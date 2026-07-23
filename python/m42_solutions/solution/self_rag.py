"""SelfRAG — retrieve → reflect (relevance + usefulness) → generate, with re-retrieve loop."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class SelfRAG(AbstractRagSolution):
    """Self-reflective RAG: evaluates retrieval quality and re-retrieves if needed."""

    MAX_RETRIEVAL_ROUNDS = 3

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)

        for round_num in range(self.MAX_RETRIEVAL_ROUNDS):
            docs = self._retrieve(query)
            relevance_score = self._evaluate_relevance(query.text, docs)

            if relevance_score >= 0.7 or round_num == self.MAX_RETRIEVAL_ROUNDS - 1:
                usefulness_score = self._evaluate_usefulness(query.text, docs)
                if usefulness_score >= 0.5:
                    prompt = self._build_prompt(query.text, docs)
                    return self._generate(prompt)
                else:
                    query = self._refine_query(query)
            else:
                query = self._expand_query(query)

        # Fallback
        docs = self._retrieve(query)
        return self._generate(self._build_prompt(query.text, docs))

    def _evaluate_relevance(self, query: str, docs: list[Document]) -> float:
        doc_list = "\n".join(d.title for d in docs[:5])
        prompt = (
            f"Rate how relevant these documents are to the query on a scale of 0-10.\n"
            f"Query: {query}\nDocuments:\n{doc_list}\nRating:"
        )
        try:
            return float(self._generate(prompt).strip()) / 10.0
        except (ValueError, TypeError):
            return 0.5

    def _evaluate_usefulness(self, query: str, docs: list[Document]) -> float:
        doc_list = "\n".join(d.content[:200] for d in docs[:3])
        prompt = (
            f"Can these documents answer the query? Rate 0-10.\n"
            f"Query: {query}\nDocuments:\n{doc_list}\nRating:"
        )
        try:
            return float(self._generate(prompt).strip()) / 10.0
        except (ValueError, TypeError):
            return 0.5

    def _refine_query(self, query: Query) -> Query:
        refined = self._generate(f"Refine this query for better specificity: {query.text}")
        return Query(text=refined.strip())

    def _expand_query(self, query: Query) -> Query:
        expanded = self._generate(f"Expand this query with related terms: {query.text}")
        return Query(text=expanded.strip())
