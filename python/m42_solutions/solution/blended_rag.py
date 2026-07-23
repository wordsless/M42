"""BlendedRAG — multi-retriever adaptive weight fusion."""
from m42_core.entity import Query, Document
from m42_core.retriever import Retriever
from m42_core.chat_model import ChatModelGenerateService
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class BlendedRAG(AbstractRagSolution):
    """Fuses results from multiple retrievers with LLM-determined weights."""

    def __init__(self, retrievers: list[Retriever] | None = None, llm: ChatModelGenerateService | None = None):
        super().__init__(llm=llm)
        self._retrievers = retrievers or []

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        weights = self._determine_weights(query.text)
        all_docs: dict[int, tuple[Document, float]] = {}
        for retriever, weight in zip(self._retrievers, weights):
            docs = retriever.retrieve_top_k(query, 10)
            for rank, doc in enumerate(docs):
                score = weight * (1.0 / (rank + 1))
                if doc.id in all_docs:
                    d, s = all_docs[doc.id]
                    all_docs[doc.id] = (d, s + score)
                else:
                    all_docs[doc.id] = (doc, score)
        ranked = sorted(all_docs.values(), key=lambda x: x[1], reverse=True)
        top_docs = [doc for doc, _ in ranked[:10]]
        return self._generate(self._build_prompt(query.text, top_docs))

    def _determine_weights(self, text: str) -> list[float]:
        if not self._retrievers:
            return []
        n = len(self._retrievers)
        result = self._generate(
            f"Assign weights (0-1) to {n} retrievers for: {text}\n"
            f"Weights (comma-separated):"
        )
        try:
            weights = [float(w.strip()) for w in result.split(",")]
            total = sum(weights) or 1.0
            return [w / total for w in weights]
        except (ValueError, AttributeError):
            return [1.0 / n] * n
