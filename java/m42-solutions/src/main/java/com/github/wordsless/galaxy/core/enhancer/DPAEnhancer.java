package com.github.wordsless.galaxy.core.enhancer;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * DPAEnhancer — DPA-RAG (Dual Preference Alignment) enhancer.
 *
 * <p>Uses LLM to preference-align retrieved documents by scoring each on
 * relevance + helpfulness dimensions, then re-ranks and filters out
 * low-quality documents.
 */
public class DPAEnhancer implements RetrieverEnhancer {

    private static final Logger log = Logger.getLogger(DPAEnhancer.class.getName());

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate preferenceTemplate;
    private final double relevanceThreshold;
    private final double helpfulnessThreshold;

    public DPAEnhancer(ChatModelDelegator delegator,
                       ChatModelRequestTemplate preferenceTemplate,
                       double relevanceThreshold,
                       double helpfulnessThreshold) {
        this.delegator = delegator;
        this.preferenceTemplate = preferenceTemplate;
        this.relevanceThreshold = relevanceThreshold;
        this.helpfulnessThreshold = helpfulnessThreshold;
    }

    public DPAEnhancer(ChatModelDelegator delegator,
                       ChatModelRequestTemplate preferenceTemplate) {
        this(delegator, preferenceTemplate, 0.5, 0.5);
    }

    @Override
    public List<Document> enhance(Query query, List<Document> docs) {
        if (docs == null || docs.isEmpty()) return docs != null ? docs : List.of();
        if (delegator == null || preferenceTemplate == null) {
            log.fine("DPAEnhancer: delegator or template is null, keeping original order");
            return docs;
        }

        // Score each document on relevance + helpfulness
        List<PrefScoredDoc> scored = new ArrayList<>();
        for (Document doc : docs) {
            PrefScore score = scoreDocument(query, doc);
            if (score != null && score.relevance >= relevanceThreshold
                    && score.helpfulness >= helpfulnessThreshold) {
                scored.add(new PrefScoredDoc(doc, score));
            }
        }

        // Sort by combined score descending (relevance * 0.6 + helpfulness * 0.4)
        scored.sort((a, b) -> Double.compare(
                b.score.relevance * 0.6 + b.score.helpfulness * 0.4,
                a.score.relevance * 0.6 + a.score.helpfulness * 0.4));

        log.fine("DPAEnhancer: filtered " + docs.size() + " -> " + scored.size() + " documents");

        return scored.stream()
                .map(sd -> sd.doc)
                .collect(Collectors.toList());
    }

    private PrefScore scoreDocument(Query query, Document doc) {
        try {
            Context ctx = new Context();
            ctx.setRawQuery(query);
            ctx.setRewrittenQuery(new Query(
                    "Document: " + (doc.getTitle() != null ? doc.getTitle() + " — " : "") + doc.getContent()
            ));

            ChatModelRequestTemplate request = preferenceTemplate
                    .withQuery(query)
                    .withContext(ctx);

            String response = delegator.delegate(request, null);
            if (response != null) {
                return parsePreferenceScore(response.trim());
            }
        } catch (Exception e) {
            log.fine("DPA scoring failed for doc " + doc.getId() + ": " + e.getMessage());
        }
        return null;
    }

    private PrefScore parsePreferenceScore(String text) {
        double relevance = 0.5;
        double helpfulness = 0.5;

        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var tree = mapper.readTree(text);
            if (tree.has("relevance")) {
                relevance = tree.get("relevance").asDouble() / 10.0;
            }
            if (tree.has("helpfulness")) {
                helpfulness = tree.get("helpfulness").asDouble() / 10.0;
            }
            if (tree.has("relevance_score")) {
                relevance = tree.get("relevance_score").asDouble() / 10.0;
            }
            if (tree.has("helpfulness_score")) {
                helpfulness = tree.get("helpfulness_score").asDouble() / 10.0;
            }
        } catch (Exception ignored) {
            // Simple extraction fallback
            String lower = text.toLowerCase();
            if (lower.contains("high")) { relevance = 0.8; helpfulness = 0.8; }
            else if (lower.contains("medium")) { relevance = 0.5; helpfulness = 0.5; }
            else if (lower.contains("low")) { relevance = 0.2; helpfulness = 0.2; }
        }

        relevance = Math.max(0, Math.min(1, relevance));
        helpfulness = Math.max(0, Math.min(1, helpfulness));
        return new PrefScore(relevance, helpfulness);
    }

    private record PrefScore(double relevance, double helpfulness) {}
    private record PrefScoredDoc(Document doc, PrefScore score) {}
}
