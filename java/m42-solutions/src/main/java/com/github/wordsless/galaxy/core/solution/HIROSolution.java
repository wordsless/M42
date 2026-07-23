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
 * HIROSolution — HIRO (Hierarchical Iterative Retrieval Optimization) solution.
 *
 * <p>Multi-step retrieval with hierarchical refinement. Retrieves at multiple
 * granularity levels (coarse → fine), using results from each level to inform
 * the next retrieval step.
 */
public class HIROSolution extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(HIROSolution.class.getName());

    private final HiroActivitySpace space;
    private final int numLevels;
    private final int maxIterationsPerLevel;

    public HIROSolution(HiroActivitySpace space, int numLevels, int maxIterationsPerLevel) {
        this.space = space;
        this.numLevels = Math.max(numLevels, 2);
        this.maxIterationsPerLevel = Math.max(maxIterationsPerLevel, 1);
    }

    public HiroActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(HiroCoarseRetrieveState.class, space.getCoarseRetrieve());
        sm.register(HiroFineRetrieveState.class, space.getFineRetrieve());
        sm.register(HiroRefineState.class, space.getRefine());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[HIRO] No context available";

        // Level 1: Coarse retrieval
        sm.next(HiroCoarseRetrieveState.class, ctx);

        // Intermediate levels: refine and retrieve
        for (int level = 1; level < numLevels - 1; level++) {
            ctx.put("hiroLevel", level);
            sm.next(HiroRefineState.class, ctx);
            sm.next(HiroFineRetrieveState.class, ctx);
        }

        // Final level: refine and generate
        if (numLevels > 1) {
            ctx.put("hiroLevel", numLevels - 1);
            sm.next(HiroRefineState.class, ctx);
        }

        return sm.next(GenerateAnswerState.class, ctx);
    }

    // ==================== Custom States ====================

    public static class HiroCoarseRetrieveState extends com.github.wordsless.galaxy.core.state.State {}
    public static class HiroFineRetrieveState extends com.github.wordsless.galaxy.core.state.State {}
    public static class HiroRefineState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class HiroActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(HiroActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate refineTemplate;
        private ChatModelRequestTemplate generateTemplate;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getRefineTemplate() { return refineTemplate; }
        public void setRefineTemplate(ChatModelRequestTemplate template) { this.refineTemplate = template; }
        public ChatModelRequestTemplate getGenerateTemplate() { return generateTemplate; }
        public void setGenerateTemplate(ChatModelRequestTemplate template) { this.generateTemplate = template; }

        // ==================== Coarse Retrieve ====================

        private final Function<Map<String, ?>, List<Document>> coarseRetrieve = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retriever == null) return List.of();

            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (query == null) return List.of();

            List<Document> docs = retriever.retrieve(query);
            ctx.getReferences().put(query, docs);
            return docs;
        };

        public Function<Map<String, ?>, List<Document>> getCoarseRetrieve() { return coarseRetrieve; }

        // ==================== Refine ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> refine = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || delegator == null || refineTemplate == null) return "";

            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (query == null) return "";

            try {
                String result = delegator.delegate(
                        refineTemplate.withQuery(query).withContext(ctx), null);
                if (result != null && !result.isBlank()) {
                    Map<String, Object> hiroArgs = (Map<String, Object>) args; hiroArgs.put("hiroRefinedQuery", result.trim());
                    return result.trim();
                }
            } catch (Exception e) {
                log.warning("HIRO refine failed: " + e.getMessage());
            }
            return "";
        };

        public Function<Map<String, ?>, String> getRefine() { return refine; }

        // ==================== Fine Retrieve ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, List<Document>> fineRetrieve = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retriever == null) return List.of();

            Object refinedObj = args.get("hiroRefinedQuery");
            String refinedQuery = refinedObj instanceof String ? (String) refinedObj : "";
            String queryText = refinedQuery != null && !refinedQuery.isBlank() ? refinedQuery
                    : (ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery().getText()
                    : ctx.getRawQuery() != null ? ctx.getRawQuery().getText() : "");

            if (queryText.isBlank()) return List.of();

            Query fineQuery = new Query(queryText);
            List<Document> docs = retriever.retrieve(fineQuery);
            ctx.getReferences().put(fineQuery, docs);
            return docs;
        };

        public Function<Map<String, ?>, List<Document>> getFineRetrieve() { return fineRetrieve; }

        // ==================== Generate Answer ====================

        @Override
        public Function<Map<String, ?>, String> getAnswerGenerator() {
            return (args) -> {
                Context ctx = arg(args, "context", Context.class);
                if (ctx == null) return "";

                Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();

                if (delegator != null && generateTemplate != null) {
                    try {
                        String result = delegator.delegate(
                                generateTemplate.withQuery(query).withContext(ctx), null);
                        if (result != null && !result.isBlank()) return result;
                    } catch (Exception e) {
                        log.warning("HIRO generation failed: " + e.getMessage());
                    }
                }

                List<Document> docs = ctx.getReferences().values().stream()
                        .flatMap(List::stream)
                        .toList();
                StringBuilder sb = new StringBuilder();
                sb.append("[HIRO Answer for: ").append(query != null ? query.getText() : "").append("]\n");
                sb.append("\n--- Retrieved Documents ---\n");
                for (int i = 0; i < docs.size(); i++) {
                    Document d = docs.get(i);
                    sb.append("[").append(i + 1).append("] ")
                            .append(d.getTitle() != null ? d.getTitle() : "(no title)").append("\n")
                            .append(d.getContent()).append("\n\n");
                }
                return sb.toString();
            };
        }
    }
}
