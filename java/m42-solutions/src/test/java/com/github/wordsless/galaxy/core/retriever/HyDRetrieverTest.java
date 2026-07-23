package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.ChatModelGenerateService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HyDRetrieverTest extends RetrieverTestBase {

    @Mock
    private VectorDB vectorDB;

    @Mock
    private ChatModelGenerateService chatModelGenerateService;

    @Captor
    private ArgumentCaptor<String> searchTextCaptor;

    @Captor
    private ArgumentCaptor<Boolean> denseCaptor;

    private HyDRetriever retriever;

    @Override
    protected Retriever createRetriever() {
        return retriever;
    }

    @BeforeEach
    void setUp() {
        retriever = new HyDRetriever(vectorDB, chatModelGenerateService);
    }

    @Test
    @DisplayName("should generate hypo-doc and search with it")
    void generateHypoAndSearch() {
        when(chatModelGenerateService.generate(anyString(), anyString()))
                .thenReturn("The capital of France is Paris. It is known for the Eiffel Tower.");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of(
                new Document(1L, "result1", "content1")
        ));

        List<Document> docs = retriever.retrieve(new Query("What is the capital of France?"));

        assertThat(docs).hasSize(1);
        verify(chatModelGenerateService).generate(contains("capital of France"), eq(""));
        verify(vectorDB).search(searchTextCaptor.capture(), eq(true));
        assertThat(searchTextCaptor.getValue()).contains("capital of France");
    }

    @Test
    @DisplayName("should fall back to direct query search when no LLM service")
    void fallbackWithoutLLM() {
        retriever = new HyDRetriever(vectorDB, null);
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of(
                new Document(1L, "direct", "content")
        ));

        List<Document> docs = retriever.retrieve(new Query("direct query"));

        assertThat(docs).hasSize(1);
        verify(vectorDB).search("direct query", true);
        verifyNoInteractions(chatModelGenerateService);
    }

    @Test
    @DisplayName("should fall back to query text when LLM returns blank")
    void fallbackWhenLLMReturnsBlank() {
        when(chatModelGenerateService.generate(anyString(), anyString())).thenReturn("");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of());

        retriever.retrieve(new Query("blank response"));

        verify(vectorDB).search("blank response", true);
    }

    @Test
    @DisplayName("should use dense search mode")
    void usesDenseSearch() {
        when(chatModelGenerateService.generate(anyString(), anyString())).thenReturn("hypo doc");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of());

        retriever.retrieve(new Query("test"));

        verify(vectorDB).search(anyString(), eq(true));
    }

    @Test
    @DisplayName("should return empty list for blank query text")
    void blankQuery() {
        // Override base test: retriever with LLM available
        List<Document> docs = retriever.retrieve(new Query("   "));
        assertThat(docs).isEmpty();
        verifyNoInteractions(chatModelGenerateService, vectorDB);
    }

    @Test
    @DisplayName("should return empty list for empty query text")
    void emptyQuery() {
        List<Document> docs = retriever.retrieve(new Query(""));
        assertThat(docs).isEmpty();
        verifyNoInteractions(chatModelGenerateService, vectorDB);
    }

    @Test
    @DisplayName("retrieve(String) should work as well")
    void stringRetrieve() {
        when(chatModelGenerateService.generate(anyString(), anyString())).thenReturn("hypo doc");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of(
                new Document(1L, "t", "c")
        ));

        List<Document> docs = retriever.retrieve("string query");

        assertThat(docs).hasSize(1);
        verify(chatModelGenerateService).generate(contains("string query"), eq(""));
    }

    @Test
    @DisplayName("prompt template should include the question")
    void promptContainsQuestion() {
        when(chatModelGenerateService.generate(anyString(), anyString())).thenReturn("hypo");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of());

        retriever.retrieve(new Query("specific question?"));

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatModelGenerateService).generate(promptCaptor.capture(), eq(""));
        assertThat(promptCaptor.getValue()).contains("specific question?");
        assertThat(promptCaptor.getValue()).contains("Question:");
    }
}
