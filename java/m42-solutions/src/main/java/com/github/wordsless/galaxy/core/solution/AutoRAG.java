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
 * AutoRAG — Auto-RAG solution.
 *
 * <p>Automatically decides whether to retrieve, retrieve multiple times,
 * or generate directly based on LLM judgment. Supports three modes:
 * <ul>
 *   <li>GENERATE — answer directly without retrieval</li>
 *   <li>RETRIEVE_ONCE — single retrieval then generate</li>
 *   <li>RETRIEVE_MULTI — iterative multi-step retrieval</li>
 * </ul>
 */
public class AutoRAG extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(AutoRAG.class.getName());

    public enum Decision { GENERATE, RETRIEVE_ONCE, RETRIEVE_MULTI }

    private final AutoRagActivitySpace space;
    private final int maxIterations;

    public AutoRAG(AutoRagActivitySpace space, int maxIterations) {
        this.space = space;
        this.maxIterations = maxIterations > 0 ? maxIterations : 3;
    }

    public AutoRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(AutoRagDecideState.class, space.getDecideAction());
        sm.register(NaiveRetrieveStrategyState.class, space.getRetrieveOnce());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        Decision decision = sm.next(AutoRagDecideState.class, ctx);
        if (decision == null) decision = Decision.RETRIEVE_ONCE;

        return switch (decision) {
            case GENERATE -> sm.next(GenerateAnswerState.class, ctx);
            case RETRIEVE_ONCE -> {
                sm.next(NaiveRetrieveStrategyState.class, ctx);
                yield sm.next(GenerateAnswerState.class, ctx);
            }
            case RETRIEVE_MULTI -> {
                for (int i = 0; i < maxIterations; i++) {
                    ctx.put("autoRagIteration", i);
                    sm.next(NaiveRetrieveStrategyState.class, ctx);

                    if (i < maxIterations - 1) {
                        // Check if we should continue retrieving
                        Decision cont = checkContinue(ctx);
                        if (cont != Decision.RETRIEVE_MULTI) break;
                    }
                }
                yield sm.next(GenerateAnswerState.class, ctx);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private Decision checkContinue(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null || space.delegator == null) return Decision.RETRIEVE_ONCE;
        // Check accumulated evidence sufficiency via LLM
        try {
            ChatModelRequestTemplate req = space.decisionTemplate
                    .withQuery(context.getRawQuery())
                    .withContext(context);
            String result = space.delegator.delegate(req, null);
            if (result != null) {
                String upper = result.trim().toUpperCase();
                if (upper.contains("GENERATE") || upper.contains("STOP")) return Decision.GENERATE;
                if (upper.contains("RETRIEVE_ONCE") || upper.contains("SINGLE")) return Decision.RETRIEVE_ONCE;
            }
        } catch (Exception e) {
            log.fine("Continue check failed: " + e.getMessage());
        }
        return Decision.RETRIEVE_MULTI;
    }

    // ==================== Custom States ====================

    public static class AutoRagDecideState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class AutoRagActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(AutoRagActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate decisionTemplate;
        private ChatModelRequestTemplate generateTemplate;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getDecisionTemplate() { return decisionTemplate; }
        public void setDecisionTemplate(ChatModelRequestTemplate template) { this.decisionTemplate = template; }
        public ChatModelRequestTemplate getGenerateTemplate() { return generateTemplate; }
        public void setGenerateTemplate(ChatModelRequestTemplate template) { this.generateTemplate = template; }

        // ==================== Decide Action ====================

        private final Function<Map<String, ?>, Decision> decideAction = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || ctx.getRawQuery() == null) return Decision.RETRIEVE_ONCE;
            if (delegator == null || decisionTemplate == null) return Decision.RETRIEVE_ONCE;

            try {
                String result = delegator.delegate(
                        decisionTemplate.withQuery(ctx.getRawQuery()).withContext(ctx), null);
                if (result != null) {
                    String upper = result.trim().toUpperCase();
                    if (upper.contains("GENERATE")) return Decision.GENERATE;
                    if (upper.contains("MULTI") || upper.contains("ITERATIVE")) return Decision.RETRIEVE_MULTI;
                }
            } catch (Exception e) {
                log.warning("AutoRAG decision failed: " + e.getMessage());
            }
            return Decision.RETRIEVE_ONCE;
        };

        public Function<Map<String, ?>, Decision> getDecideAction() { return decideAction; }

        // ==================== Retrieve Once ====================

        private final Function<Map<String, ?>, List<Document>> retrieveOnce = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retriever == null) return List.of();

            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (query == null) return List.of();

            List<Document> docs = retriever.retrieve(query);
            ctx.getReferences().put(query, docs);
            return docs;
        };

        public Function<Map<String, ?>, List<Document>> getRetrieveOnce() { return retrieveOnce; }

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
                        log.warning("AutoRAG generation failed: " + e.getMessage());
                    }
                }

                // Fallback
                List<Document> docs = ctx.getReferences().values().stream()
                        .flatMap(List::stream)
                        .toList();
                StringBuilder sb = new StringBuilder();
                sb.append("[AutoRAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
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
