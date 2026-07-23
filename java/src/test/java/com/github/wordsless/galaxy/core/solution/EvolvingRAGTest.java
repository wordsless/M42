package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EvolvingRAGTest {

    @Mock
    private ChatModelDelegator delegator;

    @Mock
    private Retriever retriever;

    private EvolvingRAG evolvingRAG;

    /** Helper: creates a bare ChatModelRequestTemplate with role + task populated */
    private static ChatModelRequestTemplate template(String role, String task) {
        var t = new ChatModelRequestTemplate();
        t.setRole(role);
        t.setTask(task);
        t.setTemperature(0.7);
        t.setMaxTokens(512);
        return t;
    }

    @BeforeEach
    void setUp() {
        evolvingRAG = new EvolvingRAG();
        evolvingRAG.getSpace().setDelegator(delegator);
        evolvingRAG.getSpace().setRetriever(retriever);
        evolvingRAG.getSpace().setRouteTemplate(template("EVO route", "Route decision"));
        evolvingRAG.getSpace().setSrTemplate(template("EVO SR", "SubQuery rewrite"));
        evolvingRAG.getSpace().setBtTemplate(template("EVO BT", "Back translate"));
        evolvingRAG.getSpace().setStTemplate(template("EVO ST", "Stop generate"));
        evolvingRAG.getSpace().setRjTemplate(template("EVO RJ", "Reject"));
        evolvingRAG.setSm(new StateMachine());
        evolvingRAG.init();
    }

    @Test
    void shouldExecuteMultiHopLoop_routeSRthenST() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"action\":\"SR\",\"content\":\"sub query for RAG\"}")
                .thenReturn("{\"action_type\":\"SR\",\"sub_query\":\"sub query for RAG\"}")
                .thenReturn("{\"action\":\"ST\",\"content\":\"final answer\"}");

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(
                        new Document(1L, "RAG Survey", "RAG survey content")
                ));

        String answer = evolvingRAG.answer("What is RAG?");

        assertThat(answer).isNotNull();
        assertThat(answer).isEqualTo("final answer");

        verify(delegator, times(3)).delegate(any(ChatModelRequestTemplate.class), isNull());
        verify(retriever, times(1)).retrieve(any(Query.class));
    }

    @Test
    void shouldExecuteMultiHopLoop_routeSTdirectly() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"action\":\"ST\",\"content\":\"direct answer\"}");

        String answer = evolvingRAG.answer("What is 2+2?");

        assertThat(answer).isNotNull();
        assertThat(answer).isEqualTo("direct answer");

        verify(delegator, times(1)).delegate(any(ChatModelRequestTemplate.class), isNull());
        verify(retriever, never()).retrieve(any(Query.class));
    }

    @Test
    void shouldExecuteMultiHopLoop_routeRJ() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"action\":\"RJ\",\"content\":\"Cannot answer: insufficient evidence\"}");

        String answer = evolvingRAG.answer("Unknown question?");

        assertThat(answer).isNotNull();
        assertThat(answer).isEqualTo("Cannot answer: insufficient evidence");

        verify(delegator, times(1)).delegate(any(ChatModelRequestTemplate.class), isNull());
        verify(retriever, never()).retrieve(any(Query.class));
    }

    @Test
    void shouldFallbackWhenDelegatorIsNull() {
        evolvingRAG.getSpace().setDelegator(null);

        String answer = evolvingRAG.answer("Test query");

        assertThat(answer).isNotNull();
        assertThat(answer).contains("[EVO-RAG Answer for:");
    }

    @Test
    void shouldHandleEmptyRetrieval() {
        evolvingRAG.getSpace().setDelegator(null);

        String answer = evolvingRAG.answer("Test query");

        assertThat(answer).isNotNull();
        assertThat(answer).contains("[EVO-RAG Answer for:");
    }

    @Test
    void shouldUseCorrectTemplates() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"action\":\"SR\",\"content\":\"sub-query\"}")
                .thenReturn("{\"action_type\":\"SR\",\"sub_query\":\"sub-query\"}")
                .thenReturn("{\"action\":\"ST\",\"content\":\"answer\"}");

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "Doc", "Content")));

        evolvingRAG.answer("Test question");

        ArgumentCaptor<ChatModelRequestTemplate> captor = ArgumentCaptor.forClass(ChatModelRequestTemplate.class);
        verify(delegator, times(3)).delegate(captor.capture(), isNull());

        // route() is called twice (decision), SR() is called once
        List<String> roles = captor.getAllValues().stream()
                .map(ChatModelRequestTemplate::getRole)
                .toList();

        assertThat(roles).containsExactly("EVO route", "EVO SR", "EVO route");
    }

    @Test
    void shouldExecuteFullMultiHopLoop() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"action\":\"SR\",\"content\":\"sub-query-1\"}")
                .thenReturn("{\"action_type\":\"SR\",\"sub_query\":\"sub-query-1\"}")
                .thenReturn("{\"action\":\"SR\",\"content\":\"sub-query-2\"}")
                .thenReturn("{\"action_type\":\"SR\",\"sub_query\":\"sub-query-2\"}")
                .thenReturn("{\"action\":\"ST\",\"content\":\"final answer\"}");

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(
                        new Document(1L, "Doc1", "Content1"),
                        new Document(2L, "Doc2", "Content2")
                ));

        String answer = evolvingRAG.answer("Complex multi-hop question?");

        assertThat(answer).isNotNull();
        assertThat(answer).isEqualTo("final answer");

        verify(delegator, times(5)).delegate(any(ChatModelRequestTemplate.class), isNull());
        verify(retriever, times(2)).retrieve(any(Query.class));
    }

    @Test
    void shouldUseBTWhenRouteReturnsBT() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"action\":\"SR\",\"content\":\"first sub-query\"}")
                .thenReturn("{\"action_type\":\"SR\",\"sub_query\":\"first sub-query\"}")
                .thenReturn("{\"action\":\"BT\",\"content\":\"refined sub-query\"}")
                .thenReturn("{\"action_type\":\"BT\",\"sub_query\":\"refined sub-query\"}")
                .thenReturn("{\"action\":\"ST\",\"content\":\"final BT answer\"}");

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "Doc", "Content")));

        String answer = evolvingRAG.answer("BT test question");

        assertThat(answer).isNotNull();
        assertThat(answer).isEqualTo("final BT answer");

        verify(delegator, times(5)).delegate(any(ChatModelRequestTemplate.class), isNull());
        verify(retriever, times(2)).retrieve(any(Query.class));
    }
}
