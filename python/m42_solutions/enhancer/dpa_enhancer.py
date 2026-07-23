"""DPAEnhancer — Dual Preference Alignment filtering and scoring."""
from m42_core.enhancer import RetrieverEnhancer
from m42_core.entity import Query, Document
from m42_core.chat_model import ChatModelGenerateService


class DPAEnhancer(RetrieverEnhancer):
    """Filters and scores documents using dual-preference alignment."""

    def __init__(self, llm: ChatModelGenerateService):
        self._llm = llm

    def enhance(self, query: Query, documents: list[Document]) -> tuple[Query, list[Document]]:
        if not documents:
            return query, documents

        # Score each document on two dimensions: informativeness and conciseness
        scored: list[tuple[Document, float]] = []
        for doc in documents:
            info_score = self._score_informativeness(query.text, doc)
            conc_score = self._score_conciseness(doc)
            combined = (info_score + conc_score) / 2.0
            scored.append((doc, combined))
        scored.sort(key=lambda x: x[1], reverse=True)
        return query, [doc for doc, _ in scored]

    def _score_informativeness(self, query: str, doc: Document) -> float:
        result = self._llm.generate(
            f"Informativeness (0-10) for '{query}':\n{doc.content[:200]}\nScore:"
        )
        try:
            return float(result.strip()) / 10.0
        except (ValueError, TypeError):
            return 0.5

    def _score_conciseness(self, doc: Document) -> float:
        # Heuristic: moderate length is preferred
        length = len(doc.content.split())
        if length < 20:
            return 0.3
        elif length < 300:
            return 1.0
        elif length < 600:
            return 0.7
        else:
            return 0.4
