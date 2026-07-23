package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HybridRetrieverTest extends RetrieverTestBase {

    @Mock
    private Retriever denseRetriever;

    @Mock
    private Retriever sparseRetriever;

    private HybridRetriever retriever;

    @Override
    protected Retriever createRetriever() {
        return retriever;
    }

    @BeforeEach
    void setUp() {
        retriever = new HybridRetriever(denseRetriever, sparseRetriever, 0.6, 0.4);
    }

    @Test
    @DisplayName("should merge results from both retrievers")
    void mergeBothResults() {
        when(denseRetriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "dense1", "c1"),
                new Document(2L, "dense2", "c2")
        ));
        when(sparseRetriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(3L, "sparse1", "c3")
        ));

        List<Document> results = retriever.retrieve(new Query("hybrid test"));

        assertThat(results).hasSize(3);
        verify(denseRetriever).retrieve(any(Query.class));
        verify(sparseRetriever).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("should deduplicate documents by ID")
    void deduplicateById() {
        when(denseRetriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "same", "from dense")
        ));
        when(sparseRetriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "same", "from sparse")
        ));

        List<Document> results = retriever.retrieve(new Query("dedup test"));

        assertThat(results).hasSize(1);
    }

    @Test
    @DisplayName("should interleave results by score")
    void interleaveByScore() {
        when(denseRetriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "denseA", "c"),
                new Document(2L, "denseB", "c")
        ));
        when(sparseRetriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(3L, "sparseA", "c")
        ));

        List<Document> results = retriever.retrieve(new Query("score test"));

        // dense has 2 docs, sparse has 1, weights 0.6:0.4
        // Scores: dense[0]=0.6, dense[1]=0.3, sparse[0]=0.4
        // Order: denseA (0.6), sparseA (0.4), denseB (0.3)
        assertThat(results).hasSize(3);
        assertThat(results.get(0).getTitle()).isEqualTo("denseA");
    }

    @Test
    @DisplayName("should handle null result from a retriever")
    void nullFromRetriever() {
        when(denseRetriever.retrieve(any(Query.class))).thenReturn(null);
        when(sparseRetriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "onlySparse", "c")
        ));

        List<Document> results = retriever.retrieve(new Query("null test"));

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getTitle()).isEqualTo("onlySparse");
    }

    @Test
    @DisplayName("should return empty when all retrievers return empty")
    void allEmpty() {
        when(denseRetriever.retrieve(any(Query.class))).thenReturn(List.of());
        when(sparseRetriever.retrieve(any(Query.class))).thenReturn(List.of());

        List<Document> results = retriever.retrieve(new Query("empty"));

        assertThat(results).isEmpty();
    }
}
