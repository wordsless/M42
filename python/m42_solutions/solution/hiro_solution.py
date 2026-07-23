"""HIROSolution — Hierarchical coarse-to-fine retrieval."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class HIROSolution(AbstractRagSolution):
    """Hierarchical retrieval: coarse filtering → fine-grained re-ranking."""

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        # Coarse retrieval
        coarse_docs = self._retrieve(query, top_k=20)
        # Fine-grained re-ranking with LLM
        fine_docs = self._fine_rerank(query.text, coarse_docs)
        return self._generate(self._build_prompt(query.text, fine_docs))

    def _fine_rerank(self, query: str, docs: list[Document]) -> list[Document]:
        if not docs:
            return []
        doc_list = "\n".join(
            f"[{i}] {d.title}: {d.content[:100]}" for i, d in enumerate(docs)
        )
        result = self._generate(
            f"Select the top 5 most relevant documents for: {query}\n"
            f"Documents:\n{doc_list}\n"
            f"Output indices (comma-separated):"
        )
        try:
            indices = [int(i.strip()) for i in result.split(",")]
            return [docs[i] for i in indices if 0 <= i < len(docs)][:5]
        except (ValueError, IndexError):
            return docs[:5]
