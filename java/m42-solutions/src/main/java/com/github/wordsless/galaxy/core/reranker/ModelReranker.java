package com.github.wordsless.galaxy.core.reranker;

import com.fasterxml.jackson.core.type.TypeReference;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * ModelReranker — 基于 LLM 的模型重排序实现。
 *
 * <p>使用 LLM 对检索结果进行逐条评分（0-10），然后按分数降序重排。
 * 通过 {@link ChatModelRequestTemplate} 实例的 {@code @With} 克隆方式构建请求。
 *
 * <p>当 {@code delegator} 为 null 或模板为 null 时保持原始顺序。
 */
public class ModelReranker implements Reranker {

    private static final Logger log = Logger.getLogger(ModelReranker.class.getName());

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate rerankTemplate;

    public ModelReranker(ChatModelDelegator delegator, ChatModelRequestTemplate rerankTemplate) {
        this.delegator = delegator;
        this.rerankTemplate = rerankTemplate;
    }

    @Override
    public List<Document> rerank(Query query, List<Document> docs) {
        if (docs == null || docs.isEmpty()) {
            return docs != null ? docs : List.of();
        }
        if (delegator == null || rerankTemplate == null) {
            log.fine("ModelReranker: delegator or template is null, keeping original order");
            return docs;
        }

        // 为每个文档评分
        List<ScoredDocument> scored = new ArrayList<>();
        for (Document doc : docs) {
            double score = scoreDocument(query, doc);
            scored.add(new ScoredDocument(doc, score));
        }

        // 按分数降序排列
        scored.sort((a, b) -> Double.compare(b.score, a.score));

        // 记录重排序前后的变化
        if (log.isLoggable(java.util.logging.Level.FINE)) {
            log.fine("Reranked " + docs.size() + " documents:");
            for (int i = 0; i < scored.size(); i++) {
                ScoredDocument sd = scored.get(i);
                log.fine("  [" + (i + 1) + "] score=" + sd.score + " id=" + sd.document.getId());
            }
        }

        return scored.stream()
                .map(sd -> sd.document)
                .collect(Collectors.toList());
    }

    /**
     * 使用 LLM 对单个文档的相关性打分。
     * 期望 LLM 返回一个 0-10 的数字。
     */
    private double scoreDocument(Query query, Document doc) {
        try {
            Context ctx = new Context();
            ctx.setRawQuery(query);
            ctx.setRewrittenQuery(new Query(
                    "Document: " + (doc.getTitle() != null ? doc.getTitle() + " — " : "") + doc.getContent()
            ));

            ChatModelRequestTemplate request = rerankTemplate
                    .withQuery(query)
                    .withContext(ctx);

            String response = delegator.delegate(request, null);
            if (response != null) {
                return parseScore(response.trim());
            }
        } catch (Exception e) {
            log.warning("Score failed for doc " + doc.getId() + ": " + e.getMessage());
        }
        return 0.0;
    }

    /**
     * 从 LLM 响应中解析分数，支持纯数字、JSON 格式、或包含数字的文本。
     */
    static double parseScore(String text) {
        if (text == null || text.isBlank()) return 0.0;

        // 尝试 JSON 格式: {"score": 8.5}
        if (text.startsWith("{")) {
            try {
                var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                var node = mapper.readTree(text);
                if (node.has("score")) {
                    return node.get("score").asDouble();
                }
                if (node.has("relevance_score")) {
                    return node.get("relevance_score").asDouble();
                }
            } catch (Exception ignored) {}
        }

        // 尝试直接提取数字
        String cleaned = text.replaceAll("[^0-9.]", "").trim();
        if (!cleaned.isEmpty()) {
            try {
                double score = Double.parseDouble(cleaned);
                // 规范化到 0-10 范围
                if (score >= 0 && score <= 10) return score;
                if (score > 10 && score <= 100) return score / 10.0;
            } catch (NumberFormatException ignored) {}
        }

        return 0.0;
    }

    /** 带分数的文档包装 */
    private static class ScoredDocument {
        final Document document;
        final double score;

        ScoredDocument(Document document, double score) {
            this.document = document;
            this.score = score;
        }
    }
}
