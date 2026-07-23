package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.space.AdaptiveTopicRagActivitySpace;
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
class AdaptiveTopicRAGTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private AdaptiveTopicRagActivitySpace space;
    private AdaptiveTopicRAG solution;

    @BeforeEach
    void setUp() {
        space = new AdaptiveTopicRagActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setTopicDecomposeTemplate(new ChatModelRequestTemplate());
        space.setFilterTemplate(new ChatModelRequestTemplate());
        space.setGenerateTemplate(new ChatModelRequestTemplate());
        solution = new AdaptiveTopicRAG(space, 3);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer performs topic decomposition and iterative retrieval")
    void executeBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"topics\": [\"topic1\", \"topic2\"]}", "relevant", "");

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "topic1", "content about topic 1")));

        String result = solution.answer("multi-topic query");

        assertThat(result).contains("AdaptiveTopicRAG Answer");
        verify(retriever, atLeastOnce()).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer accumulates evidence in pool across topics")
    void executeEvidencePool() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"topics\": [\"t1\", \"t2\"]}", "relevant", "relevant", "");

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "t1", "c1")))
                .thenReturn(List.of(new Document(2L, "t2", "c2")));

        String result = solution.answer("test");

        assertThat(result).contains("AdaptiveTopicRAG Answer");
    }

    @Test
    @DisplayName("answer stops when no documents retrieved")
    void executeEmptyRetrieval() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"topics\": [\"topic1\"]}", "");

        when(retriever.retrieve(any(Query.class))).thenReturn(List.of());

        String result = solution.answer("test");
        assertThat(result).contains("AdaptiveTopicRAG Answer");
        verify(retriever, times(1)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("topic retrieve returns docs when delegator is null (fallback path)")
    void topicRetrieveNoDelegator() {
        AdaptiveTopicRagActivitySpace noDelSpace = new AdaptiveTopicRagActivitySpace();
        noDelSpace.setRetriever(retriever);

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "d", "c")));

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        ctx.setRewrittenQuery(new Query("test"));
        args.put("context", ctx);

        List<Document> result = noDelSpace.getTopicRetrieve().apply(args);
        assertThat(result).isNotEmpty();
    }

    @Test
    @DisplayName("topic filter returns all docs when delegator is null")
    void topicFilterNoDelegator() {
        AdaptiveTopicRagActivitySpace noDelSpace = new AdaptiveTopicRagActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        ctx.setRewrittenQuery(new Query("test"));
        ctx.getReferences().put(new Query("test"), List.of(
                new Document(1L, "d", "c")
        ));
        args.put("context", ctx);

        List<Document> result = noDelSpace.getTopicFilter().apply(args);
        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("answer generator returns fallback with evidence pool")
    void answerGeneratorFallback() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);
        args.put("adaptiveTopicEvidencePool", List.of(
                new Document(1L, "doc", "evidence content")
        ));

        String result = space.getAnswerGenerator().apply(args);

        assertThat(result).contains("Evidence Pool");
        assertThat(result).contains("doc");
    }

    @Test
    @DisplayName("topic decompose returns entire query as single topic when delegator is null")
    void topicDecomposeNoDelegator() {
        AdaptiveTopicRagActivitySpace noDelSpace = new AdaptiveTopicRagActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test query"));
        ctx.setRewrittenQuery(new Query("test query"));
        args.put("context", ctx);

        List<String> result = noDelSpace.getTopicDecompose().apply(args);
        assertThat(result).containsExactly("test query");
    }
}
