package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * FLARESolution — FLARE (Forward-Looking Active RAG) solution.
 *
 * <p>Active retrieval during generation. Generates a partial answer,
 * identifies uncertain tokens or claims, and retrieves additional
 * information to fill gaps. Iterates until the answer is complete.
 */
public class FLARESolution extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(FLARESolution.class.getName());

    private final FlareActivitySpace space;
    private final int maxIterations;

    public FLARESolution(FlareActivitySpace space, int maxIterations) {
        this.space = space;
        this.maxIterations = maxIterations > 0 ? maxIterations : 5;
    }

    public FlareActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(FlareGenerateState.class, space.getGenerateFunc());
        sm.register(FlareIdentifyGapState.class, space.getIdentifyGap());
        sm.register(FlareRetrieveState.class, space.getRetrieveFunc());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[FLARE] No context available";

        StringBuilder fullAnswer = new StringBuilder();

        for (int i = 0; i < maxIterations; i++) {
            ctx.put("flareIteration", i);

            // Generate partial answer
            Object partialObj = sm.next(FlareGenerateState.class, ctx);
            String partial = partialObj instanceof String ? (String) partialObj : null;
            if (partial == null || partial.isBlank()) break;

            fullAnswer.append(partial);

            // Check if answer is complete
            Object gapObj = sm.next(FlareIdentifyGapState.class, ctx);
            String gap = gapObj instanceof String ? (String) gapObj : null;
            if (gap == null || gap.isBlank() || "[COMPLETE]".equals(gap)) {
                break;
            }

            // Retrieve additional info for the gap
            ctx.put("flareGap", gap);
            sm.next(FlareRetrieveState.class, ctx);
        }

        return fullAnswer.toString().isBlank()
                ? "[FLARE] Failed to generate answer"
                : fullAnswer.toString();
    }

    // ==================== Custom States ====================

    public static class FlareGenerateState extends com.github.wordsless.galaxy.core.state.State {}
    public static class FlareIdentifyGapState extends com.github.wordsless.galaxy.core.state.State {}
    public static class FlareRetrieveState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class FlareActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(FlareActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate generateTemplate;
        private ChatModelRequestTemplate gapTemplate;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getGenerateTemplate() { return generateTemplate; }
        public void setGenerateTemplate(ChatModelRequestTemplate template) { this.generateTemplate = template; }
        public ChatModelRequestTemplate getGapTemplate() { return gapTemplate; }
        public void setGapTemplate(ChatModelRequestTemplate template) { this.gapTemplate = template; }

        // ==================== Generate Partial ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> generateFunc = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || ctx.getRawQuery() == null) return "";

            String partialSoFar = args.get("flarePartialAnswer") instanceof String ? (String) args.get("flarePartialAnswer") : "";

            if (delegator != null && generateTemplate != null) {
                Context genCtx = new Context();
                genCtx.setRawQuery(ctx.getRawQuery());
                genCtx.setRewrittenQuery(new Query("partial: " + partialSoFar));
                try {
                    String result = delegator.delegate(
                            generateTemplate.withQuery(ctx.getRawQuery()).withContext(genCtx), null);
                    if (result != null && !result.isBlank()) {
                        // safe cast
            ((Map<String, Object>) args).put("flarePartialAnswer", partialSoFar + " " + result.trim());
                        return result.trim();
                    }
                } catch (Exception e) {
                    log.warning("FLARE generation failed: " + e.getMessage());
                }
            }

            return "[FLARE partial]";
        };

        public Function<Map<String, ?>, String> getGenerateFunc() { return generateFunc; }

        // ==================== Identify Gap ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> identifyGap = (args) -> {
            if (delegator == null || gapTemplate == null) return "[COMPLETE]";

            Context ctx = arg(args, "context", Context.class);
            if (ctx == null) return "[COMPLETE]";

            String partialAnswer = args.get("flarePartialAnswer") instanceof String ? (String) args.get("flarePartialAnswer") : "";

            try {
                Context gapCtx = new Context();
                gapCtx.setRawQuery(ctx.getRawQuery());
                gapCtx.setRewrittenQuery(new Query("partial_answer: " + partialAnswer));
                String result = delegator.delegate(
                        gapTemplate.withQuery(ctx.getRawQuery()).withContext(gapCtx), null);
                if (result != null) {
                    String trimmed = result.trim();
                    if (trimmed.isEmpty() || trimmed.toUpperCase().contains("COMPLETE")
                            || trimmed.toUpperCase().contains("NONE")) {
                        return "[COMPLETE]";
                    }
                    return extractGap(trimmed);
                }
            } catch (Exception e) {
                log.warning("FLARE gap identification failed: " + e.getMessage());
            }

            return "[COMPLETE]";
        };

        public Function<Map<String, ?>, String> getIdentifyGap() { return identifyGap; }

        // ==================== Retrieve for Gap ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, List<Document>> retrieveFunc = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retriever == null) return List.of();

            String gap = (String) args.get("flareGap");
            if (gap == null || gap.isBlank()) return List.of();

            Query gapQuery = new Query(gap);
            List<Document> docs = retriever.retrieve(gapQuery);
            ctx.getReferences().put(gapQuery, docs);
            return docs;
        };

        public Function<Map<String, ?>, List<Document>> getRetrieveFunc() { return retrieveFunc; }

        @Override
        public Function<Map<String, ?>, String> getAnswerGenerator() {
            return generateFunc;
        }

        private String extractGap(String text) {
            try {
                var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                var tree = mapper.readTree(text);
                if (tree.has("gap")) return tree.get("gap").asText();
                if (tree.has("missing_info")) return tree.get("missing_info").asText();
                if (tree.has("question")) return tree.get("question").asText();
            } catch (Exception ignored) {}
            return text;
        }
    }
}
