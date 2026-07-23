package com.github.wordsless.galaxy.core.vectordb;

import com.github.wordsless.galaxy.core.entity.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Contract test for {@link VectorDB} implementations.
 *
 * <p>Subclass this test and provide a concrete {@link VectorDB} instance
 * via {@link #createVectorDB()} to verify the implementation meets the interface contract.
 */
public abstract class VectorDBContractTest {

    protected abstract VectorDB createVectorDB();

    @Test
    @DisplayName("should save and search dense vector")
    void saveAndSearchDense() {
        VectorDB db = createVectorDB();
        float[] vector = {0.1f, 0.2f, 0.3f, 0.4f};

        Long id = db.save(vector);
        assertThat(id).isNotNull().isPositive();

        List<Document> results = db.search(vector);
        assertThat(results).isNotNull();
    }

    @Test
    @DisplayName("should save and search sparse vector")
    void saveAndSearchSparse() {
        VectorDB db = createVectorDB();
        SortedMap<Long, Float> sparse = new TreeMap<>();
        sparse.put(1L, 0.5f);
        sparse.put(100L, 0.8f);

        Long id = db.save(sparse);
        assertThat(id).isNotNull().isPositive();

        List<Document> results = db.search(sparse);
        assertThat(results).isNotNull();
    }

    @Test
    @DisplayName("should search by text in dense mode")
    void searchByTextDense() {
        VectorDB db = createVectorDB();
        List<Document> results = db.search("test query", true);
        assertThat(results).isNotNull();
    }

    @Test
    @DisplayName("should search by text in sparse mode")
    void searchByTextSparse() {
        VectorDB db = createVectorDB();
        List<Document> results = db.search("test query", false);
        assertThat(results).isNotNull();
    }
}
