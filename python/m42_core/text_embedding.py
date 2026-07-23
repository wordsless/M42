"""TextEmbeddingService interface — text vectorization."""
from abc import ABC, abstractmethod


class TextEmbeddingService(ABC):
    """Embeds text into dense vector representations."""

    @abstractmethod
    def embed(self, text: str) -> list[float]:
        ...

    @abstractmethod
    def embed_batch(self, texts: list[str]) -> list[list[float]]:
        ...
