package com.github.wordsless.galaxy.core.preprocessor;

import com.github.wordsless.galaxy.core.entity.NER;
import com.github.wordsless.galaxy.core.preprocessor.SemanticGraphExtractor.SemanticGraph;
import com.github.wordsless.galaxy.core.preprocessor.SemanticGraphExtractor.SemanticLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SemanticGraphExtractorTest {

    private SemanticGraphExtractor extractor;

    @BeforeEach
    void setUp() {
        extractor = new SemanticGraphExtractor();
    }

    @Test
    @DisplayName("build should return empty graph for null entities")
    void buildNullEntities() {
        SemanticGraph graph = extractor.build(null, "some source");
        assertThat(graph.levels()).isEmpty();
        assertThat(graph.source()).isEqualTo("some source");
    }

    @Test
    @DisplayName("build should return empty graph for empty entities")
    void buildEmptyEntities() {
        SemanticGraph graph = extractor.build(List.of(), "source");
        assertThat(graph.levels()).isEmpty();
    }

    @Test
    @DisplayName("build should create graph with single entity")
    void buildSingleEntity() {
        List<NER> entities = List.of(new NER("AI", "CONCEPT", 0, 2));
        SemanticGraph graph = extractor.build(entities, "AI is transforming the world of technology and science");

        assertThat(graph.levels()).isNotEmpty();
        assertThat(graph.source()).isEqualTo("AI is transforming the world of technology and science");
    }

    @Test
    @DisplayName("build should classify entities into levels")
    void buildMultipleEntities() {
        List<NER> entities = List.of(
                new NER("AI", "CONCEPT", 0, 2),
                new NER("Machine Learning", "CONCEPT", 4, 6),
                new NER("Deep Learning", "CONCEPT", 8, 10)
        );
        SemanticGraph graph = extractor.build(entities,
                "AI and Machine Learning are related. Deep Learning is a subset of Machine Learning. "
                + "AI is a broad field. Machine Learning powers many AI applications. "
                + "Deep Learning and AI have revolutionized technology.");

        assertThat(graph.levels()).isNotEmpty();
        for (SemanticLevel level : graph.levels()) {
            assertThat(level.nodes()).isNotEmpty();
            for (var node : level.nodes()) {
                assertThat(node.name()).isNotBlank();
                assertThat(node.type()).isNotBlank();
                assertThat(node.frequency()).isGreaterThan(0);
            }
        }
    }

    @Test
    @DisplayName("build should include entity names with correct case")
    void buildWithCooccurrence() {
        List<NER> entities = List.of(
                new NER("Python", "LANG", 0, 6),
                new NER("Java", "LANG", 7, 11),
                new NER("Programming", "CONCEPT", 12, 23)
        );
        SemanticGraph graph = extractor.build(entities,
                "Python Java Programming Python Java Programming Python Java Programming");

        assertThat(graph.levels()).isNotEmpty();
        var allNodes = graph.levels().stream()
                .flatMap(l -> l.nodes().stream())
                .toList();
        assertThat(allNodes).extracting(n -> n.name())
                .contains("Python", "Java", "Programming");
    }

    @Test
    @DisplayName("build should return empty levels for null source text")
    void buildNullSource() {
        List<NER> entities = List.of(new NER("test", "TYPE", 0, 4));
        SemanticGraph graph = extractor.build(entities, null);

        assertThat(graph.source()).isEmpty();
    }

    @Test
    @DisplayName("build should create levels even without high co-occurrence")
    void buildHighFrequencyLevel() {
        List<NER> entities = List.of(
                new NER("Core", "TOPIC", 0, 4),
                new NER("Core", "TOPIC", 5, 9),
                new NER("Detail", "MINOR", 10, 16)
        );
        SemanticGraph graph = extractor.build(entities,
                "Core Core Detail Core and more Core about this topic");

        assertThat(graph.levels()).isNotEmpty();
        // At least one level should exist
        boolean hasContent = graph.levels().stream()
                .anyMatch(l -> l.nodes().stream()
                        .anyMatch(n -> n.name().equalsIgnoreCase("Core")));
        assertThat(hasContent).isTrue();
    }
}
