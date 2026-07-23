package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.vectordb.VectorDB;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.SortedMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SpladeV3RetrieverTest extends RetrieverTestBase {

    @Mock
    private SpladeEncoder spladeEncoder;

    @Mock
    private VectorDB vectorDB;

    @Captor
    private ArgumentCaptor<SortedMap<Long, Float>> sparseVectorCaptor;

    private SpladeV3Retriever retriever;

    @Override
    protected Retriever createRetriever() {
        return retriever;
    }

    @BeforeEach
    void setUp() {
        retriever = new SpladeV3Retriever(spladeEncoder, vectorDB);
    }

    @Test
    @DisplayName("should encode query and search via sparse vector")
    void encodeAndSearchSparse() {
        when(spladeEncoder.encode("test query")).thenReturn(Map.of("test", 2.5f, "query", 1.8f));
        when(vectorDB.search(any(SortedMap.class))).thenReturn(List.of(
                new Document(1L, "result1", "content1")
        ));

        List<Document> docs = retriever.retrieve(new Query("test query"));

        assertThat(docs).hasSize(1);
        verify(spladeEncoder).encode("test query");
        verify(vectorDB).search(sparseVectorCaptor.capture());

        SortedMap<Long, Float> captured = sparseVectorCaptor.getValue();
        assertThat(captured).isNotEmpty();
        // Both terms should be present with positive weights
        assertThat(captured.values()).allMatch(w -> w > 0);
    }

    @Test
    @DisplayName("should filter out zero-weight terms from sparse vector")
    void filterZeroWeightTerms() {
        when(spladeEncoder.encode("filtered")).thenReturn(Map.of("keep", 3.0f, "discard", 0.0f, "alsoKeep", 1.5f));
        when(vectorDB.search(any(SortedMap.class))).thenReturn(List.of());

        retriever.retrieve(new Query("filtered"));

        verify(vectorDB).search(sparseVectorCaptor.capture());
        SortedMap<Long, Float> captured = sparseVectorCaptor.getValue();
        // Should only have 2 entries (keep, alsoKeep) — discard filtered out
        assertThat(captured).hasSize(2);
    }

    @Test
    @DisplayName("should produce consistent hash for same term")
    void consistentTermHash() {
        when(spladeEncoder.encode("repeat")).thenReturn(Map.of("word", 1.0f));
        when(vectorDB.search(any(SortedMap.class))).thenReturn(List.of());

        retriever.retrieve(new Query("repeat"));
        retriever.retrieve(new Query("repeat"));

        verify(vectorDB, times(2)).search(sparseVectorCaptor.capture());
        List<SortedMap<Long, Float>> allCaptures = sparseVectorCaptor.getAllValues();

        // Same term should produce same dimension index across calls
        Long firstDim = allCaptures.get(0).firstKey();
        Long secondDim = allCaptures.get(1).firstKey();
        assertThat(firstDim).isEqualTo(secondDim);
    }

    @Test
    @DisplayName("should produce different hash for different terms")
    void differentTermsDifferentHash() {
        when(spladeEncoder.encode("multi")).thenReturn(Map.of("alpha", 1.0f, "beta", 1.0f));
        when(vectorDB.search(any(SortedMap.class))).thenReturn(List.of());

        retriever.retrieve(new Query("multi"));

        verify(vectorDB).search(sparseVectorCaptor.capture());
        SortedMap<Long, Float> captured = sparseVectorCaptor.getValue();
        // alpha and beta should hash to different dimensions
        assertThat(captured).hasSize(2);
    }

    @Test
    @DisplayName("should return empty when spladeEncoder returns empty")
    void emptyEncodeResult() {
        when(spladeEncoder.encode("empty")).thenReturn(Map.of());
        when(vectorDB.search(any(SortedMap.class))).thenReturn(List.of());

        List<Document> docs = retriever.retrieve(new Query("empty"));

        assertThat(docs).isEmpty();
    }
}
