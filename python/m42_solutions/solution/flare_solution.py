"""FLARESolution — forward-looking active retrieval during generation."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class FLARESolution(AbstractRagSolution):
    """Generates text while proactively retrieving when confidence is low."""

    CONFIDENCE_THRESHOLD = 0.5

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        tokens: list[str] = []
        all_docs: list[Document] = []

        generation_active = True
        current_sentence: list[str] = []
        current_confidence = 1.0

        while generation_active:
            result = self._generate_next(
                query.text, tokens, current_confidence
            )
            # Check for retrieval trigger
            if "RETRIEVE" in result.upper():
                sub_query = result.split("RETRIEVE:", 1)[-1].strip() if ":" in result else " ".join(current_sentence)
                docs = self._retrieve(Query(text=sub_query), top_k=3)
                all_docs.extend(docs)
                current_confidence = 1.0
                current_sentence = []
                continue

            tokens.append(result)
            if result in (".", "\n") or len(current_sentence) > 20:
                current_confidence = self._estimate_confidence(query.text, current_sentence)
                current_sentence = []

            if len(tokens) > 500:
                generation_active = False

        return " ".join(tokens)

    def _generate_next(self, query: str, tokens: list[str], confidence: float) -> str:
        so_far = " ".join(tokens[-50:])
        if confidence < self.CONFIDENCE_THRESHOLD:
            return "RETRIEVE:" + so_far.rsplit(".", 1)[-1].strip()
        result = self._generate(f"Continue: Q: {query}\nA: {so_far}")
        return result.strip()

    def _estimate_confidence(self, query: str, tokens: list[str]) -> float:
        text = " ".join(tokens)
        result = self._generate(
            f"Rate confidence in this text (0-10) for query '{query}':\n{text}\nConfidence:"
        )
        try:
            return float(result.strip()) / 10.0
        except (ValueError, TypeError):
            return 0.5
