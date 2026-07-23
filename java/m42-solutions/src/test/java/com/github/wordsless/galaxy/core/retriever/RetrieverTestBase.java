package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base test for {@link Retriever} implementations.
 *
 * <p>Provides common tests for null/blank query handling and basic execution.
 */
public abstract class RetrieverTestBase {

    protected abstract Retriever createRetriever();

    @Test
    @DisplayName("should return empty list for null query")
    void nullQuery() {
        List<Document> docs = createRetriever().retrieve(null);
        assertThat(docs).isEmpty();
    }

    @Test
    @DisplayName("should return empty list for null query text")
    void nullText() {
        List<Document> docs = createRetriever().retrieve(new Query(null));
        assertThat(docs).isEmpty();
    }

    @Test
    @DisplayName("should return empty list for blank query text")
    void blankText() {
        List<Document> docs = createRetriever().retrieve(new Query("   "));
        assertThat(docs).isEmpty();
    }

    @Test
    @DisplayName("should return empty list for empty query text")
    void emptyText() {
        List<Document> docs = createRetriever().retrieve(new Query(""));
        assertThat(docs).isEmpty();
    }
}
