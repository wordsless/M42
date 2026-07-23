"""DMQRRewriter — Dynamic Multi-Query Rewriting with 5 strategies."""
from m42_core.rewriter import QueryRewriter
from m42_core.entity import Query
from m42_core.chat_model import ChatModelGenerateService


class DMQRRewriter(QueryRewriter):
    """Dynamic Multi-Query Rewriting supporting 5 strategies:
    CCE (Concept), GQR (General), KWR (Keyword), PAR (Paraphrase), Adaptive.
    """

    STRATEGY_CCE = "cce"
    STRATEGY_GQR = "gqr"
    STRATEGY_KWR = "kwr"
    STRATEGY_PAR = "par"
    STRATEGY_ADAPTIVE = "adaptive"

    def __init__(self, llm: ChatModelGenerateService, strategy: str = "adaptive"):
        self._llm = llm
        self._strategy = strategy

    def rewrite(self, query: Query) -> list[Query]:
        if self._strategy == self.STRATEGY_ADAPTIVE:
            strategy = self._select_strategy(query.text)
        else:
            strategy = self._strategy
        return [Query(text=t) for t in self._rewrite_with_strategy(query.text, strategy)]

    def _select_strategy(self, text: str) -> str:
        result = self._llm.generate(
            f"Choose best strategy (cce/gqr/kwr/par) for: {text}\nStrategy:"
        ).strip().lower()
        for s in (self.STRATEGY_CCE, self.STRATEGY_GQR, self.STRATEGY_KWR, self.STRATEGY_PAR):
            if s in result:
                return s
        return self.STRATEGY_PAR

    def _rewrite_with_strategy(self, text: str, strategy: str) -> list[str]:
        prompts = {
            self.STRATEGY_CCE: f"Extract key concepts: {text}",
            self.STRATEGY_GQR: f"Generalize this query: {text}",
            self.STRATEGY_KWR: f"Extract keywords: {text}",
            self.STRATEGY_PAR: f"Paraphrase: {text}",
        }
        prompt = prompts.get(strategy, f"Rewrite: {text}")
        result = self._llm.generate(f"{prompt}\nOne per line:")
        return [line.strip("- ").strip() for line in result.split("\n") if line.strip()]
