"""Tests for M42 Solutions RAG implementations."""
import pytest
from unittest.mock import Mock, MagicMock
from m42_core.entity import Query, Document
from m42_solutions.solution import NaiveRAG, AdaptiveRAG


SAMPLE_DOCS = [
    Document(id=1, title="RAG", content="RAG stands for Retrieval Augmented Generation"),
    Document(id=2, title="LLM", content="LLMs are large language models"),
]


class TestNaiveRAG:
    def test_answer_with_mocks(self):
        mock_retriever = Mock()
        mock_retriever.retrieve_top_k.return_value = SAMPLE_DOCS
        mock_llm = Mock()
        mock_llm.generate.return_value = "RAG is Retrieval Augmented Generation."

        rag = NaiveRAG(retriever=mock_retriever, llm=mock_llm)
        answer = rag.answer("What is RAG?")
        assert answer == "RAG is Retrieval Augmented Generation."
        mock_retriever.retrieve_top_k.assert_called_once()
        mock_llm.generate.assert_called_once()

    def test_answer_with_query_object(self):
        mock_retriever = Mock()
        mock_retriever.retrieve_top_k.return_value = SAMPLE_DOCS
        mock_llm = Mock()
        mock_llm.generate.return_value = "answer"

        rag = NaiveRAG(retriever=mock_retriever, llm=mock_llm)
        answer = rag.answer(Query(text="What is RAG?"))
        assert answer == "answer"

    def test_retrieve_fails_without_retriever(self):
        rag = NaiveRAG()
        with pytest.raises(RuntimeError, match="No retriever"):
            rag._retrieve(Query(text="test"))

    def test_generate_fails_without_llm(self):
        rag = NaiveRAG()
        with pytest.raises(RuntimeError, match="No LLM"):
            rag._generate("prompt")


class TestAdaptiveRAG:
    def test_simple_query_retrieves_once(self):
        mock_retriever = Mock()
        mock_retriever.retrieve_top_k.return_value = SAMPLE_DOCS
        mock_llm = Mock()
        # First call: complexity assessment → "simple"
        # Second call: generate answer
        mock_llm.generate.side_effect = ["simple", "The answer is RAG."]

        rag = AdaptiveRAG(retriever=mock_retriever, llm=mock_llm)
        answer = rag.answer("What is RAG?")
        assert answer == "The answer is RAG."
        # Should only call retrieve_top_k once for simple queries
        assert mock_retriever.retrieve_top_k.call_count == 1
