"""HyDE Retriever — Hypothetical Document Embeddings."""
from __future__ import annotations

from m42_core import Retriever, Query, Document
from m42_core.chat_model import ChatModelGenerateService


class HyDRetriever(Retriever):
    """Generates a hypothetical document, then retrieves via embedding similarity."""

    def __init__(self, llm: ChatModelGenerateService, embedding_model: str = "text-embedding-3-small"):
        self._llm = llm
        self._embedding_model = embedding_model
        self._documents: list[Document] = []
        self._doc_vectors: list = []
        self._embedder = None

    def index(self, documents: list[Document]):
        self._documents = documents

    def _get_embedding(self, text: str):
        import numpy as np
        if self._embedder is None:
            from langchain_openai import OpenAIEmbeddings
            self._embedder = OpenAIEmbeddings(model=self._embedding_model)
        return np.array(self._embedder.embed_query(text))

    def retrieve(self, query: Query) -> list[Document]:
        return self.retrieve_top_k(query, 10)

    def retrieve_top_k(self, query: Query, k: int) -> list[Document]:
        import numpy as np
        # Step 1: Generate hypothetical document
        hypo = self._llm.generate(
            f"Write a passage that answers the following question:\n{query.text}\n\nPassage:"
        )
        # Step 2: Embed hypothetical document and search
        hypo_vec = self._get_embedding(hypo)

        if not self._doc_vectors:
            self._doc_vectors = [self._get_embedding(d.content) for d in self._documents]

        scores = [
            float(np.dot(hypo_vec, doc_vec) /
                  (np.linalg.norm(hypo_vec) * np.linalg.norm(doc_vec)))
            for doc_vec in self._doc_vectors
        ]
        ranked = sorted(enumerate(scores), key=lambda x: x[1], reverse=True)
        return [self._documents[i] for i, _ in ranked[:k]]
