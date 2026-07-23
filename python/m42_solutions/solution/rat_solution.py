"""RATSolution — Retrieval-Augmented Thinking: interleaved chain-of-thought + retrieval."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class RATSolution(AbstractRagSolution):
    """Interleaves chain-of-thought reasoning with retrieval steps."""

    MAX_THOUGHT_STEPS = 4

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        thoughts: list[str] = []
        all_docs: list[Document] = []

        for step in range(self.MAX_THOUGHT_STEPS):
            thought = self._generate_thought(query.text, thoughts, all_docs)
            thoughts.append(thought)

            if "FINAL ANSWER:" in thought:
                return thought.split("FINAL ANSWER:", 1)[1].strip()

            if "RETRIEVE:" in thought:
                sub_query = thought.split("RETRIEVE:", 1)[1].strip()
                docs = self._retrieve(Query(text=sub_query), top_k=3)
                all_docs.extend(docs)

        return self._generate(self._build_prompt(query.text, all_docs[-10:] if all_docs else []))

    def _generate_thought(self, query: str, thoughts: list[str], docs: list[Document]) -> str:
        thought_history = "\n".join(f"Step {i+1}: {t}" for i, t in enumerate(thoughts))
        doc_info = "\n".join(d.content[:100] for d in docs[-3:]) if docs else "(no documents)"
        return self._generate(
            f"Query: {query}\nAvailable info: {doc_info}\n"
            f"Previous steps:\n{thought_history}\n"
            f"Next step (or 'FINAL ANSWER: ...'):"
        )
