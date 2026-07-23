"""Tests for M42 Solutions rewriters."""
from unittest.mock import Mock
from m42_core.entity import Query
from m42_solutions.rewriter import RaFeRewriter, RQRewriter, QOQARewriter


class TestRaFeRewriter:
    def test_rewrite_generates_variants(self):
        mock_llm = Mock()
        mock_llm.generate.return_value = "variant 1\nvariant 2\nvariant 3"
        rewriter = RaFeRewriter(llm=mock_llm, num_variants=3)
        result = rewriter.rewrite(Query(text="What is RAG?"))
        assert len(result) == 3
        assert all(isinstance(q, Query) for q in result)

    def test_fewer_variants_than_requested(self):
        mock_llm = Mock()
        mock_llm.generate.return_value = "variant 1"
        rewriter = RaFeRewriter(llm=mock_llm, num_variants=3)
        result = rewriter.rewrite(Query(text="test"))
        assert len(result) == 1


class TestRQRewriter:
    def test_simple_strategy(self):
        mock_llm = Mock()
        mock_llm.generate.return_value = "Refined question"
        rewriter = RQRewriter(llm=mock_llm, strategy="simple")
        result = rewriter.rewrite(Query(text="test"))
        assert len(result) == 1

    def test_parallel_strategy(self):
        mock_llm = Mock()
        mock_llm.generate.return_value = "q1\nq2\nq3"
        rewriter = RQRewriter(llm=mock_llm, strategy="parallel")
        result = rewriter.rewrite(Query(text="test"))
        assert len(result) == 3


class TestQOQARewriter:
    def test_generates_multi_perspective(self):
        mock_llm = Mock()
        mock_llm.generate.return_value = "angle 1\nangle 2\nangle 3"
        rewriter = QOQARewriter(llm=mock_llm, num_perspectives=3)
        result = rewriter.rewrite(Query(text="What is AI?"))
        assert len(result) == 3
