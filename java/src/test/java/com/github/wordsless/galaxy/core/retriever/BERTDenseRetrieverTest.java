package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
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
class BERTDenseRetrieverTest extends RetrieverTestBase {

    @Mock
    private VectorDB vectorDB;

    @Captor
    private ArgumentCaptor<String> queryCaptor;

    @Captor
    private ArgumentCaptor<Boolean> denseCaptor;

    private BERTDenseRetriever retriever;

    @Override
    protected Retriever createRetriever() {
        return retriever;
    }

    @BeforeEach
    void setUp() {
        // default: CONTRIEVER mode
        retriever = new BERTDenseRetriever(vectorDB, "CONTRIEVER");
    }

    @Test
    @DisplayName("should call vectorDB.search with dense=true in CONTRIEVER mode")
    void contrieverMode() {
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of(new Document(1L, "doc1", "content1")));

        List<Document> docs = retriever.retrieve("test query");

        assertThat(docs).hasSize(1);
        assertThat(docs.get(0).getTitle()).isEqualTo("doc1");
        verify(vectorDB).search("test query", true);
    }

    @Test
    @DisplayName("should call vectorDB.search with dense=true in DPR mode")
    void dprMode() {
        retriever = new BERTDenseRetriever(vectorDB, "DPR");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of(new Document(1L, "dpr", "content")));

        retriever.retrieve("dpr query");

        verify(vectorDB).search("dpr query", true);
    }

    @Test
    @DisplayName("should call vectorDB.search with dense=true in COLBERT mode")
    void colbertMode() {
        retriever = new BERTDenseRetriever(vectorDB, "COLBERT");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of(new Document(1L, "colbert", "content")));

        retriever.retrieve("colbert query");

        verify(vectorDB).search("colbert query", true);
    }

    @Test
    @DisplayName("should prepend instruction prefix in BGE mode")
    void bgeMode() {
        retriever = new BERTDenseRetriever(vectorDB, "BGE");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of(new Document(1L, "bge", "content")));

        retriever.retrieve("bge query");

        verify(vectorDB).search(queryCaptor.capture(), eq(true));
        assertThat(queryCaptor.getValue()).startsWith("Represent this query for searching relevant passages:");
        assertThat(queryCaptor.getValue()).contains("bge query");
    }

    @Test
    @DisplayName("should default to CONTRIEVER for unknown mode")
    void unknownModeDefaultsToContriever() {
        retriever = new BERTDenseRetriever(vectorDB, "UNKNOWN");
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of());

        retriever.retrieve("fallback");

        verify(vectorDB).search("fallback", true);
    }

    @Test
    @DisplayName("should default to CONTRIEVER for null mode")
    void nullModeDefaultsToContriever() {
        retriever = new BERTDenseRetriever(vectorDB, null);
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of());

        retriever.retrieve("null mode");

        verify(vectorDB).search("null mode", true);
    }

    @Test
    @DisplayName("retrieve(String) delegates to retriever(String)")
    void stringRetrieve() {
        when(vectorDB.search(anyString(), eq(true))).thenReturn(List.of(new Document(1L, "s", "c")));

        List<Document> docs = retriever.retrieve("direct string");

        assertThat(docs).hasSize(1);
        verify(vectorDB).search("direct string", true);
    }

    @Test
    @DisplayName("should return current mode")
    void getMode() {
        assertThat(retriever.getMode()).isEqualTo("CONTRIEVER");

        retriever = new BERTDenseRetriever(vectorDB, "BGE");
        assertThat(retriever.getMode()).isEqualTo("BGE");
    }
}
