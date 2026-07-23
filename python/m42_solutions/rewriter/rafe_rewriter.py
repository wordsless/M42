"""RaFeRewriter — multi-version query rewriting to improve retrieval coverage."""
from m42_core.rewriter import QueryRewriter
from m42_core.entity import Query
from m42_core.chat_model import ChatModelGenerateService


class RaFeRewriter(QueryRewriter):
    """Generates multiple rewritten versions of a query for broader coverage."""

    def __init__(self, llm: ChatModelGenerateService, num_variants: int = 3):
        self._llm = llm
        self._num_variants = num_variants

    def rewrite(self, query: Query) -> list[Query]:
        result = self._llm.generate(
            f"Rewrite this query in {self._num_variants} different ways to improve retrieval coverage:\n"
            f"Original: {query.text}\nOne per line:"
        )
        variants = [line.strip("- ").strip() for line in result.split("\n") if line.strip()]
        return [Query(text=v) for v in variants[:self._num_variants]]
