"""RQRewriter — Refined Query Rewriting with 3 strategies (simple/parallel/vertical)."""
from m42_core.rewriter import QueryRewriter
from m42_core.entity import Query
from m42_core.chat_model import ChatModelGenerateService


class RQRewriter(QueryRewriter):
    """Refined Query Rewriting: simple, parallel (semantic decompose), vertical (drill-down)."""

    STRATEGY_SIMPLE = "simple"
    STRATEGY_PARALLEL = "parallel"
    STRATEGY_VERTICAL = "vertical"

    def __init__(self, llm: ChatModelGenerateService, strategy: str = "simple"):
        self._llm = llm
        self._strategy = strategy

    def rewrite(self, query: Query) -> list[Query]:
        if self._strategy == self.STRATEGY_SIMPLE:
            refined = self._llm.generate(f"Refine for clarity: {query.text}")
            return [Query(text=refined.strip())]
        elif self._strategy == self.STRATEGY_PARALLEL:
            result = self._llm.generate(
                f"Decompose into 3 parallel sub-questions:\n{query.text}\nOne per line:"
            )
            return [Query(text=line.strip("- ").strip()) for line in result.split("\n") if line.strip()]
        else:
            result = self._llm.generate(
                f"Drill down with 3 increasingly specific questions:\n{query.text}\nOne per line:"
            )
            return [Query(text=line.strip("- ").strip()) for line in result.split("\n") if line.strip()]
