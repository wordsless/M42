"""ConvRAG — conversation history context-enhanced retrieval."""
from m42_core.entity import Query, Context, Conversation
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class ConvRAG(AbstractRagSolution):
    """Enhances retrieval by incorporating conversation history."""

    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        self._context = Context()

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        augmented_text = self._augment_with_history(query.text)
        augmented_query = Query(text=augmented_text)
        docs = self._retrieve(augmented_query)
        answer = self._generate(self._build_prompt(query.text, docs))
        self._context.conversations.append(Conversation(role="user", content=query.text))
        self._context.conversations.append(Conversation(role="assistant", content=answer))
        return answer

    def _augment_with_history(self, text: str) -> str:
        if not self._context.conversations:
            return text
        history = "\n".join(
            f"{c.role}: {c.content}" for c in self._context.conversations[-4:]
        )
        return f"Conversation history:\n{history}\n\nCurrent query: {text}"
