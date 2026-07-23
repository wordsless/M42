"""ReActSolution — Thought → Action → Observation → Final Answer loop."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class ReActSolution(AbstractRagSolution):
    """Interleaved reasoning and retrieval using the ReAct pattern."""

    MAX_STEPS = 5

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        context_docs: list[Document] = []
        thought = ""

        for step in range(self.MAX_STEPS):
            action = self._decide_action(query.text, thought)
            if action["type"] == "retrieve":
                docs = self._retrieve(Query(text=action["query"]), top_k=3)
                context_docs.extend(docs)
                thought = self._think(query.text, context_docs)
            elif action["type"] == "answer":
                return self._generate(
                    self._build_prompt(query.text, context_docs[-10:] if context_docs else []))
            elif action["type"] == "think":
                thought = self._think(query.text, context_docs)

        return self._generate(self._build_prompt(query.text, context_docs[-10:] if context_docs else []))

    def _decide_action(self, query: str, thought: str) -> dict:
        prompt = (
            f"Decide next action. Reply 'retrieve: <query>' or 'answer'.\n"
            f"Query: {query}\nCurrent thought: {thought}\nAction:"
        )
        result = self._generate(prompt).strip()
        if result.lower().startswith("retrieve:"):
            return {"type": "retrieve", "query": result.split(":", 1)[1].strip()}
        return {"type": "answer"}

    def _think(self, query: str, docs: list[Document]) -> str:
        doc_text = "\n".join(d.content[:200] for d in docs[-3:]) if docs else "(no documents yet)"
        return self._generate(
            f"Query: {query}\nAvailable info: {doc_text}\nYour reasoning so far:"
        )
