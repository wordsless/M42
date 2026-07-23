"""ChatModelGenerateService interface — LLM text generation."""
from abc import ABC, abstractmethod

from .engine import GenerationParams


class ChatModelGenerateService(ABC):
    """Generates text responses using an LLM."""

    @abstractmethod
    def generate(self, prompt: str, params: GenerationParams | None = None) -> str:
        ...

    @abstractmethod
    def generate_with_messages(
        self, messages: list[dict[str, str]], params: GenerationParams | None = None
    ) -> str:
        ...
