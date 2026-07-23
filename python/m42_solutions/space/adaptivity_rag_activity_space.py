"""AdaptivityRAG Activity Space — adaptive topic and retrieval orchestration."""
from m42_core.space import ActivitySpace
from m42_core.entity import Query, Document


class AdaptivityRagActivitySpace(ActivitySpace):
    """Clusters topic extraction, relevance filtering, and retrieval for AdaptivityRAG."""

    def __init__(self, retrieve_fn, llm):
        self.retrieve_fn = retrieve_fn
        self.llm = llm

    def extract_topics(self, text: str, max_topics: int = 3) -> list[str]:
        result = self.llm.generate(
            f"Extract up to {max_topics} topics (comma-separated): {text}"
        )
        return [t.strip() for t in result.split(",") if t.strip()]

    def is_relevant(self, topic: str, doc: Document) -> bool:
        result = self.llm.generate(
            f"Is this about '{topic}'? Reply yes/no.\n{doc.content[:200]}"
        )
        return "yes" in result.strip().lower()

    def retrieve(self, query: Query, top_k: int = 5) -> list[Document]:
        return self.retrieve_fn(query, top_k)
