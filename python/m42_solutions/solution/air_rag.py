"""AirRAG — MCTS-style path exploration and selection."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class AirRAG(AbstractRagSolution):
    """Monte Carlo Tree Search style RAG: explores multiple retrieval paths."""

    NUM_PATHS = 3
    SEARCH_DEPTH = 2

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        best_path_docs: list[Document] = []
        best_score = -1.0

        # Explore multiple candidate sub-queries
        candidates = self._generate_candidates(query.text)
        for candidate in candidates[:self.NUM_PATHS]:
            path_docs: list[Document] = []
            sub = Query(text=candidate)
            for depth in range(self.SEARCH_DEPTH):
                docs = self._retrieve(sub, top_k=3)
                path_docs.extend(docs)
                if depth < self.SEARCH_DEPTH - 1:
                    sub = self._expand(Qualcomm(text=docs[-1].content[:200]) if docs else sub)
            score = self._evaluate_path(query.text, path_docs)
            if score > best_score:
                best_score = score
                best_path_docs = path_docs

        return self._generate(self._build_prompt(query.text, best_path_docs[:10]))

    def _generate_candidates(self, text: str) -> list[str]:
        result = self._generate(
            f"Generate 3 alternative phrasings:\n{text}\nOne per line:"
        )
        return [line.strip("- ").strip() for line in result.split("\n") if line.strip()]

    def _evaluate_path(self, query: str, docs: list[Document]) -> float:
        doc_text = "\n".join(d.content[:100] for d in docs[:5]) if docs else "(empty)"
        result = self._generate(
            f"Rate path quality (0-10) for '{query}':\n{doc_text}\nRating:"
        )
        try:
            return float(result.strip()) / 10.0
        except (ValueError, TypeError):
            return 0.5
