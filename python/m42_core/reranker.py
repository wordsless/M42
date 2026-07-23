"""Reranker interface — reorders retrieved documents."""
from abc import ABC, abstractmethod

from .entity import Query, Document


class Reranker(ABC):
    """Re-ranks a list of documents for improved relevance."""

    @abstractmethod
    def rerank(self, query: Query, documents: list[Document]) -> list[Document]:
        ...
