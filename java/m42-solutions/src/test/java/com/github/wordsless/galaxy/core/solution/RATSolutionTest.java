package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.RATSolution.RatActivitySpace;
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
class RATSolutionTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private RatActivitySpace space;
    private RATSolution solution;

    @BeforeEach
    void setUp() {
        space = new RatActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setReasonTemplate(new ChatModelRequestTemplate());
        space.setAnswerTemplate(new ChatModelRequestTemplate());
        solution = new RATSolution(space, 3);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer interleaves reasoning and retrieval steps")
    void executeBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("First reasoning step")
                .thenReturn("")
                .thenReturn("Final answer content");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "evidence", "supporting evidence")));

        String result = solution.answer("Complex reasoning question");

        assertThat(result).contains("[RAT Answer]");
        verify(retriever).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer stops reasoning when reason step returns blank")
    void executeBlankReason() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("")
                .thenReturn("");

        String result = solution.answer("test");
        assertThat(result).contains("Insufficient reasoning");
    }

    @Test
    @DisplayName("answer retrieves for each reasoning step")
    void executeRetrievalPerStep() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("Step 1 reasoning")
                .thenReturn("")
                .thenReturn("Step 2 reasoning")
                .thenReturn("")
                .thenReturn("Final answer here");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "d1", "c1")))
                .thenReturn(List.of(new Document(2L, "d2", "c2")));

        String result = solution.answer("test");

        assertThat(result).contains("[RAT Answer]");
        verify(retriever, times(2)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer stops after maxSteps, final answerFunc returns result")
    void executeMaxSteps() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("Reasoning step")
                .thenReturn("")
                .thenReturn("Reasoning step 2")
                .thenReturn("")
                .thenReturn("Reasoning step 3")
                .thenReturn("")
                .thenReturn("Final generated answer");

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "d", "c")));

        String result = solution.answer("test");

        assertThat(result).contains("[RAT Answer]");
        assertThat(result).contains("Final generated answer");
    }

    @Test
    @DisplayName("reason function returns empty when delegator is null")
    void reasonNoDelegator() {
        RatActivitySpace noDelSpace = new RatActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        String result = noDelSpace.getReasonFunc().apply(args);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("answer function returns empty when delegator is null")
    void answerNoDelegator() {
        RatActivitySpace noDelSpace = new RatActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        String result = noDelSpace.getAnswerFunc().apply(args);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("retrieve uses last reasoning step as query context")
    void retrieveWithReasoningContext() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        ctx.setRewrittenQuery(new Query("test"));
        args.put("context", ctx);
        args.put("ratReasoningChain", List.of("Need more information about X"));

        List<Document> result = space.getRetrieveFunc().apply(args);
        assertThat(result).isNotEmpty();
        verify(retriever).retrieve(any(Query.class));
    }
}
