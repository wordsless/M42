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
 * SelfRagActivitySpace — Self-RAG 活动空间。
 *
 * <p>实现 README 3.3.2 的 Self-RAG 策略：
 * <ol>
 *   <li><b>Retrieve</b> — 执行检索，返回文档列表</li>
 *   <li><b>Reflect</b> — 用 LLM 评估每个文档的 relevance（相关）和 usefulness（有用），过滤低质量片段</li>
 *   <li><b>Generate</b> — 基于过滤后的片段生成回答</li>
 * </ol>
 *
 * <p>所有 LLM 调用均通过 {@link ChatModelRequestTemplate} 实例的 {@code @With}
 * 克隆方式构建，模板由 Config 注入。
 */
public class SelfRagActivitySpace extends ActivitySpace<String> {

    private static final Logger log = Logger.getLogger(SelfRagActivitySpace.class.getName());

    private Retriever retriever;
    private ChatModelDelegator delegator;
    private int maxRetries = 2;

    /** 从 Config 注入的模板实例 */
    private ChatModelRequestTemplate reflectTemplate;

    public Retriever getRetriever() { return retriever; }
    public void setRetriever(Retriever retriever) { this.retriever = retriever; }
    public ChatModelDelegator getDelegator() { return delegator; }
    public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
    public ChatModelRequestTemplate getReflectTemplate() { return reflectTemplate; }
    public void setReflectTemplate(ChatModelRequestTemplate reflectTemplate) { this.reflectTemplate = reflectTemplate; }

    // ==================== Retrieve ====================

    private final Function<Map<String, ?>, List<Document>> retrieveFunc = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || retriever == null) return List.of();

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        if (query == null || query.getText() == null || query.getText().isBlank()) return List.of();

        List<Document> docs = retriever.retrieve(query);
        ctx.getReferences().put(query, docs);

        Map<String, Object> rawArgs = castArgs(args);
        rawArgs.put("selfragRetrievedDocs", new ArrayList<>(docs));
        rawArgs.put("selfragRetryCount", 0);

        return docs;
    };

    // ==================== Reflect ====================

    @SuppressWarnings("unchecked")
    private final Function<Map<String, ?>, List<Document>> reflectFunc = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null) return List.of();

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        String questionText = query != null ? query.getText() : "";

        List<Document> allDocs = new ArrayList<>();
        for (List<Document> docs : ctx.getReferences().values()) {
            allDocs.addAll(docs);
        }

        if (allDocs.isEmpty() || delegator == null) {
            Map<String, Object> rawArgs = castArgs(args);
            rawArgs.put("selfragFilteredDocs", allDocs);
            return allDocs;
        }

        List<Document> filtered = new ArrayList<>();
        for (Document doc : allDocs) {
            String result = reflectOnDocument(questionText, doc);
            if (result != null && result.contains("\"relevant\":true") && result.contains("\"useful\":true")) {
                filtered.add(doc);
            }
        }

        Map<String, Object> rawArgs = castArgs(args);
        Object rawRetry = rawArgs.get("selfragRetryCount");
        int retryCount = rawRetry instanceof Integer ? (Integer) rawRetry : 0;

        if (filtered.isEmpty() && retryCount < maxRetries) {
            rawArgs.put("selfragRetryCount", retryCount + 1);
            log.fine("Self-RAG: all docs filtered, retrying (" + (retryCount + 1) + "/" + maxRetries + ")");
            return null;
        }

        log.fine("Self-RAG: " + filtered.size() + "/" + allDocs.size() + " docs passed reflection");
        rawArgs.put("selfragFilteredDocs", filtered);
        return filtered;
    };

    @Override
    public Function<Map<String, ?>, String> getAnswerGenerator() {
        return generateFunc;
    }

    // ==================== Generate ====================

    @SuppressWarnings("unchecked")
    private final Function<Map<String, ?>, String> generateFunc = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null) return "";

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();

        Map<String, Object> rawArgs = castArgs(args);
        Object rawFiltered = rawArgs.get("selfragFilteredDocs");
        List<Document> filtered;
        if (rawFiltered instanceof List) {
            filtered = (List<Document>) rawFiltered;
        } else {
            filtered = ctx.getReferences().values().stream()
                    .flatMap(List::stream)
                    .toList();
        }

        StringBuilder sb = new StringBuilder();
        sb.append("[Self-RAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
        if (filtered.isEmpty()) {
            sb.append("\nNo relevant documents found after reflection.");
        } else {
            sb.append("\n--- Reflected Documents ---\n");
            for (int i = 0; i < filtered.size(); i++) {
                Document d = filtered.get(i);
                String title = d.getTitle() != null ? d.getTitle() : "(no title)";
                sb.append("[").append(i + 1).append("] ")
                        .append(title).append("\n")
                        .append(d.getContent()).append("\n\n");
            }
        }
        return sb.toString();
    };

    public Function<Map<String, ?>, List<Document>> getRetrieveFunc() { return retrieveFunc; }
    public Function<Map<String, ?>, List<Document>> getReflectFunc() { return reflectFunc; }

    private String reflectOnDocument(String question, Document doc) {
        if (delegator == null || reflectTemplate == null) return null;

        String passage = doc.getTitle() != null ? doc.getTitle() + ": " + doc.getContent() : doc.getContent();

        // 构建包含问题和文档的 context
        Context ctx = new Context();
        ctx.setRawQuery(new Query(question));
        Query refQuery = new Query("passage: " + passage);
        ctx.setRewrittenQuery(refQuery);

        try {
            return delegator.delegate(
                    reflectTemplate.withQuery(new Query(question)).withContext(ctx), null);
        } catch (Exception e) {
            log.warning("Reflect failed for doc " + doc.getId() + ": " + e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castArgs(Map<String, ?> args) {
        return (Map<String, Object>) (Map<?, ?>) args;
    }
}
