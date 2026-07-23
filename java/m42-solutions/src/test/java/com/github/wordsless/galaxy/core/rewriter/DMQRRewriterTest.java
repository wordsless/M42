package com.github.wordsless.galaxy.core.rewriter;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.rewriter.DMQRRewriter.Strategy;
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
class DMQRRewriterTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate cceTemplate;
    private ChatModelRequestTemplate gqrTemplate;
    private ChatModelRequestTemplate kwrTemplate;
    private ChatModelRequestTemplate parTemplate;
    private ChatModelRequestTemplate adaptiveTemplate;
    private DMQRRewriter rewriter;

    @BeforeEach
    void setUp() {
        cceTemplate = new ChatModelRequestTemplate();
        cceTemplate.setRole("CCE");
        gqrTemplate = new ChatModelRequestTemplate();
        gqrTemplate.setRole("GQR");
        kwrTemplate = new ChatModelRequestTemplate();
        kwrTemplate.setRole("KWR");
        parTemplate = new ChatModelRequestTemplate();
        parTemplate.setRole("PAR");
        adaptiveTemplate = new ChatModelRequestTemplate();
        adaptiveTemplate.setRole("Adaptive");
        rewriter = new DMQRRewriter(delegator, cceTemplate, gqrTemplate,
                kwrTemplate, parTemplate, adaptiveTemplate, Strategy.ADAPTIVE);
    }

    @Test
    @DisplayName("CCE strategy should return original plus CCE variants")
    void cceStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"clarified query\"]");

        List<String> result = rewriter.rewrite("test query", Strategy.CCE);

        assertThat(result).contains("test query", "clarified query");
        verify(delegator).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("GQR strategy should return original plus GQR variants")
    void gqrStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"reformulated\"]");

        List<String> result = rewriter.rewrite("test", Strategy.GQR);

        assertThat(result).contains("test", "reformulated");
    }

    @Test
    @DisplayName("KWR strategy should return original plus keyword variants")
    void kwrStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"keyword variant\"]");

        List<String> result = rewriter.rewrite("test", Strategy.KWR);

        assertThat(result).contains("test", "keyword variant");
    }

    @Test
    @DisplayName("PAR strategy should return original plus paraphrase variants")
    void parStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"paraphrased variant\"]");

        List<String> result = rewriter.rewrite("test", Strategy.PAR);

        assertThat(result).contains("test", "paraphrased variant");
    }

    @Test
    @DisplayName("ADAPTIVE strategy directly uses adaptiveTemplate")
    void adaptiveStrategy() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"adapted query\"]");

        List<String> result = rewriter.rewrite("test", Strategy.ADAPTIVE);

        assertThat(result).contains("test", "adapted query");
        verify(delegator, times(1)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("adaptive selection from default selects strategy via LLM")
    void adaptiveSelection() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("CCE")
                .thenReturn("[\"adapted query\"]");

        List<String> result = rewriter.rewrite("test");

        assertThat(result).contains("test", "adapted query");
        verify(delegator, times(2)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("rewrite should return empty list for null input")
    void rewriteNullInput() {
        List<String> result = rewriter.rewrite(null);
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rewrite should handle null delegator gracefully")
    void rewriteNullDelegator() {
        DMQRRewriter nullRewriter = new DMQRRewriter(null, cceTemplate, gqrTemplate,
                kwrTemplate, parTemplate, adaptiveTemplate, Strategy.GQR);
        List<String> result = nullRewriter.rewrite("test", Strategy.CCE);
        assertThat(result).containsExactly("test");
    }

    @Test
    @DisplayName("rewrite should fall back to GQR when adaptive template is null")
    void rewriteAdaptiveNoTemplate() {
        DMQRRewriter noAdaptive = new DMQRRewriter(delegator, cceTemplate, gqrTemplate,
                kwrTemplate, parTemplate, null, Strategy.ADAPTIVE);
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"gqr fallback\"]");

        List<String> result = noAdaptive.rewrite("test");
        assertThat(result).contains("gqr fallback");
    }

    @Test
    @DisplayName("rewrite should parse rewritten_query field")
    void rewriteWithRewrittenQuery() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[{\"rewritten_query\": \"improved\"}]");

        List<String> result = rewriter.rewrite("test", Strategy.CCE);
        assertThat(result).contains("improved");
    }
}
