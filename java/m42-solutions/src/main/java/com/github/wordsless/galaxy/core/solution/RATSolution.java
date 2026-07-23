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
 * RATSolution — RAT (Retrieval Augmented Thinking) solution.
 *
 * <p>Interleaves retrieval with chain-of-thought reasoning. At each reasoning
 * step, identifies information needs, retrieves relevant documents, and
 * continues the reasoning chain with the retrieved evidence.
 */
public class RATSolution extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(RATSolution.class.getName());

    private final RatActivitySpace space;
    private final int maxSteps;

    public RATSolution(RatActivitySpace space, int maxSteps) {
        this.space = space;
        this.maxSteps = maxSteps > 0 ? maxSteps : 6;
    }

    public RatActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(RatReasonState.class, space.getReasonFunc());
        sm.register(RatRetrieveState.class, space.getRetrieveFunc());
        sm.register(RatAnswerState.class, space.getAnswerFunc());
    }

    @Override
    @SuppressWarnings("unchecked")
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[RAT] No context available";

        List<String> reasoningChain = new ArrayList<>();
        ctx.put("ratReasoningChain", reasoningChain);

        for (int step = 0; step < maxSteps; step++) {
            ctx.put("ratStep", step);

            // Reason step: produce next reasoning step or identify info need
            Object reasonObj = sm.next(RatReasonState.class, ctx);
            String reason = reasonObj instanceof String ? (String) reasonObj : null;
            if (reason == null || reason.isBlank()) break;

            reasoningChain.add(reason);

            // Check if we can answer now
            Object ansObj = sm.next(RatAnswerState.class, ctx);
            String answer = ansObj instanceof String ? (String) ansObj : null;
            if (answer != null && !answer.isBlank()) {
                String trajectory = String.join("\n", reasoningChain);
                return "[RAT Reasoning]\n" + trajectory + "\n\n[RAT Answer]\n" + answer;
            }

            // Retrieve for the current reasoning step
            sm.next(RatRetrieveState.class, ctx);
        }

        String trajectory = String.join("\n", reasoningChain);
        String finalAnswer = sm.next(RatAnswerState.class, ctx);
        if (finalAnswer == null || finalAnswer.isBlank()) {
            return "[RAT] Insufficient reasoning. Chain:\n" + trajectory;
        }
        return "[RAT Reasoning]\n" + trajectory + "\n\n[RAT Answer]\n" + finalAnswer;
    }

    // ==================== Custom States ====================

    public static class RatReasonState extends com.github.wordsless.galaxy.core.state.State {}
    public static class RatRetrieveState extends com.github.wordsless.galaxy.core.state.State {}
    public static class RatAnswerState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class RatActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(RatActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate reasonTemplate;
        private ChatModelRequestTemplate answerTemplate;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getReasonTemplate() { return reasonTemplate; }
        public void setReasonTemplate(ChatModelRequestTemplate template) { this.reasonTemplate = template; }
        public ChatModelRequestTemplate getAnswerTemplate() { return answerTemplate; }
        public void setAnswerTemplate(ChatModelRequestTemplate template) { this.answerTemplate = template; }

        // ==================== Reason ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> reasonFunc = (args) -> {
            if (delegator == null || reasonTemplate == null) return "";

            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || ctx.getRawQuery() == null) return "";

            List<String> chain = (List<String>) args.get("ratReasoningChain") instanceof List ? (List<String>) args.get("ratReasoningChain") : List.of();
            String chainText = chain.isEmpty() ? "" : String.join("\n", chain);

            Context reasonCtx = new Context();
            reasonCtx.setRawQuery(ctx.getRawQuery());
            reasonCtx.setRewrittenQuery(new Query("reasoning_so_far:\n" + chainText));

            try {
                String result = delegator.delegate(
                        reasonTemplate.withQuery(ctx.getRawQuery()).withContext(reasonCtx), null);
                return result != null ? result.trim() : "";
            } catch (Exception e) {
                log.warning("RAT reasoning failed: " + e.getMessage());
                return "";
            }
        };

        public Function<Map<String, ?>, String> getReasonFunc() { return reasonFunc; }

        // ==================== Retrieve ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, List<Document>> retrieveFunc = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retriever == null) return List.of();

            List<String> chain = (List<String>) args.get("ratReasoningChain") instanceof List ? (List<String>) args.get("ratReasoningChain") : List.of();
            String lastReason = chain.isEmpty() ? "" : chain.get(chain.size() - 1);

            // Use the last reasoning step as retrieval query
            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (lastReason != null && !lastReason.isBlank()) {
                Query retrievalQuery = new Query(query.getText() + " " + lastReason);
                List<Document> docs = retriever.retrieve(retrievalQuery);
                ctx.getReferences().put(retrievalQuery, docs);
                return docs;
            }

            if (query == null) return List.of();
            List<Document> docs = retriever.retrieve(query);
            ctx.getReferences().put(query, docs);
            return docs;
        };

        public Function<Map<String, ?>, List<Document>> getRetrieveFunc() { return retrieveFunc; }

        // ==================== Answer ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> answerFunc = (args) -> {
            if (delegator == null || answerTemplate == null) return "";

            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || ctx.getRawQuery() == null) return "";

            List<String> chain = (List<String>) args.get("ratReasoningChain") instanceof List ? (List<String>) args.get("ratReasoningChain") : List.of();

            try {
                String result = delegator.delegate(
                        answerTemplate.withQuery(ctx.getRawQuery()).withContext(ctx), null);
                if (result != null && !result.isBlank()) return result.trim();
            } catch (Exception e) {
                log.fine("RAT answer check failed: " + e.getMessage());
            }

            return "";
        };

        public Function<Map<String, ?>, String> getAnswerFunc() { return answerFunc; }

        @Override
        public Function<Map<String, ?>, String> getAnswerGenerator() {
            return answerFunc;
        }
    }
}
