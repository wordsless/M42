"""AAREnhancer — Adaptive Query Adjustment and Retrieval Enhancement."""
from m42_core.enhancer import RetrieverEnhancer
from m42_core.entity import Query, Document
from m42_core.chat_model import ChatModelGenerateService


class AAREnhancer(RetrieverEnhancer):
    """Adaptively adjusts the query to improve retrieval quality."""

    def __init__(self, llm: ChatModelGenerateService):
        self._llm = llm

    def enhance(self, query: Query, documents: list[Document]) -> tuple[Query, list[Document]]:
        if not documents:
            # Expand query for better retrieval
            expanded = self._llm.generate(
                f"Expand this query with synonyms and related terms: {query.text}"
            )
            return Query(text=expanded.strip()), documents

        # Filter documents by relevance
        filtered = []
        for doc in documents:
            if self._is_relevant(query.text, doc):
                filtered.append(doc)
        return query, filtered if filtered else documents

    def _is_relevant(self, query: str, doc: Document) -> bool:
        result = self._llm.generate(
            f"Is this doc relevant to '{query}'? Reply yes/no.\n{doc.content[:200]}"
        )
        return "yes" in result.strip().lower()
