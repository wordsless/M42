"""AdaptiveRAG — complexity-adaptive retrieval."""
from m42_core.entity import Query
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class AdaptiveRAG(AbstractRagSolution):
    """Routes simple queries to single retrieval, complex ones to iterative retrieval."""

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        complexity = self._assess_complexity(query.text)
        if complexity == "simple":
            docs = self._retrieve(query, top_k=5)
        else:
            # Iterative retrieval for complex queries
            docs = self._retrieve_iteratively(query)
        prompt = self._build_prompt(query.text, docs)
        return self._generate(prompt)

    def _assess_complexity(self, text: str) -> str:
        prompt = (
            f"Classify this query as 'simple' or 'complex'.\n"
            f"Query: {text}\nClassification:"
        )
        result = self._generate(prompt).strip().lower()
        return "simple" if "simple" in result else "complex"

    def _retrieve_iteratively(self, query: Query) -> list:
        all_docs = []
        seen_ids: set[int] = set()
        for q_text in self._decompose(query.text):
            sub_query = Query(text=q_text)
            docs = self._retrieve(sub_query, top_k=3)
            for doc in docs:
                if doc.id not in seen_ids:
                    all_docs.append(doc)
                    seen_ids.add(doc.id)
            if len(all_docs) >= 10:
                break
        return all_docs[:10]

    def _decompose(self, text: str) -> list[str]:
        prompt = (
            f"Decompose this complex question into 2-3 simpler sub-questions.\n"
            f"Question: {text}\n"
            f"Output one sub-question per line."
        )
        result = self._generate(prompt)
        return [line.strip("- ").strip() for line in result.split("\n") if line.strip()]
