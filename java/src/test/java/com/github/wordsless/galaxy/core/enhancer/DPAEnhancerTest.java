package com.github.wordsless.galaxy.core.enhancer;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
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
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DPAEnhancerTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate preferenceTemplate;
    private DPAEnhancer enhancer;

    @BeforeEach
    void setUp() {
        preferenceTemplate = new ChatModelRequestTemplate();
        preferenceTemplate.setRole("Scorer");
        preferenceTemplate.setTask("Score relevance and helpfulness");
        enhancer = new DPAEnhancer(delegator, preferenceTemplate, 0.5, 0.5);
    }

    @Test
    @DisplayName("enhance should filter and re-rank documents by preference scores")
    void enhanceBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"relevance\": 9, \"helpfulness\": 8}")
                .thenReturn("{\"relevance\": 2, \"helpfulness\": 3}");

        List<Document> docs = List.of(
                new Document(1L, "Good", "Highly relevant content"),
                new Document(2L, "Bad", "Irrelevant content")
        );

        List<Document> result = enhancer.enhance(new Query("test"), docs);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getId()).isEqualTo(1L);
        verify(delegator, times(2)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("enhance should return original docs when delegator is null")
    void enhanceNullDelegator() {
        DPAEnhancer nullEnhancer = new DPAEnhancer(null, preferenceTemplate, 0.5, 0.5);
        List<Document> docs = List.of(new Document(1L, "t", "c"));

        List<Document> result = nullEnhancer.enhance(new Query("test"), docs);

        assertThat(result).isEqualTo(docs);
    }

    @Test
    @DisplayName("enhance should return original docs when template is null")
    void enhanceNullTemplate() {
        DPAEnhancer nullEnhancer = new DPAEnhancer(delegator, null, 0.5, 0.5);
        List<Document> docs = List.of(new Document(1L, "t", "c"));

        List<Document> result = nullEnhancer.enhance(new Query("test"), docs);

        assertThat(result).isEqualTo(docs);
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("enhance should return empty list for null docs")
    void enhanceNullDocs() {
        List<Document> result = enhancer.enhance(new Query("test"), null);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("enhance should return empty list for empty docs")
    void enhanceEmptyDocs() {
        List<Document> result = enhancer.enhance(new Query("test"), List.of());
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("enhance should use relevance_score and helpfulness_score fields")
    void enhanceAlternateFieldNames() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"relevance_score\": 7, \"helpfulness_score\": 6}");

        List<Document> docs = List.of(new Document(1L, "Doc", "Content"));
        List<Document> result = enhancer.enhance(new Query("test"), docs);

        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("enhance should handle LLM failure gracefully")
    void enhanceLmFailure() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenThrow(new RuntimeException("LLM error"));

        List<Document> docs = List.of(new Document(1L, "t", "c"));
        List<Document> result = enhancer.enhance(new Query("test"), docs);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("enhance should correctly order by combined score (relevance*0.6 + helpfulness*0.4)")
    void enhanceOrdering() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"relevance\": 9, \"helpfulness\": 5}")
                .thenReturn("{\"relevance\": 5, \"helpfulness\": 9}")
                .thenReturn("{\"relevance\": 1, \"helpfulness\": 1}");

        List<Document> docs = List.of(
                new Document(1L, "A", "High relevance content"),
                new Document(2L, "B", "High helpfulness content"),
                new Document(3L, "C", "Low quality content")
        );

        List<Document> result = enhancer.enhance(new Query("test"), docs);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getId()).isEqualTo(1L);
        assertThat(result.get(1).getId()).isEqualTo(2L);
    }
}
