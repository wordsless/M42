package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Context.Conversation;
import com.github.wordsless.galaxy.core.entity.Context.ConversationType;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.state.GenerateAnswerState;
import com.github.wordsless.galaxy.core.state.NaiveRetrieveStrategyState;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * ConvRAG — Conversational RAG solution.
 *
 * <p>Maintains conversation history and uses it for context-enhanced retrieval.
 * The conversation history is used to disambiguate queries and provide
 * context-aware answers.
 */
public class ConvRAG extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(ConvRAG.class.getName());

    private final ConvRagActivitySpace space;
    private final int maxHistoryTurns;

    public ConvRAG(ConvRagActivitySpace space, int maxHistoryTurns) {
        this.space = space;
        this.maxHistoryTurns = Math.max(maxHistoryTurns, 1);
    }

    public ConvRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(ConvRagContextualizeState.class, space.getContextualizeQuery());
        sm.register(NaiveRetrieveStrategyState.class, space.getRetrieveFunc());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[ConvRAG] No context available";

        // Build conversation history from context
        List<Conversation> history = context.getConversations();
        if (history != null && !history.isEmpty()) {
            ctx.put("convHistory", history);
        }

        // Contextualize the query using conversation history
        sm.next(ConvRagContextualizeState.class, ctx);

        // Retrieve with contextualized query
        sm.next(NaiveRetrieveStrategyState.class, ctx);

        // Record current turn
        String answer = sm.next(GenerateAnswerState.class, ctx);
        recordTurn(context, ctx, answer);

        return answer;
    }

    private void recordTurn(Context context, Map<String, Object> ctx, String answer) {
        Query rawQuery = context.getRawQuery();
        if (rawQuery != null) {
            Conversation userTurn = new Conversation()
                    .withRole("user")
                    .withContent(rawQuery.getText())
                    .withTimestamp(System.currentTimeMillis())
                    .withType(ConversationType.NORMAL);
            context.getConversations().add(userTurn);
        }

        if (answer != null && !answer.isBlank()) {
            Conversation assistantTurn = new Conversation()
                    .withRole("assistant")
                    .withContent(answer)
                    .withTimestamp(System.currentTimeMillis())
                    .withType(ConversationType.NORMAL);
            context.getConversations().add(assistantTurn);
        }

        // Trim old history
        while (context.getConversations().size() > maxHistoryTurns * 2) {
            context.getConversations().remove(0);
        }
    }

    // ==================== Custom States ====================

    public static class ConvRagContextualizeState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class ConvRagActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(ConvRagActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate contextualizeTemplate;
        private ChatModelRequestTemplate generateTemplate;
        private final int maxHistoryTurns = 5;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getContextualizeTemplate() { return contextualizeTemplate; }
        public void setContextualizeTemplate(ChatModelRequestTemplate template) { this.contextualizeTemplate = template; }
        public ChatModelRequestTemplate getGenerateTemplate() { return generateTemplate; }
        public void setGenerateTemplate(ChatModelRequestTemplate template) { this.generateTemplate = template; }

        // ==================== Contextualize Query ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, String> contextualizeQuery = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null) return "";

            List<Conversation> history = (List<Conversation>) args.get("convHistory");
            Query originalQuery = ctx.getRawQuery();
            if (originalQuery == null) return "";

            if (history == null || history.isEmpty() || delegator == null || contextualizeTemplate == null) {
                ctx.setRewrittenQuery(originalQuery);
                return originalQuery.getText();
            }

            try {
                // Build history context
                StringBuilder historySb = new StringBuilder();
                int start = Math.max(0, history.size() - maxHistoryTurns * 2);
                for (int i = start; i < history.size(); i++) {
                    Conversation conv = history.get(i);
                    historySb.append(conv.getRole()).append(": ").append(conv.getContent()).append("\n");
                }

                Context ctxWithHistory = new Context();
                ctxWithHistory.setRawQuery(originalQuery);
                ctxWithHistory.setRewrittenQuery(new Query("history:\n" + historySb.toString().trim()));

                String result = delegator.delegate(
                        contextualizeTemplate.withQuery(originalQuery).withContext(ctxWithHistory), null);
                if (result != null && !result.isBlank()) {
                    String contextualized = extractContextualizedQuery(result);
                    if (contextualized != null && !contextualized.isBlank()) {
                        Query rewritten = new Query(contextualized.trim());
                        ctx.setRewrittenQuery(rewritten);
                        return contextualized.trim();
                    }
                }
            } catch (Exception e) {
                log.warning("Query contextualization failed: " + e.getMessage());
            }

            ctx.setRewrittenQuery(originalQuery);
            return originalQuery.getText();
        };

        public Function<Map<String, ?>, String> getContextualizeQuery() { return contextualizeQuery; }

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
                        log.warning("ConvRAG generation failed: " + e.getMessage());
                    }
                }

                List<Document> docs = ctx.getReferences().values().stream()
                        .flatMap(List::stream)
                        .toList();
                StringBuilder sb = new StringBuilder();
                sb.append("[ConvRAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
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

        private String extractContextualizedQuery(String text) {
            try {
                var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                var tree = mapper.readTree(text);
                if (tree.has("contextualized_query")) {
                    return tree.get("contextualized_query").asText();
                }
                if (tree.has("rewritten_query")) {
                    return tree.get("rewritten_query").asText();
                }
                if (tree.has("query")) {
                    return tree.get("query").asText();
                }
            } catch (Exception ignored) {}
            return text.trim();
        }
    }
}
