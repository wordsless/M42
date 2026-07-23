package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.AutoRAG.AutoRagActivitySpace;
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
class AutoRAGTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private AutoRagActivitySpace space;
    private AutoRAG solution;

    @BeforeEach
    void setUp() {
        space = new AutoRagActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setDecisionTemplate(new ChatModelRequestTemplate());
        space.setGenerateTemplate(new ChatModelRequestTemplate());
        solution = new AutoRAG(space, 3);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("GENERATE path returns answer without retrieval")
    void generatePath() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("GENERATE", "[AutoRAG] Direct answer");

        String result = solution.answer("simple question");

        assertThat(result).contains("Direct answer");
        verify(retriever, never()).retrieve(any());
    }

    @Test
    @DisplayName("RETRIEVE_ONCE path retrieves then generates")
    void retrieveOncePath() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("RETRIEVE_ONCE", "");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));

        String result = solution.answer("test query");

        assertThat(result).contains("AutoRAG Answer");
        assertThat(result).contains("doc");
        verify(retriever).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("RETRIEVE_MULTI path retrieves iteratively")
    void retrieveMultiPath() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("RETRIEVE_MULTI", "GENERATE", "");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));

        String result = solution.answer("complex query");

        assertThat(result).contains("AutoRAG Answer");
        verify(retriever, times(1)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("decideAction falls back to RETRIEVE_ONCE when delegator is null")
    void decideActionNoDelegator() {
        AutoRagActivitySpace noDelegatorSpace = new AutoRagActivitySpace();
        noDelegatorSpace.setRetriever(retriever);
        AutoRAG noDelegatorSolution = new AutoRAG(noDelegatorSpace, 3);
        StateMachine sm = new StateMachine();
        noDelegatorSolution.setSm(sm);
        noDelegatorSolution.init();

        String result = noDelegatorSolution.answer("test");

        assertThat(result).contains("AutoRAG Answer");
    }

    @Test
    @DisplayName("answer returns result via default RETRIEVE_ONCE when LLM unavailable")
    void executeDefaultDecision() {
        String result = solution.answer("test");
        assertThat(result).contains("AutoRAG Answer");
    }

    @Test
    @DisplayName("RETRIEVE_ONCE with null retriever falls back gracefully")
    void retrieveOnceNoRetriever() {
        AutoRagActivitySpace noRetSpace = new AutoRagActivitySpace();
        noRetSpace.setDelegator(delegator);
        ChatModelRequestTemplate dt = new ChatModelRequestTemplate();
        dt.setRole("Test");
        dt.setTask("Test");
        noRetSpace.setDecisionTemplate(dt);
        AutoRAG noRetSolution = new AutoRAG(noRetSpace, 3);
        StateMachine sm = new StateMachine();
        noRetSolution.setSm(sm);
        noRetSolution.init();

        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("RETRIEVE_ONCE", "");

        String result = noRetSolution.answer("test");
        assertThat(result).contains("AutoRAG Answer");
    }

    @Test
    @DisplayName("decideAction returns RETRIEVE_ONCE for null context")
    void decideActionNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        AutoRAG.Decision decision = space.getDecideAction().apply(args);
        assertThat(decision).isEqualTo(AutoRAG.Decision.RETRIEVE_ONCE);
    }
}
