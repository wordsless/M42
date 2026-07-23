package com.github.wordsless.galaxy.core.space;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SelfRagActivitySpaceTest {

    @Mock
    private Retriever retriever;

    private SelfRagActivitySpace space;

    @BeforeEach
    void setUp() {
        space = new SelfRagActivitySpace();
        space.setRetriever(retriever);
    }

    // ==================== Retrieve ====================

    @Test
    @DisplayName("retrieve returns docs and stores in context")
    void retrieveBasic() {
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "doc1", "c1"),
                new Document(2L, "doc2", "c2")
        ));

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("test"));
        args.put("context", ctx);

        List<Document> docs = space.getRetrieveFunc().apply(args);

        assertThat(docs).hasSize(2);
        assertThat(ctx.getReferences()).isNotEmpty();
        assertThat(args.get("selfragRetryCount")).isEqualTo(0);
        verify(retriever).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("retrieve returns empty for null context")
    void retrieveNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        List<Document> docs = space.getRetrieveFunc().apply(args);

        assertThat(docs).isEmpty();
        verifyNoInteractions(retriever);
    }

    @Test
    @DisplayName("retrieve returns empty for null retriever")
    void retrieveNullRetriever() {
        space.setRetriever(null);

        Map<String, Object> args = new HashMap<>();
        args.put("context", new Context());

        List<Document> docs = space.getRetrieveFunc().apply(args);

        assertThat(docs).isEmpty();
    }

    // ==================== Reflect ====================

    @Test
    @DisplayName("reflect keeps all docs when delegator is null")
    void reflectWithoutDelegator() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("q"));
        ctx.getReferences().put(new Query("sub"), List.of(
                new Document(1L, "keep", "content")
        ));
        args.put("context", ctx);

        List<Document> result = space.getReflectFunc().apply(args);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("reflect returns empty for null context")
    void reflectNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        List<Document> result = space.getReflectFunc().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("reflect returns empty list when no docs retrieved")
    void reflectNoDocs() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", new Context());

        List<Document> result = space.getReflectFunc().apply(args);

        assertThat(result).isEmpty();
    }

    // ==================== Generate ====================

    @Test
    @DisplayName("generate builds answer from filtered docs")
    void generateBasic() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("q"));
        args.put("context", ctx);
        args.put("selfragFilteredDocs", List.of(
                new Document(1L, "filtered1", "content1")
        ));

        String result = space.getAnswerGenerator().apply(args);

        assertThat(result).contains("Self-RAG Answer for: q");
        assertThat(result).contains("filtered1", "content1");
    }

    @Test
    @DisplayName("generate falls back to context references when no filtered docs")
    void generateFallbackToContext() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("q"));
        ctx.getReferences().put(new Query("sub"), List.of(
                new Document(1L, "fallback", "content")
        ));
        args.put("context", ctx);

        String result = space.getAnswerGenerator().apply(args);

        assertThat(result).contains("fallback");
    }

    @Test
    @DisplayName("generate returns empty for null context")
    void generateNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getAnswerGenerator().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("generate shows no documents message when filtered docs empty")
    void generateNoDocs() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("q"));
        args.put("context", ctx);
        args.put("selfragFilteredDocs", List.of());

        String result = space.getAnswerGenerator().apply(args);

        assertThat(result).contains("No relevant documents found after reflection");
    }
}
