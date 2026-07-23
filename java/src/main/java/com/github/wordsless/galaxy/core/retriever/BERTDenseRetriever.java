package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.vectordb.VectorDB;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * BERTDenseRetriever — BERT-based dense retriever unifying DPR, ColBERT, Contriever, and BGE retrieval behaviors.
 *
 * <p>Delegates dense text search to the configured {@link VectorDB#search(String, boolean)} with
 * dense mode enabled. The VectorDB implementation handles embedding internally via
 * {@link com.github.wordsless.galaxy.core.TextEmbeddingService}.
 *
 * <p><b>Supported retrieval paradigms:</b>
 * <ul>
 *   <li><b>DPR</b> — Dual-encoder architecture: query and document encoded separately</li>
 *   <li><b>ColBERT</b> — Late interaction with token-level similarity matching</li>
 *   <li><b>Contriever</b> — Contrastive learning encoder; same encoder for query and doc</li>
 *   <li><b>BGE</b> — Unified vector representation with instruction-optimized encoding</li>
 * </ul>
 *
 * <p><b>Mode differentiation:</b> All modes currently use the same dense text search
 * ({@code vectorDB.search(queryText, true)}). BGE applies an instruction prefix before
 * passing the query text. Future versions may differentiate embedding strategies further.
 */
@Component
public class BERTDenseRetriever implements Retriever {

    private final VectorDB vectorDB;
    private final String mode;

    /**
     * Supported dense retrieval modes.
     */
    public enum Mode {
        DPR,
        COLBERT,
        CONTRIEVER,
        BGE
    }

    public BERTDenseRetriever(
            VectorDB vectorDB,
            @Value("${bert.retriever.mode:CONTRIEVER}") String mode) {
        this.vectorDB = vectorDB;
        this.mode = mode != null ? mode.toUpperCase() : "CONTRIEVER";
    }

    @Override
    public List<Document> retrieve(Query query) {
        if (query == null || query.getText() == null || query.getText().isBlank()) return List.of();
        return retrieve(query.getText());
    }

    public List<Document> retrieve(String queryText) {
        if (queryText == null || queryText.isBlank()) return List.of();

        return switch (mode) {
            case "BGE" -> retrieveBGE(queryText);
            default -> retrieveDefault(queryText);
        };
    }

    /**
     * DPR / ColBERT / Contriever: standard dense text search via VectorDB.
     */
    private List<Document> retrieveDefault(String queryText) {
        return vectorDB.search(queryText, true);
    }

    /**
     * BGE: apply instruction prefix before encoding, then dense text search.
     */
    private List<Document> retrieveBGE(String queryText) {
        String instruction = "Represent this query for searching relevant passages: ";
        return vectorDB.search(instruction + queryText, true);
    }

    public String getMode() { return mode; }
}
