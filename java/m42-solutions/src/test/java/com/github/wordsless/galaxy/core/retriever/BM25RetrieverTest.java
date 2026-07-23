package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.vectordb.VectorDB;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BM25RetrieverTest extends RetrieverTestBase {

    @Mock
    private VectorDB vectorDB;

    private BM25Retriever retriever;

    @Override
    protected Retriever createRetriever() {
        return retriever;
    }

    @BeforeEach
    void setUp() {
        retriever = new BM25Retriever(vectorDB);
    }

    @Test
    @DisplayName("should call vectorDB.search with dense=false")
    void callsSparseSearch() {
        when(vectorDB.search(anyString(), eq(false))).thenReturn(List.of(
                new Document(1L, "doc1", "content1"),
                new Document(2L, "doc2", "content2")
        ));

        List<Document> docs = retriever.retrieve(new Query("keyword search"));

        assertThat(docs).hasSize(2);
        assertThat(docs.get(0).getTitle()).isEqualTo("doc1");
        verify(vectorDB).search("keyword search", false);
    }

    @Test
    @DisplayName("should return empty list when vectorDB returns empty")
    void emptyResults() {
        when(vectorDB.search(anyString(), eq(false))).thenReturn(List.of());

        List<Document> docs = retriever.retrieve(new Query("no results"));

        assertThat(docs).isEmpty();
        verify(vectorDB).search("no results", false);
    }

    @Test
    @DisplayName("should pass query text exactly as received")
    void preservesQueryText() {
        when(vectorDB.search(anyString(), eq(false))).thenReturn(List.of());

        String exactQuery = "  spaced   query  ";
        retriever.retrieve(new Query(exactQuery));

        verify(vectorDB).search(exactQuery, false);
    }
}
