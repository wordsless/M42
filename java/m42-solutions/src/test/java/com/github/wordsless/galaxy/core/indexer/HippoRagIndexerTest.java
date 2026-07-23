package com.github.wordsless.galaxy.core.indexer;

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
class HippoRagIndexerTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate nerTemplate;
    private ChatModelRequestTemplate relationTemplate;
    private HippoRagIndexer indexer;

    @BeforeEach
    void setUp() {
        nerTemplate = new ChatModelRequestTemplate();
        nerTemplate.setRole("NER");
        nerTemplate.setTask("Extract entities");

        relationTemplate = new ChatModelRequestTemplate();
        relationTemplate.setRole("RE");
        relationTemplate.setTask("Extract relations");

        indexer = new HippoRagIndexer(delegator, nerTemplate, relationTemplate, 1);
    }

    @Test
    @DisplayName("index should return empty list for null/empty input")
    void indexEmptyInput() {
        assertThat(indexer.index(null)).isEmpty();
        assertThat(indexer.index(List.of())).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("index should enhance documents with KG context when LLM returns entities")
    void indexBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"Apple\", \"Microsoft\", \"AI\"]")  // NER result
                .thenReturn("[{\"subject\":\"Apple\",\"relation\":\"competes_with\",\"object\":\"Microsoft\"}]");  // Relation result

        List<Document> docs = List.of(
                new Document(1L, "Tech", "Apple and Microsoft compete in AI.")
        );

        List<Document> result = indexer.index(docs);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContent()).contains("[KG]");
        verify(delegator, times(2)).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("index should handle LLM returning non-JSON NER results")
    void indexNonJsonNer() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("Apple\nMicrosoft\n- Google\n* OpenAI");

        List<Document> docs = List.of(
                new Document(1L, "Tech", "Apple and Microsoft compete.")
        );

        // Relation extraction won't be called since we have no NER results parsed
        List<Document> result = indexer.index(docs);

        assertThat(result).hasSize(1);
        // Content may or may not have KG prefix depending on parse
        assertThat(result.get(0).getContent()).isNotNull();
    }

    @Test
    @DisplayName("index should work without delegator (fallback NER)")
    void indexWithoutDelegator() {
        HippoRagIndexer noDelegate = new HippoRagIndexer(null, null, null, 1);

        List<Document> docs = List.of(
                new Document(1L, "Test", "Apple and Microsoft.")
        );

        List<Document> result = noDelegate.index(docs);
        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("queryKgContext should return empty when no entities match")
    void queryKgEmpty() {
        String context = indexer.queryKgContext(new Query("nothing relevant"));
        assertThat(context).isEmpty();
    }

    @Test
    @DisplayName("queryKgContext should return KG context for matching query")
    void queryKgContext() {
        // Pre-populate index
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"Apple\", \"Microsoft\"]")
                .thenReturn("[{\"subject\":\"Apple\",\"relation\":\"competes_with\",\"object\":\"Microsoft\"}]");

        indexer.index(List.of(
                new Document(1L, "Tech", "Apple and Microsoft compete.")
        ));

        // Query containing Apple
        String context = indexer.queryKgContext(new Query("Tell me about Apple"));
        assertThat(context).contains("Apple");
        assertThat(context).contains("Microsoft");
    }

    @Test
    @DisplayName("getStats should return index statistics")
    void getStats() {
        var stats = indexer.getStats();
        assertThat(stats).containsKey("entities");
        assertThat(stats).containsKey("relations");
        assertThat(stats).containsKey("docs");
    }

    @Test
    @DisplayName("queryKgContext should handle null query")
    void queryKgNullQuery() {
        assertThat(indexer.queryKgContext(null)).isEmpty();
    }

    @Test
    @DisplayName("queryKgContext should handle blank query")
    void queryKgBlankQuery() {
        assertThat(indexer.queryKgContext(new Query("  "))).isEmpty();
    }
}
