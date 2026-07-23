package com.github.wordsless.galaxy.core.vectordb;

import com.github.wordsless.galaxy.core.TextEmbeddingService;
import com.github.wordsless.galaxy.core.common.SnowflakeIdGenerator;
import com.github.wordsless.galaxy.core.entity.Document;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.vector.request.InsertReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.data.FloatVec;
import io.milvus.v2.service.vector.request.data.SparseFloatVec;
import io.milvus.v2.service.vector.response.SearchResp;

import com.google.gson.JsonObject;
import com.google.gson.Gson;

import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * MilvusVectorDB — Milvus 向量数据库实现的 {@link VectorDB} 接口。
 *
 * <p>统一使用 Milvus SDK v2 {@link MilvusClientV2} 支持稠密向量和稀疏向量的存储与检索。
 * 使用雪花算法 ID 生成器自动生成文档 ID。
 *
 * <p><b>稀疏文本搜索 ({@code search(String query, false)}):</b>
 * 对查询文本进行简单的 tokenize + term frequency 加权，使用 FNV-1a 哈希
 * 将 term 映射到稀疏向量维度索引，然后在稀疏集合中执行 ANN 搜索。
 */
public class MilvusVectorDB implements VectorDB {

    private static final Logger log = Logger.getLogger(MilvusVectorDB.class.getName());

    private final MilvusClientV2 milvusClientV2;
    private final TextEmbeddingService textEmbeddingService;
    private final String denseCollectionName;
    private final String sparseCollectionName;
    private final int topK;
    private final SnowflakeIdGenerator idGenerator;

    private static final String DENSE_VECTOR_FIELD = "vector";
    private static final String SPARSE_VECTOR_FIELD = "sparse_vector";
    private static final String TEXT_FIELD = "text";
    private static final String ID_FIELD = "doc_id";
    private static final Gson GSON = new Gson();

    public MilvusVectorDB(MilvusClientV2 milvusClientV2, String collectionName,
                          TextEmbeddingService textEmbeddingService) {
        this(milvusClientV2, collectionName, collectionName + "_sparse",
                textEmbeddingService, 10, SnowflakeIdGenerator.getInstance());
    }

    public MilvusVectorDB(MilvusClientV2 milvusClientV2, String denseCollectionName,
                          String sparseCollectionName,
                          TextEmbeddingService textEmbeddingService,
                          int topK, SnowflakeIdGenerator idGenerator) {
        this.milvusClientV2 = Objects.requireNonNull(milvusClientV2, "milvusClientV2 must not be null");
        this.textEmbeddingService = Objects.requireNonNull(textEmbeddingService, "textEmbeddingService must not be null");
        this.denseCollectionName = Objects.requireNonNull(denseCollectionName, "denseCollectionName must not be null");
        this.sparseCollectionName = Objects.requireNonNull(sparseCollectionName, "sparseCollectionName must not be null");
        this.topK = topK;
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator must not be null");

        checkCollection(denseCollectionName, "dense");
        checkCollection(sparseCollectionName, "sparse");
    }

    private void checkCollection(String collectionName, String type) {
        boolean exists = milvusClientV2.hasCollection(
                HasCollectionReq.builder().collectionName(collectionName).build());
        if (!exists) {
            throw new IllegalStateException(
                    "Milvus collection '" + collectionName + "' (" + type + ") does not exist. "
                    + "Please create it before constructing MilvusVectorDB.");
        }
        log.info("Milvus collection '" + collectionName + "' (" + type + ") verified.");
    }

    @Override
    public Long save(float[] vectorIndex) {
        return save(vectorIndex, "");
    }

    @Override
    public Long save(SortedMap<Long, Float> sparseVector) {
        return save(sparseVector, "");
    }

    /**
     * 保存稠密向量并附带文本内容。
     *
     * @param vectorIndex 稠密向量
     * @param text        关联的文本内容
     * @return 雪花算法生成的文档 ID
     */
    public Long save(float[] vectorIndex, String text) {
        long docId = idGenerator.nextId();
        JsonObject row = new JsonObject();
        row.addProperty(ID_FIELD, docId);
        row.add(DENSE_VECTOR_FIELD, GSON.toJsonTree(toFloatList(vectorIndex)));
        row.addProperty(TEXT_FIELD, text != null ? text : "");
        InsertReq insertReq = InsertReq.builder()
                .collectionName(denseCollectionName)
                .data(List.of(row))
                .build();
        milvusClientV2.insert(insertReq);
        return docId;
    }

    /**
     * 保存稀疏向量并附带文本内容。
     *
     * @param sparseVector 稀疏向量
     * @param text         关联的文本内容
     * @return 雪花算法生成的文档 ID
     */
    public Long save(SortedMap<Long, Float> sparseVector, String text) {
        long docId = idGenerator.nextId();
        JsonObject row = new JsonObject();
        row.addProperty(ID_FIELD, docId);
        row.add(SPARSE_VECTOR_FIELD, GSON.toJsonTree(sparseVector));
        row.addProperty(TEXT_FIELD, text != null ? text : "");
        InsertReq insertReq = InsertReq.builder()
                .collectionName(sparseCollectionName)
                .data(List.of(row))
                .build();
        milvusClientV2.insert(insertReq);
        return docId;
    }

    @Override
    public List<Document> search(float[] vectorIndex) {
        SearchReq searchReq = SearchReq.builder()
                .collectionName(denseCollectionName)
                .annsField(DENSE_VECTOR_FIELD)
                .data(List.of(new FloatVec(vectorIndex)))
                .topK(topK)
                .metricType(IndexParam.MetricType.COSINE)
                .outputFields(List.of(TEXT_FIELD, ID_FIELD))
                .build();
        SearchResp searchResp = milvusClientV2.search(searchReq);
        return convertSearchResults(searchResp);
    }

    @Override
    public List<Document> search(SortedMap<Long, Float> sparseVector) {
        SparseFloatVec sparseFloatVec = new SparseFloatVec(sparseVector);
        SearchReq searchReq = SearchReq.builder()
                .collectionName(sparseCollectionName)
                .annsField(SPARSE_VECTOR_FIELD)
                .data(List.of(sparseFloatVec))
                .topK(topK)
                .metricType(IndexParam.MetricType.IP)
                .outputFields(List.of(TEXT_FIELD, ID_FIELD))
                .build();
        SearchResp searchResp = milvusClientV2.search(searchReq);
        return convertSearchResults(searchResp);
    }

    @Override
    public List<Document> search(String query, boolean dense) {
        if (dense) {
            float[] queryEmbedding = textEmbeddingService.embed(query);
            return search(queryEmbedding);
        } else {
            SortedMap<Long, Float> sparseVector = buildSparseVector(query);
            return search(sparseVector);
        }
    }

    /**
     * 将查询文本构建为稀疏向量，供稀疏集合搜索。
     *
     * <p>通过简单的 tokenize + TF 加权，使用 FNV-1a 哈希将 term 映射到
     * {@code SortedMap<Long, Float>} 维度索引，保持与 {@link SpladeV3Retriever}
     * 兼容的哈希策略。
     */
    private static SortedMap<Long, Float> buildSparseVector(String text) {
        String[] tokens = text.toLowerCase()
                .replaceAll("[^a-z0-9\\u4e00-\\u9fff]+", " ")
                .trim()
                .split("\\s+");
        if (tokens.length == 0 || (tokens.length == 1 && tokens[0].isEmpty())) {
            return new TreeMap<>();
        }

        // 计算 term frequency
        Map<String, Long> tf = Arrays.stream(tokens)
                .filter(t -> !t.isEmpty())
                .collect(Collectors.groupingBy(t -> t, Collectors.counting()));

        // 计算最大词频用于归一化
        long maxTf = tf.values().stream().mapToLong(Long::longValue).max().orElse(1L);

        SortedMap<Long, Float> sparseVector = new TreeMap<>();
        for (Map.Entry<String, Long> entry : tf.entrySet()) {
            // 归一化 TF: tf / maxTf
            float weight = (float) entry.getValue() / maxTf;
            long dimIndex = hashTerm(entry.getKey());
            sparseVector.put(dimIndex, weight);
        }
        return sparseVector;
    }

    /**
     * FNV-1a 64-bit 稳定哈希，与 {@code SpladeV3Retriever.hashTerm()} 保持一致。
     */
    private static long hashTerm(String term) {
        long hash = 0xCBF29CE484222325L;
        for (int i = 0; i < term.length(); i++) {
            hash ^= term.charAt(i);
            hash *= 0x100000001B3L;
        }
        return hash & Long.MAX_VALUE;
    }

    private List<Document> convertSearchResults(SearchResp searchResp) {
        List<List<SearchResp.SearchResult>> resultsList = searchResp.getSearchResults();
        if (resultsList == null || resultsList.isEmpty()) {
            return Collections.emptyList();
        }
        List<SearchResp.SearchResult> results = resultsList.get(0);
        if (results == null || results.isEmpty()) {
            return Collections.emptyList();
        }
        List<Document> documents = new ArrayList<>();
        for (SearchResp.SearchResult result : results) {
            long docId = 0L;
            Map<String, Object> entity = result.getEntity();
            if (entity != null && entity.get(ID_FIELD) instanceof Number) {
                docId = ((Number) entity.get(ID_FIELD)).longValue();
            }
            String text = entity != null && entity.get(TEXT_FIELD) != null
                    ? entity.get(TEXT_FIELD).toString() : "";
            documents.add(new Document(docId, "", text));
        }
        return documents;
    }

    private static List<Float> toFloatList(float[] array) {
        List<Float> list = new ArrayList<>(array.length);
        for (float v : array) {
            list.add(v);
        }
        return list;
    }
}
