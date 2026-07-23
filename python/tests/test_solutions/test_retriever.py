"""Tests for M42 Solutions retrievers."""
import pytest
from m42_core.entity import Document, Query
from m42_solutions.retriever import (
    BM25Retriever, TfIdfRetriever, HybridRetriever,
)


SAMPLE_DOCS = [
    Document(id=1, title="RAG Intro", content="Retrieval Augmented Generation combines retrieval with LLMs"),
    Document(id=2, title="BM25", content="BM25 is a popular sparse retrieval algorithm based on TF-IDF"),
    Document(id=3, title="Python", content="Python is a programming language used for machine learning"),
    Document(id=4, title="Vector DB", content="Vector databases store embeddings for similarity search in RAG"),
    Document(id=5, title="LLM", content="Large Language Models generate text based on prompts and context"),
]


class TestBM25Retriever:
    def test_index_and_retrieve(self):
        retriever = BM25Retriever()
        retriever.index(SAMPLE_DOCS)
        results = retriever.retrieve_top_k(Query(text="retrieval algorithm"), k=3)
        assert len(results) > 0
        assert len(results) <= 3

    def test_empty_vocabulary(self):
        retriever = BM25Retriever()
        retriever.index(SAMPLE_DOCS)
        results = retriever.retrieve_top_k(Query(text="zzznonexistentzzz"), k=3)
        assert results == []

    def test_exact_match_ranks_highest(self):
        retriever = BM25Retriever()
        retriever.index(SAMPLE_DOCS)
        results = retriever.retrieve_top_k(Query(text="BM25 algorithm"), k=3)
        # Doc 2 (BM25) should be among top results
        assert any(doc.id == 2 for doc in results)


class TestTfIdfRetriever:
    def test_index_and_retrieve(self):
        retriever = TfIdfRetriever()
        retriever.index(SAMPLE_DOCS)
        results = retriever.retrieve_top_k(Query(text="language models"), k=3)
        assert len(results) > 0

    def test_empty_query(self):
        retriever = TfIdfRetriever()
        retriever.index(SAMPLE_DOCS)
        results = retriever.retrieve_top_k(Query(text=""), k=3)
        assert results == []


class TestHybridRetriever:
    def test_fusion_combines_results(self):
        bm25 = BM25Retriever()
        tfidf = TfIdfRetriever()
        bm25.index(SAMPLE_DOCS)
        tfidf.index(SAMPLE_DOCS)
        hybrid = HybridRetriever(retrievers=[bm25, tfidf], weights=[0.5, 0.5])
        results = hybrid.retrieve_top_k(Query(text="RAG retrieval"), k=5)
        assert len(results) > 0
