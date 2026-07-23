"""CtrlARAG — confidence scoring with low-confidence re-retrieval."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class CtrlARAG(AbstractRagSolution):
    """Confidence-based retrieval control: re-retrieves when confidence is low."""

    CONFIDENCE_THRESHOLD = 0.7
    MAX_RETRIES = 3

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)

        for retry in range(self.MAX_RETRIES):
            docs = self._retrieve(query)
            confidence = self._estimate_confidence(query.text, docs)
            if confidence >= self.CONFIDENCE_THRESHOLD:
                return self._generate(self._build_prompt(query.text, docs))
            query = self._reformulate(query)

        docs = self._retrieve(query)
        return self._generate(self._build_prompt(query.text, docs))

    def _estimate_confidence(self, query: str, docs: list[Document]) -> float:
        result = self._generate(
            f"Rate confidence that these documents answer '{query}' (0-10):\n"
            + "\n".join(d.title for d in docs[:5])
        )
        try:
            return float(result.strip()) / 10.0
        except (ValueError, TypeError):
            return 0.5

    def _reformulate(self, query: Query) -> Query:
        new_text = self._generate(
            f"Reformulate for better retrieval: {query.text}"
        )
        return Query(text=new_text.strip())
