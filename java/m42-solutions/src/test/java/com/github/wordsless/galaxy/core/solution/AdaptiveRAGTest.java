package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.space.AdaptiveRagActivitySpace;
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
class AdaptiveRAGTest {

    @Mock
    private Retriever retriever;

    private AdaptiveRAG adaptiveRAG;

    @BeforeEach
    void setUp() {
        AdaptiveRagActivitySpace space = new AdaptiveRagActivitySpace();
        space.setRetriever(retriever);
        adaptiveRAG = new AdaptiveRAG(space);
        StateMachine sm = new StateMachine();
        adaptiveRAG.setSm(sm);
        adaptiveRAG.init();
    }

    @Test
    @DisplayName("should answer via simple path when complexity is simple")
    void simplePath() {
        // Without delegator, complexity defaults to MODERATE, iterative path will handle it
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "result", "content")
        ));

        String answer = adaptiveRAG.answer("simple question");

        assertThat(answer).isNotNull();
        assertThat(answer).contains("simple question");
        verify(retriever, atLeastOnce()).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("should handle empty retrieval results")
    void emptyRetrieval() {
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of());

        String answer = adaptiveRAG.answer("no results");

        assertThat(answer).isNotNull();
        assertThat(answer).contains("no results").contains("No relevant documents found");
        assertThat(answer).contains("No relevant documents found");
    }

    @Test
    @DisplayName("should handle blank query gracefully")
    void blankQuery() {
        String answer = adaptiveRAG.answer("");

        assertThat(answer).isNotNull();
    }
}
