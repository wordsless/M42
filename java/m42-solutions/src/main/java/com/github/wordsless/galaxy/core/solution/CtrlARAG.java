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
 * CtrlARAG — CtrlA (Confidence-aware RAG) solution.
 *
 * <p>Uses confidence scoring to decide whether retrieved documents are sufficient
 * for answer generation. If confidence is low, triggers re-retrieval with
 * adjusted queries or alternative strategies.
 */
public class CtrlARAG extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(CtrlARAG.class.getName());

    private final CtrlAActivitySpace space;
    private final int maxRetrievalAttempts;
    private final double confidenceThreshold;

    public CtrlARAG(CtrlAActivitySpace space, int maxRetrievalAttempts, double confidenceThreshold) {
        this.space = space;
        this.maxRetrievalAttempts = Math.max(maxRetrievalAttempts, 1);
        this.confidenceThreshold = confidenceThreshold;
    }

    public CtrlAActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(CtrlARetrieveState.class, space.getRetrieveFunc());
        sm.register(CtrlAConfidenceState.class, space.getConfidenceCheck());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[CtrlA] No context available";

        for (int attempt = 0; attempt < maxRetrievalAttempts; attempt++) {
            ctx.put("ctrlAAttempt", attempt);

            // Retrieve
            sm.next(CtrlARetrieveState.class, ctx);

            // Check confidence
            Object confObj = sm.next(CtrlAConfidenceState.class, ctx);
            Double confidence = confObj instanceof Double ? (Double) confObj : null;
            if (confidence == null) confidence = 0.0;

            if (confidence >= confidenceThreshold) {
                ctx.put("ctrlAConfidence", confidence);
                return sm.next(GenerateAnswerState.class, ctx);
            }

            log.fine("CtrlA: confidence=" + confidence + " below threshold=" + confidenceThreshold
                    + ", attempt=" + (attempt + 1) + "/" + maxRetrievalAttempts);

            // Not confident enough — prepare for re-retrieval
            context.getReferences().clear();
        }

        // Max attempts reached, generate with what we have
        ctx.put("ctrlAConfidence", 0.0);
        return sm.next(GenerateAnswerState.class, ctx);
    }

    // ==================== Custom States ====================

    public static class CtrlARetrieveState extends com.github.wordsless.galaxy.core.state.State {}
    public static class CtrlAConfidenceState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class CtrlAActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(CtrlAActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate confidenceTemplate;
        private ChatModelRequestTemplate generateTemplate;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getConfidenceTemplate() { return confidenceTemplate; }
        public void setConfidenceTemplate(ChatModelRequestTemplate template) { this.confidenceTemplate = template; }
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

        // ==================== Confidence Check ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, Double> confidenceCheck = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null) return 0.0;

            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (query == null) return 0.0;

            List<Document> docs = ctx.getReferences().values().stream()
                    .flatMap(List::stream)
                    .toList();
            if (docs.isEmpty()) return 0.0;

            if (delegator == null || confidenceTemplate == null) {
                // Simple heuristic: confidence based on number of docs
                return Math.min(1.0, docs.size() / 5.0);
            }

            try {
                String result = delegator.delegate(
                        confidenceTemplate.withQuery(query).withContext(ctx), null);
                if (result != null) {
                    return parseConfidence(result.trim());
                }
            } catch (Exception e) {
                log.warning("Confidence check failed: " + e.getMessage());
            }

            return 0.5;
        };

        public Function<Map<String, ?>, Double> getConfidenceCheck() { return confidenceCheck; }

        private double parseConfidence(String text) {
            try {
                var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                var tree = mapper.readTree(text);
                if (tree.has("confidence")) {
                    return Math.max(0, Math.min(1, tree.get("confidence").asDouble()));
                }
                if (tree.has("score")) {
                    return Math.max(0, Math.min(1, tree.get("score").asDouble() / 10.0));
                }
            } catch (Exception ignored) {}
            // Fallback: extract number
            String cleaned = text.replaceAll("[^0-9.]", "").trim();
            if (!cleaned.isEmpty()) {
                try {
                    double val = Double.parseDouble(cleaned);
                    return Math.max(0, Math.min(1, val > 1 ? val / 10.0 : val));
                } catch (NumberFormatException ignored) {}
            }
            return 0.5;
        }

        // ==================== Generate Answer ====================

        @Override
        public Function<Map<String, ?>, String> getAnswerGenerator() {
            return (args) -> {
                Context ctx = arg(args, "context", Context.class);
                if (ctx == null) return "";

                Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
                double confidence = args.get("ctrlAConfidence") instanceof Double ? (double) args.get("ctrlAConfidence") : 0.0;

                if (delegator != null && generateTemplate != null) {
                    try {
                        String result = delegator.delegate(
                                generateTemplate.withQuery(query).withContext(ctx), null);
                        if (result != null && !result.isBlank()) {
                            return "[CtrlA confidence=" + String.format("%.2f", confidence) + "]\n" + result;
                        }
                    } catch (Exception e) {
                        log.warning("CtrlA generation failed: " + e.getMessage());
                    }
                }

                List<Document> docs = ctx.getReferences().values().stream()
                        .flatMap(List::stream)
                        .toList();
                StringBuilder sb = new StringBuilder();
                sb.append("[CtrlA confidence=").append(String.format("%.2f", confidence));
                sb.append(" Answer for: ").append(query != null ? query.getText() : "").append("]\n");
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
