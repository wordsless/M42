package com.github.wordsless.galaxy.core.indexer;

import com.github.wordsless.galaxy.core.TextEmbeddingService;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * RaptorIndexer — RAPTOR 分层索引实现（README 3.4.2）。
 *
 * <p>递归地对文档进行聚类 → 摘要 → 合并，构建一棵多层级摘要树。
 * 底层是原始文档，高层是递归摘要。检索时先检索摘要树再从相关叶节点取全文。
 *
 * <p><b>流程：</b>
 * <ol>
 *   <li>将文档按 chunkSize 分块</li>
 *   <li>对块进行聚类（基于向量相似度）</li>
 *   <li>对每个聚类用 LLM 生成摘要作为父节点</li>
 *   <li>递归直到所有节点数 ≤ targetLevelSize</li>
 *   <li>每个 Document 的 content 为：层前缀 + 原文/摘要</li>
 * </ol>
 */
public class RaptorIndexer implements DocumentIndexer {

    private static final Logger log = Logger.getLogger(RaptorIndexer.class.getName());

    private final TextEmbeddingService embeddingService;
    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate summaryTemplate;

    /** 每个块的目标 token 数（近似字符数） */
    private final int chunkSize;

    /** 聚类相似度阈值（cosine） */
    private final double clusterThreshold;

    /** 目标层级大小，低于此值停止递归 */
    private final int targetLevelSize;

    public RaptorIndexer(TextEmbeddingService embeddingService,
                         ChatModelDelegator delegator,
                         ChatModelRequestTemplate summaryTemplate,
                         int chunkSize,
                         double clusterThreshold,
                         int targetLevelSize) {
        this.embeddingService = embeddingService;
        this.delegator = delegator;
        this.summaryTemplate = summaryTemplate;
        this.chunkSize = chunkSize > 0 ? chunkSize : 500;
        this.clusterThreshold = clusterThreshold > 0 ? clusterThreshold : 0.75;
        this.targetLevelSize = targetLevelSize > 0 ? targetLevelSize : 5;
    }

    @Override
    public List<Document> index(List<Document> documents) {
        if (documents == null || documents.isEmpty()) return List.of();

        // Step 1: 分块
        List<IndexNode> leaves = chunkDocuments(documents);
        if (leaves.isEmpty()) return List.of();

        // Step 2: 递归构建摘要树
        List<IndexNode> allNodes = new ArrayList<>(leaves);
        List<IndexNode> currentLevel = leaves;
        int level = 0;

        while (currentLevel.size() > targetLevelSize) {
            level++;
            List<IndexNode> nextLevel = buildSummaries(currentLevel, level);
            allNodes.addAll(nextLevel);
            currentLevel = nextLevel;
            log.fine("RAPTOR level " + level + ": " + currentLevel.size() + " summary nodes");
        }

        // 转换为 Document 列表
        List<Document> result = new ArrayList<>();
        for (IndexNode node : allNodes) {
            String prefix = "L" + node.level + ":" + node.clusterId + " ";
            result.add(new Document(node.docId, prefix + node.label, node.summary));
        }

        log.fine("RAPTOR: " + documents.size() + " docs → " + result.size() + " index nodes (" +
                (level + 1) + " levels)");
        return result;
    }

    /**
     * 将原始文档分块。
     */
    private List<IndexNode> chunkDocuments(List<Document> docs) {
        List<IndexNode> nodes = new ArrayList<>();
        long docId = 1;
        for (Document doc : docs) {
            String content = doc.getContent();
            if (content == null || content.isBlank()) continue;

            for (int start = 0; start < content.length(); start += chunkSize) {
                int end = Math.min(start + chunkSize, content.length());
                String chunk = content.substring(start, end);
                float[] embedding = embeddingService.embed(chunk);
                IndexNode node = new IndexNode();
                node.docId = docId++;
                node.label = doc.getTitle() + " (chunk)";
                node.summary = chunk;
                node.embedding = embedding;
                node.level = 0;
                node.clusterId = "L0_" + node.docId;
                nodes.add(node);
            }
        }
        return nodes;
    }

    /**
     * 对当前层的节点进行聚类 → 摘要，生成父层。
     */
    private List<IndexNode> buildSummaries(List<IndexNode> nodes, int level) {
        // 聚类
        List<List<IndexNode>> clusters = clusterNodes(nodes);

        // 每个聚类生成摘要
        List<IndexNode> summaries = new ArrayList<>();
        int clusterIdx = 1;
        for (List<IndexNode> cluster : clusters) {
            if (cluster.isEmpty()) continue;

            String clusterContent = cluster.stream()
                    .map(n -> n.summary)
                    .collect(Collectors.joining("\n\n"));

            String summaryText = cluster.size() == 1
                    ? cluster.get(0).summary
                    : generateSummary(clusterContent);

            // 聚类的 embedding 取其成员的平均
            float[] avgEmbedding = averageEmbedding(cluster);

            IndexNode summaryNode = new IndexNode();
            summaryNode.docId = nodes.size() + summaries.size() + 1;
            summaryNode.label = "Cluster " + level + "_" + clusterIdx;
            summaryNode.summary = summaryText;
            summaryNode.embedding = avgEmbedding;
            summaryNode.level = level;
            summaryNode.clusterId = "L" + level + "_C" + clusterIdx;

            // 记录子节点
            for (IndexNode child : cluster) {
                child.parentClusterId = summaryNode.clusterId;
                child.parentLevel = level;
            }
            summaries.add(summaryNode);
            clusterIdx++;
        }
        return summaries;
    }

    /**
     * 简单贪心聚类：按向量相似度将节点分簇。
     */
    private List<List<IndexNode>> clusterNodes(List<IndexNode> nodes) {
        List<List<IndexNode>> clusters = new ArrayList<>();
        boolean[] assigned = new boolean[nodes.size()];

        for (int i = 0; i < nodes.size(); i++) {
            if (assigned[i]) continue;

            List<IndexNode> cluster = new ArrayList<>();
            cluster.add(nodes.get(i));
            assigned[i] = true;
            float[] anchorEmb = nodes.get(i).embedding;

            for (int j = i + 1; j < nodes.size(); j++) {
                if (assigned[j]) continue;
                double sim = cosineSimilarity(anchorEmb, nodes.get(j).embedding);
                if (sim >= clusterThreshold) {
                    cluster.add(nodes.get(j));
                    assigned[j] = true;
                }
            }
            clusters.add(cluster);
        }
        return clusters;
    }

    /**
     * 用 LLM 生成聚类摘要。
     */
    private String generateSummary(String content) {
        if (delegator == null || summaryTemplate == null) {
            // 降级：截取前 chunkSize 个字符
            int maxLen = Math.min(chunkSize * 2, content.length());
            return content.substring(0, maxLen);
        }

        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query("Summarize the following documents into a concise paragraph"));
            ctx.setRewrittenQuery(new Query("content: " + content));

            ChatModelRequestTemplate request = summaryTemplate
                    .withQuery(new Query("Summarize the following documents into a concise paragraph"))
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result != null && !result.isBlank()) {
                return result.trim();
            }
        } catch (Exception e) {
            log.warning("RAPTOR summary generation failed: " + e.getMessage());
        }

        // 降级
        int maxLen = Math.min(chunkSize * 2, content.length());
        return content.substring(0, maxLen);
    }

    private static float[] averageEmbedding(List<IndexNode> nodes) {
        if (nodes.isEmpty()) return new float[0];
        int dim = nodes.get(0).embedding.length;
        float[] avg = new float[dim];
        for (IndexNode node : nodes) {
            for (int i = 0; i < dim; i++) {
                avg[i] += node.embedding[i];
            }
        }
        for (int i = 0; i < dim; i++) {
            avg[i] /= nodes.size();
        }
        return avg;
    }

    private static double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) return 0.0;
        double dot = 0.0, normA = 0.0, normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        return denom == 0 ? 0.0 : dot / denom;
    }

    /** 内部索引节点 */
    private static class IndexNode {
        long docId;
        String label;
        String summary;
        float[] embedding;
        int level;
        String clusterId;
        String parentClusterId;
        int parentLevel;

        IndexNode() {
            parentClusterId = "";
            parentLevel = -1;
        }
    }
}
