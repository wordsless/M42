"""AdaptiveTopicRAG (AT-RAG) — topic-aware iterative retrieval and filtering."""
from m42_core.entity import Query, Document
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class AdaptiveTopicRAG(AbstractRagSolution):
    """Topic-aware retrieval: extracts topics, retrieves per topic, filters by relevance."""

    MAX_TOPICS = 3

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        topics = self._extract_topics(query.text)
        all_docs: list[Document] = []
        seen_ids: set[int] = set()

        for topic in topics[:self.MAX_TOPICS]:
            topic_query = Query(text=f"{query.text} {topic}")
            docs = self._retrieve(topic_query, top_k=5)
            for doc in docs:
                if doc.id not in seen_ids and self._is_relevant(topic, doc):
                    all_docs.append(doc)
                    seen_ids.add(doc.id)

        if not all_docs:
            all_docs = self._retrieve(query, top_k=5)

        return self._generate(self._build_prompt(query.text, all_docs[:10]))

    def _extract_topics(self, text: str) -> list[str]:
        result = self._generate(
            f"Extract up to {self.MAX_TOPICS} key topics (comma-separated): {text}"
        )
        return [t.strip() for t in result.split(",") if t.strip()]

    def _is_relevant(self, topic: str, doc: Document) -> bool:
        result = self._generate(
            f"Is this document about '{topic}'? Reply yes/no.\n{doc.content[:200]}"
        ).strip().lower()
        return "yes" in result
