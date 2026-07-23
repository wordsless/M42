from abc import ABC, abstractmethod


class ChatModelRequestTemplate(ABC):
    """Template for building LLM chat requests."""

    @abstractmethod
    def build_system_message(self, context: dict | None = None) -> str:
        ...

    @abstractmethod
    def build_user_message(self, query: str, documents: list[str] | None = None) -> str:
        ...
