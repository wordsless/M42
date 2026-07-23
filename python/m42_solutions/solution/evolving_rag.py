"""EvolvingRAG — multi-step reasoning state machine: Route → SR / BT / ST / RJ."""
from m42_core.entity import Query, Document
from m42_core.state import State
from m42_solutions.solution.abstract_rag_solution import AbstractRagSolution


class RouteState(State): pass
class SRState(State): pass       # Single Retrieval
class BTState(State): pass       # Back Translation
class STState(State): pass       # Semantic Transform
class RJState(State): pass       # Rejection


class EvolvingRAG(AbstractRagSolution):
    """Evolving retrieval strategy through a state machine."""

    def answer(self, query_text: str | Query) -> str:
        query = query_text if isinstance(query_text, Query) else Query(text=query_text)
        context: dict = {"query": query, "docs": []}

        # Route: decide initial strategy
        route_result = self._generate(
            f"Classify: '{query.text}' -> SR (single), BT (back-translate), ST (semantic), RJ (reject).\nStrategy:"
        ).strip().upper()

        strategy_map = {"SR": SRState, "BT": BTState, "ST": STState, "RJ": RJState}
        chosen = strategy_map.get(route_result[:2], SRState)

        self._state_machine.register(RouteState, lambda ctx: None)
        self._state_machine.register(SRState, self._handle_sr)
        self._state_machine.register(BTState, self._handle_bt)
        self._state_machine.register(STState, self._handle_st)
        self._state_machine.register(RJState, self._handle_rj)

        self._state_machine.next([RouteState, chosen], context)

        docs = context.get("docs", [])
        if not docs:
            docs = self._retrieve(query)
        return self._generate(self._build_prompt(query.text, docs))

    def _handle_sr(self, ctx: dict):
        docs = self._retrieve(ctx["query"], top_k=5)
        ctx["docs"] = docs

    def _handle_bt(self, ctx: dict):
        translated = self._generate(f"Translate to English and back: {ctx['query'].text}")
        rewritten = Query(text=translated.strip())
        docs = self._retrieve(rewritten, top_k=5)
        ctx["docs"] = docs

    def _handle_st(self, ctx: dict):
        semantic = self._generate(f"Semantically expand: {ctx['query'].text}")
        rewritten = Query(text=semantic.strip())
        docs = self._retrieve(rewritten, top_k=5)
        ctx["docs"] = docs

    def _handle_rj(self, ctx: dict):
        # Rejection: try a totally different approach
        alternative = self._generate(f"Ask differently about: {ctx['query'].text}")
        rewritten = Query(text=alternative.strip())
        docs = self._retrieve(rewritten, top_k=5)
        ctx["docs"] = docs
