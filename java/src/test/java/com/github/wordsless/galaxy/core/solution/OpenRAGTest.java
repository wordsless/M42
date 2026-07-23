package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.OpenRAG.OpenRagActivitySpace;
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
class OpenRAGTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private OpenRagActivitySpace space;
    private OpenRAG solution;

    @BeforeEach
    void setUp() {
        space = new OpenRagActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setReflectTemplate(new ChatModelRequestTemplate());
        space.setGenerateTemplate(new ChatModelRequestTemplate());
        solution = new OpenRAG(space, 3);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer retrieves, reflects and generates")
    void executeBasic() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "relevant content")));
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("yes", "");

        String result = solution.answer("test query");

        assertThat(result).contains("OpenRAG Answer");
        verify(retriever).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer re-retrieves when reflection returns null")
    void executeReRetrieve() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));
        // xyz for initial reflect => no relevant docs => re-retrieve
        // yes for 2nd reflect 1st doc => relevant
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("xyz", "yes", "");

        String result = solution.answer("test");

        assertThat(result).contains("OpenRAG Answer");
        verify(retriever, times(2)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer stops re-retrieval after max retries")
    void executeMaxRetries() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));
        // All reflect calls return "xyz" => no relevant => re-retrieves each time
        // After maxRetries (3) retries, it stops. Total: 1 initial + 3 retries = 4 retrieves
        // But the reflect loop: null check in doAnswer triggers re-retrieve+reflect,
        // and filtered is returned so we exit the while
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("xyz", "xyz", "xyz", "xyz", "xyz", "xyz",
                        "xyz", "xyz", "xyz", "xyz", "xyz", "xyz",
                        "xyz", "xyz", "xyz", "xyz", "xyz", "xyz",
                        "xyz", "");

        String result = solution.answer("test");

        assertThat(result).isNotNull();
        // Initial retrieve + up to maxRetries re-retrieves = 1 + 3 = 4
        verify(retriever, times(4)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("answer with LLM generation returns delegator result")
    void executeWithLlmGen() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("yes", "LLM generated OpenRAG answer");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));

        String result = solution.answer("test");
        assertThat(result).isEqualTo("LLM generated OpenRAG answer");
    }

    @Test
    @DisplayName("reflect returns all docs when delegator is null")
    void reflectNoDelegator() {
        OpenRagActivitySpace noDelSpace = new OpenRagActivitySpace();
        noDelSpace.setRetriever(retriever);

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        ctx.setRewrittenQuery(new Query("test"));
        ctx.getReferences().put(new Query("test"), List.of(
                new Document(1L, "d", "c")
        ));
        args.put("context", ctx);

        List<Document> result = noDelSpace.getReflectFunc().apply(args);
        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("retrieve returns empty for null context")
    void retrieveNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        List<Document> result = space.getRetrieveFunc().apply(args);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("retrieve returns empty for null retriever")
    void retrieveNullRetriever() {
        OpenRagActivitySpace noRetSpace = new OpenRagActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        List<Document> result = noRetSpace.getRetrieveFunc().apply(args);
        assertThat(result).isEmpty();
    }
}
