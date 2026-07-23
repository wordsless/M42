package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.space.SelfRagActivitySpace;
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
class SelfRAGTest {

    @Mock
    private Retriever retriever;

    private SelfRAG selfRAG;

    @BeforeEach
    void setUp() {
        SelfRagActivitySpace space = new SelfRagActivitySpace();
        space.setRetriever(retriever);
        selfRAG = new SelfRAG(space);
        StateMachine sm = new StateMachine();
        selfRAG.setSm(sm);
        selfRAG.init();
    }

    @Test
    @DisplayName("should answer with retrieved documents")
    void basicAnswer() {
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "doc1", "content1")
        ));

        String answer = selfRAG.answer("test query");

        assertThat(answer).isNotNull();
        assertThat(answer).contains("Self-RAG Answer for: test query");
        assertThat(answer).contains("doc1", "content1");
        verify(retriever, atLeastOnce()).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("should handle empty retrieval")
    void emptyRetrieval() {
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of());

        String answer = selfRAG.answer("no docs");

        assertThat(answer).isNotNull();
        assertThat(answer).contains("Self-RAG Answer for: no docs");
        assertThat(answer).contains("No relevant documents found");
    }

    @Test
    @DisplayName("should handle blank query")
    void blankQuery() {
        String answer = selfRAG.answer("");

        assertThat(answer).isNotNull();
    }
}
