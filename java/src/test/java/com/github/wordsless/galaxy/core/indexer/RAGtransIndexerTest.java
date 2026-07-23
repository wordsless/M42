package com.github.wordsless.galaxy.core.indexer;

import com.github.wordsless.galaxy.core.entity.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RAGtransIndexerTest {

    private RAGtransIndexer indexer;

    @BeforeEach
    void setUp() {
        indexer = new RAGtransIndexer(3, 0.1);
    }

    @Test
    @DisplayName("index should enhance documents with cross-references")
    void indexBasic() {
        List<Document> docs = List.of(
                new Document(1L, "AI Overview", "Artificial intelligence and machine learning are transforming technology."),
                new Document(2L, "ML Basics", "Machine learning is a subset of artificial intelligence focused on data."),
                new Document(3L, "Database", "SQL and NoSQL databases store and retrieve data efficiently.")
        );

        List<Document> result = indexer.index(docs);

        assertThat(result).hasSize(3);
        assertThat(result.get(0).getContent()).contains("[Cross References]");
        // Documents 1 and 2 should reference each other (similar content)
        assertThat(result.get(0).getContent()).contains("ML Basics");
        assertThat(result.get(1).getContent()).contains("AI Overview");
    }

    @Test
    @DisplayName("index should return empty list for null documents")
    void indexNullDocs() {
        List<Document> result = indexer.index(null);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("index should return empty list for empty documents")
    void indexEmptyDocs() {
        List<Document> result = indexer.index(List.of());
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("index should handle single document gracefully")
    void indexSingleDoc() {
        List<Document> docs = List.of(
                new Document(1L, "Lone", "Single document without cross-references")
        );

        List<Document> result = indexer.index(docs);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContent()).doesNotContain("[Cross References]");
    }

    @Test
    @DisplayName("index should skip documents below similarity threshold")
    void indexLowSimilarity() {
        RAGtransIndexer strictIndexer = new RAGtransIndexer(5, 0.9);

        List<Document> docs = List.of(
                new Document(1L, "AI", "Artificial intelligence and machine learning"),
                new Document(2L, "Cooking", "Recipes for pasta and pizza making")
        );

        List<Document> result = strictIndexer.index(docs);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getContent()).doesNotContain("[Cross References]");
        assertThat(result.get(1).getContent()).doesNotContain("[Cross References]");
    }

    @Test
    @DisplayName("index should limit max cross-references")
    void indexMaxReferences() {
        RAGtransIndexer limitedIndexer = new RAGtransIndexer(1, 0.0);
        List<Document> docs = List.of(
                new Document(1L, "Doc1", "common topic words that appear everywhere"),
                new Document(2L, "Doc2", "common topic words that appear everywhere too"),
                new Document(3L, "Doc3", "common topic words that appear everywhere also")
        );

        List<Document> result = limitedIndexer.index(docs);

        assertThat(result).hasSize(3);
        long refCount = result.stream()
                .filter(d -> d.getContent().contains("[Cross References]"))
                .count();
        assertThat(refCount).isEqualTo(3);
    }

    @Test
    @DisplayName("index should preserve original document IDs")
    void indexPreservesIds() {
        List<Document> docs = List.of(
                new Document(42L, "Title", "Content about machine learning and AI"),
                new Document(99L, "Other", "More content about machine learning and artificial intelligence")
        );

        List<Document> result = indexer.index(docs);

        assertThat(result.get(0).getId()).isEqualTo(42L);
        assertThat(result.get(1).getId()).isEqualTo(99L);
    }

    @Test
    @DisplayName("index with default constructor uses sensible defaults")
    void indexDefaultConstructor() {
        RAGtransIndexer defaultIndexer = new RAGtransIndexer();

        List<Document> docs = List.of(
                new Document(1L, "AI", "Artificial intelligence and machine learning are transforming technology."),
                new Document(2L, "ML", "Machine learning is a subset of artificial intelligence focused on data.")
        );

        List<Document> result = defaultIndexer.index(docs);
        assertThat(result).hasSize(2);
        assertThat(result.get(0).getContent()).contains("[Cross References]");
    }
}
