package com.github.wordsless.galaxy.core.indexer;

import com.github.wordsless.galaxy.core.TextEmbeddingService;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Document;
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
class RaptorIndexerTest {

    @Mock
    private TextEmbeddingService embeddingService;

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate summaryTemplate;
    private RaptorIndexer indexer;

    @BeforeEach
    void setUp() {
        summaryTemplate = new ChatModelRequestTemplate();
        summaryTemplate.setRole("RAPTOR");
        summaryTemplate.setTask("Summarize");

        // Default: small cluster threshold so documents don't merge
        indexer = new RaptorIndexer(embeddingService, delegator, summaryTemplate, 100, 0.99, 5);
    }

    @Test
    @DisplayName("index should return empty list for null/empty input")
    void indexEmptyInput() {
        assertThat(indexer.index(null)).isEmpty();
        assertThat(indexer.index(List.of())).isEmpty();
        verifyNoInteractions(embeddingService, delegator);
    }

    @Test
    @DisplayName("index should chunk documents and preserve original content")
    void indexBasic() {
        when(embeddingService.embed(anyString()))
                .thenReturn(new float[]{0.1f, 0.2f, 0.3f});

        List<Document> docs = List.of(
                new Document(1L, "Doc1", "This is a short document.")
        );

        List<Document> result = indexer.index(docs);

        assertThat(result).isNotEmpty();
        assertThat(result.get(0).getContent()).contains("This is a short document.");
        assertThat(result.get(0).getTitle()).startsWith("L0:");
        verify(embeddingService, atLeastOnce()).embed(anyString());
    }

    @Test
    @DisplayName("index should chunk long documents into multiple nodes")
    void indexLongDocument() {
        when(embeddingService.embed(anyString()))
                .thenReturn(new float[]{0.1f, 0.2f, 0.3f});

        RaptorIndexer smallChunk = new RaptorIndexer(embeddingService, delegator, summaryTemplate, 20, 0.99, 10);
        String longContent = "A ".repeat(50);

        List<Document> docs = List.of(
                new Document(1L, "LongDoc", longContent)
        );

        List<Document> result = smallChunk.index(docs);

        // 50 chars / 20 chunk size = at least 2 chunks
        assertThat(result.size()).isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("index should handle multiple documents")
    void indexMultipleDocs() {
        when(embeddingService.embed(anyString()))
                .thenReturn(new float[]{0.1f, 0.2f, 0.3f});

        List<Document> docs = List.of(
                new Document(1L, "A", "Content A"),
                new Document(2L, "B", "Content B")
        );

        List<Document> result = indexer.index(docs);

        assertThat(result).hasSize(2);
    }

    @Test
    @DisplayName("index should use delegator for summarization when threshold triggers clustering")
    void indexWithSummarization() {
        // All embeddings identical → will cluster (threshold 0.75)
        when(embeddingService.embed(anyString()))
                .thenReturn(new float[]{0.5f, 0.5f, 0.5f});

        RaptorIndexer clusterIndexer = new RaptorIndexer(
                embeddingService, delegator, summaryTemplate, 100, 0.75, 1);

        List<Document> docs = List.of(
                new Document(1L, "A", "Content about AI"),
                new Document(2L, "B", "Content about ML")
        );

        // When summarization is called, return mock summary
        when(delegator.delegate(any(ChatModelRequestTemplate.class), any()))
                .thenReturn("Summary of AI and ML cluster");

        List<Document> result = clusterIndexer.index(docs);

        // Documents cluster into 1 group (similar embeddings), then summary created
        // Level 0: 2 chunk nodes, Level 1: 1 summary node
        assertThat(result).hasSize(3); // 2 chunks + 1 summary

        // Verify delegator was called for summarization
        verify(delegator, atLeastOnce()).delegate(any(ChatModelRequestTemplate.class), any());
    }

    @Test
    @DisplayName("index should fallback to truncation when delegator/template is null")
    void indexWithoutDelegator() {
        when(embeddingService.embed(anyString()))
                .thenReturn(new float[]{0.5f, 0.5f, 0.5f});

        RaptorIndexer noDelegate = new RaptorIndexer(
                embeddingService, null, null, 100, 0.75, 1);

        List<Document> docs = List.of(
                new Document(1L, "A", "Content A here with more detail"),
                new Document(2L, "B", "Content B here with more detail")
        );

        // Should still work with truncation fallback
        List<Document> result = noDelegate.index(docs);
        assertThat(result).isNotEmpty();
    }
}
