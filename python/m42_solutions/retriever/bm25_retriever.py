"""BM25 Retrieval — classic sparse keyword retrieval."""
import math
from collections import defaultdict

from m42_core import Retriever, Query, Document


class BM25Retriever(Retriever):
    """Sparse keyword retriever using BM25 scoring."""

    def __init__(self, k1: float = 1.5, b: float = 0.75):
        self._k1 = k1
        self._b = b
        self._documents: list[Document] = []
        self._doc_lengths: list[int] = []
        self._avg_doc_length: float = 0.0
        self._inverted_index: dict[str, dict[int, int]] = defaultdict(dict)
        self._doc_freqs: dict[str, int] = defaultdict(int)
        self._num_docs: int = 0

    def index(self, documents: list[Document]):
        self._documents = documents
        self._num_docs = len(documents)
        self._doc_lengths = [len(d.content.split()) for d in documents]
        self._avg_doc_length = sum(self._doc_lengths) / max(self._num_docs, 1)
        self._inverted_index.clear()
        self._doc_freqs.clear()

        for doc_id, doc in enumerate(documents):
            term_freqs: dict[str, int] = defaultdict(int)
            for term in doc.content.lower().split():
                term_freqs[term] += 1
            for term, freq in term_freqs.items():
                self._inverted_index[term][doc_id] = freq
                self._doc_freqs[term] += 1

    def retrieve(self, query: Query) -> list[Document]:
        return self.retrieve_top_k(query, 10)

    def retrieve_top_k(self, query: Query, k: int) -> list[Document]:
        query_terms = query.text.lower().split()
        scores: list[float] = [0.0] * self._num_docs

        for term in query_terms:
            df = self._doc_freqs.get(term, 0)
            if df == 0:
                continue
            idf = math.log((self._num_docs - df + 0.5) / (df + 0.5) + 1.0)
            for doc_id, tf in self._inverted_index[term].items():
                doc_len = self._doc_lengths[doc_id]
                numerator = tf * (self._k1 + 1)
                denominator = tf + self._k1 * (1 - self._b + self._b * doc_len / self._avg_doc_length)
                scores[doc_id] += idf * numerator / denominator

        ranked = sorted(
            [(i, s) for i, s in enumerate(scores) if s > 0],
            key=lambda x: x[1], reverse=True
        )
        return [self._documents[i] for i, _ in ranked[:k]]
