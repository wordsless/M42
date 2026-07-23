package com.github.wordsless.galaxy.core.space;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * AdaptiveTopicRagActivitySpace — 自适应主题 RAG 活动空间。
 *
 * <p>实现 "Adaptive Topic RAG" 论文中的策略：
 * <ol>
 *   <li><b>Topic Decomposition</b> — 用 LLM 将复杂查询分解为多个子主题</li>
 *   <li><b>Topic Retrieval</b> — 针对每个主题进行文档检索</li>
 *   <li><b>Relevance Filtering</b> — 用 LLM 过滤与当前主题和原查询相关的文档</li>
 *   <li><b>Answer Generation</b> — 基于累积的证据库生成最终回答</li>
 * </ol>
 *
 * <p>所有 LLM 调用均通过 {@link ChatModelRequestTemplate} 实例的 {@code withQuery}
 * 方式构建，模板由 Config 注入。
 */
public class AdaptiveTopicRagActivitySpace extends ActivitySpace<String> {

    private static final Logger log = Logger.getLogger(AdaptiveTopicRagActivitySpace.class.getName());

    private Retriever retriever;
    private ChatModelDelegator delegator;

    /** 从 Config 注入的模板实例 */
    private ChatModelRequestTemplate topicDecomposeTemplate;
    private ChatModelRequestTemplate filterTemplate;
    private ChatModelRequestTemplate generateTemplate;

    public Retriever getRetriever() { return retriever; }
    public void setRetriever(Retriever retriever) { this.retriever = retriever; }
    public ChatModelDelegator getDelegator() { return delegator; }
    public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
    public ChatModelRequestTemplate getTopicDecomposeTemplate() { return topicDecomposeTemplate; }
    public void setTopicDecomposeTemplate(ChatModelRequestTemplate template) { this.topicDecomposeTemplate = template; }
    public ChatModelRequestTemplate getFilterTemplate() { return filterTemplate; }
    public void setFilterTemplate(ChatModelRequestTemplate template) { this.filterTemplate = template; }
    public ChatModelRequestTemplate getGenerateTemplate() { return generateTemplate; }
    public void setGenerateTemplate(ChatModelRequestTemplate template) { this.generateTemplate = template; }

    // ==================== Topic Decomposition ====================

    private final Function<Map<String, ?>, List<String>> topicDecompose = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null) return List.of();

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        if (query == null || query.getText() == null || query.getText().isBlank()) return List.of();

        if (delegator == null || topicDecomposeTemplate == null) {
            return List.of(query.getText());
        }

        try {
            String result = delegator.delegate(
                    topicDecomposeTemplate.withQuery(query).withContext(ctx), null);
            if (result != null && !result.isBlank()) {
                List<String> topics = parseTopics(result);
                if (!topics.isEmpty()) {
                    return topics;
                }
            }
        } catch (Exception e) {
            log.warning("Topic decomposition failed: " + e.getMessage());
        }

        return List.of(query.getText());
    };

    // ==================== Topic Retrieval ====================

    private final Function<Map<String, ?>, List<Document>> topicRetrieve = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || retriever == null) return List.of();

        Query originalQ = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        if (originalQ == null) return List.of();

        String topic = (String) args.get("adaptiveTopicCurrent");
        String queryText = originalQ.getText();
        if (topic != null && !topic.isBlank()) {
            queryText = queryText + " " + topic;
        }

        Query searchQuery = new Query(queryText);
        List<Document> docs = retriever.retrieve(searchQuery);
        ctx.getReferences().put(searchQuery, docs);

        return docs;
    };

    // ==================== Relevance Filtering ====================

    @SuppressWarnings("unchecked")
    private final Function<Map<String, ?>, List<Document>> topicFilter = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null) return List.of();

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        if (query == null) return List.of();

        String topic = (String) args.get("adaptiveTopicCurrent");

        List<Document> allDocs = ctx.getReferences().values().stream()
                .flatMap(List::stream)
                .toList();
        if (allDocs.isEmpty()) return List.of();

        if (delegator == null || filterTemplate == null) return allDocs;

        List<Document> filtered = new ArrayList<>();
        for (Document doc : allDocs) {
            try {
                Context docCtx = new Context();
                docCtx.setRawQuery(query);
                String passage = (doc.getTitle() != null ? doc.getTitle() + ": " : "") + doc.getContent();
                docCtx.setRewrittenQuery(new Query("topic: " + (topic != null ? topic : "") + " | doc: " + passage));

                String result = delegator.delegate(
                        filterTemplate.withQuery(query).withContext(docCtx), null);
                if (result != null) {
                    String lower = result.trim().toLowerCase();
                    if (lower.contains("relevant") || lower.contains("yes")) {
                        filtered.add(doc);
                    }
                }
            } catch (Exception e) {
                log.fine("Filter failed for doc " + doc.getId() + ": " + e.getMessage());
                filtered.add(doc);
            }
        }
        return filtered;
    };

    // ==================== Answer Generation ====================

    @Override
    public Function<Map<String, ?>, String> getAnswerGenerator() {
        return answerGenerator;
    }

    @SuppressWarnings("unchecked")
    private final Function<Map<String, ?>, String> answerGenerator = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null) return "";

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        List<Document> pool = args.get("adaptiveTopicEvidencePool") instanceof List
                ? (List<Document>) args.get("adaptiveTopicEvidencePool")
                : List.of();

        if (delegator != null && generateTemplate != null) {
            try {
                Context genCtx = new Context();
                genCtx.setRawQuery(query);
                StringBuilder evidenceText = new StringBuilder();
                for (int i = 0; i < pool.size(); i++) {
                    Document d = pool.get(i);
                    evidenceText.append("[").append(i + 1).append("] ");
                    if (d.getTitle() != null) evidenceText.append(d.getTitle()).append(": ");
                    evidenceText.append(d.getContent()).append("\n");
                }
                genCtx.setRewrittenQuery(new Query("evidence:\n" + evidenceText.toString()));

                String result = delegator.delegate(
                        generateTemplate.withQuery(query).withContext(genCtx), null);
                if (result != null && !result.isBlank()) return result;
            } catch (Exception e) {
                log.warning("AdaptiveTopicRAG generation failed: " + e.getMessage());
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("[AdaptiveTopicRAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
        sb.append("\n--- Evidence Pool ---\n");
        for (int i = 0; i < pool.size(); i++) {
            Document d = pool.get(i);
            sb.append("[").append(i + 1).append("] ")
                    .append(d.getTitle() != null ? d.getTitle() : "(no title)").append("\n")
                    .append(d.getContent()).append("\n\n");
        }
        return sb.toString();
    };

    // ==================== Public Accessors ====================

    public Function<Map<String, ?>, List<String>> getTopicDecompose() { return topicDecompose; }
    public Function<Map<String, ?>, List<Document>> getTopicRetrieve() { return topicRetrieve; }
    public Function<Map<String, ?>, List<Document>> getTopicFilter() { return topicFilter; }

    // ==================== Helpers ====================

    private static List<String> parseTopics(String text) {
        List<String> topics = new ArrayList<>();
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var tree = mapper.readTree(text);
            if (tree.has("topics") && tree.get("topics").isArray()) {
                for (var node : tree.get("topics")) {
                    String t = node.isTextual() ? node.asText()
                            : node.has("topic") ? node.get("topic").asText() : "";
                    if (!t.isBlank()) topics.add(t.trim());
                }
            }
        } catch (Exception ignored) {}
        return topics;
    }
}
