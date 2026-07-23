package com.github.wordsless.galaxy.core.compressor;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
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
class LLMCompressorTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate template;
    private LLMCompressor compressor;

    @BeforeEach
    void setUp() {
        template = new ChatModelRequestTemplate();
        template.setRole("Compressor");
        template.setTask("Compress context");
        compressor = new LLMCompressor(delegator, template, 2000);
    }

    @Test
    @DisplayName("compress should return LLM-compressed text")
    void compressBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("Compressed: key fact 1, key fact 2.");

        List<Document> docs = List.of(
                new Document(1L, "Doc1", "Long content about fact 1 that is very detailed and verbose."),
                new Document(2L, "Doc2", "Long content about fact 2 with lots of extra words.")
        );

        String result = compressor.compress(new Query("test query"), docs);

        assertThat(result).isEqualTo("Compressed: key fact 1, key fact 2.");
        verify(delegator).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("compress should return empty string for null/empty docs")
    void compressEmptyDocs() {
        assertThat(compressor.compress(new Query("test"), null)).isEmpty();
        assertThat(compressor.compress(new Query("test"), List.of())).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("compress should truncate when delegator is null")
    void compressNoDelegator() {
        LLMCompressor fallback = new LLMCompressor(null, template, 30);
        List<Document> docs = List.of(
                new Document(1L, "T", "This is a very long document content that should be truncated.")
        );
        String result = fallback.compress(new Query("q"), docs);
        assertThat(result).contains("[truncated]");
    }

    @Test
    @DisplayName("compress should truncate when template is null")
    void compressNoTemplate() {
        LLMCompressor fallback = new LLMCompressor(delegator, null, 30);
        List<Document> docs = List.of(
                new Document(1L, "T", "X".repeat(200))
        );
        String result = fallback.compress(new Query("q"), docs);
        assertThat(result).contains("[truncated]");
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("compress should handle LLM failure with truncation fallback")
    void compressFailure() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenThrow(new RuntimeException("LLM error"));

        List<Document> docs = List.of(
                new Document(1L, "Doc", "Some content here")
        );
        String result = compressor.compress(new Query("test"), docs);
        assertThat(result).contains("Some content here");
    }

    @Test
    @DisplayName("compress should truncate LLM result when too long")
    void compressTruncateLongResult() {
        LLMCompressor shortCompressor = new LLMCompressor(delegator, template, 10);

        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("This is a very long compressed result that exceeds the max length.");

        List<Document> docs = List.of(
                new Document(1L, "D", "content")
        );
        String result = shortCompressor.compress(new Query("q"), docs);
        assertThat(result).contains("[truncated]");
    }

    // ==================== truncate tests ====================

    @Test
    @DisplayName("truncate should keep short text as-is")
    void truncateShort() {
        assertThat(LLMCompressor.truncate("hello", 100)).isEqualTo("hello");
    }

    @Test
    @DisplayName("truncate should trim long text")
    void truncateLong() {
        String result = LLMCompressor.truncate("hello world this is long", 10);
        assertThat(result).startsWith("hello worl");
        assertThat(result).contains("[truncated]");
    }

    @Test
    @DisplayName("truncate should return empty for null")
    void truncateNull() {
        assertThat(LLMCompressor.truncate(null, 100)).isEmpty();
    }

    @Test
    @DisplayName("compress should handle single document")
    void compressSingleDoc() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("Single compressed doc.");

        List<Document> docs = List.of(
                new Document(1L, "Only", "Single document content")
        );
        String result = compressor.compress(new Query("q"), docs);
        assertThat(result).isEqualTo("Single compressed doc.");
    }
}
