package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.vectordb.VectorDB;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.logging.Logger;

/**
 * SpladeV3Retriever — SPLADE-v3 稀疏检索器。
 *
 * <p>使用 {@link SpladeEncoder} 将查询编码为 term-weight 稀疏向量，
 * 通过 {@link VectorDB#search(SortedMap)} 在 Milvus 稀疏集合中检索。
 */
@Component
public class SpladeV3Retriever implements Retriever {

    private static final Logger log = Logger.getLogger(SpladeV3Retriever.class.getName());

    private final SpladeEncoder spladeEncoder;
    private final VectorDB vectorDB;

    public SpladeV3Retriever(SpladeEncoder spladeEncoder, VectorDB vectorDB) {
        this.spladeEncoder = spladeEncoder;
        this.vectorDB = vectorDB;
    }

    @Override
    public List<Document> retrieve(Query rewritedQuery) {
        if (rewritedQuery == null || rewritedQuery.getText() == null || rewritedQuery.getText().isBlank()) {
            return List.of();
        }
        String queryText = rewritedQuery.getText();

        SortedMap<Long, Float> sparseVector = generateSparseVector(queryText);
        return vectorDB.search(sparseVector);
    }

    /**
     * 将 SPLADE 编码的 term-weight 映射转换为 {@code SortedMap<Long, Float>} 稀疏向量。
     *
     * <p>term 到 dimension index 的映射使用 term 字符串的稳定哈希，
     * 确保相同 term 在同一 JVM 生命周期内映射到相同的 long 值。
     */
    private SortedMap<Long, Float> generateSparseVector(String queryText) {
        Map<String, Float> termWeights = spladeEncoder.encode(queryText);
        SortedMap<Long, Float> sparseVector = new TreeMap<>();
        for (Map.Entry<String, Float> entry : termWeights.entrySet()) {
            if (entry.getValue() <= 0.0f) continue;
            long dimIndex = hashTerm(entry.getKey());
            sparseVector.put(dimIndex, entry.getValue());
        }
        return sparseVector;
    }

    /**
     * 对 term 字符串做稳定哈希，返回非负 long 值作为稀疏向量的维度索引。
     *
     * <p>使用 FNV-1a 64 位哈希，碰撞概率低，适合 embedding 维度。
     */
    private static long hashTerm(String term) {
        long hash = 0xCBF29CE484222325L; // FNV offset basis
        for (int i = 0; i < term.length(); i++) {
            hash ^= term.charAt(i);
            hash *= 0x100000001B3L; // FNV prime
        }
        return hash & Long.MAX_VALUE; // 保证非负
    }
}
