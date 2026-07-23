"""ModelReranker — LLM-based per-document scoring (0-10) then descending sort."""
from m42_core.reranker import Reranker
from m42_core.entity import Query, Document
from m42_core.chat_model import ChatModelGenerateService


class ModelReranker(Reranker):
    """Uses an LLM to score each document's relevance, then re-ranks."""

    def __init__(self, llm: ChatModelGenerateService):
        self._llm = llm

    def rerank(self, query: Query, documents: list[Document]) -> list[Document]:
        if not documents:
            return []
        scored: list[tuple[Document, float]] = []
        for doc in documents:
            score = self._score(query.text, doc)
            scored.append((doc, score))
        scored.sort(key=lambda x: x[1], reverse=True)
        return [doc for doc, _ in scored]

    def _score(self, query: str, doc: Document) -> float:
        result = self._llm.generate(
            f"Rate relevance (0-10) for '{query}':\n{doc.content[:200]}\nRating:"
        )
        try:
            return float(result.strip()) / 10.0
        except (ValueError, TypeError):
            return 0.5
