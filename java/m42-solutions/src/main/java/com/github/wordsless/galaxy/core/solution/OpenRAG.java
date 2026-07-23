package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.state.GenerateAnswerState;
import com.github.wordsless.galaxy.core.state.NaiveRetrieveStrategyState;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * OpenRAG — Open-RAG solution.
 *
 * <p>Mirrors Self-RAG but with an open-source model focus. Implements a
 * retrieve → reflect → generate cycle. Reflection evaluates retrieved
 * documents for relevance and utility, filtering out noise before generation.
 */
public class OpenRAG extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(OpenRAG.class.getName());

    private final OpenRagActivitySpace space;
    private final int maxRetries;

    public OpenRAG(OpenRagActivitySpace space, int maxRetries) {
        this.space = space;
        this.maxRetries = Math.max(maxRetries, 1);
    }

    public OpenRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(OpenRagRetrieveState.class, space.getRetrieveFunc());
        sm.register(OpenRagReflectState.class, space.getReflectFunc());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @SuppressWarnings("unchecked")
    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[OpenRAG] No context available";

        // Retrieve
        sm.next(OpenRagRetrieveState.class, ctx);

        // Reflect — may signal re-retrieval
        List<Document> filtered = sm.next(OpenRagReflectState.class, ctx);
        int retryCount = 0;

        while (filtered == null && retryCount < maxRetries) {
            retryCount++;
            ctx.put("openragRetryCount", retryCount);
            sm.next(OpenRagRetrieveState.class, ctx);
            filtered = sm.next(OpenRagReflectState.class, ctx);
        }

        if (filtered != null) {
            // Update references with filtered docs
            ctx.put("openragFilteredDocs", filtered);
        }

        return sm.next(GenerateAnswerState.class, ctx);
    }

    // ==================== Custom States ====================

    public static class OpenRagRetrieveState extends com.github.wordsless.galaxy.core.state.State {}
    public static class OpenRagReflectState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class OpenRagActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(OpenRagActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate reflectTemplate;
        private ChatModelRequestTemplate generateTemplate;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getReflectTemplate() { return reflectTemplate; }
        public void setReflectTemplate(ChatModelRequestTemplate template) { this.reflectTemplate = template; }
        public ChatModelRequestTemplate getGenerateTemplate() { return generateTemplate; }
        public void setGenerateTemplate(ChatModelRequestTemplate template) { this.generateTemplate = template; }

        // ==================== Retrieve ====================

        private final Function<Map<String, ?>, List<Document>> retrieveFunc = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retriever == null) return List.of();

            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (query == null) return List.of();

            List<Document> docs = retriever.retrieve(query);
            ctx.getReferences().put(query, docs);
            return docs;
        };

        public Function<Map<String, ?>, List<Document>> getRetrieveFunc() { return retrieveFunc; }

        // ==================== Reflect ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, List<Document>> reflectFunc = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null) return List.of();

            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (query == null) return List.of();

            List<Document> allDocs = ctx.getReferences().values().stream()
                    .flatMap(List::stream)
                    .toList();
            if (allDocs.isEmpty()) return List.of();

            if (delegator == null || reflectTemplate == null) return allDocs;

            List<Document> filtered = new ArrayList<>();
            boolean anyRelevant = false;

            for (Document doc : allDocs) {
                try {
                    Context docCtx = new Context();
                    docCtx.setRawQuery(query);
                    docCtx.setRewrittenQuery(new Query(doc.getContent()));
                    String result = delegator.delegate(
                            reflectTemplate.withQuery(query).withContext(docCtx), null);
                    if (result != null) {
                        String lower = result.trim().toLowerCase();
                        boolean isRelevant = lower.contains("relevant") || lower.contains("yes") || lower.contains("useful");
                        if (isRelevant) {
                            filtered.add(doc);
                            anyRelevant = true;
                        }
                    }
                } catch (Exception e) {
                    log.fine("Reflect failed for doc " + doc.getId() + ": " + e.getMessage());
                    filtered.add(doc);
                    anyRelevant = true;
                }
            }

            // If all filtered out, signal re-retrieval by returning null
            if (!anyRelevant) return null;

            return filtered;
        };

        public Function<Map<String, ?>, List<Document>> getReflectFunc() { return reflectFunc; }

        // ==================== Generate Answer ====================

        @Override
        public Function<Map<String, ?>, String> getAnswerGenerator() {
            return (args) -> {
                Context ctx = arg(args, "context", Context.class);
                if (ctx == null) return "";

                Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();

                @SuppressWarnings("unchecked")
                List<Document> filtered = (List<Document>) args.get("openragFilteredDocs");
                if (filtered == null || filtered.isEmpty()) {
                    filtered = ctx.getReferences().values().stream()
                            .flatMap(List::stream)
                            .toList();
                }

                if (delegator != null && generateTemplate != null) {
                    // Build context with filtered docs only
                    Context genCtx = new Context();
                    genCtx.setRawQuery(query);
                    Query refQuery = new Query("evidence_pool");
                    genCtx.setRewrittenQuery(refQuery);
                    Map<Query, List<Document>> refs = new HashMap<>();
                    refs.put(refQuery, filtered);
                    genCtx.setReferences(refs);

                    try {
                        String result = delegator.delegate(
                                generateTemplate.withQuery(query).withContext(genCtx), null);
                        if (result != null && !result.isBlank()) return result;
                    } catch (Exception e) {
                        log.warning("OpenRAG generation failed: " + e.getMessage());
                    }
                }

                StringBuilder sb = new StringBuilder();
                sb.append("[OpenRAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
                sb.append("\n--- Filtered Documents ---\n");
                for (int i = 0; i < filtered.size(); i++) {
                    Document d = filtered.get(i);
                    sb.append("[").append(i + 1).append("] ")
                            .append(d.getTitle() != null ? d.getTitle() : "(no title)").append("\n")
                            .append(d.getContent()).append("\n\n");
                }
                return sb.toString();
            };
        }
    }
}
