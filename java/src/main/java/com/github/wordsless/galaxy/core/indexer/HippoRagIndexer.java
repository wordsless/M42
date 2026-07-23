package com.github.wordsless.galaxy.core.indexer;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.NER;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * HippoRagIndexer — HippoRAG 知识图谱索引实现（README 3.4.1 结构化数据优化）。
 *
 * <p>从文档中提取实体和关系，构建轻量级知识图谱。检索时通过实体链接从知识图谱中
 * 获取相关子图，扩展检索上下文。
 *
 * <p><b>流程：</b>
 * <ol>
 *   <li>NER 提取实体</li>
 *   <li>用 LLM 提取实体间关系（subject → relation → object）</li>
 *   <li>构建邻接表索引</li>
 *   <li>检索时从查询中提取实体，沿图谱扩展 1-2 跳</li>
 * </ol>
 */
public class HippoRagIndexer implements DocumentIndexer {

    private static final Logger log = Logger.getLogger(HippoRagIndexer.class.getName());

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate nerTemplate;
    private final ChatModelRequestTemplate relationTemplate;

    /** 图谱扩展跳数 */
    private final int hopCount;

    /** 全局知识图谱：实体 → (关系 → [目标实体]) */
    private final Map<String, Map<String, Set<String>>> knowledgeGraph = new HashMap<>();

    /** 文档 → 实体 的反向索引 */
    private final Map<Long, Set<String>> docEntities = new HashMap<>();

    /** 实体 → 文档 的正向索引 */
    private final Map<String, Set<Long>> entityDocs = new HashMap<>();

    public HippoRagIndexer(ChatModelDelegator delegator,
                           ChatModelRequestTemplate nerTemplate,
                           ChatModelRequestTemplate relationTemplate,
                           int hopCount) {
        this.delegator = delegator;
        this.nerTemplate = nerTemplate;
        this.relationTemplate = relationTemplate;
        this.hopCount = hopCount > 0 ? hopCount : 1;
    }

    @Override
    public List<Document> index(List<Document> documents) {
        if (documents == null || documents.isEmpty()) return List.of();

        // 清空旧索引
        knowledgeGraph.clear();
        docEntities.clear();
        entityDocs.clear();

        for (Document doc : documents) {
            // Step 1: NER
            Set<String> entities = extractEntities(doc);
            docEntities.put(doc.getId(), entities);
            for (String entity : entities) {
                entityDocs.computeIfAbsent(entity, k -> new HashSet<>()).add(doc.getId());
            }

            // Step 2: 关系提取
            Map<String, Map<String, Set<String>>> relations = extractRelations(doc, entities);
            for (var entry : relations.entrySet()) {
                String subject = entry.getKey();
                knowledgeGraph.putIfAbsent(subject, new HashMap<>());
                for (var relEntry : entry.getValue().entrySet()) {
                    String relation = relEntry.getKey();
                    knowledgeGraph.get(subject)
                            .computeIfAbsent(relation, k -> new HashSet<>())
                            .addAll(relEntry.getValue());
                }
            }
        }

        log.fine("HippoRAG: indexed " + documents.size() + " docs, " +
                knowledgeGraph.size() + " entities, " +
                knowledgeGraph.values().stream().mapToInt(m -> m.values().stream().mapToInt(Set::size).sum()).sum() +
                " relations");

        // 返回增强后的文档（附加上下文）
        List<Document> enhanced = new ArrayList<>();
        for (Document doc : documents) {
            Set<String> entities = docEntities.getOrDefault(doc.getId(), Set.of());
            String kgContext = buildKgContext(entities, 1);
            String enhancedContent = doc.getContent();
            if (!kgContext.isBlank()) {
                enhancedContent = "[KG] " + kgContext + "\n\n" + enhancedContent;
            }
            enhanced.add(new Document(doc.getId(), doc.getTitle(), enhancedContent));
        }
        return enhanced;
    }

    /**
     * 从文档中提取实体（用 LLM NER）。
     */
    private Set<String> extractEntities(Document doc) {
        Set<String> entities = new HashSet<>();

        if (delegator == null || nerTemplate == null) {
            // 降级：简单提取大写/专有名词
            String text = doc.getContent();
            if (text != null) {
                for (String word : text.split("\\s+")) {
                    if (word.length() > 2 && Character.isUpperCase(word.charAt(0))) {
                        entities.add(word.replaceAll("[^a-zA-Z0-9\\u4e00-\\u9fff]", ""));
                    }
                }
            }
            return entities;
        }

        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query("Extract named entities from: " + doc.getContent()));

            ChatModelRequestTemplate request = nerTemplate
                    .withQuery(new Query("Extract named entities from the following text"))
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result != null) {
                // 解析 JSON 格式的 NER 结果
                try {
                    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                    var tree = mapper.readTree(result);
                    if (tree.isArray()) {
                        for (var node : tree) {
                            String name = node.has("name") ? node.get("name").asText() : node.asText();
                            if (!name.isBlank()) entities.add(name.trim());
                        }
                    } else if (tree.has("entities") && tree.get("entities").isArray()) {
                        for (var node : tree.get("entities")) {
                            String name = node.has("name") ? node.get("name").asText() : node.asText();
                            if (!name.isBlank()) entities.add(name.trim());
                        }
                    }
                } catch (Exception ignored) {
                    // 非 JSON 格式，按行解析
                    for (String line : result.split("\n")) {
                        String trimmed = line.replaceAll("^[-*\\d.\\s]+", "").trim();
                        if (!trimmed.isBlank() && trimmed.length() > 1) {
                            entities.add(trimmed);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warning("NER failed for doc " + doc.getId() + ": " + e.getMessage());
        }

        return entities;
    }

    /**
     * 提取实体间关系（用 LLM）。
     */
    private Map<String, Map<String, Set<String>>> extractRelations(Document doc, Set<String> entities) {
        Map<String, Map<String, Set<String>>> relations = new HashMap<>();

        if (delegator == null || relationTemplate == null || entities.size() < 2) {
            return relations;
        }

        try {
            String entityList = String.join(", ", entities);
            Context ctx = new Context();
            ctx.setRawQuery(new Query("Extract relationships between: " + entityList));
            ctx.setRewrittenQuery(new Query("doc: " + doc.getContent()));

            ChatModelRequestTemplate request = relationTemplate
                    .withQuery(new Query("Extract relationships between entities"))
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result != null) {
                // 解析 JSON 格式: [{"subject":"A","relation":"works_at","object":"B"}, ...]
                try {
                    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                    var tree = mapper.readTree(result);
                    if (tree.isArray()) {
                        for (var node : tree) {
                            String subject = node.has("subject") ? node.get("subject").asText() : "";
                            String relation = node.has("relation") ? node.get("relation").asText() : "";
                            String object = node.has("object") ? node.get("object").asText() : "";
                            if (!subject.isBlank() && !relation.isBlank() && !object.isBlank()) {
                                relations.computeIfAbsent(subject, k -> new HashMap<>())
                                        .computeIfAbsent(relation, k -> new HashSet<>())
                                        .add(object);
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            log.warning("Relation extraction failed for doc " + doc.getId() + ": " + e.getMessage());
        }

        return relations;
    }

    /**
     * 根据实体集合构建知识图谱上下文（多跳扩展）。
     */
    private String buildKgContext(Set<String> seedEntities, int maxHops) {
        if (seedEntities.isEmpty()) return "";

        Set<String> visited = new HashSet<>(seedEntities);
        Set<String> frontier = new HashSet<>(seedEntities);
        StringBuilder sb = new StringBuilder();

        for (int hop = 0; hop < maxHops && !frontier.isEmpty(); hop++) {
            Set<String> nextFrontier = new HashSet<>();

            for (String entity : frontier) {
                Map<String, Set<String>> relations = knowledgeGraph.get(entity);
                if (relations == null) continue;

                for (var entry : relations.entrySet()) {
                    String relation = entry.getKey();
                    for (String target : entry.getValue()) {
                        sb.append(entity).append(" —[").append(relation).append("]→ ").append(target).append("\n");
                        if (visited.add(target)) {
                            nextFrontier.add(target);
                        }
                    }
                }
            }
            frontier = nextFrontier;
        }

        return sb.toString().trim();
    }

    /**
     * 从查询中提取实体，并返回知识图谱上下文。
     */
    public String queryKgContext(Query query) {
        if (query == null || query.getText() == null || query.getText().isBlank()) return "";

        // 从查询中提取实体
        Set<String> queryEntities = new HashSet<>();
        for (String entity : entityDocs.keySet()) {
            if (query.getText().toLowerCase().contains(entity.toLowerCase())) {
                queryEntities.add(entity);
            }
        }

        return buildKgContext(queryEntities, hopCount);
    }

    /** 获取知识图谱大小统计 */
    public Map<String, Object> getStats() {
        int totalRelations = knowledgeGraph.values().stream()
                .mapToInt(m -> m.values().stream().mapToInt(Set::size).sum()).sum();
        return Map.of(
                "entities", knowledgeGraph.size(),
                "relations", totalRelations,
                "docs", docEntities.size()
        );
    }
}
