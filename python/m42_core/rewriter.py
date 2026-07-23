"""QueryRewriter interface — rewrites queries for better retrieval."""
from abc import ABC, abstractmethod

from .entity import Query


class QueryRewriter(ABC):
    """Rewrites a query to improve retrieval coverage or precision."""

    @abstractmethod
    def rewrite(self, query: Query) -> list[Query]:
        ...
