"""LLMCompressor — LLM-based document compression."""
from m42_core.compressor import Compressor
from m42_core.entity import Document
from m42_core.chat_model import ChatModelGenerateService


class LLMCompressor(Compressor):
    """Uses an LLM to merge/compress multiple documents into concise context."""

    def __init__(self, llm: ChatModelGenerateService):
        self._llm = llm

    def compress(self, documents: list[Document], query: str = "") -> list[Document]:
        if not documents:
            return []
        doc_text = "\n---\n".join(
            f"[{d.id}] {d.title}: {d.content}" for d in documents
        )
        prompt = (
            f"Summarize these documents into one concise passage. "
            f"Keep all key facts relevant to: {query}\n\n{doc_text}\n\nSummary:"
        )
        summary = self._llm.generate(prompt)
        return [Document(
            id=-1,
            title="Compressed Summary",
            content=summary,
        )]
