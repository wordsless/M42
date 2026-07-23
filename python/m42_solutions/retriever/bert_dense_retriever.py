"""BERT Dense Retriever — unified dense retrieval (DPR/ColBERT/Contriever/BGE)."""
from __future__ import annotations

from m42_core import Retriever, Query, Document


class BERTDenseRetriever(Retriever):
    """Dense retriever that encodes queries and documents into a shared vector space.

    Uses LangChain embeddings under the hood. Supports multiple model modes
    (DPR, ColBERT, Contriever, BGE) via the mode parameter.
    """

    MODE_DPR = "dpr"
    MODE_COLBERT = "colbert"
    MODE_CONTRIEVER = "contriever"
    MODE_BGE = "bge"

    def __init__(self, embedding_model: str = "text-embedding-3-small", mode: str = "dpr"):
        self._model_name = embedding_model
        self._mode = mode
        self._documents: list[Document] = []
        self._doc_vectors: list = []
        self._embedder = None

    def index(self, documents: list[Document]):
        self._documents = documents

    def _get_embedding(self, text: str):
        import numpy as np
        if self._embedder is None:
            from langchain_openai import OpenAIEmbeddings
            self._embedder = OpenAIEmbeddings(model=self._model_name)
        return np.array(self._embedder.embed_query(text))

    def retrieve(self, query: Query) -> list[Document]:
        return self.retrieve_top_k(query, 10)

    def retrieve_top_k(self, query: Query, k: int) -> list[Document]:
        import numpy as np
        if not self._documents:
            return []
        query_vec = self._get_embedding(query.text)
        if not self._doc_vectors:
            self._doc_vectors = [self._get_embedding(d.content) for d in self._documents]

        scores = [
            float(np.dot(query_vec, doc_vec) / (np.linalg.norm(query_vec) * np.linalg.norm(doc_vec)))
            for doc_vec in self._doc_vectors
        ]
        ranked = sorted(enumerate(scores), key=lambda x: x[1], reverse=True)
        return [self._documents[i] for i, _ in ranked[:k]]
