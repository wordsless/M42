package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.HIROSolution.HiroActivitySpace;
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
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HIROSolutionTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private HiroActivitySpace space;
    private HIROSolution solution;

    @BeforeEach
    void setUp() {
        space = new HiroActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setRefineTemplate(new ChatModelRequestTemplate());
        space.setGenerateTemplate(new ChatModelRequestTemplate());
        solution = new HIROSolution(space, 3, 2);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer performs coarse and fine retrieval with refinement")
    void executeBasic() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "coarse", "coarse content")))
                .thenReturn(List.of(new Document(2L, "fine", "fine content")));

        String result = solution.answer("test query");

        assertThat(result).contains("HIRO Answer");
        verify(retriever, atLeast(2)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer with LLM refine delegates to LLM")
    void executeWithLlmRefine() {
        // 1st: refine returns "refined query", 2nd: answerGenerator returns fallback => ""
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("refined query", "");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc1", "content1")))
                .thenReturn(List.of(new Document(2L, "doc2", "content2")));

        String result = solution.answer("test");

        assertThat(result).contains("HIRO Answer");
    }

    @Test
    @DisplayName("answer with LLM generation returns delegator result")
    void executeWithLlmGen() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("refined query", "LLM generated HIRO answer");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "d1", "c1")))
                .thenReturn(List.of(new Document(2L, "d2", "c2")));

        String result = solution.answer("test");

        assertThat(result).isEqualTo("LLM generated HIRO answer");
    }

    @Test
    @DisplayName("answer without delegator falls back to fallback answer format")
    void executeNoDelegator() {
        HiroActivitySpace noDelSpace = new HiroActivitySpace();
        noDelSpace.setRetriever(retriever);
        HIROSolution noDelSolution = new HIROSolution(noDelSpace, 2, 1);
        StateMachine sm = new StateMachine();
        noDelSolution.setSm(sm);
        noDelSolution.init();

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "d", "c")));

        String result = noDelSolution.answer("test");
        assertThat(result).contains("HIRO Answer");
    }

    @Test
    @DisplayName("coarse retrieve returns empty for null context")
    void coarseRetrieveNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        List<Document> result = space.getCoarseRetrieve().apply(args);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("refine returns empty when delegator is null")
    void refineNoDelegator() {
        HiroActivitySpace noDelSpace = new HiroActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        String result = noDelSpace.getRefine().apply(args);
        assertThat(result).isEmpty();
    }
}
