"""Tests for M42 Core entity models."""
import pytest
from m42_core.entity import Document, Query, NER, Context, Conversation, ConversationType


class TestDocument:
    def test_create_document(self):
        doc = Document(id=1, title="Test", content="Hello World")
        assert doc.id == 1
        assert doc.title == "Test"
        assert doc.content == "Hello World"

    def test_document_str(self):
        doc = Document(id=1, title="Test", content="Hello")
        assert "1" in str(doc)
        assert "Test" in str(doc)
        assert "Hello" in str(doc)


class TestNER:
    def test_create_ner(self):
        ner = NER(text="Apple", entity="ORG", start=0, end=5)
        assert ner.text == "Apple"
        assert ner.entity == "ORG"
        assert ner.start == 0
        assert ner.end == 5


class TestQuery:
    def test_create_query(self):
        q = Query(text="What is RAG?")
        assert q.text == "What is RAG?"
        assert q.sn == 0
        assert q.ners == []
        assert q.topics == []

    def test_query_with_metadata(self):
        q = Query(text="test", sn=42, vector=[0.1, 0.2], topics=["ai", "nlp"])
        assert q.sn == 42
        assert q.vector == [0.1, 0.2]
        assert q.topics == ["ai", "nlp"]


class TestContext:
    def test_create_context(self):
        ctx = Context()
        assert ctx.raw_query is None
        assert ctx.conversations == []
        assert ctx.references == {}

    def test_context_with_query(self):
        ctx = Context(raw_query=Query(text="test"))
        assert ctx.raw_query.text == "test"

    def test_conversation_model(self):
        conv = Conversation(
            timestamp=1234567890,
            role="user",
            content="Hello",
            type=ConversationType.NORMAL,
        )
        assert conv.role == "user"
        assert conv.type == ConversationType.NORMAL
