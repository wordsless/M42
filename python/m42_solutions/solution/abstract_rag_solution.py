"""AbstractRagSolution — base class for all RAG solutions.

Mirrors the Java AbstractRagSolution: holds a StateMachine,
retrieves documents via a Retriever, and produces answers via an LLM.
"""
from abc import ABC, abstractmethod

from m42_core import StateMachine, Query, Document, Context, GenerationParams
from m42_core.retriever import Retriever
from m42_core.chat_model import ChatModelGenerateService


class AbstractRagSolution(ABC):
    """Base class for all RAG solution implementations."""

    def __init__(
        self,
        retriever: Retriever | None = None,
        llm: ChatModelGenerateService | None = None,
    ):
        self._retriever = retriever
        self._llm = llm
        self._state_machine = StateMachine()

    @abstractmethod
    def answer(self, query_text: str | Query) -> str:
        """Execute the RAG pipeline and return an answer."""
        ...

    @property
    def retriever(self) -> Retriever | None:
        return self._retriever

    @retriever.setter
    def retriever(self, r: Retriever):
        self._retriever = r

    @property
    def llm(self) -> ChatModelGenerateService | None:
        return self._llm

    @llm.setter
    def llm(self, l: ChatModelGenerateService):
        self._llm = l

    @property
    def state_machine(self) -> StateMachine:
        return self._state_machine

    def _retrieve(self, query: Query, top_k: int = 5) -> list[Document]:
        if self._retriever is None:
            raise RuntimeError("No retriever configured")
        return self._retriever.retrieve_top_k(query, top_k)

    def _generate(self, prompt: str, params: GenerationParams | None = None) -> str:
        if self._llm is None:
            raise RuntimeError("No LLM configured")
        return self._llm.generate(prompt, params or GenerationParams())

    def _build_prompt(self, query: str, documents: list[Document]) -> str:
        doc_text = "\n\n".join(
            f"[{d.id}] {d.title}\n{d.content}" for d in documents
        )
        return (
            f"Answer the question based on the following documents.\n\n"
            f"Documents:\n{doc_text}\n\n"
            f"Question: {query}\nAnswer:"
        )
