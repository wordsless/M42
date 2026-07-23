"""SpladeEncoder interface — SPLADE sparse encoding."""
from abc import ABC, abstractmethod


class SpladeEncoder(ABC):
    """Encodes text into SPLADE sparse vectors."""

    @abstractmethod
    def encode(self, text: str) -> dict[int, float]:
        ...
