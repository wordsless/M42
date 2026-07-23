"""NERService interface — named entity recognition."""
from abc import ABC, abstractmethod

from .entity import Query, NER


class NERService(ABC):
    """Extracts named entities from query text."""

    @abstractmethod
    def extract(self, query: Query) -> list[NER]:
        ...
