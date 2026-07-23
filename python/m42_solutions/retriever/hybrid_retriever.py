"""Hybrid Retriever — combines dense and sparse retrieval."""
from m42_core import Retriever, Query, Document


class HybridRetriever(Retriever):
    """Weighted fusion of multiple retrievers."""

    def __init__(self, retrievers: list[Retriever], weights: list[float] | None = None):
        self._retrievers = retrievers
        self._weights = weights or [1.0 / len(retrievers)] * len(retrievers)

    def retrieve(self, query: Query) -> list[Document]:
        return self.retrieve_top_k(query, 10)

    def retrieve_top_k(self, query: Query, k: int) -> list[Document]:
        all_docs: dict[int, tuple[Document, float]] = {}
        for retriever, weight in zip(self._retrievers, self._weights):
            docs = retriever.retrieve_top_k(query, k)
            for rank, doc in enumerate(docs):
                score = weight * (1.0 / (rank + 1))
                if doc.id in all_docs:
                    _, existing_score = all_docs[doc.id]
                    all_docs[doc.id] = (doc, existing_score + score)
                else:
                    all_docs[doc.id] = (doc, score)

        ranked = sorted(all_docs.values(), key=lambda x: x[1], reverse=True)
        return [doc for doc, _ in ranked[:k]]
