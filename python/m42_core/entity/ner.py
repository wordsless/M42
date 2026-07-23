from dataclasses import dataclass


@dataclass
class NER:
    """Named Entity Recognition result."""
    text: str
    entity: str
    start: int
    end: int
