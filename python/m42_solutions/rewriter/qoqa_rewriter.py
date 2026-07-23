"""QOQARewriter — multi-perspective sub-query generation."""
from m42_core.rewriter import QueryRewriter
from m42_core.entity import Query
from m42_core.chat_model import ChatModelGenerateService


class QOQARewriter(QueryRewriter):
    """Generates sub-queries from multiple perspectives for comprehensive coverage."""

    def __init__(self, llm: ChatModelGenerateService, num_perspectives: int = 3):
        self._llm = llm
        self._num_perspectives = num_perspectives

    def rewrite(self, query: Query) -> list[Query]:
        result = self._llm.generate(
            f"Generate {self._num_perspectives} sub-questions from different angles:\n"
            f"{query.text}\nOne per line:"
        )
        return [Query(text=line.strip("- ").strip()) for line in result.split("\n") if line.strip()]
