"""LLMNERService — LLM-based Named Entity Recognition."""
from m42_core.preprocessor import NERService
from m42_core.entity import Query, NER
from m42_core.chat_model import ChatModelGenerateService


class LLMNERService(NERService):
    """Extracts named entities from text using an LLM."""

    def __init__(self, llm: ChatModelGenerateService):
        self._llm = llm

    def extract(self, query: Query) -> list[NER]:
        result = self._llm.generate(
            f"Extract named entities (entity_type: text, position).\n"
            f"Text: {query.text}\n"
            f"Format: TYPE: text (start-end)\n"
            f"Entities:"
        )
        entities: list[NER] = []
        for line in result.split("\n"):
            line = line.strip()
            if ":" in line:
                try:
                    entity_type, rest = line.split(":", 1)
                    text_part = rest.rsplit("(", 1)[0].strip()
                    start = 0
                    end = len(text_part)
                    entities.append(NER(
                        text=text_part,
                        entity=entity_type.strip(),
                        start=start,
                        end=end,
                    ))
                except (ValueError, IndexError):
                    continue
        return entities
