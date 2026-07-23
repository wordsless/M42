package com.github.wordsless.galaxy.core.reranker;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * RuleReranker — Rule-based document reranker.
 *
 * <p>Uses simple heuristics (position bias, length score, keyword match score)
 * to re-rank documents without LLM calls. Fast and deterministic.
 */
public class RuleReranker implements Reranker {

    private static final Logger log = Logger.getLogger(RuleReranker.class.getName());

    /** Weight for position bias (earlier docs get higher score) */
    private final double positionWeight;

    /** Weight for keyword match score */
    private final double keywordWeight;

    /** Weight for length score (penalize very short or very long docs) */
    private final double lengthWeight;

    /** Weight for title presence bonus */
    private final double titleWeight;

    /** Number of top documents to consider for position bias decay */
    private final int positionConsiderationWindow;

    /** Minimum content length for length scoring */
    private final int minContentLength;

    /** Maximum content length for length scoring */
    private final int maxContentLength;

    public RuleReranker(double positionWeight, double keywordWeight,
                        double lengthWeight, double titleWeight,
                        int positionConsiderationWindow,
                        int minContentLength, int maxContentLength) {
        this.positionWeight = positionWeight;
        this.keywordWeight = keywordWeight;
        this.lengthWeight = lengthWeight;
        this.titleWeight = titleWeight;
        this.positionConsiderationWindow = positionConsiderationWindow;
        this.minContentLength = minContentLength;
        this.maxContentLength = maxContentLength;
    }

    public RuleReranker() {
        this(0.3, 0.4, 0.1, 0.2, 10, 50, 2000);
    }

    @Override
    public List<Document> rerank(Query query, List<Document> docs) {
        if (docs == null || docs.isEmpty()) return docs != null ? docs : List.of();

        // Extract query keywords
        Set<String> queryKeywords = extractKeywords(query != null ? query.getText() : "");

        // Score each document
        List<ScoredDoc> scored = new ArrayList<>();
        for (int i = 0; i < docs.size(); i++) {
            Document doc = docs.get(i);
            double score = computeScore(doc, queryKeywords, i, docs.size());
            scored.add(new ScoredDoc(doc, score));
        }

        // Sort by score descending
        scored.sort((a, b) -> Double.compare(b.score, a.score));

        if (log.isLoggable(java.util.logging.Level.FINE)) {
            log.fine("RuleReranker: reranked " + docs.size() + " documents");
            for (int i = 0; i < Math.min(3, scored.size()); i++) {
                ScoredDoc sd = scored.get(i);
                log.fine("  [" + (i + 1) + "] score=" + String.format("%.4f", sd.score)
                        + " id=" + sd.document.getId());
            }
        }

        return scored.stream()
                .map(sd -> sd.document)
                .collect(Collectors.toList());
    }

    private double computeScore(Document doc, Set<String> queryKeywords,
                                int position, int totalDocs) {
        double score = 0.0;

        // 1. Position bias: earlier docs score higher
        if (totalDocs > 1 && position < positionConsiderationWindow) {
            double positionScore = 1.0 - ((double) position / positionConsiderationWindow);
            score += positionWeight * positionScore;
        }

        // 2. Keyword match score
        double keywordMatch = computeKeywordMatch(doc, queryKeywords);
        score += keywordWeight * keywordMatch;

        // 3. Length score
        double lengthScore = computeLengthScore(doc);
        score += lengthWeight * lengthScore;

        // 4. Title presence bonus
        if (doc.getTitle() != null && !doc.getTitle().isBlank()) {
            score += titleWeight * 1.0;
        }

        return score;
    }

    private double computeKeywordMatch(Document doc, Set<String> queryKeywords) {
        if (queryKeywords.isEmpty()) return 0.0;

        String content = ((doc.getTitle() != null ? doc.getTitle() + " " : "")
                + doc.getContent()).toLowerCase();

        int matchCount = 0;
        for (String keyword : queryKeywords) {
            String kw = keyword.toLowerCase();
            if (content.contains(kw)) {
                matchCount++;
                // Bonus for title matches
                if (doc.getTitle() != null && doc.getTitle().toLowerCase().contains(kw)) {
                    matchCount++;
                }
            }
        }

        // Normalize by number of unique query keywords
        return (double) matchCount / (queryKeywords.size() * 2);
    }

    private double computeLengthScore(Document doc) {
        int len = doc.getContent() != null ? doc.getContent().length() : 0;
        if (len == 0) return 0.0;

        if (len >= minContentLength && len <= maxContentLength) {
            // Optimal length: score = 1.0
            return 1.0;
        } else if (len < minContentLength) {
            // Too short: linear penalty
            return (double) len / minContentLength;
        } else {
            // Too long: gradual penalty
            double ratio = (double) maxContentLength / len;
            return Math.max(0.3, ratio);
        }
    }

    private Set<String> extractKeywords(String text) {
        if (text == null || text.isBlank()) return Set.of();
        return Arrays.stream(text.toLowerCase()
                        .replaceAll("[^a-z0-9\\s]", " ")
                        .trim()
                        .split("\\s+"))
                .filter(w -> w.length() > 2) // skip very short words
                .collect(Collectors.toSet());
    }

    private record ScoredDoc(Document document, double score) {}
}
