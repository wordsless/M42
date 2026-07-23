package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.FLARESolution.FlareActivitySpace;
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
class FLARESolutionTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private FlareActivitySpace space;
    private FLARESolution solution;

    @BeforeEach
    void setUp() {
        space = new FlareActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setGenerateTemplate(new ChatModelRequestTemplate());
        space.setGapTemplate(new ChatModelRequestTemplate());
        solution = new FLARESolution(space, 3);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer generates forward-looking retrieval for identified gaps")
    void executeBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("partial generation")
                .thenReturn("[COMPLETE]");

        String result = solution.answer("test query");

        assertThat(result).isNotEmpty();
        verify(delegator, times(2)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("answer identifies gaps and retrieves additional information")
    void executeWithGapRetrieval() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("first generation")
                .thenReturn("{\"gap\": \"missing information\"}")
                .thenReturn("second generation")
                .thenReturn("[COMPLETE]");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "gap", "gap content")));

        String result = solution.answer("test");

        assertThat(result).contains("first generation");
        assertThat(result).contains("second generation");
        verify(retriever).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer stops at max iterations")
    void executeMaxIterations() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("partial")
                .thenReturn("{\"gap\": \"need more info\"}")
                .thenReturn("partial 2")
                .thenReturn("{\"gap\": \"need more\"}")
                .thenReturn("partial 3")
                .thenReturn("{\"gap\": \"keep going\"}");

        String result = solution.answer("test");

        assertThat(result).contains("partial");
    }

    @Test
    @DisplayName("answer stops when identifyGap returns COMPLETE")
    void executeCompleteImmediately() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("complete answer")
                .thenReturn("[COMPLETE]");

        String result = solution.answer("test");
        assertThat(result).isEqualTo("complete answer");
    }

    @Test
    @DisplayName("generate returns FLARE partial when delegator is null")
    void generateNoDelegator() {
        FlareActivitySpace noDelSpace = new FlareActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        String result = noDelSpace.getGenerateFunc().apply(args);
        assertThat(result).isEqualTo("[FLARE partial]");
    }

    @Test
    @DisplayName("identifyGap returns COMPLETE when delegator is null")
    void identifyGapNoDelegator() {
        FlareActivitySpace noDelSpace = new FlareActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        String result = noDelSpace.getIdentifyGap().apply(args);
        assertThat(result).isEqualTo("[COMPLETE]");
    }

    @Test
    @DisplayName("retrieve returns empty for null gap")
    void retrieveNullGap() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        List<Document> result = space.getRetrieveFunc().apply(args);
        assertThat(result).isEmpty();
    }
}
