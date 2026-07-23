"""SelfRAG Activity Space — retrieval, reflection, generation functions."""
from m42_core.space import ActivitySpace
from m42_core.entity import Query, Document


class SelfRagActivitySpace(ActivitySpace):
    """Clusters retrieval, reflection, and generation for SelfRAG."""

    def __init__(self, retrieve_fn, llm):
        self.retrieve_fn = retrieve_fn
        self.llm = llm

    def retrieve(self, query: Query, top_k: int = 5) -> list[Document]:
        return self.retrieve_fn(query, top_k)

    def evaluate_relevance(self, query: str, docs: list[Document]) -> float:
        prompt = f"Rate relevance of docs for '{query}' (0-10):\n" + "\n".join(d.title for d in docs[:5])
        result = self.llm.generate(prompt)
        try:
            return float(result.strip()) / 10.0
        except (ValueError, TypeError):
            return 0.5

    def generate(self, prompt: str) -> str:
        return self.llm.generate(prompt)
