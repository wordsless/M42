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

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdaptivityRagActivitySpaceTest {

    @Mock
    private Retriever retriever;

    private AdaptivityRagActivitySpace space;

    @BeforeEach
    void setUp() {
        space = new AdaptivityRagActivitySpace();
        space.setRetriever(retriever);
    }

    // ==================== NR — Naive Retrieve ====================

    @Test
    @DisplayName("NR should retrieve using rewritten query and store in context")
    void nrBasic() {
        Query rewrittenQuery = new Query("rewritten query");
        Context ctx = new Context();
        ctx.setRewrittenQuery(rewrittenQuery);

        when(retriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "doc1", "content1")
        ));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getNR().apply(args);

        assertThat(result).contains("rewritten query");
        assertThat(result).contains("doc1");
        assertThat(ctx.getReferences()).isNotEmpty();
        assertThat(ctx.getReferences().get(rewrittenQuery)).hasSize(1);
        verify(retriever).retrieve(rewrittenQuery);
    }

    @Test
    @DisplayName("NR should return empty string when context is null")
    void nrNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getNR().apply(args);

        assertThat(result).isEmpty();
        verifyNoInteractions(retriever);
    }

    @Test
    @DisplayName("NR should return empty string when retriever is null")
    void nrNullRetriever() {
        space.setRetriever(null);

        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("test"));
        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getNR().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("NR should return empty when rewritten query is null")
    void nrNullQuery() {
        Context ctx = new Context();
        ctx.setRewrittenQuery(null);
        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getNR().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("NR should return empty when query text is blank")
    void nrBlankQuery() {
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("   "));
        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getNR().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("NR should handle multiple documents")
    void nrMultipleDocs() {
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("multi doc query"));

        when(retriever.retrieve(any(Query.class))).thenReturn(List.of(
                new Document(1L, "doc1", "c1"),
                new Document(2L, "doc2", "c2")
        ));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getNR().apply(args);

        assertThat(result).contains("doc1", "doc2");
    }

    // ==================== MQR — Multi-Query Retrieval ====================

    @Test
    @DisplayName("MQR should split query and merge results from sub-queries")
    void mqrBasic() {
        space.setQuerySplitter(query -> List.of("sub1", "sub2"));

        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("original"));

        when(retriever.retrieve(argThat(q -> q != null && q.getText().equals("sub1"))))
                .thenReturn(List.of(new Document(1L, "doc1", "c1")));
        when(retriever.retrieve(argThat(q -> q != null && q.getText().equals("sub2"))))
                .thenReturn(List.of(new Document(2L, "doc2", "c2")));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getMQR().apply(args);

        assertThat(result).contains("original (MQR, 2 sub-queries)");
        assertThat(result).contains("doc1", "doc2");
        verify(retriever, times(2)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("MQR should deduplicate documents by ID")
    void mqrDeduplicate() {
        space.setQuerySplitter(query -> List.of("sub1", "sub2"));

        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("original"));

        when(retriever.retrieve(argThat(q -> q != null && q.getText().equals("sub1"))))
                .thenReturn(List.of(new Document(1L, "dup", "content")));
        when(retriever.retrieve(argThat(q -> q != null && q.getText().equals("sub2"))))
                .thenReturn(List.of(new Document(1L, "dup", "content")));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getMQR().apply(args);

        assertThat(result).containsOnlyOnce("dup");
        verify(retriever, times(2)).retrieve(any(Query.class));
    }

    @Test
    @DisplayName("MQR should fall back to rawQuery when rewrittenQuery is null")
    void mqrFallbackToRawQuery() {
        space.setQuerySplitter(query -> List.of(query));

        Context ctx = new Context();
        ctx.setRawQuery(new Query("raw text"));

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "rawDoc", "content")));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getMQR().apply(args);

        assertThat(result).contains("raw text");
    }

    @Test
    @DisplayName("MQR should return empty when context is null")
    void mqrNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getMQR().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("MQR should return empty when retriever is null")
    void mqrNullRetriever() {
        space.setRetriever(null);

        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("test"));
        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getMQR().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("MQR should return empty when query splitter returns empty")
    void mqrEmptySplit() {
        space.setQuerySplitter(query -> List.of());

        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("test"));
        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getMQR().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("MQR should store per sub-query results in context references")
    void mqrStoresPerSubQuery() {
        space.setQuerySplitter(query -> List.of("subA", "subB"));

        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("original"));

        when(retriever.retrieve(any(Query.class)))
                .thenReturn(List.of(new Document(1L, "doc", "c")));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        space.getMQR().apply(args);

        assertThat(ctx.getReferences()).hasSize(2);
    }

    // ==================== DA — Direct Answer ====================

    @Test
    @DisplayName("DA should format answer with all referenced documents")
    void daBasic() {
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("test query"));

        Query subQ = new Query("sub query");
        ctx.getReferences().put(subQ, List.of(
                new Document(1L, "title1", "content1"),
                new Document(2L, "title2", "content2")
        ));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getDA().apply(args);

        assertThat(result).contains("AdaptivityRAG Answer for: test query");
        assertThat(result).contains("title1", "content1");
        assertThat(result).contains("title2", "content2");
    }

    @Test
    @DisplayName("DA should fall back to rawQuery when rewrittenQuery is null")
    void daFallbackToRawQuery() {
        Context ctx = new Context();
        ctx.setRawQuery(new Query("raw query"));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getDA().apply(args);

        assertThat(result).contains("raw query");
    }

    @Test
    @DisplayName("DA should return empty string when context is null")
    void daNullContext() {
        Map<String, Object> args = new HashMap<>();
        args.put("context", null);

        String result = space.getDA().apply(args);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("DA should show 'no documents found' when references are empty")
    void daNoDocuments() {
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("empty query"));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getDA().apply(args);

        assertThat(result).contains("No relevant documents found");
    }

    @Test
    @DisplayName("DA should handle null title gracefully")
    void daNullTitle() {
        Context ctx = new Context();
        ctx.setRewrittenQuery(new Query("q"));

        Query subQ = new Query("sub");
        ctx.getReferences().put(subQ, List.of(
                new Document(1L, null, "content")
        ));

        Map<String, Object> args = new HashMap<>();
        args.put("context", ctx);

        String result = space.getDA().apply(args);

        assertThat(result).contains("(no title)");
        assertThat(result).contains("content");
    }

    // ==================== Query splitter default ====================

    @Test
    @DisplayName("default query splitter should return single element list")
    void defaultQuerySplitter() {
        AdaptivityRagActivitySpace defaultSpace = new AdaptivityRagActivitySpace();
        List<String> result = defaultSpace.getQuerySplitter().apply("test query");
        assertThat(result).containsExactly("test query");
    }

    @Test
    @DisplayName("setQuerySplitter with null should fall back to default")
    void nullQuerySplitterFallback() {
        space.setQuerySplitter(null);
        List<String> result = space.getQuerySplitter().apply("fallback test");
        assertThat(result).containsExactly("fallback test");
    }

    // ==================== Getter identity ====================

    @Test
    @DisplayName("getNR and getDA should return the same instances")
    void getterReturnsSameInstance() {
        assertThat(space.getNR()).isSameAs(space.getNR());
        assertThat(space.getAnswerGenerator()).isSameAs(space.getDA());
        assertThat(space.getMQR()).isSameAs(space.getMQR());
    }

    // ==================== Inherited rawQueryRewrite ====================

    @Test
    @DisplayName("inherited rawQueryRewrite should create context with query")
    void rawQueryRewrite() {
        Map<String, Object> args = new HashMap<>();
        args.put("rawQuery", new Query("original"));

        Context ctx = space.getRawQueryRewrite().apply(args);

        assertThat(ctx).isNotNull();
        assertThat(ctx.getRawQuery().getText()).isEqualTo("original");
        assertThat(ctx.getRewrittenQuery().getText()).isEqualTo("original");
    }
}
