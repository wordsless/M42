"""OpenRAG — open-model variant of retrieve → reflect → generate."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class OpenRAG(AbstractRagSolution):
    """Open model version of self-reflective RAG, optimized for open-source LLMs."""

    MAX_RETRIEVAL_ROUNDS = 3

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)

        for round_num in range(self.MAX_RETRIEVAL_ROUNDS):
            docs = self._retrieve(query)
            if self._is_sufficient(query.text, docs) or round_num == self.MAX_RETRIEVAL_ROUNDS - 1:
                return self._generate(self._build_prompt(query.text, docs))
            query = self._expand_query(query)

        docs = self._retrieve(query)
        return self._generate(self._build_prompt(query.text, docs))

    def _is_sufficient(self, query: str, docs: list[Document]) -> bool:
        result = self._generate(
            f"Are these documents sufficient to answer '{query}'? Reply yes/no.\n"
            + "\n".join(d.title for d in docs[:5])
        ).strip().lower()
        return "yes" in result

    def _expand_query(self, query: Query) -> Query:
        expanded = self._generate(f"Add more detail: {query.text}")
        return Query(text=expanded.strip())
