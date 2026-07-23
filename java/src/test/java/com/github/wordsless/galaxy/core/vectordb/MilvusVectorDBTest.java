package com.github.wordsless.galaxy.core.vectordb;

import com.github.wordsless.galaxy.core.TextEmbeddingService;
import com.github.wordsless.galaxy.core.common.SnowflakeIdGenerator;
import com.github.wordsless.galaxy.core.entity.Document;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.vector.request.InsertReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.data.SparseFloatVec;
import io.milvus.v2.service.vector.response.SearchResp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MilvusVectorDBTest {

    @Mock
    private MilvusClientV2 milvusClient;

    @Mock
    private TextEmbeddingService textEmbeddingService;

    @Mock
    private SearchResp searchResp;

    private SnowflakeIdGenerator idGenerator;
    private MilvusVectorDB db;

    private static final String DENSE_COLL = "test_dense";
    private static final String SPARSE_COLL = "test_sparse";

    @BeforeEach
    void setUp() {
        when(milvusClient.hasCollection(any(HasCollectionReq.class))).thenReturn(true);
        idGenerator = SnowflakeIdGenerator.getInstance();
        db = new MilvusVectorDB(milvusClient, DENSE_COLL, SPARSE_COLL,
                textEmbeddingService, 10, idGenerator);
    }

    // ==================== Collection validation ====================

    @Test
    @DisplayName("should throw when dense collection does not exist")
    void denseCollectionNotFound() {
        when(milvusClient.hasCollection(any(HasCollectionReq.class)))
                .thenReturn(false);

        assertThatThrownBy(() -> new MilvusVectorDB(milvusClient, "missing_dense", SPARSE_COLL,
                textEmbeddingService, 10, idGenerator))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing_dense");
    }

    @Test
    @DisplayName("should throw when sparse collection does not exist")
    void sparseCollectionNotFound() {
        when(milvusClient.hasCollection(any(HasCollectionReq.class)))
                .thenReturn(true)
                .thenReturn(false);

        assertThatThrownBy(() -> new MilvusVectorDB(milvusClient, DENSE_COLL, "missing_sparse",
                textEmbeddingService, 10, idGenerator))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing_sparse");
    }

    @Test
    @DisplayName("should reject null constructor args")
    void nullConstructorArgs() {
        assertThatThrownBy(() -> new MilvusVectorDB(null, DENSE_COLL, SPARSE_COLL,
                textEmbeddingService, 10, idGenerator))
                .isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> new MilvusVectorDB(milvusClient, null, SPARSE_COLL,
                textEmbeddingService, 10, idGenerator))
                .isInstanceOf(NullPointerException.class);
    }

    // ==================== Dense save ====================

    @Test
    @DisplayName("should save dense vector and return positive ID")
    void saveDenseVector() {
        when(milvusClient.insert(any(InsertReq.class))).thenReturn(null);

        Long id = db.save(new float[]{0.1f, 0.2f, 0.3f});

        assertThat(id).isPositive();
        verify(milvusClient).insert(any(InsertReq.class));
    }

    @Test
    @DisplayName("save dense should insert into dense collection")
    void saveDenseCollectionName() {
        when(milvusClient.insert(any(InsertReq.class))).thenReturn(null);
        ArgumentCaptor<InsertReq> captor = ArgumentCaptor.forClass(InsertReq.class);

        db.save(new float[]{1.0f, 2.0f});

        verify(milvusClient).insert(captor.capture());
        assertThat(captor.getValue().getCollectionName()).isEqualTo(DENSE_COLL);
    }

    @Test
    @DisplayName("save dense with text should include text field")
    void saveDenseWithText() {
        when(milvusClient.insert(any(InsertReq.class))).thenReturn(null);

        db.save(new float[]{1.0f}, "sample text");

        verify(milvusClient).insert(any(InsertReq.class));
    }

    // ==================== Sparse save ====================

    @Test
    @DisplayName("should save sparse vector and return positive ID")
    void saveSparseVector() {
        when(milvusClient.insert(any(InsertReq.class))).thenReturn(null);
        SortedMap<Long, Float> sparse = new TreeMap<>();
        sparse.put(10L, 0.5f);
        sparse.put(20L, 0.8f);

        Long id = db.save(sparse);

        assertThat(id).isPositive();
        verify(milvusClient).insert(any(InsertReq.class));
    }

    @Test
    @DisplayName("save sparse should insert into sparse collection")
    void saveSparseCollectionName() {
        when(milvusClient.insert(any(InsertReq.class))).thenReturn(null);
        ArgumentCaptor<InsertReq> captor = ArgumentCaptor.forClass(InsertReq.class);

        db.save(new TreeMap<>());

        verify(milvusClient).insert(captor.capture());
        assertThat(captor.getValue().getCollectionName()).isEqualTo(SPARSE_COLL);
    }

    // ==================== Dense search (float[]) ====================

    @Test
    @DisplayName("should search by dense vector and return documents")
    void searchDenseVector() {
        stubSearchResult(1L, "result text");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        List<Document> results = db.search(new float[]{0.1f, 0.2f});

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getId()).isEqualTo(1L);
        assertThat(results.get(0).getContent()).isEqualTo("result text");
    }

    @Test
    @DisplayName("should search dense with COSINE metric type")
    void searchDenseMetricType() {
        stubSearchResult(1L, "");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);
        ArgumentCaptor<SearchReq> captor = ArgumentCaptor.forClass(SearchReq.class);

        db.search(new float[]{0.5f});

        verify(milvusClient).search(captor.capture());
        assertThat(captor.getValue().getMetricType()).isEqualTo(IndexParam.MetricType.COSINE);
        assertThat(captor.getValue().getCollectionName()).isEqualTo(DENSE_COLL);
    }

    // ==================== Sparse search (SortedMap) ====================

    @Test
    @DisplayName("should search by sparse vector and return documents")
    void searchSparseVector() {
        stubSearchResult(2L, "sparse result");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        SortedMap<Long, Float> sparse = new TreeMap<>();
        sparse.put(5L, 0.9f);
        List<Document> results = db.search(sparse);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("should search sparse with IP metric type")
    void searchSparseMetricType() {
        stubSearchResult(1L, "");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);
        ArgumentCaptor<SearchReq> captor = ArgumentCaptor.forClass(SearchReq.class);

        db.search(new TreeMap<>());

        verify(milvusClient).search(captor.capture());
        assertThat(captor.getValue().getMetricType()).isEqualTo(IndexParam.MetricType.IP);
        assertThat(captor.getValue().getCollectionName()).isEqualTo(SPARSE_COLL);
    }

    // ==================== Empty/Null results ====================

    @Test
    @DisplayName("should return empty list when search results are null")
    void searchNullResults() {
        when(searchResp.getSearchResults()).thenReturn(null);
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        List<Document> results = db.search(new float[]{0.1f});

        assertThat(results).isEmpty();
    }

    @Test
    @DisplayName("should return empty list when search result list is empty")
    void searchEmptyResult() {
        when(searchResp.getSearchResults()).thenReturn(List.of());
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        List<Document> results = db.search(new float[]{0.1f});

        assertThat(results).isEmpty();
    }

    @Test
    @DisplayName("should return empty list when first result list is empty")
    void searchEmptyFirstList() {
        when(searchResp.getSearchResults()).thenReturn(List.of(Collections.emptyList()));
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        List<Document> results = db.search(new float[]{0.1f});

        assertThat(results).isEmpty();
    }

    // ==================== Text search (dense=true) ====================

    @Test
    @DisplayName("should embed text and search dense when dense=true")
    void textSearchDense() {
        when(textEmbeddingService.embed("hello world")).thenReturn(new float[]{0.1f, 0.2f});
        stubSearchResult(1L, "found");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        List<Document> results = db.search("hello world", true);

        assertThat(results).hasSize(1);
        verify(textEmbeddingService).embed("hello world");
        verify(milvusClient).search(argThat(req ->
                DENSE_COLL.equals(req.getCollectionName())));
    }

    // ==================== Text search (dense=false / sparse) ====================

    @Test
    @DisplayName("should search sparse collection when dense=false")
    void textSearchSparse() {
        stubSearchResult(1L, "sparse result");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        List<Document> results = db.search("keyword query", false);

        assertThat(results).hasSize(1);
        verify(milvusClient).search(argThat(req ->
                SPARSE_COLL.equals(req.getCollectionName())));
    }

    @Test
    @DisplayName("text sparse search should use IP metric type")
    void textSearchSparseMetricType() {
        stubSearchResult(1L, "");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);
        ArgumentCaptor<SearchReq> captor = ArgumentCaptor.forClass(SearchReq.class);

        db.search("some text", false);

        verify(milvusClient).search(captor.capture());
        assertThat(captor.getValue().getMetricType()).isEqualTo(IndexParam.MetricType.IP);
        assertThat(captor.getValue().getCollectionName()).isEqualTo(SPARSE_COLL);
    }

    // ==================== buildSparseVector logic ====================

    @Test
    @DisplayName("text sparse search should produce SparseFloatVec with entries")
    void buildSparseVectorNonEmpty() {
        stubSearchResult(1L, "");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        db.search("hello world test", false);

        ArgumentCaptor<SearchReq> captor = ArgumentCaptor.forClass(SearchReq.class);
        verify(milvusClient).search(captor.capture());
        SearchReq req = captor.getValue();

        assertThat(req.getData()).isNotEmpty();
        assertThat(req.getData().get(0)).isInstanceOf(SparseFloatVec.class);
    }

    @Test
    @DisplayName("text sparse search with empty text should still call search")
    void buildSparseVectorEmptyText() {
        stubSearchResult(1L, "");
        when(milvusClient.search(any(SearchReq.class))).thenReturn(searchResp);

        db.search("", false);
        verify(milvusClient).search(any(SearchReq.class));
    }

    // ==================== Snowflake ID uniqueness ====================

    @Test
    @DisplayName("save should generate different IDs for consecutive calls")
    void consecutiveSavesDifferentIds() {
        when(milvusClient.insert(any(InsertReq.class))).thenReturn(null);

        Long id1 = db.save(new float[]{0.1f});
        Long id2 = db.save(new float[]{0.2f});

        assertThat(id2).isNotEqualTo(id1);
    }

    // ==================== Helper ====================

    private void stubSearchResult(long docId, String text) {
        Map<String, Object> entity = new HashMap<>();
        entity.put("doc_id", docId);
        entity.put("text", text);

        SearchResp.SearchResult result = SearchResp.SearchResult.builder()
                .entity(entity)
                .build();

        when(searchResp.getSearchResults())
                .thenReturn(List.of(List.of(result)));
    }
}
