package com.github.wordsless.galaxy.core.rewriter;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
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
class RaFeRewriterTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate rewriteTemplate;
    private RaFeRewriter rewriter;

    @BeforeEach
    void setUp() {
        rewriteTemplate = new ChatModelRequestTemplate();
        rewriteTemplate.setRole("Rewriter");
        rewriteTemplate.setTask("Rewrite query");
        rewriter = new RaFeRewriter(delegator, rewriteTemplate, 3);
    }

    @Test
    @DisplayName("rewrite should return original plus JSON array variants")
    void rewriteBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"What is AI?\", \"Explain artificial intelligence\", \"AI basics\"]");

        List<String> result = rewriter.rewrite("What is AI?");

        assertThat(result).isNotEmpty();
        assertThat(result.get(0)).isEqualTo("What is AI?");
        assertThat(result).contains("What is AI?", "What is AI?", "Explain artificial intelligence", "AI basics");
        verify(delegator).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("rewrite should return empty list for null input")
    void rewriteNullInput() {
        List<String> result = rewriter.rewrite(null);
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rewrite should return empty list for blank input")
    void rewriteBlankInput() {
        List<String> result = rewriter.rewrite("   ");
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rewrite should return original query when LLM returns null")
    void rewriteNullLmResult() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull())).thenReturn(null);

        List<String> result = rewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
    }

    @Test
    @DisplayName("rewrite should return original query when LLM returns blank")
    void rewriteBlankLmResult() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull())).thenReturn("");

        List<String> result = rewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
    }

    @Test
    @DisplayName("rewrite should return original when delegator is null")
    void rewriteNullDelegator() {
        RaFeRewriter nullRewriter = new RaFeRewriter(null, rewriteTemplate, 3);
        List<String> result = nullRewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
    }

    @Test
    @DisplayName("rewrite should return original when template is null")
    void rewriteNullTemplate() {
        RaFeRewriter nullRewriter = new RaFeRewriter(delegator, null, 3);
        List<String> result = nullRewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rewrite should handle LLM failure gracefully")
    void rewriteLmFailure() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenThrow(new RuntimeException("LLM error"));

        List<String> result = rewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
    }

    @Test
    @DisplayName("rewrite should parse rewritten_queries wrapper format")
    void rewriteQueriesWrapper() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"rewritten_queries\": [{\"query\": \"variant1\"}, {\"query\": \"variant2\"}]}");

        List<String> result = rewriter.rewrite("original");
        assertThat(result).contains("original", "variant1", "variant2");
    }

    @Test
    @DisplayName("rewrite should respect maxVariants limit")
    void rewriteMaxVariants() {
        RaFeRewriter limited = new RaFeRewriter(delegator, rewriteTemplate, 1);
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"v1\", \"v2\", \"v3\"]");

        List<String> result = limited.rewrite("original");
        assertThat(result).hasSize(2); // original + maxVariants
        assertThat(result.get(0)).isEqualTo("original");
    }
}
