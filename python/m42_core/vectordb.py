"""VectorDB interface — vector database operations."""
from abc import ABC, abstractmethod

from .entity import Document


class VectorDB(ABC):
    """Abstraction over vector database operations."""

    @abstractmethod
    def search(self, vector: list[float], top_k: int = 10) -> list[Document]:
        ...

    @abstractmethod
    def insert(self, documents: list[Document], vectors: list[list[float]]):
        ...

    @abstractmethod
    def delete(self, ids: list[int]):
        ...
