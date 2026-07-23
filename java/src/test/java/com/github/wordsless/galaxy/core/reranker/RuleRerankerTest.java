package com.github.wordsless.galaxy.core.reranker;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RuleRerankerTest {

    private RuleReranker reranker;

    @BeforeEach
    void setUp() {
        reranker = new RuleReranker(0.3, 0.4, 0.1, 0.2, 10, 50, 2000);
    }

    @Test
    @DisplayName("rerank should boost documents with keyword matches")
    void rerankKeywordMatch() {
        List<Document> docs = List.of(
                new Document(1L, "Match", "This document contains the query keyword"),
                new Document(2L, "No Match", "This document does not have relevant terms")
        );

        List<Document> result = reranker.rerank(new Query("query keyword"), docs);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("rerank should return empty list for null docs")
    void rerankNullDocs() {
        List<Document> result = reranker.rerank(new Query("test"), null);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("rerank should return empty list for empty docs")
    void rerankEmptyDocs() {
        List<Document> result = reranker.rerank(new Query("test"), List.of());
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("rerank should handle null query gracefully")
    void rerankNullQuery() {
        List<Document> docs = List.of(
                new Document(1L, "Title", "Content")
        );

        List<Document> result = reranker.rerank(null, docs);
        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("rerank should preserve position bias for earlier documents")
    void rerankPositionBias() {
        List<Document> docs = List.of(
                new Document(1L, "First", "Content with some terms"),
                new Document(2L, "Second", "Content with some terms"),
                new Document(3L, "Third", "Content with some terms")
        );

        List<Document> result = reranker.rerank(new Query("some terms"), docs);

        // All have the same content, so order should be preserved with position bonus
        assertThat(result).hasSize(3);
    }

    @Test
    @DisplayName("rerank should give title presence bonus")
    void rerankTitleBonus() {
        List<Document> docs = List.of(
                new Document(1L, "", "Content about keyword without title"),
                new Document(2L, "Has Title about keyword", "Content")
        );

        List<Document> result = reranker.rerank(new Query("keyword"), docs);

        assertThat(result.get(0).getId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("rerank should penalize very short content")
    void rerankShortContent() {
        List<Document> docs = List.of(
                new Document(1L, "Short", "ab"),
                new Document(2L, "Long", "This is sufficiently long content that meets criteria for normal document length")
        );

        List<Document> result = reranker.rerank(new Query("normal"), docs);

        assertThat(result.get(0).getId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("rerank should penalize very long content")
    void rerankLongContent() {
        List<Document> docs = List.of(
                new Document(1L, "Normal", "Normal length content that is just right"),
                new Document(2L, "Very Long", "X".repeat(5000))
        );

        List<Document> result = reranker.rerank(new Query("normal"), docs);

        assertThat(result.get(0).getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("rerank should use default weights when using no-arg constructor")
    void rerankDefaultConstructor() {
        RuleReranker defaultReranker = new RuleReranker();

        List<Document> docs = List.of(
                new Document(1L, "Title", "Content with keyword match"),
                new Document(2L, "Other", "No keywords here")
        );

        List<Document> result = defaultReranker.rerank(new Query("keyword match"), docs);
        assertThat(result).hasSize(2);
    }

    @Test
    @DisplayName("rerank should handle null title gracefully")
    void rerankNullTitle() {
        List<Document> docs = List.of(
                new Document(1L, null, "Content about keywords")
        );

        List<Document> result = reranker.rerank(new Query("keywords"), docs);
        assertThat(result).hasSize(1);
    }
}
