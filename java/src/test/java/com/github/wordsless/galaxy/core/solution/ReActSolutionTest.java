package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.ReActSolution.ReActActivitySpace;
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
class ReActSolutionTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private ReActActivitySpace space;
    private ReActSolution solution;

    @BeforeEach
    void setUp() {
        space = new ReActActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setReactTemplate(new ChatModelRequestTemplate());
        solution = new ReActSolution(space, 5);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer follows Thought → Action → Observation → Final loop")
    void executeBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("Need to search for information")
                .thenReturn("[FINAL] The answer is 42");

        String result = solution.answer("What is the answer?");

        assertThat(result).contains("[ReAct]");
        assertThat(result).contains("The answer is 42");
    }

    @Test
    @DisplayName("answer respects maxSteps limit")
    void executeMaxSteps() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("Thinking step")
                .thenReturn("Retrieve more info");

        String result = solution.answer("test");
        assertThat(result).contains("[ReAct] Max steps reached");
    }

    @Test
    @DisplayName("answer stops when action starts with ANSWER:")
    void executeAnswerPrefix() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("I know the answer")
                .thenReturn("ANSWER: The answer is 42");

        String result = solution.answer("test");
        assertThat(result).contains("42");
    }

    @Test
    @DisplayName("answer handles empty thought action")
    void executeEmptyAction() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("")
                .thenReturn("");

        String result = solution.answer("test");
        assertThat(result).contains("[ReAct] Max steps reached");
    }

    @Test
    @DisplayName("thought function returns empty when delegator is null")
    void thoughtNoDelegator() {
        ReActActivitySpace noDelSpace = new ReActActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        String result = noDelSpace.getThoughtFunc().apply(args);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("observe returns observation from retrieved documents")
    void observeBasic() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(
                        new Document(1L, "Source", "Important information found")
                ));

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        ctx.setRewrittenQuery(new Query("test"));
        args.put("context", ctx);

        String result = space.getObserveFunc().apply(args);
        assertThat(result).contains("Retrieved");
        assertThat(result).contains("Source");
    }

    @Test
    @DisplayName("observe returns empty when no docs found")
    void observeNoDocs() {
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of());

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        ctx.setRewrittenQuery(new Query("test"));
        args.put("context", ctx);

        String result = space.getObserveFunc().apply(args);
        assertThat(result).contains("No relevant documents found");
    }
}
