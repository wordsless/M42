"""Tests for M42 Solutions rerankers."""
from m42_core.entity import Document, Query
from m42_solutions.reranker import RuleReranker


SAMPLE_DOCS = [
    Document(id=1, title="A", content="This is about machine learning"),
    Document(id=2, title="B", content="Machine learning and deep neural networks"),
    Document(id=3, title="C", content="This is about cooking recipes"),
]


class TestRuleReranker:
    def test_rerank_returns_all_documents(self):
        reranker = RuleReranker()
        result = reranker.rerank(Query(text="machine learning"), SAMPLE_DOCS)
        assert len(result) == len(SAMPLE_DOCS)

    def test_relevant_docs_ranked_higher(self):
        reranker = RuleReranker()
        result = reranker.rerank(Query(text="machine learning"), SAMPLE_DOCS)
        # Docs 1 and 2 should rank above doc 3 (cooking is irrelevant)
        top_ids = [doc.id for doc in result[:2]]
        assert all(doc_id in (1, 2) for doc_id in top_ids)

    def test_empty_list(self):
        reranker = RuleReranker()
        result = reranker.rerank(Query(text="test"), [])
        assert result == []
