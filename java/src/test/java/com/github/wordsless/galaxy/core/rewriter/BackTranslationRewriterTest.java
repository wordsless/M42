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
class BackTranslationRewriterTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate backTranslateTemplate;
    private BackTranslationRewriter rewriter;

    @BeforeEach
    void setUp() {
        backTranslateTemplate = new ChatModelRequestTemplate();
        backTranslateTemplate.setRole("Translator");
        backTranslateTemplate.setTask("Back translate");
        rewriter = new BackTranslationRewriter(delegator, backTranslateTemplate);
    }

    @Test
    @DisplayName("rewrite should return original plus back-translated query")
    void rewriteBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"back_translated_query\": \"What is artificial intelligence?\"}");

        List<String> result = rewriter.rewrite("What is AI?");

        assertThat(result).hasSize(2);
        assertThat(result.get(0)).isEqualTo("What is AI?");
        assertThat(result.get(1)).isEqualTo("What is artificial intelligence?");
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
        BackTranslationRewriter nullRewriter = new BackTranslationRewriter(null, backTranslateTemplate);
        List<String> result = nullRewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
    }

    @Test
    @DisplayName("rewrite should return original when template is null")
    void rewriteNullTemplate() {
        BackTranslationRewriter nullRewriter = new BackTranslationRewriter(delegator, null);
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
    @DisplayName("rewrite should parse rewritten_query field as fallback")
    void rewriteWithRewrittenQueryField() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"rewritten_query\": \"alternative phrasing\"}");

        List<String> result = rewriter.rewrite("original");
        assertThat(result).contains("original", "alternative phrasing");
    }

    @Test
    @DisplayName("rewrite should parse translated_query field as fallback")
    void rewriteWithTranslatedQueryField() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"translated_query\": \"translated version\"}");

        List<String> result = rewriter.rewrite("original");
        assertThat(result).contains("original", "translated version");
    }

    @Test
    @DisplayName("rewrite should skip identical back-translated query")
    void rewriteSkipIdentical() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"back_translated_query\": \"test query\"}");

        List<String> result = rewriter.rewrite("test query");
        assertThat(result).containsExactly("test query");
    }
}
