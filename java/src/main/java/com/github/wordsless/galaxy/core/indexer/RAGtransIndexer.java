package com.github.wordsless.galaxy.core.indexer;

import com.github.wordsless.galaxy.core.entity.Document;

import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * RAGtransIndexer — RAGtrans-style document indexer.
 *
 * <p>Enhances documents by adding cross-document references and relationships.
 * Builds a document relationship graph and appends reference context to each
 * document's content for improved retrieval.
 */
public class RAGtransIndexer implements DocumentIndexer {

    private static final Logger log = Logger.getLogger(RAGtransIndexer.class.getName());

    /** Max cross-references per document */
    private final int maxReferences;

    /** Similarity threshold for linking documents (0.0 - 1.0) */
    private final double similarityThreshold;

    public RAGtransIndexer(int maxReferences, double similarityThreshold) {
        this.maxReferences = Math.max(maxReferences, 1);
        this.similarityThreshold = Math.max(0, Math.min(1, similarityThreshold));
    }

    public RAGtransIndexer() {
        this(5, 0.3);
    }

    @Override
    public List<Document> index(List<Document> documents) {
        if (documents == null || documents.isEmpty()) return List.of();

        // Build term frequency vectors for each document
        Map<Long, Map<String, Integer>> docVectors = new HashMap<>();
        for (Document doc : documents) {
            docVectors.put(doc.getId(), buildTermVector(doc));
        }

        // Compute similarity matrix and build cross-references
        Map<Long, List<Document>> crossRefs = new HashMap<>();
        for (Document doc : documents) {
            List<Document> refs = findReferences(doc, documents, docVectors);
            crossRefs.put(doc.getId(), refs);
        }

        // Enhance documents with cross-reference context
        List<Document> enhanced = new ArrayList<>();
        for (Document doc : documents) {
            List<Document> refs = crossRefs.getOrDefault(doc.getId(), List.of());
            String enhancedContent = buildEnhancedContent(doc, refs);
            enhanced.add(new Document(doc.getId(), doc.getTitle(), enhancedContent));
        }

        log.fine("RAGtransIndexer: enhanced " + enhanced.size() + " documents with cross-references");
        return enhanced;
    }

    /**
     * Builds a simple term frequency vector from document content.
     */
    private Map<String, Integer> buildTermVector(Document doc) {
        Map<String, Integer> tf = new HashMap<>();
        String text = (doc.getTitle() != null ? doc.getTitle() + " " : "") + doc.getContent();
        if (text.isBlank()) return tf;

        String[] terms = text.toLowerCase()
                .replaceAll("[^a-z0-9\\s]", " ")
                .trim()
                .split("\\s+");
        for (String term : terms) {
            if (term.length() > 2) { // skip very short terms
                tf.merge(term, 1, Integer::sum);
            }
        }
        return tf;
    }

    /**
     * Computes cosine similarity between two term vectors.
     */
    private double cosineSimilarity(Map<String, Integer> vecA, Map<String, Integer> vecB) {
        if (vecA.isEmpty() || vecB.isEmpty()) return 0.0;

        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;

        for (var entry : vecA.entrySet()) {
            double valA = entry.getValue();
            normA += valA * valA;
            Integer valB = vecB.get(entry.getKey());
            if (valB != null) {
                dotProduct += valA * valB;
            }
        }
        for (double val : vecB.values()) {
            normB += val * val;
        }

        if (normA == 0 || normB == 0) return 0.0;
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /**
     * Finds top-k most similar documents as cross-references.
     */
    private List<Document> findReferences(Document doc, List<Document> allDocs,
                                          Map<Long, Map<String, Integer>> docVectors) {
        Map<String, Integer> docVec = docVectors.get(doc.getId());
        if (docVec == null || docVec.isEmpty()) return List.of();

        List<ScoredDoc> scored = new ArrayList<>();
        for (Document other : allDocs) {
            if (other.getId() == doc.getId()) continue;
            Map<String, Integer> otherVec = docVectors.get(other.getId());
            if (otherVec == null || otherVec.isEmpty()) continue;

            double similarity = cosineSimilarity(docVec, otherVec);
            if (similarity >= similarityThreshold) {
                scored.add(new ScoredDoc(other, similarity));
            }
        }

        // Sort by similarity descending
        scored.sort((a, b) -> Double.compare(b.score, a.score));

        return scored.stream()
                .limit(maxReferences)
                .map(sd -> sd.doc)
                .collect(Collectors.toList());
    }

    private String buildEnhancedContent(Document doc, List<Document> references) {
        if (references.isEmpty()) return doc.getContent();

        StringBuilder sb = new StringBuilder();
        sb.append(doc.getContent());

        sb.append("\n\n[Cross References]\n");
        for (int i = 0; i < references.size(); i++) {
            Document ref = references.get(i);
            sb.append("[").append(i + 1).append("] ")
                    .append(ref.getTitle() != null ? ref.getTitle() : "(no title)")
                    .append(": ")
                    .append(truncate(ref.getContent(), 200))
                    .append("\n");
        }

        return sb.toString().trim();
    }

    private static String truncate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) return text != null ? text : "";
        return text.substring(0, maxLen) + "...";
    }

    private record ScoredDoc(Document doc, double score) {}
}
