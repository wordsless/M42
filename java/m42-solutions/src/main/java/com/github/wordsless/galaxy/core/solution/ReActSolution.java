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
 * ReActSolution — ReAct (Reasoning + Acting) solution.
 *
 * <p>Implements the ReAct pattern: Thought → Action → Observation → ... → Final Answer.
 * Iteratively reasons (via LLM), acts (retrieves documents), observes results,
 * and continues until a final answer is produced.
 */
public class ReActSolution extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(ReActSolution.class.getName());

    private final ReActActivitySpace space;
    private final int maxSteps;

    public ReActSolution(ReActActivitySpace space, int maxSteps) {
        this.space = space;
        this.maxSteps = maxSteps > 0 ? maxSteps : 10;
    }

    public ReActActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(ReActThoughtState.class, space.getThoughtFunc());
        sm.register(ReActActionState.class, space.getActionFunc());
        sm.register(ReActObserveState.class, space.getObserveFunc());
    }

    @Override
    @SuppressWarnings("unchecked")
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[ReAct] No context available";

        StringBuilder trajectory = new StringBuilder();
        ctx.put("reactTrajectory", trajectory);

        for (int step = 0; step < maxSteps; step++) {
            ctx.put("reactStep", step);

            // Thought
            String thought = sm.next(ReActThoughtState.class, ctx);
            if (thought != null && !thought.isBlank()) {
                trajectory.append("Thought ").append(step).append(": ").append(thought).append("\n");
            }

            // Action
            String action = sm.next(ReActActionState.class, ctx);
            if (action == null || action.isBlank()) break;

            // Check if this is a final answer
            if (action.startsWith("[FINAL]") || action.startsWith("ANSWER:")) {
                String answer = action.replaceFirst("^\\[FINAL\\]\\s*", "")
                        .replaceFirst("^ANSWER:\\s*", "");
                return "[ReAct] " + answer.trim();
            }

            trajectory.append("Action ").append(step).append(": ").append(action).append("\n");

            // Observation (retrieve based on action)
            String observation = sm.next(ReActObserveState.class, ctx);
            if (observation != null && !observation.isBlank()) {
                trajectory.append("Observation ").append(step).append(": ").append(observation).append("\n");
            }
        }

        return "[ReAct] Max steps reached. Trajectory:\n" + trajectory;
    }

    // ==================== Custom States ====================

    public static class ReActThoughtState extends com.github.wordsless.galaxy.core.state.State {}
    public static class ReActActionState extends com.github.wordsless.galaxy.core.state.State {}
    public static class ReActObserveState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class ReActActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(ReActActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate reactTemplate;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getReactTemplate() { return reactTemplate; }
        public void setReactTemplate(ChatModelRequestTemplate template) { this.reactTemplate = template; }

        // ==================== Thought ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> thoughtFunc = (args) -> {
            if (delegator == null || reactTemplate == null) return "";

            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || ctx.getRawQuery() == null) return "";

            StringBuilder trajectory = (StringBuilder) args.get("reactTrajectory");
            String contextStr = trajectory != null ? trajectory.toString() : "";

            Context thoughtCtx = new Context();
            thoughtCtx.setRawQuery(ctx.getRawQuery());
            thoughtCtx.setRewrittenQuery(new Query("trajectory:\n" + contextStr));

            try {
                // For thought generation, we prompt with "Think about what to do next"
                ChatModelRequestTemplate req = reactTemplate
                        .withQuery(new Query(ctx.getRawQuery().getText() + "\n\n[Think step by step]"))
                        .withContext(thoughtCtx);
                String result = delegator.delegate(req, null);
                return result != null ? result.trim() : "";
            } catch (Exception e) {
                log.warning("ReAct thought failed: " + e.getMessage());
                return "";
            }
        };

        public Function<Map<String, ?>, String> getThoughtFunc() { return thoughtFunc; }

        // ==================== Action ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> actionFunc = (args) -> {
            if (delegator == null || reactTemplate == null) return "";

            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || ctx.getRawQuery() == null) return "";

            StringBuilder trajectory = (StringBuilder) args.get("reactTrajectory");
            String contextStr = trajectory != null ? trajectory.toString() : "";

            Context actionCtx = new Context();
            actionCtx.setRawQuery(ctx.getRawQuery());
            actionCtx.setRewrittenQuery(new Query("trajectory:\n" + contextStr));

            try {
                ChatModelRequestTemplate req = reactTemplate
                        .withQuery(new Query(ctx.getRawQuery().getText()
                                + "\n\n[Decide next action: Retrieve, Search, or Answer]"))
                        .withContext(actionCtx);
                String result = delegator.delegate(req, null);
                return result != null ? result.trim() : "";
            } catch (Exception e) {
                log.warning("ReAct action failed: " + e.getMessage());
                return "";
            }
        };

        public Function<Map<String, ?>, String> getActionFunc() { return actionFunc; }

        // ==================== Observe ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> observeFunc = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retriever == null) return "";

            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (query == null) return "";

            List<Document> docs = retriever.retrieve(query);
            ctx.getReferences().put(query, docs);

            if (docs.isEmpty()) return "No relevant documents found.";

            StringBuilder obs = new StringBuilder();
            obs.append("Retrieved ").append(docs.size()).append(" documents:\n");
            for (int i = 0; i < Math.min(docs.size(), 3); i++) {
                Document d = docs.get(i);
                obs.append("- ").append(d.getTitle() != null ? d.getTitle() : "(doc)")
                        .append(": ").append(truncate(d.getContent(), 200)).append("\n");
            }
            return obs.toString().trim();
        };

        public Function<Map<String, ?>, String> getObserveFunc() { return observeFunc; }

        @Override
        public Function<Map<String, ?>, String> getAnswerGenerator() {
            return actionFunc;
        }

        private static String truncate(String text, int maxLen) {
            if (text == null || text.length() <= maxLen) return text != null ? text : "";
            return text.substring(0, maxLen) + "...";
        }
    }
}
