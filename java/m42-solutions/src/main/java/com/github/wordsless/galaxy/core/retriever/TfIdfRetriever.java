package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * TfIdfRetriever — TF-IDF based sparse retriever.
 *
 * <p>Computes term frequency and inverse document frequency scores from
 * an in-memory document store. Implements retrieve() by scoring documents
 * against the query using TF-IDF cosine similarity and returning the top-k.
 */
public class TfIdfRetriever implements Retriever {

    private static final Logger log = Logger.getLogger(TfIdfRetriever.class.getName());

    private final List<Document> indexedDocuments;
    private final int topK;

    /** Term -> document IDs containing the term */
    private Map<String, Set<Long>> invertedIndex;

    /** Document ID -> document */
    private Map<Long, Document> docMap;

    /** Document ID -> term frequency map */
    private Map<Long, Map<String, Integer>> docTermFreqs;

    /** Total number of documents */
    private int totalDocs;

    public TfIdfRetriever(List<Document> indexedDocuments, int topK) {
        this.indexedDocuments = indexedDocuments != null ? indexedDocuments : List.of();
        this.topK = Math.max(topK, 1);
        buildIndex();
    }

    public TfIdfRetriever(List<Document> indexedDocuments) {
        this(indexedDocuments, 10);
    }

    /**
     * Builds the TF-IDF index from the document list.
     */
    private void buildIndex() {
        invertedIndex = new HashMap<>();
        docMap = new HashMap<>();
        docTermFreqs = new HashMap<>();
        totalDocs = indexedDocuments.size();

        for (Document doc : indexedDocuments) {
            long docId = doc.getId();
            docMap.put(docId, doc);

            String content = (doc.getTitle() != null ? doc.getTitle() + " " : "") + doc.getContent();
            if (content.isBlank()) continue;

            String[] terms = tokenize(content);
            Map<String, Integer> tf = new HashMap<>();
            for (String term : terms) {
                tf.merge(term, 1, Integer::sum);
                invertedIndex.computeIfAbsent(term, k -> new HashSet<>()).add(docId);
            }
            docTermFreqs.put(docId, tf);
        }

        log.fine("TfIdfRetriever: indexed " + totalDocs + " documents, " + invertedIndex.size() + " unique terms");
    }

    @Override
    public List<Document> retrieve(Query query) {
        if (query == null || query.getText() == null || query.getText().isBlank()) {
            return List.of();
        }
        if (totalDocs == 0) return List.of();

        String[] queryTerms = tokenize(query.getText());
        if (queryTerms.length == 0) return List.of();

        // Score each document
        List<ScoredDoc> scored = new ArrayList<>();
        for (Document doc : indexedDocuments) {
            double score = computeTfIdfScore(doc.getId(), queryTerms);
            if (score > 0) {
                scored.add(new ScoredDoc(doc, score));
            }
        }

        // Sort descending by score, return top-k
        scored.sort((a, b) -> Double.compare(b.score, a.score));
        return scored.stream()
                .limit(topK)
                .map(sd -> sd.doc)
                .collect(Collectors.toList());
    }

    /**
     * Computes TF-IDF cosine similarity between a document and query terms.
     */
    private double computeTfIdfScore(long docId, String[] queryTerms) {
        Map<String, Integer> tf = docTermFreqs.get(docId);
        if (tf == null || tf.isEmpty()) return 0.0;

        double score = 0.0;
        for (String term : queryTerms) {
            int termFreq = tf.getOrDefault(term, 0);
            if (termFreq == 0) continue;

            double tfWeight = 1 + Math.log(termFreq);
            int docFreq = invertedIndex.getOrDefault(term, Set.of()).size();
            double idf = Math.log(1 + (double) totalDocs / (1 + docFreq));
            score += tfWeight * idf;
        }
        return score;
    }

    /**
     * Simple tokenizer: lowercases and splits on non-alphanumeric characters.
     */
    private static String[] tokenize(String text) {
        if (text == null || text.isBlank()) return new String[0];
        return text.toLowerCase()
                .replaceAll("[^a-z0-9\\s]", " ")
                .trim()
                .split("\\s+");
    }

    private record ScoredDoc(Document doc, double score) {}
}
