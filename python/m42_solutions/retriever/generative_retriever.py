"""Generative Retriever — ListGR/PAG/MVDR-GR style retrieval."""
from m42_core import Retriever, Query, Document
from m42_core.chat_model import ChatModelGenerateService
from m42_core.engine import GenerationParams


class GenerativeRetriever(Retriever):
    """Generates document identifiers directly via LLM, then resolves to documents."""

    def __init__(self, llm: ChatModelGenerateService, doc_map: dict[str, Document] | None = None):
        self._llm = llm
        self._doc_map = doc_map or {}

    def index(self, documents: list[Document]):
        self._doc_map = {str(doc.id): doc for doc in documents}

    def retrieve(self, query: Query) -> list[Document]:
        return self.retrieve_top_k(query, 10)

    def retrieve_top_k(self, query: Query, k: int) -> list[Document]:
        prompt = (
            f"Given the query, list up to {k} most relevant document IDs.\n"
            f"Query: {query.text}\n"
            f"Available document IDs: {list(self._doc_map.keys())}\n"
            f"Respond with comma-separated IDs only."
        )
        response = self._llm.generate(prompt)
        ids = [id_str.strip() for id_str in response.split(",")]
        return [doc for id_str in ids if id_str in self._doc_map
                for doc in [self._doc_map[id_str]]]
