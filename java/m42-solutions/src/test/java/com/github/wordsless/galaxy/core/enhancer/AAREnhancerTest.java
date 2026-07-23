package com.github.wordsless.galaxy.core.enhancer;

import com.github.wordsless.galaxy.core.Retriever;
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
class AAREnhancerTest {

    @Mock
    private Retriever wrappedRetriever;

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate adaptTemplate;
    private AAREnhancer enhancer;

    @BeforeEach
    void setUp() {
        adaptTemplate = new ChatModelRequestTemplate();
        adaptTemplate.setRole("Adapter");
        adaptTemplate.setTask("Adapt query");
        enhancer = new AAREnhancer(wrappedRetriever, delegator, adaptTemplate);
    }

    @Test
    @DisplayName("enhance should use LLM-adapted query for retrieval and merge results")
    void enhanceBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"adapted_query\": \"adapted version\"}");
        when(wrappedRetriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(2L, "adapted", "adapted content")));

        List<Document> docs = List.of(new Document(1L, "original", "original content"));
        List<Document> result = enhancer.enhance(new Query("test query"), docs);

        assertThat(result).isNotEmpty();
        assertThat(result).hasSize(2);
        verify(delegator).delegate(any(ChatModelRequestTemplate.class), isNull());
        verify(wrappedRetriever, times(1)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("enhance should return original docs when query is null")
    void enhanceNullQuery() {
        List<Document> docs = List.of(new Document(1L, "t", "c"));
        List<Document> result = enhancer.enhance(null, docs);

        assertThat(result).isEqualTo(docs);
        verifyNoInteractions(delegator, wrappedRetriever);
    }

    @Test
    @DisplayName("enhance should return empty list for null query and null docs")
    void enhanceNullQueryNullDocs() {
        List<Document> result = enhancer.enhance(null, null);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("enhance should fall back to wrapped retriever when delegator is null")
    void enhanceNullDelegator() {
        AAREnhancer nullEnhancer = new AAREnhancer(wrappedRetriever, null, adaptTemplate);
        when(wrappedRetriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "t", "c")));

        List<Document> result = nullEnhancer.enhance(new Query("test"), List.of());
        assertThat(result).isNotEmpty();
        verify(delegator, never()).delegate(any(), any());
    }

    @Test
    @DisplayName("enhance should return original docs when wrapped retriever is null")
    void enhanceNullWrapped() {
        AAREnhancer nullEnhancer = new AAREnhancer(null, delegator, adaptTemplate);
        List<Document> docs = List.of(new Document(1L, "t", "c"));

        List<Document> result = nullEnhancer.enhance(new Query("test"), docs);
        assertThat(result).isEqualTo(docs);
        verify(delegator, never()).delegate(any(), any());
    }

    @Test
    @DisplayName("enhance should handle LLM failure gracefully")
    void enhanceLmFailure() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenThrow(new RuntimeException("LLM error"));
        when(wrappedRetriever.retrieve(any(Query.class)))
                .thenReturn(List.of());

        List<Document> docs = List.of(new Document(1L, "original", "content"));
        List<Document> result = enhancer.enhance(new Query("test"), docs);

        assertThat(result).isNotEmpty();
    }

    @Test
    @DisplayName("enhance should handle blank query")
    void enhanceBlankQuery() {
        List<Document> docs = List.of(new Document(1L, "t", "c"));
        List<Document> result = enhancer.enhance(new Query("   "), docs);
        assertThat(result).isEqualTo(docs);
    }

    @Test
    @DisplayName("enhance should return adapted docs when no original docs provided")
    void enhanceNoOriginalDocs() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"adapted_query\": \"adapted\"}");
        when(wrappedRetriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(2L, "adapted", "content")));

        List<Document> result = enhancer.enhance(new Query("test"), null);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTitle()).isEqualTo("adapted");
    }
}
