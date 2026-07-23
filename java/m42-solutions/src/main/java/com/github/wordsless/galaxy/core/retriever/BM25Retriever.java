package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.vectordb.VectorDB;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * BM25Retriever — BM25 sparse retrieval via VectorDB.
 *
 * <p>Implements keyword-based sparse retrieval using the BM25 ranking function.
 * Delegates the actual search to the configured {@link VectorDB}, which handles
 * the inverted index and scoring logic.
 *
 * <p><b>Algorithm:</b> BM25 — a bag-of-words retrieval function that ranks documents
 * based on term frequency (TF) and inverse document frequency (IDF) with length
 * normalization, providing effective sparse retrieval for ad-hoc search.
 */
@Component
public class BM25Retriever implements Retriever {

    private final VectorDB vectorDB;

    /**
     * Constructs a BM25Retriever backed by the given VectorDB.
     *
     * @param vectorDB  the vector database that implements BM25 search
     */
    public BM25Retriever(VectorDB vectorDB) {
        this.vectorDB = vectorDB;
    }

    /**
     * Retrieves documents matching the query using BM25 sparse retrieval.
     *
     * @param query  the query to search for
     * @return a list of retrieved documents ranked by BM25 score
     */
    @Override
    public List<Document> retrieve(Query query) {
        if (query == null || query.getText() == null || query.getText().isBlank()) {
            return List.of();
        }
        return vectorDB.search(query.getText(), false);
    }
}
