"""TF-IDF Retrieval — term frequency-inverse document frequency retrieval."""
import math
from collections import defaultdict

from m42_core import Retriever, Query, Document


class TfIdfRetriever(Retriever):
    """TF-IDF based document retriever."""

    def __init__(self):
        self._documents: list[Document] = []
        self._doc_term_freqs: list[dict[str, int]] = []
        self._idf: dict[str, float] = {}
        self._num_docs: int = 0

    def index(self, documents: list[Document]):
        self._documents = documents
        self._num_docs = len(documents)
        self._doc_term_freqs = []
        doc_freqs: dict[str, int] = defaultdict(int)

        for doc in documents:
            tf: dict[str, int] = defaultdict(int)
            for term in doc.content.lower().split():
                tf[term] += 1
            self._doc_term_freqs.append(tf)
            for term in tf:
                doc_freqs[term] += 1

        self._idf = {
            term: math.log(self._num_docs / (df + 1)) + 1
            for term, df in doc_freqs.items()
        }

    def retrieve(self, query: Query) -> list[Document]:
        return self.retrieve_top_k(query, 10)

    def retrieve_top_k(self, query: Query, k: int) -> list[Document]:
        query_terms = query.text.lower().split()
        query_tf: dict[str, int] = defaultdict(int)
        for term in query_terms:
            query_tf[term] += 1

        scores: list[float] = [0.0] * self._num_docs
        for term, qtf in query_tf.items():
            if term not in self._idf:
                continue
            idf = self._idf[term]
            for doc_id, doc_tf in enumerate(self._doc_term_freqs):
                dtf = doc_tf.get(term, 0)
                if dtf > 0:
                    scores[doc_id] += (1 + math.log(dtf)) * idf * qtf

        ranked = sorted(
            [(i, s) for i, s in enumerate(scores) if s > 0],
            key=lambda x: x[1], reverse=True,
        )
        return [self._documents[i] for i, _ in ranked[:k]]
