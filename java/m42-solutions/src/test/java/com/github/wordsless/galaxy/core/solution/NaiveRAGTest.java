package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.space.NaiveRagActivitySpace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NaiveRAGTest {

    private NaiveRAG naiveRAG;
    private Retriever retriever;

    @BeforeEach
    void setUp() {
        retriever = mock(Retriever.class);
        NaiveRagActivitySpace space = new NaiveRagActivitySpace();
        space.setRetriever(retriever);
        naiveRAG = new NaiveRAG(space);
        StateMachine sm = new StateMachine();
        naiveRAG.setSm(sm);
        naiveRAG.init();
    }

    @Test
    void shouldReturnAnswerWithRetrievedDocuments() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(
                        new Document(1L, "Doc 1", "Content of document 1"),
                        new Document(2L, "Doc 2", "Content of document 2")
                ));

        String answer = naiveRAG.answer("test query");

        assertThat(answer).isNotNull();
        assertThat(answer).contains("[NaiveRAG Answer for: test query]");
        assertThat(answer).contains("Doc 1");
        assertThat(answer).contains("Doc 2");
        assertThat(answer).contains("Content of document 1");
        assertThat(answer).contains("Content of document 2");
    }

    @Test
    void shouldHandleEmptyRetrieval() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of());

        String answer = naiveRAG.answer("empty query");

        assertThat(answer).isNotNull();
        assertThat(answer).contains("[NaiveRAG Answer for: empty query]");
    }
}
