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
class QOQARewriterTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate rewriteTemplate;
    private QOQARewriter rewriter;

    @BeforeEach
    void setUp() {
        rewriteTemplate = new ChatModelRequestTemplate();
        rewriteTemplate.setRole("QOQA");
        rewriteTemplate.setTask("Generate sub-queries");
        rewriter = new QOQARewriter(delegator, rewriteTemplate, 4);
    }

    @Test
    @DisplayName("rewrite should return original plus sub-queries from JSON array")
    void rewriteBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[{\"sub_query\": \"sub query 1\"}, {\"sub_query\": \"sub query 2\"}, {\"sub_query\": \"sub query 3\"}]");

        List<String> result = rewriter.rewrite("What is machine learning?");

        assertThat(result).isNotEmpty();
        assertThat(result.get(0)).isEqualTo("What is machine learning?");
        assertThat(result).contains("sub query 1", "sub query 2", "sub query 3");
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
    @DisplayName("rewrite should return original when delegator is null")
    void rewriteNullDelegator() {
        QOQARewriter nullRewriter = new QOQARewriter(null, rewriteTemplate, 4);
        List<String> result = nullRewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
    }

    @Test
    @DisplayName("rewrite should return original when template is null")
    void rewriteNullTemplate() {
        QOQARewriter nullRewriter = new QOQARewriter(delegator, null, 4);
        List<String> result = nullRewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rewrite should return original when LLM returns null")
    void rewriteNullLmResult() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull())).thenReturn(null);

        List<String> result = rewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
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
    @DisplayName("rewrite should parse sub_queries wrapper format")
    void rewriteSubQueriesWrapper() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"sub_queries\": [{\"sub_query\": \"sq1\"}, {\"sub_query\": \"sq2\"}]}");

        List<String> result = rewriter.rewrite("original");
        assertThat(result).contains("original", "sq1", "sq2");
    }

    @Test
    @DisplayName("rewrite should parse queries array format")
    void rewriteQueriesArray() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"queries\": [\"q1\", \"q2\", \"q3\"]}");

        List<String> result = rewriter.rewrite("original");
        assertThat(result).contains("original", "q1", "q2");
    }

    @Test
    @DisplayName("rewrite should respect maxSubQueries limit")
    void rewriteMaxSubQueries() {
        QOQARewriter limited = new QOQARewriter(delegator, rewriteTemplate, 2);
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[{\"sub_query\": \"sq1\"}, {\"sub_query\": \"sq2\"}, {\"sub_query\": \"sq3\"}]");

        List<String> result = limited.rewrite("original");
        assertThat(result).hasSize(2); // original + 1 sub-query (max 2 total)
    }

    @Test
    @DisplayName("rewrite should handle plain JSON array of strings")
    void rewritePlainArray() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"sq1\", \"sq2\", \"sq3\"]");

        List<String> result = rewriter.rewrite("original");
        assertThat(result).contains("original", "sq1", "sq2", "sq3");
    }
}
