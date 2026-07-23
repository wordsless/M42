"""AdaptiveRAG Activity Space — complexity assessment and retrieval."""
from m42_core.space import ActivitySpace
from m42_core.entity import Query, Document


class AdaptiveRagActivitySpace(ActivitySpace):
    """Clusters complexity assessment and retrieval for AdaptiveRAG."""

    def __init__(self, retrieve_fn, llm):
        self.retrieve_fn = retrieve_fn
        self.llm = llm

    def assess_complexity(self, text: str) -> str:
        result = self.llm.generate(
            f"Classify as 'simple' or 'complex': {text}"
        )
        return "simple" if "simple" in result.strip().lower() else "complex"

    def retrieve(self, query: Query, top_k: int = 5) -> list[Document]:
        return self.retrieve_fn(query, top_k)

    def generate(self, prompt: str) -> str:
        return self.llm.generate(prompt)
