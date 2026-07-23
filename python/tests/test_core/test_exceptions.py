"""Tests for M42 Core custom exceptions."""
import pytest
from m42_core.exception import (
    ChatModelInvokerError,
    EmbeddingError,
    NamedEntityRecognizeError,
    PromptBuildError,
    RetrievalStrategyScheduleError,
    UnableMeetRequirementsPromptError,
)


class TestExceptions:
    def test_chat_model_invoker_error(self):
        with pytest.raises(ChatModelInvokerError):
            raise ChatModelInvokerError("LLM failed")

    def test_embedding_error(self):
        with pytest.raises(EmbeddingError):
            raise EmbeddingError("embedding failed")

    def test_named_entity_recognize_error(self):
        with pytest.raises(NamedEntityRecognizeError):
            raise NamedEntityRecognizeError("NER failed")

    def test_prompt_build_error(self):
        with pytest.raises(PromptBuildError):
            raise PromptBuildError("prompt failed")

    def test_exceptions_are_exception_subclass(self):
        excs = [
            ChatModelInvokerError, EmbeddingError, NamedEntityRecognizeError,
            PromptBuildError, RetrievalStrategyScheduleError, UnableMeetRequirementsPromptError,
        ]
        for exc_cls in excs:
            assert issubclass(exc_cls, Exception)
