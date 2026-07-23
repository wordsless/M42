"""Compressor interface — compresses retrieved documents."""
from abc import ABC, abstractmethod

from .entity import Document


class Compressor(ABC):
    """Compresses a list of documents into a smaller, more focused set."""

    @abstractmethod
    def compress(self, documents: list[Document], query: str = "") -> list[Document]:
        ...
