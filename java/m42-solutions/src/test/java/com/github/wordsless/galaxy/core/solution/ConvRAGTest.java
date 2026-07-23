package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Context.Conversation;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.solution.ConvRAG.ConvRagActivitySpace;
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
class ConvRAGTest {

    @Mock
    private Retriever retriever;

    @Mock
    private ChatModelDelegator delegator;

    private ConvRagActivitySpace space;
    private ConvRAG solution;

    @BeforeEach
    void setUp() {
        space = new ConvRagActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setContextualizeTemplate(new ChatModelRequestTemplate());
        space.setGenerateTemplate(new ChatModelRequestTemplate());
        solution = new ConvRAG(space, 5);
        StateMachine sm = new StateMachine();
        solution.setSm(sm);
        solution.init();
    }

    @Test
    @DisplayName("answer with LLM generation returns delegator result")
    void executeWithLlmGen() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("LLM generated ConvRAG answer");
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "d", "c")));

        String result = solution.answer("test");
        assertThat(result).isEqualTo("LLM generated ConvRAG answer");
    }

    @Test
    @DisplayName("answer returns fallback answer format")
    void executeBasic() {
        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "content")));

        String result = solution.answer("test query");

        assertThat(result).contains("ConvRAG Answer");
    }

    @Test
    @DisplayName("contextualize query returns original when no history")
    void contextualizeNoHistory() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        String result = space.getContextualizeQuery().apply(args);
        assertThat(result).isEqualTo("test");
    }

    @Test
    @DisplayName("contextualize query returns original when delegator is null")
    void contextualizeNoDelegator() {
        ConvRagActivitySpace noDelSpace = new ConvRagActivitySpace();

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("test"));
        args.put("context", ctx);

        String result = noDelSpace.getContextualizeQuery().apply(args);
        assertThat(result).isEqualTo("test");
    }

    @Test
    @DisplayName("contextualize query with history uses LLM")
    void contextualizeWithHistory() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"contextualized_query\": \"contextualized question\"}");

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("what about it?"));
        Conversation conv1 = new Conversation();
        conv1.setRole("user");
        conv1.setContent("tell me about AI");
        conv1.setTimestamp(1L);
        ctx.getConversations().add(conv1);
        Conversation conv2 = new Conversation();
        conv2.setRole("assistant");
        conv2.setContent("AI is artificial intelligence");
        conv2.setTimestamp(2L);
        ctx.getConversations().add(conv2);
        args.put("context", ctx);
        args.put("convHistory", ctx.getConversations());

        String result = space.getContextualizeQuery().apply(args);
        assertThat(result).isEqualTo("contextualized question");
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
    @DisplayName("retrieve returns empty for null context")
    void retrieveNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        List<Document> result = space.getRetrieveFunc().apply(args);
        assertThat(result).isEmpty();
    }
}
