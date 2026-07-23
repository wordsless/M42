package com.github.wordsless.galaxy.core.rewriter;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.rewriter.RQRewriter.Strategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RQRewriterTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate simpleTemplate;
    private ChatModelRequestTemplate parallelTemplate;
    private ChatModelRequestTemplate verticalTemplate;
    private ChatModelRequestTemplate actionSelectTemplate;
    private RQRewriter rewriter;

    @BeforeEach
    void setUp() {
        simpleTemplate = new ChatModelRequestTemplate();
        simpleTemplate.setRole("Rewriter");
        simpleTemplate.setTask("Simple rewrite");
        parallelTemplate = new ChatModelRequestTemplate();
        parallelTemplate.setRole("Rewriter");
        parallelTemplate.setTask("Parallel rewrite");
        verticalTemplate = new ChatModelRequestTemplate();
        verticalTemplate.setRole("Rewriter");
        verticalTemplate.setTask("Vertical rewrite");
        actionSelectTemplate = new ChatModelRequestTemplate();
        actionSelectTemplate.setRole("Selector");
        actionSelectTemplate.setTask("Select strategy");
        rewriter = new RQRewriter(delegator, simpleTemplate, parallelTemplate,
                verticalTemplate, actionSelectTemplate, Strategy.SIMPLE);
    }

    @Test
    @DisplayName("SIMPLE strategy should return original plus one variant")
    void simpleStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"reformulated query\"]");

        List<String> result = rewriter.rewrite("test query", Strategy.SIMPLE);

        assertThat(result).contains("test query", "reformulated query");
        verify(delegator, times(1)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("PARALLEL strategy should return original plus multiple variants")
    void parallelStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"v1\", \"v2\", \"v3\"]");

        List<String> result = rewriter.rewrite("test", Strategy.PARALLEL);

        assertThat(result).contains("test", "v1", "v2", "v3");
    }

    @Test
    @DisplayName("VERTICAL strategy should return original plus depth variants")
    void verticalStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"deeper query\", \"broader query\"]");

        List<String> result = rewriter.rewrite("test", Strategy.VERTICAL);

        assertThat(result).contains("test", "deeper query", "broader query");
    }

    @Test
    @DisplayName("rewrite should return empty list for null input")
    void rewriteNullInput() {
        List<String> result = rewriter.rewrite(null);
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rewrite should return empty for blank input")
    void rewriteBlankInput() {
        List<String> result = rewriter.rewrite("   ");
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rewrite should fall back to SIMPLE when delegator is null")
    void rewriteNullDelegator() {
        RQRewriter nullRewriter = new RQRewriter(null, simpleTemplate, parallelTemplate,
                verticalTemplate, actionSelectTemplate, Strategy.SIMPLE);
        List<String> result = nullRewriter.rewrite("test", Strategy.PARALLEL);
        assertThat(result).containsExactly("test");
    }

    @Test
    @DisplayName("rewrite with null strategy uses default (SIMPLE) via selectStrategy calling LLM")
    void rewriteNullStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"default simple result\"]");

        List<String> result = rewriter.rewrite("test", null);

        assertThat(result).contains("test");
        verify(delegator, times(2)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("rewrite should select strategy from LLM when no explicit strategy given")
    void rewriteSelectStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("PARALLEL")
                .thenReturn("[\"p1\", \"p2\", \"p3\"]");

        List<String> result = rewriter.rewrite("test");

        assertThat(result).contains("test", "p1", "p2", "p3");
        verify(delegator, times(2)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("rewrite should fall back to simple variant parsing when template is null")
    void rewriteFallbackTemplate() {
        RQRewriter partial = new RQRewriter(delegator, null, parallelTemplate,
                verticalTemplate, actionSelectTemplate, Strategy.SIMPLE);
        List<String> result = partial.rewrite("test", Strategy.SIMPLE);
        assertThat(result).containsExactly("test");
    }

    @Test
    @DisplayName("rewrite should handle rewritten_query field in JSON objects")
    void rewriteWithRewrittenQueryField() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[{\"rewritten_query\": \"improved query\"}]");

        List<String> result = rewriter.rewrite("test", Strategy.SIMPLE);
        assertThat(result).contains("improved query");
    }

    @Test
    @DisplayName("rewrite should handle queries array format")
    void rewriteWithQueriesArray() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"queries\": [\"q1\", \"q2\"]}");

        List<String> result = rewriter.rewrite("test", Strategy.SIMPLE);
        assertThat(result).contains("test", "q1");
    }
}
