"""RetrieverEnhancer interface — enhances retrieval results."""
from abc import ABC, abstractmethod

from .entity import Query, Document


class RetrieverEnhancer(ABC):
    """Enhances retrieval by adjusting queries or filtering results."""

    @abstractmethod
    def enhance(self, query: Query, documents: list[Document]) -> tuple[Query, list[Document]]:
        ...
