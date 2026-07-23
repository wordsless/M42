"""BertGenerateService interface — BERT-based generation."""
from abc import ABC, abstractmethod


class BertGenerateService(ABC):
    """Generates embeddings using BERT-family models."""

    @abstractmethod
    def generate(self, text: str) -> list[float]:
        ...
