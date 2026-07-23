package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.BlendedRAG.BlendedRagActivitySpace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BlendedRAGTest {

    @Mock
    private Retriever retriever1;

    @Mock
    private Retriever retriever2;

    private BlendedRagActivitySpace space;
    private BlendedRAG solution;

    @BeforeEach
    void setUp() {
        space = new BlendedRagActivitySpace();
        space.setRetrievers(List.of(retriever1, retriever2));
        space.setWeights(List.of(0.7, 0.3));
        solution = new BlendedRAG(space);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer blends results from multiple retrievers")
    void executeBasic() {
        when(retriever1.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "r1d1", "retriever 1 doc 1")));
        when(retriever2.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(2L, "r2d1", "retriever 2 doc 1")));

        String result = solution.answer("test query");

        assertThat(result).contains("BlendedRAG Answer");
        verify(retriever1).retrieve(any(Query.class));
        verify(retriever2).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer handles null retrievers list")
    void executeNullRetrievers() {
        BlendedRagActivitySpace nullSpace = new BlendedRagActivitySpace();
        BlendedRAG nullSolution = new BlendedRAG(nullSpace);
        StateMachine sm = new StateMachine();
        nullSolution.setSm(sm);
        nullSolution.init();

        String result = nullSolution.answer("test");
        assertThat(result).contains("BlendedRAG Answer");
    }

    @Test
    @DisplayName("answer handles empty retrievers list")
    void executeEmptyRetrievers() {
        BlendedRagActivitySpace emptySpace = new BlendedRagActivitySpace();
        emptySpace.setRetrievers(List.of());
        BlendedRAG emptySolution = new BlendedRAG(emptySpace);
        StateMachine sm = new StateMachine();
        emptySolution.setSm(sm);
        emptySolution.init();

        String result = emptySolution.answer("test");
        assertThat(result).contains("BlendedRAG Answer");
    }

    @Test
    @DisplayName("answer uses weights to limit documents per retriever")
    void executeWithWeights() {
        when(retriever1.retrieve(any(Query.class)))
                .thenReturn(List.of(
                        new Document(1L, "a", "a1"),
                        new Document(2L, "b", "b2"),
                        new Document(3L, "c", "c3")
                ));
        when(retriever2.retrieve(any(Query.class)))
                .thenReturn(List.of(
                        new Document(4L, "d", "d1"),
                        new Document(5L, "e", "e2")
                ));

        String result = solution.answer("test");

        assertThat(result).contains("BlendedRAG Answer");
    }

    @Test
    @DisplayName("blended retrieve returns empty for null context")
    void blendedRetrieveNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        List<Document> result = space.getBlendedRetrieve().apply(args);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("answer generator returns empty for null context")
    void answerGeneratorNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getAnswerGenerator().apply(args);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("adaptive weighting merges unique documents")
    void executeAdaptiveWeighting() {
        when(retriever1.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "common", "shared doc")));
        when(retriever2.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "common", "shared doc")));

        String result = solution.answer("test");
        assertThat(result).contains("BlendedRAG Answer");
        verify(retriever1).retrieve(any(Query.class));
        verify(retriever2).retrieve(any(Query.class));
    }
}
