package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.AirRAG.AirRagActivitySpace;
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
class AirRAGTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private AirRagActivitySpace space;
    private AirRAG solution;

    @BeforeEach
    void setUp() {
        space = new AirRagActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setSubQueryTemplate(new ChatModelRequestTemplate());
        space.setGenerateTemplate(new ChatModelRequestTemplate());
        solution = new AirRAG(space, 3, 2);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer returns AirRAG answer when query is provided")
    void executeBasic() {
        String result = solution.answer("test query");
        assertThat(result).contains("AirRAG Answer");
    }

    @Test
    @DisplayName("answer retrieves documents when delegator returns null")
    void executeWithRetrieval() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));

        String result = solution.answer("test query");
        assertThat(result).contains("AirRAG Answer");
    }

    @Test
    @DisplayName("answer uses LLM generation when generateTemplate is set")
    void executeWithLlm() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("LLM generated answer");

        String result = solution.answer("test");
        assertThat(result).isEqualTo("LLM generated answer");
    }

    @Test
    @DisplayName("answer falls back to fallback content when delegator is null")
    void executeNoDelegator() {
        AirRagActivitySpace noDelSpace = new AirRagActivitySpace();
        noDelSpace.setRetriever(retriever);
        AirRAG noDelSolution = new AirRAG(noDelSpace, 3, 2);
        StateMachine sm = new StateMachine();
        noDelSolution.setSm(sm);
        noDelSolution.init();

        String result = noDelSolution.answer("test");
        assertThat(result).contains("AirRAG Answer");
    }

    @Test
    @DisplayName("answer works with MCTS path data")
    void executeWithMctsPaths() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[{\"sub_query\": \"sub q1\"}, {\"sub_query\": \"sub q2\"}]", "");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));

        String result = solution.answer("test");
        assertThat(result).contains("AirRAG Answer");
    }

    @Test
    @DisplayName("answer generator handles empty context gracefully")
    void answerGeneratorEmptyContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getAnswerGenerator().apply(args);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("answer returns result when retriever returns empty")
    void executeEmptyRetrieval() {
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of());

        String result = solution.answer("test");
        assertThat(result).contains("AirRAG Answer");
    }
}
