package com.github.wordsless.galaxy.core.indexer;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.NER;
import com.github.wordsless.galaxy.core.preprocessor.NERService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GraphRAGIndexerTest {

    @Mock
    private NERService nerService;

    private GraphRAGIndexer indexer;

    @BeforeEach
    void setUp() {
        indexer = new GraphRAGIndexer(nerService);
    }

    @Test
    @DisplayName("index should build entity-relation graph from documents")
    void indexBasic() {
        when(nerService.extract(anyString()))
                .thenReturn(List.of(
                        new NER("AI", "CONCEPT", 0, 2),
                        new NER("Machine Learning", "CONCEPT", 4, 6)
                ));

        List<Document> docs = List.of(
                new Document(1L, "AI Overview", "Artificial intelligence and machine learning are related.")
        );

        List<Document> result = indexer.index(docs);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContent()).contains("[Graph Context]");
        verify(nerService).extract(anyString());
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
    @DisplayName("index should handle single document with no entities")
    void indexSingleDocNoEntities() {
        when(nerService.extract(anyString())).thenReturn(List.of());

        List<Document> docs = List.of(
                new Document(1L, "Plain", "Simple text without entities")
        );

        List<Document> result = indexer.index(docs);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContent()).doesNotContain("[Graph Context]");
    }

    @Test
    @DisplayName("index should build co-occurrence relations between entities")
    void indexWithCooccurrence() {
        when(nerService.extract(anyString()))
                .thenReturn(List.of(
                        new NER("AI", "CONCEPT", 0, 2),
                        new NER("ML", "CONCEPT", 3, 5),
                        new NER("Deep Learning", "CONCEPT", 6, 8)
                ));

        List<Document> docs = List.of(
                new Document(1L, "Tech", "AI ML Deep Learning are all related technologies")
        );

        indexer.index(docs);

        Map<String, Map<String, Set<String>>> adj = indexer.getAdjacencyList();
        assertThat(adj).isNotEmpty();
        assertThat(adj.containsKey("ai")).isTrue();
        assertThat(adj.get("ai")).containsKey("co_occurs_with");
    }

    @Test
    @DisplayName("queryGraph should return related entities within hop limit")
    void queryGraphBasic() {
        when(nerService.extract(anyString()))
                .thenReturn(List.of(
                        new NER("AI", "CONCEPT", 0, 2),
                        new NER("ML", "CONCEPT", 3, 5),
                        new NER("Data", "CONCEPT", 6, 8)
                ));

        List<Document> docs = List.of(
                new Document(1L, "Tech", "AI ML Data are related technologies")
        );

        indexer.index(docs);

        Set<String> result = indexer.queryGraph(Set.of("ai"), 1);
        assertThat(result).contains("ml", "data");
    }

    @Test
    @DisplayName("getStats should return index statistics")
    void getStats() {
        when(nerService.extract(anyString()))
                .thenReturn(List.of(new NER("AI", "CONCEPT", 0, 2)));

        List<Document> docs = List.of(
                new Document(1L, "T", "Content about AI")
        );

        indexer.index(docs);

        Map<String, Object> stats = indexer.getStats();
        assertThat(stats.get("entities")).isEqualTo(0);
        assertThat(stats.get("documents")).isEqualTo(1);
        assertThat(stats.get("indexed")).isEqualTo(true);
    }

    @Test
    @DisplayName("getRelations should return extracted relation triples")
    void getRelations() {
        when(nerService.extract(anyString()))
                .thenReturn(List.of(
                        new NER("AI", "CONCEPT", 0, 2),
                        new NER("ML", "CONCEPT", 3, 5)
                ));

        List<Document> docs = List.of(
                new Document(1L, "T", "AI and ML are related technologies")
        );

        indexer.index(docs);

        assertThat(indexer.getRelations()).isNotEmpty();
        assertThat(indexer.getRelations()).allMatch(r ->
                r.subject() != null && r.relation() != null && r.object() != null);
    }

    @Test
    @DisplayName("index should handle NER service failure gracefully")
    void indexNerFailure() {
        when(nerService.extract(anyString()))
                .thenThrow(new RuntimeException("NER failed"));

        List<Document> docs = List.of(
                new Document(1L, "T", "Content")
        );

        List<Document> result = indexer.index(docs);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContent()).doesNotContain("[Graph Context]");
    }
}
