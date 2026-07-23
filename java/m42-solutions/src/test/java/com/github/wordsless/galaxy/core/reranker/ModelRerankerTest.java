package com.github.wordsless.galaxy.core.reranker;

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
class ModelRerankerTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate template;
    private ModelReranker reranker;

    @BeforeEach
    void setUp() {
        template = new ChatModelRequestTemplate();
        template.setRole("Reranker");
        template.setTask("Score relevance");
        reranker = new ModelReranker(delegator, template);
    }

    @Test
    @DisplayName("rerank should reorder documents by LLM score descending")
    void rerankBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("8")    // doc1
                .thenReturn("3")    // doc2
                .thenReturn("10");  // doc3

        List<Document> docs = List.of(
                new Document(1L, "A", "content A"),
                new Document(2L, "B", "content B"),
                new Document(3L, "C", "content C")
        );

        List<Document> result = reranker.rerank(new Query("test"), docs);

        assertThat(result).hasSize(3);
        assertThat(result.get(0).getId()).isEqualTo(3L); // score 10
        assertThat(result.get(1).getId()).isEqualTo(1L); // score 8
        assertThat(result.get(2).getId()).isEqualTo(2L); // score 3
        verify(delegator, times(3)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("rerank should return empty list for null input")
    void rerankNullInput() {
        List<Document> result = reranker.rerank(new Query("test"), null);
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rerank should return original list for empty list")
    void rerankEmptyList() {
        List<Document> result = reranker.rerank(new Query("test"), List.of());
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rerank should keep original order when delegator is null")
    void rerankNoDelegator() {
        ModelReranker noDelegate = new ModelReranker(null, template);
        List<Document> docs = List.of(
                new Document(1L, "A", "a"),
                new Document(2L, "B", "b")
        );
        List<Document> result = noDelegate.rerank(new Query("test"), docs);
        assertThat(result).hasSize(2);
        assertThat(result.get(0).getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("rerank should keep original order when template is null")
    void rerankNoTemplate() {
        ModelReranker noTemplate = new ModelReranker(delegator, null);
        List<Document> docs = List.of(
                new Document(1L, "A", "a")
        );
        List<Document> result = noTemplate.rerank(new Query("test"), docs);
        assertThat(result).hasSize(1);
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("rerank should handle LLM returning JSON score")
    void rerankJsonScore() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"score\": 9.5}")
                .thenReturn("{\"score\": 2.0}");

        List<Document> docs = List.of(
                new Document(1L, "A", "a"),
                new Document(2L, "B", "b")
        );

        List<Document> result = reranker.rerank(new Query("test"), docs);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getId()).isEqualTo(1L); // 9.5 > 2.0
    }

    @Test
    @DisplayName("rerank should handle LLM failure gracefully")
    void rerankScoreFailure() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenThrow(new RuntimeException("LLM error"));

        List<Document> docs = List.of(
                new Document(1L, "A", "a"),
                new Document(2L, "B", "b")
        );

        // All scores default to 0, order preserved
        List<Document> result = reranker.rerank(new Query("test"), docs);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getId()).isEqualTo(1L);
    }

    // ==================== parseScore tests ====================

    @Test
    @DisplayName("parseScore should extract plain number")
    void parseScorePlainNumber() {
        assertThat(ModelReranker.parseScore("8")).isEqualTo(8.0);
        assertThat(ModelReranker.parseScore("10")).isEqualTo(10.0);
        assertThat(ModelReranker.parseScore("0")).isEqualTo(0.0);
    }

    @Test
    @DisplayName("parseScore should extract JSON score")
    void parseScoreJson() {
        assertThat(ModelReranker.parseScore("{\"score\": 8.5}")).isEqualTo(8.5);
        assertThat(ModelReranker.parseScore("{\"score\": 10}")).isEqualTo(10.0);
        assertThat(ModelReranker.parseScore("{\"relevance_score\": 7.0}")).isEqualTo(7.0);
    }

    @Test
    @DisplayName("parseScore should normalize 100-scale scores")
    void parseScoreNormalize() {
        assertThat(ModelReranker.parseScore("85")).isEqualTo(8.5);
        assertThat(ModelReranker.parseScore("100")).isEqualTo(10.0);
    }

    @Test
    @DisplayName("parseScore should return 0 for non-numeric text")
    void parseScoreNonNumeric() {
        assertThat(ModelReranker.parseScore("not a score")).isEqualTo(0.0);
        assertThat(ModelReranker.parseScore("")).isEqualTo(0.0);
        assertThat(ModelReranker.parseScore(null)).isEqualTo(0.0);
    }
}
