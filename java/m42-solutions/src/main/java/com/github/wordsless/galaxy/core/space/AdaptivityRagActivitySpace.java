package com.github.wordsless.galaxy.core.space;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * AdaptivityRagActivitySpace — 自适应 RAG 活动空间。
 *
 * <p>提供三个核心活动函数：
 * <ul>
 *   <li><b>NR (Naive Retrieve)</b> — 基于 rewrite 后的 query 做单次检索</li>
 *   <li><b>MQR (Multi-Query Retrieval)</b> — 将原始 query 拆分为多个子查询，分别检索后合并去重</li>
 *   <li><b>DA (Direct Answer)</b> — 基于检索结果生成最终回答</li>
 * </ul>
 *
 * <p>NR 和 MQR 都依赖 {@link Retriever}。当 retriever 为 null 时返回空结果。
 * MQR 需要一个外部 {@code splitQueries} 函数来将 query 拆分为子查询列表。
 */
public class AdaptivityRagActivitySpace extends ActivitySpace<String> {

    private static final Logger log = Logger.getLogger(AdaptivityRagActivitySpace.class.getName());

    private Retriever retriever;

    /**
     * 外部注入的 query 拆分函数，用于 MQR 模式。
     * 输入：原始 query 字符串；输出：子查询列表。
     * 默认实现将原 query 自身作为唯一子查询。
     */
    private Function<String, List<String>> querySplitter = Collections::singletonList;

    public Retriever getRetriever() { return retriever; }
    public void setRetriever(Retriever retriever) { this.retriever = retriever; }

    public Function<String, List<String>> getQuerySplitter() { return querySplitter; }
    public void setQuerySplitter(Function<String, List<String>> querySplitter) {
        this.querySplitter = querySplitter != null ? querySplitter : Collections::singletonList;
    }

    // ==================== NR — Naive Retrieve ====================

    private final Function<Map<String, ?>, String> nrFunction = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || retriever == null) {
            log.fine("NR: context or retriever is null, skipping");
            return "";
        }

        Query query = ctx.getRewrittenQuery();
        if (query == null || query.getText() == null || query.getText().isBlank()) {
            log.fine("NR: query is empty");
            return "";
        }

        log.fine("NR: retrieving for query: " + query.getText());
        List<Document> docs = retriever.retrieve(query);
        ctx.getReferences().put(query, docs);
        return formatResults(query.getText(), docs);
    };

    // ==================== MQR — Multi-Query Retrieval ====================

    private final Function<Map<String, ?>, String> mqrFunction = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || retriever == null) {
            log.fine("MQR: context or retriever is null, skipping");
            return "";
        }

        Query originalQuery = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        if (originalQuery == null || originalQuery.getText() == null || originalQuery.getText().isBlank()) {
            log.fine("MQR: original query is empty");
            return "";
        }

        List<String> subQueries = querySplitter.apply(originalQuery.getText());
        if (subQueries.isEmpty()) {
            log.fine("MQR: querySplitter returned no sub-queries");
            return "";
        }

        log.fine("MQR: split into " + subQueries.size() + " sub-queries: " + subQueries);

        // Deduplicate documents by ID across all sub-queries
        Map<Long, Document> merged = new LinkedHashMap<>();
        for (String subQueryText : subQueries) {
            Query subQuery = new Query(subQueryText);
            List<Document> docs = retriever.retrieve(subQuery);
            for (Document doc : docs) {
                merged.putIfAbsent(doc.getId(), doc);
            }
            // Store per sub-query in context
            ctx.getReferences().put(subQuery, docs);
        }

        List<Document> allDocs = new ArrayList<>(merged.values());
        return formatResults(originalQuery.getText() + " (MQR, " + subQueries.size() + " sub-queries)", allDocs);
    };

    // ==================== DA — Direct Answer ====================

    @Override
    public Function<Map<String, ?>, String> getAnswerGenerator() {
        return daFunction;
    }

    private final Function<Map<String, ?>, String> daFunction = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null) return "";

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        List<Document> docs = ctx.getReferences().values().stream()
                .flatMap(List::stream)
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append("[AdaptivityRAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");

        if (docs.isEmpty()) {
            sb.append("\nNo relevant documents found.");
        } else {
            sb.append("\n--- Relevant Documents ---\n");
            for (int i = 0; i < docs.size(); i++) {
                Document d = docs.get(i);
                String title = d.getTitle() != null ? d.getTitle() : "(no title)";
                sb.append("[").append(i + 1).append("] ")
                        .append(title).append("\n")
                        .append(d.getContent()).append("\n\n");
            }
        }

        return sb.toString();
    };

    // ==================== Public accessors ====================

    public Function<Map<String, ?>, String> getNR() { return nrFunction; }
    public Function<Map<String, ?>, String> getDA() { return daFunction; }
    public Function<Map<String, ?>, String> getMQR() { return mqrFunction; }

    // ==================== Helpers ====================

    private static String formatResults(String queryLabel, List<Document> docs) {
        StringBuilder sb = new StringBuilder();
        sb.append("Retrieved for \"").append(queryLabel).append("\": ");
        if (docs.isEmpty()) {
            sb.append("no results.");
        } else {
            sb.append(docs.size()).append(" document(s).\n");
            for (int i = 0; i < docs.size(); i++) {
                Document d = docs.get(i);
                String title = d.getTitle() != null ? d.getTitle() : "(no title)";
                sb.append("  [").append(i + 1).append("] ")
                        .append(title).append(" (id=").append(d.getId()).append(")\n");
            }
        }
        return sb.toString();
    }
}
