"""AutoRAG — automatic decision: direct-generate / single-retrieve / multi-retrieve."""
from m42_core.entity import Query
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class AutoRAG(AbstractRagSolution):
    """Decides whether to retrieve at all, and how many rounds."""

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        decision = self._decide(query.text)
        if decision == "direct":
            return self._generate(f"Answer: {query.text}")
        elif decision == "single":
            docs = self._retrieve(query, top_k=5)
        else:
            all_docs = []
            seen_ids: set[int] = set()
            for q_text in self._decompose(query.text):
                sub = Query(text=q_text)
                for doc in self._retrieve(sub, top_k=3):
                    if doc.id not in seen_ids:
                        all_docs.append(doc)
                        seen_ids.add(doc.id)
            docs = all_docs[:10]
        return self._generate(self._build_prompt(query.text, docs))

    def _decide(self, text: str) -> str:
        result = self._generate(
            f"Should I retrieve documents for this query? Reply 'direct', 'single', or 'multi'.\n"
            f"Query: {text}\nDecision:"
        ).strip().lower()
        for opt in ("direct", "single", "multi"):
            if opt in result:
                return opt
        return "single"

    def _decompose(self, text: str) -> list[str]:
        result = self._generate(
            f"Decompose: {text}\nOne sub-question per line:"
        )
        return [line.strip("- ").strip() for line in result.split("\n") if line.strip()]
