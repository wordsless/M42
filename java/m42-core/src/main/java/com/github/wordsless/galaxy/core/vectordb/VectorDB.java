/*
 * MIT License
 *
 * Copyright (c) ${YEAR} Qiang Li (李强)
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package com.github.wordsless.galaxy.core.vectordb;

import com.github.wordsless.galaxy.core.entity.Document;

import java.util.List;
import java.util.SortedMap;

/**
 * VectorDB — Interface for vector database operations.
 *
 * <p>Defines the contract for vector storage and retrieval. Implementations
 * may use different backends (e.g., Milvus, FAISS, Pinecone) to provide
 * approximate nearest neighbor (ANN) search capabilities. Supports both
 * dense and sparse (BM25-style) vector representations.
 *
 * <p><b>Core operations:</b>
 * <ul>
 *   <li>{@link #save(float[])} — Store a dense vector and return its generated ID</li>
 *   <li>{@link #save(SortedMap)} — Store a sparse vector and return its generated ID</li>
 *   <li>{@link #search(float[])} — Search by a dense query vector</li>
 *   <li>{@link #search(SortedMap)} — Search by a sparse query vector</li>
 *   <li>{@link #search(String,boolean)} — Search text with dense/sparse mode selection</li>
 * </ul>
 */
public interface VectorDB {

    /**
     * Saves a vector to the database.
     *
     * @param vectorIndex  the float array representing the vector to store
     * @return the auto-generated primary key ID
     */
    Long save(float[] vectorIndex);

    /**
     * Saves a sparse vector to the database.
     *
     * <p>Sparse vectors are typically used for keyword-based (e.g., BM25) or
     * SPLADE-style retrieval, where only a subset of dimensions are non-zero.
     *
     * @param sparseVector  the sparse vector as a sorted map of dimension index to weight
     * @return the auto-generated primary key ID
     */
    Long save(SortedMap<Long, Float> sparseVector);

    /**
     * Searches for the most similar vectors to the given query vector.
     *
     * @param vectorIndex  the query float vector (dense)
     * @return a list of matching documents sorted by similarity
     */
    List<Document> search(float[] vectorIndex);

    /**
     * Searches for the most similar documents using a sparse query vector.
     *
     * <p>Used for keyword or hybrid retrieval where the query is represented
     * as a sparse term-weight mapping (e.g., BM25 or SPLADE).
     *
     * @param sparseVector  the sparse query vector as a sorted map of dimension index to weight
     * @return a list of matching documents sorted by relevance
     */
    List<Document> search(SortedMap<Long, Float> sparseVector);

    /**
     * Searches for documents by query text, selecting dense or sparse retrieval.
     *
     * <p>When {@code dense} is {@code true}, the query text is embedded into a dense vector
     * for ANN search. When {@code false}, the text is used for sparse keyword-style search.
     *
     * @param query  the query text
     * @param dense  {@code true} for dense vector search, {@code false} for sparse search
     * @return a list of matching documents sorted by similarity or relevance
     */
    List<Document> search(String query, boolean dense);


}
