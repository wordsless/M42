package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TfIdfRetrieverTest {

    @Test
    @DisplayName("retrieve should return matching documents ordered by relevance")
    void retrieveBasic() {
        List<Document> docs = List.of(
                new Document(1L, "AI", "Artificial intelligence and machine learning"),
                new Document(2L, "ML", "Machine learning is a subset of AI"),
                new Document(3L, "DB", "Database systems and SQL queries")
        );
        TfIdfRetriever retriever = new TfIdfRetriever(docs, 5);

        List<Document> result = retriever.retrieve(new Query("machine learning AI"));

        assertThat(result).isNotEmpty();
        assertThat(result.get(0).getId()).isIn(1L, 2L);
    }

    @Test
    @DisplayName("retrieve should return empty list for empty index")
    void retrieveEmptyIndex() {
        TfIdfRetriever retriever = new TfIdfRetriever(List.of(), 5);

        List<Document> result = retriever.retrieve(new Query("test"));

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("retrieve should return empty for null query")
    void retrieveNullQuery() {
        TfIdfRetriever retriever = new TfIdfRetriever(List.of(
                new Document(1L, "title", "content")
        ), 5);

        List<Document> result = retriever.retrieve(null);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("retrieve should return empty for blank query")
    void retrieveBlankQuery() {
        TfIdfRetriever retriever = new TfIdfRetriever(List.of(
                new Document(1L, "title", "content")
        ), 5);

        List<Document> result = retriever.retrieve(new Query("   "));

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("retrieve should return top-k documents")
    void retrieveTopK() {
        List<Document> docs = List.of(
                new Document(1L, "A", "apple banana cherry"),
                new Document(2L, "B", "banana cherry date"),
                new Document(3L, "C", "cherry date elderberry"),
                new Document(4L, "D", "date elderberry fig")
        );
        TfIdfRetriever retriever = new TfIdfRetriever(docs, 2);

        List<Document> result = retriever.retrieve(new Query("apple banana"));

        assertThat(result).hasSizeLessThanOrEqualTo(2);
    }

    @Test
    @DisplayName("retrieve should score documents with higher TF-IDF for better matches")
    void retrieveScoreOrdering() {
        List<Document> docs = List.of(
                new Document(1L, "Doc1", "machine learning deep learning neural networks"),
                new Document(2L, "Doc2", "machine learning is fun"),
                new Document(3L, "Doc3", "cooking recipes and kitchen tips")
        );
        TfIdfRetriever retriever = new TfIdfRetriever(docs, 3);

        List<Document> result = retriever.retrieve(new Query("machine learning deep neural"));

        assertThat(result).isNotEmpty();
        assertThat(result.get(0).getId()).isEqualTo(1L);
        assertThat(result.get(result.size() - 1).getId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("retrieve should handle documents with only title content")
    void retrieveTitleOnly() {
        List<Document> docs = List.of(
                new Document(1L, "Artificial Intelligence Overview", "")
        );
        TfIdfRetriever retriever = new TfIdfRetriever(docs, 5);

        List<Document> result = retriever.retrieve(new Query("artificial intelligence"));

        assertThat(result).isNotEmpty();
        assertThat(result.get(0).getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("retrieve should handle case-insensitive matching")
    void retrieveCaseInsensitive() {
        List<Document> docs = List.of(
                new Document(1L, "Title", "Content about MACHINE LEARNING")
        );
        TfIdfRetriever retriever = new TfIdfRetriever(docs, 5);

        List<Document> result = retriever.retrieve(new Query("Machine Learning"));

        assertThat(result).isNotEmpty();
    }

    @Test
    @DisplayName("retrieve with no matching terms returns empty")
    void retrieveNoMatch() {
        List<Document> docs = List.of(
                new Document(1L, "Title", "content about cats")
        );
        TfIdfRetriever retriever = new TfIdfRetriever(docs, 5);

        List<Document> result = retriever.retrieve(new Query("quantum physics"));

        assertThat(result).isEmpty();
    }
}
