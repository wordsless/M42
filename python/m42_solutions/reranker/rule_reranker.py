"""RuleReranker — heuristic re-ranking (position, keyword match, length)."""
from m42_core.reranker import Reranker
from m42_core.entity import Query, Document


class RuleReranker(Reranker):
    """Re-ranks using heuristic rules: position boost, keyword overlap, length penalty."""

    def rerank(self, query: Query, documents: list[Document]) -> list[Document]:
        if not documents:
            return []
        query_terms = set(query.text.lower().split())
        scored: list[tuple[Document, float]] = []
        for rank, doc in enumerate(documents):
            score = 0.0
            # Position boost (earlier docs get higher base)
            score += 1.0 / (rank + 1)
            # Keyword match
            doc_terms = set(doc.content.lower().split())
            overlap = len(query_terms & doc_terms)
            score += overlap * 0.1
            # Length penalty (prefer moderate length)
            doc_len = len(doc.content.split())
            if 50 <= doc_len <= 500:
                score += 0.2
            scored.append((doc, score))
        scored.sort(key=lambda x: x[1], reverse=True)
        return [doc for doc, _ in scored]
