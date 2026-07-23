"""Retriever interface — the core abstraction for document retrieval."""
from abc import ABC, abstractmethod

from .entity import Query, Document


class Retriever(ABC):
    """Retrieves documents relevant to a given query."""

    @abstractmethod
    def retrieve(self, query: Query) -> list[Document]:
        ...

    @abstractmethod
    def retrieve_top_k(self, query: Query, k: int) -> list[Document]:
        ...
