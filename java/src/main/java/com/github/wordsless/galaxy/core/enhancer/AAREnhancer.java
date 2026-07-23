package com.github.wordsless.galaxy.core.enhancer;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.List;
import java.util.logging.Logger;

/**
 * AAREnhancer — AAR (Adaptive Adapter for Retrieval) enhancer.
 *
 * <p>Uses an LLM to adapt/adjust the query representation before passing it
 * to the underlying retriever. This wraps around an existing Retriever and
 * enhances its results by reformulating the query to better match the
 * retrieval space.
 */
public class AAREnhancer implements RetrieverEnhancer {

    private static final Logger log = Logger.getLogger(AAREnhancer.class.getName());

    private final Retriever wrappedRetriever;
    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate adaptTemplate;

    public AAREnhancer(Retriever wrappedRetriever,
                       ChatModelDelegator delegator,
                       ChatModelRequestTemplate adaptTemplate) {
        this.wrappedRetriever = wrappedRetriever;
        this.delegator = delegator;
        this.adaptTemplate = adaptTemplate;
    }

    @Override
    public List<Document> enhance(Query query, List<Document> docs) {
        if (query == null || query.getText() == null || query.getText().isBlank()) {
            return docs != null ? docs : List.of();
        }
        if (wrappedRetriever == null) {
            return docs != null ? docs : List.of();
        }

        // Use LLM to adapt/adjust the query
        Query adaptedQuery = adaptQuery(query);

        // Retrieve with adapted query
        List<Document> adaptedDocs = wrappedRetriever.retrieve(adaptedQuery);

        // Merge: keep docs from both original and adapted retrieval
        if (docs == null || docs.isEmpty()) return adaptedDocs;
        if (adaptedDocs.isEmpty()) return docs;

        // Interleave preserving unique docs, keeping order of adapted first
        java.util.LinkedHashSet<Document> merged = new java.util.LinkedHashSet<>();
        merged.addAll(adaptedDocs);
        merged.addAll(docs);
        return List.copyOf(merged);
    }

    /**
     * Uses LLM to adapt the query representation for better retrieval.
     */
    private Query adaptQuery(Query original) {
        if (delegator == null || adaptTemplate == null) {
            return original;
        }

        try {
            Context ctx = new Context();
            ctx.setRawQuery(original);

            ChatModelRequestTemplate request = adaptTemplate
                    .withQuery(original)
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result != null && !result.isBlank()) {
                String adapted = extractAdaptedQuery(result);
                if (adapted != null && !adapted.isBlank()) {
                    return new Query(adapted.trim());
                }
            }
        } catch (Exception e) {
            log.warning("AAR query adaptation failed: " + e.getMessage());
        }

        return original;
    }

    private String extractAdaptedQuery(String text) {
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var tree = mapper.readTree(text);
            if (tree.has("adapted_query")) {
                return tree.get("adapted_query").asText();
            }
            if (tree.has("query")) {
                return tree.get("query").asText();
            }
        } catch (Exception ignored) {}
        return text.trim();
    }
}
