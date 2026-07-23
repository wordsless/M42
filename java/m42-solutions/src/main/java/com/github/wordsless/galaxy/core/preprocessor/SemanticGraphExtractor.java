package com.github.wordsless.galaxy.core.preprocessor;

import com.github.wordsless.galaxy.core.entity.NER;

import java.util.*;
import java.util.stream.Collectors;

/**
 * SemanticGraphExtractor — 语义层次图提取（README 3.1.1 输入增强）。
 *
 * <p>基于 NER 结果构建文本的语义层次图（实体 → 共现关系 → 层次聚类）。
 * 输出为层次化的实体集合，用于后续的查询理解和上下文扩展。
 */
public class SemanticGraphExtractor {

    /**
     * 语义图节点。
     */
    public record SemanticNode(String name, String type, int frequency, List<String> relatedEntities) {}

    /**
     * 语义图层次。
     */
    public record SemanticLevel(int level, String label, List<SemanticNode> nodes) {}

    /**
     * 语义层次图：按层级分组的语义节点。
     */
    public record SemanticGraph(String source, List<SemanticLevel> levels) {}

    /**
     * 从 NER 实体列表构建语义层次图。
     *
     * <p>Level 0: 高频繁共现实体（核心主题）
     * Level 1: 中频繁共现实体（子主题）
     * Level 2: 低频/独立实体（细节）
     */
    public SemanticGraph build(List<NER> entities, String sourceText) {
        if (entities == null || entities.isEmpty()) {
            return new SemanticGraph(sourceText != null ? sourceText : "", List.of());
        }

        // 统计实体频率
        Map<String, Integer> freq = new HashMap<>();
        Map<String, String> typeMap = new HashMap<>();
        for (NER e : entities) {
            freq.merge(e.getText(), 1, Integer::sum);
            typeMap.putIfAbsent(e.getText(), e.getEntity());
        }

        // 构建共现关系（滑动窗口 5 个词内的同现实体）
        Map<String, Set<String>> cooccurrence = buildCooccurrence(entities, sourceText);

        // 按频率分层
        int maxFreq = freq.values().stream().mapToInt(Integer::intValue).max().orElse(1);

        List<SemanticNode> level0 = new ArrayList<>();
        List<SemanticNode> level1 = new ArrayList<>();
        List<SemanticNode> level2 = new ArrayList<>();

        for (var entry : freq.entrySet()) {
            String name = entry.getKey();
            int f = entry.getValue();
            String type = typeMap.getOrDefault(name, "ENTITY");
            List<String> related = new ArrayList<>(cooccurrence.getOrDefault(name, Set.of()));

            SemanticNode node = new SemanticNode(name, type, f, related);

            double ratio = (double) f / maxFreq;
            if (ratio >= 0.5 && related.size() >= 2) {
                level0.add(node);
            } else if (ratio >= 0.25 || related.size() >= 1) {
                level1.add(node);
            } else {
                level2.add(node);
            }
        }

        List<SemanticLevel> levels = new ArrayList<>();
        if (!level0.isEmpty()) levels.add(new SemanticLevel(0, "Core Topics", level0));
        if (!level1.isEmpty()) levels.add(new SemanticLevel(1, "Sub Topics", level1));
        if (!level2.isEmpty()) levels.add(new SemanticLevel(2, "Details", level2));

        return new SemanticGraph(sourceText != null ? sourceText : "", levels);
    }

    private Map<String, Set<String>> buildCooccurrence(List<NER> entities, String text) {
        Map<String, Set<String>> cooccurrence = new HashMap<>();
        if (text == null || text.isBlank()) return cooccurrence;

        String[] words = text.split("\\s+");
        int windowSize = 20; // 滑动窗口大小

        // 为每个实体记录其出现位置
        Map<String, List<Integer>> positions = new HashMap<>();
        String lowerText = text.toLowerCase();

        for (NER entity : entities) {
            String name = entity.getText().toLowerCase();
            int idx = 0;
            while ((idx = lowerText.indexOf(name, idx)) != -1) {
                // 计算这个词在 word 数组中的大致位置
                int wordPos = lowerText.substring(0, idx).split("\\s+").length;
                positions.computeIfAbsent(name, k -> new ArrayList<>()).add(wordPos);
                idx += name.length();
            }
        }

        // 窗口内共现
        List<String> entityNames = new ArrayList<>(positions.keySet());
        for (int i = 0; i < entityNames.size(); i++) {
            for (int j = i + 1; j < entityNames.size(); j++) {
                String a = entityNames.get(i);
                String b = entityNames.get(j);
                if (areCooccurring(positions.get(a), positions.get(b), windowSize)) {
                    cooccurrence.computeIfAbsent(a, k -> new HashSet<>()).add(b);
                    cooccurrence.computeIfAbsent(b, k -> new HashSet<>()).add(a);
                }
            }
        }

        return cooccurrence;
    }

    private static boolean areCooccurring(List<Integer> posA, List<Integer> posB, int window) {
        for (int pa : posA) {
            for (int pb : posB) {
                if (Math.abs(pa - pb) <= window) return true;
            }
        }
        return false;
    }
}
