"""NaiveRAG — single retrieve-then-generate baseline."""
from m42_core.entity import Query
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class NaiveRAG(AbstractRagSolution):
    """Simplest RAG: retrieve once, generate answer."""

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        docs = self._retrieve(query)
        prompt = self._build_prompt(query.text, docs)
        return self._generate(prompt)
