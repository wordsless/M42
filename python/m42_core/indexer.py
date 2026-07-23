"""DocumentIndexer interface — indexes documents for retrieval."""
from abc import ABC, abstractmethod

from .entity import Document


class DocumentIndexer(ABC):
    """Indexes documents into a searchable structure."""

    @abstractmethod
    def index(self, documents: list[Document]):
        ...
