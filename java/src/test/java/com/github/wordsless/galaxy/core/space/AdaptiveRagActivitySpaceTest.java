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
class AdaptiveRagActivitySpaceTest {

    @Mock
    private Retriever retriever;

    private AdaptiveRagActivitySpace space;

    @BeforeEach
    void setUp() {
        space = new AdaptiveRagActivitySpace();
        space.setRetriever(retriever);
    }

    // ==================== Complexity Judge ====================

    @Test
    @DisplayName("complexity judge defaults to MODERATE when no delegator")
    void complexityDefaultWithoutDelegator() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("some question"));
        args.put("context", ctx);

        String result = space.getComplexityJudge().apply(args);

        assertThat(result).isEqualTo("MODERATE");
    }

    @Test
    @DisplayName("complexity judge returns MODERATE for null context")
    void complexityNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getComplexityJudge().apply(args);

        assertThat(result).isEqualTo("MODERATE");
    }

    @Test
    @DisplayName("complexity judge returns MODERATE for blank query")
    void complexityBlankQuery() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRawQuery(new Query("   "));
        args.put("context", ctx);

        String result = space.getComplexityJudge().apply(args);

        assertThat(result).isEqualTo("MODERATE");
    }

    // ==================== Naive Path ====================

    @Test
    @DisplayName("naive path retrieves and builds answer")
    void naivePathBasic() {
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "title1", "content1")
        ));

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("simple q"));
        args.put("context", ctx);

        String result = space.getNaivePath().apply(args);

        assertThat(result).contains("AdaptiveRAG Answer for: simple q");
        assertThat(result).contains("title1", "content1");
        verify(retriever).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("naive path returns empty for null context")
    void naivePathNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getNaivePath().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("naive path returns empty for null retriever")
    void naivePathNullRetriever() {
        space.setRetriever(null);
        Map<String, Object> args = new HashMap<>();
        args.put("context", new Context());

        String result = space.getNaivePath().apply(args);

        assertThat(result).isEmpty();
    }

    // ==================== Iterative Path ====================

    @Test
    @DisplayName("iterative path does single retrieve when delegator is null")
    void iterativePathSingleWithoutDelegator() {
        when(retriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "doc1", "content1")
        ));

        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("complex q"));
        args.put("context", ctx);

        String result = space.getIterativePath().apply(args);

        assertThat(result).contains("complex q");
        assertThat(result).contains("1 docs");
        verify(retriever, times(1)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("iterative path returns empty for null context")
    void iterativePathNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getIterativePath().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("iterative path returns empty for null retriever")
    void iterativePathNullRetriever() {
        space.setRetriever(null);

        Map<String, Object> args = new HashMap<>();
        args.put("context", new Context());

        String result = space.getIterativePath().apply(args);

        assertThat(result).isEmpty();
    }

    // ==================== DA (Answer Generator) ====================

    @Test
    @DisplayName("DA builds answer from context references")
    void daBasic() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("final q"));
        ctx.getReferences().put(new Query("sub"), List.of(
                new Document(1L, "docA", "contentA")
        ));
        args.put("context", ctx);

        String result = space.getAnswerGenerator().apply(args);

        assertThat(result).contains("AdaptiveRAG Answer for: final q");
        assertThat(result).contains("docA", "contentA");
    }

    @Test
    @DisplayName("DA returns empty for null context")
    void daNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getAnswerGenerator().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("DA shows no documents found when references empty")
    void daNoDocuments() {
        Map<String, Object> args = new HashMap<>();
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("empty"));
        args.put("context", ctx);

        String result = space.getAnswerGenerator().apply(args);

        assertThat(result).contains("No relevant documents found");
    }
}
