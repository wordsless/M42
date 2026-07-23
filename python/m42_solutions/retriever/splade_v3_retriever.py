"""SPLADE v3 Retriever — learnable sparse retrieval."""
from m42_core import Retriever, Query, Document, SpladeEncoder


class SpladeV3Retriever(Retriever):
    """SPLADE-based sparse retrieval with learnable term weights."""

    def __init__(self, encoder: SpladeEncoder | None = None):
        self._encoder = encoder
        self._documents: list[Document] = []
        self._doc_sparse_vectors: list[dict[int, float]] = []

    def index(self, documents: list[Document]):
        self._documents = documents
        if self._encoder:
            self._doc_sparse_vectors = [self._encoder.encode(d.content) for d in documents]

    def retrieve(self, query: Query) -> list[Document]:
        return self.retrieve_top_k(query, 10)

    def retrieve_top_k(self, query: Query, k: int) -> list[Document]:
        if not self._documents or not self._encoder:
            return []
        query_vec = self._encoder.encode(query.text)

        scores: list[float] = []
        for doc_vec in self._doc_sparse_vectors:
            score = sum(query_vec.get(tid, 0) * doc_vec.get(tid, 0)
                       for tid in set(query_vec) & set(doc_vec))
            scores.append(score)

        ranked = sorted(enumerate(scores), key=lambda x: x[1], reverse=True)
        return [self._documents[i] for i, _ in ranked[:k]]
