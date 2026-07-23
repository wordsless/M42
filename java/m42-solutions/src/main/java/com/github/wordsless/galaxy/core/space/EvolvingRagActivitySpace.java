package com.github.wordsless.galaxy.core.space;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * EvolvingRagActivitySpace — 演化 RAG 活动空间。
 *
 * <p>所有 LLM 调用均通过 {@link ChatModelRequestTemplate} 实例的 {@code @With}
 * 克隆方式构建，模板由 Config 注入。
 */
public class EvolvingRagActivitySpace extends ActivitySpace<String> {

    private ChatModelDelegator delegator;
    private Retriever retriever;
    private int maxSteps = 6;

    /** 注入的 JSON 模板实例 */
    private ChatModelRequestTemplate routeTemplate;
    private ChatModelRequestTemplate srTemplate;
    private ChatModelRequestTemplate btTemplate;
    private ChatModelRequestTemplate stTemplate;
    private ChatModelRequestTemplate rjTemplate;

    public ChatModelDelegator getDelegator() { return delegator; }
    public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
    public Retriever getRetriever() { return retriever; }
    public void setRetriever(Retriever retriever) { this.retriever = retriever; }
    public int getMaxSteps() { return maxSteps; }
    public void setMaxSteps(int maxSteps) { this.maxSteps = maxSteps; }
    public ChatModelRequestTemplate getRouteTemplate() { return routeTemplate; }
    public void setRouteTemplate(ChatModelRequestTemplate routeTemplate) { this.routeTemplate = routeTemplate; }
    public ChatModelRequestTemplate getSrTemplate() { return srTemplate; }
    public void setSrTemplate(ChatModelRequestTemplate srTemplate) { this.srTemplate = srTemplate; }
    public ChatModelRequestTemplate getBtTemplate() { return btTemplate; }
    public void setBtTemplate(ChatModelRequestTemplate btTemplate) { this.btTemplate = btTemplate; }
    public ChatModelRequestTemplate getStTemplate() { return stTemplate; }
    public void setStTemplate(ChatModelRequestTemplate stTemplate) { this.stTemplate = stTemplate; }
    public ChatModelRequestTemplate getRjTemplate() { return rjTemplate; }
    public void setRjTemplate(ChatModelRequestTemplate rjTemplate) { this.rjTemplate = rjTemplate; }

    // ==================== Route — 路由决策 ====================

    private final Function<Map<String, ?>, String> route = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || ctx.getRawQuery() == null) return "ST";
        if (delegator == null || routeTemplate == null) return "ST";

        String result = delegator.delegate(
                routeTemplate.withQuery(ctx.getRawQuery()).withContext(ctx), null);
        if (result == null || result.isBlank()) return "ST";

        try {
            var tree = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result);
            String action = tree.has("action") ? tree.get("action").asText() : "ST";
            if (tree.has("content")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> mutableArgs = (Map<String, Object>) args;
                mutableArgs.put("routeContent", tree.get("content").asText());
            }
            return action;
        } catch (Exception e) {
            return "ST";
        }
    };

    public Function<Map<String, ?>, String> getRoute() { return route; }

    // ==================== SR (SubQuery Rewrite) ====================

    private final Function<Map<String, ?>, String> subQueryRewrite = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || ctx.getRawQuery() == null) return "";
        if (delegator == null || srTemplate == null) return "";

        String result = delegator.delegate(
                srTemplate.withQuery(ctx.getRawQuery()).withContext(ctx), null);
        if (result == null || result.isBlank()) return "";

        try {
            var tree = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result);
            if (tree.has("sub_query")) {
                return tree.get("sub_query").asText();
            } else if (tree.has("subQuery")) {
                return tree.get("subQuery").asText();
            }
        } catch (Exception ignored) {
        }
        return result.trim();
    };

    public Function<Map<String, ?>, String> getSubQueryRewrite() { return subQueryRewrite; }

    // ==================== BT (Back Translate) ====================

    private final Function<Map<String, ?>, String> backTranslate = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || ctx.getRawQuery() == null) return "";
        if (delegator == null || btTemplate == null) return "";

        String result = delegator.delegate(
                btTemplate.withQuery(ctx.getRawQuery()).withContext(ctx), null);
        if (result == null || result.isBlank()) return "";

        try {
            var tree = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result);
            if (tree.has("bt_sub_query")) {
                return tree.get("bt_sub_query").asText();
            } else if (tree.has("btSubQuery")) {
                return tree.get("btSubQuery").asText();
            }
        } catch (Exception ignored) {
        }
        return result.trim();
    };

    public Function<Map<String, ?>, String> getBackTranslate() { return backTranslate; }

    // ==================== Retrieve — 检索执行 ====================

    private final Function<Map<String, ?>, List<Document>> retrieveFunc = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || retriever == null) return List.of();

        String subQueryText = arg(args, "subQuery", String.class);
        if (subQueryText == null || subQueryText.isBlank()) return List.of();

        Query subQuery = new Query(subQueryText);
        List<Document> docs = retriever.retrieve(subQuery);
        ctx.getReferences().put(subQuery, docs);
        return docs;
    };

    public Function<Map<String, ?>, List<Document>> getRetrieve() { return retrieveFunc; }

    // ==================== ST (Stop) — 生成最终答案 ====================

    @Override
    public Function<Map<String, ?>, String> getAnswerGenerator() {
        return (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null) return "";
            if (delegator == null || stTemplate == null) {
                Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
                List<Document> docs = ctx.getReferences().values().stream()
                        .flatMap(List::stream)
                        .toList();
                StringBuilder sb = new StringBuilder();
                sb.append("[EVO-RAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
                sb.append("\n--- Retrieved Documents ---\n");
                for (int i = 0; i < docs.size(); i++) {
                    Document d = docs.get(i);
                    sb.append("[").append(i + 1).append("] ")
                      .append(d.getTitle() != null ? d.getTitle() : "(no title)").append("\n")
                      .append(d.getContent()).append("\n\n");
                }
                return sb.toString();
            }

            String queryText = ctx.getRawQuery() != null ? ctx.getRawQuery().getText() : "";
            String result = delegator.delegate(
                    stTemplate.withQuery(ctx.getRawQuery()).withContext(ctx), null);
            if (result == null || result.isBlank()) {
                return "[EVO-RAG] Failed to generate answer for: " + queryText;
            }
            try {
                var tree = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result);
                if (tree.has("final_answer")) {
                    return tree.get("final_answer").asText();
                }
            } catch (Exception ignored) {
            }
            return result.trim();
        };
    }

    // ==================== RJ (Reject) — 拒绝回答 ====================

    private final Function<Map<String, ?>, String> rejectOrAccept = (args) -> {
        if (delegator == null || rjTemplate == null) {
            return "[EVO-RAG] Rejected: insufficient evidence to answer";
        }

        Context ctx = arg(args, "context", Context.class);
        String userQuestion = ctx != null && ctx.getRawQuery() != null ? ctx.getRawQuery().getText() : "";

        String result = delegator.delegate(
                rjTemplate.withQuery(ctx.getRawQuery()).withContext(ctx), null);
        if (result == null || result.isBlank()) {
            return "[EVO-RAG] Rejected: insufficient evidence to answer";
        }
        try {
            var tree = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result);
            if (tree.has("reject_msg")) {
                return tree.get("reject_msg").asText();
            }
        } catch (Exception ignored) {
        }
        return result.trim();
    };

    public Function<Map<String, ?>, String> getRejectOrAccept() { return rejectOrAccept; }
}
