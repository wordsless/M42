"""BackTranslationRewriter — translate + back-translate for semantic expansion."""
from m42_core.rewriter import QueryRewriter
from m42_core.entity import Query
from m42_core.chat_model import ChatModelGenerateService


class BackTranslationRewriter(QueryRewriter):
    """Translates a query to another language and back for semantic expansion."""

    def __init__(self, llm: ChatModelGenerateService, pivot_language: str = "Chinese"):
        self._llm = llm
        self._pivot_language = pivot_language

    def rewrite(self, query: Query) -> list[Query]:
        # Step 1: Translate to pivot language
        translated = self._llm.generate(
            f"Translate to {self._pivot_language}: {query.text}"
        ).strip()
        # Step 2: Translate back
        back_translated = self._llm.generate(
            f"Translate back to English: {translated}"
        ).strip()
        return [
            Query(text=query.text),  # original
            Query(text=back_translated),  # back-translated
        ]
