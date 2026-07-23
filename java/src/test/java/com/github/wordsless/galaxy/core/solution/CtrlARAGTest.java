package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.CtrlARAG.CtrlAActivitySpace;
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
class CtrlARAGTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private CtrlAActivitySpace space;
    private CtrlARAG solution;

    @BeforeEach
    void setUp() {
        space = new CtrlAActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setConfidenceTemplate(new ChatModelRequestTemplate());
        space.setGenerateTemplate(new ChatModelRequestTemplate());
        solution = new CtrlARAG(space, 3, 0.7);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer retrieves and generates when confidence is high")
    void executeHighConfidence() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(
                        new Document(1L, "doc1", "content1"),
                        new Document(2L, "doc2", "content2"),
                        new Document(3L, "doc3", "content3"),
                        new Document(4L, "doc4", "content4")
                ));
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"confidence\": 0.85}");

        String result = solution.answer("test query");

        assertThat(result).contains("CtrlA confidence");
        verify(retriever, times(1)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer re-retrieves when confidence is below threshold")
    void executeLowConfidence() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "d", "c")));
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"confidence\": 0.3}")
                .thenReturn("{\"confidence\": 0.9}");

        String result = solution.answer("test");

        assertThat(result).contains("CtrlA");
        verify(retriever, times(2)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer handles max retrieval attempts exhausted")
    void executeMaxAttempts() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "d", "c")));
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"confidence\": 0.0}");

        String result = solution.answer("test");

        assertThat(result).contains("CtrlA");
        verify(retriever, times(3)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("confidence check returns heuristic score when delegator is null")
    void confidenceNoDelegator() {
        CtrlAActivitySpace noDelSpace = new CtrlAActivitySpace();
        noDelSpace.setRetriever(retriever);

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        ctx.setRewrittenQuery(new Query("test"));
        ctx.getReferences().put(new Query("test"), List.of(
                new Document(1L, "d", "c")
        ));
        args.put("context", ctx);

        Double result = noDelSpace.getConfidenceCheck().apply(args);
        assertThat(result).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("confidence returns 0 for empty docs")
    void confidenceEmptyDocs() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        ctx.setRewrittenQuery(new Query("test"));
        args.put("context", ctx);

        Double result = space.getConfidenceCheck().apply(args);
        assertThat(result).isEqualTo(0.0);
    }

    @Test
    @DisplayName("answer with LLM generation returns formatted answer")
    void executeWithLlmGen() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(
                        new Document(1L, "d1", "c1"),
                        new Document(2L, "d2", "c2"),
                        new Document(3L, "d3", "c3"),
                        new Document(4L, "d4", "c4")
                ));
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"confidence\": 0.85}")
                .thenReturn("LLM generated answer");

        String result = solution.answer("test");
        assertThat(result).contains("LLM generated answer");
    }

    @Test
    @DisplayName("retrieve returns empty for null context")
    void retrieveNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        List<Document> result = space.getRetrieveFunc().apply(args);
        assertThat(result).isEmpty();
    }
}
