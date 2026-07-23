from dataclasses import dataclass, field


@dataclass
class Query:
    """Represents a user query with optional metadata."""
    text: str
    sn: int = 0
    vector: list[float] | None = None
    ners: list["NER"] = field(default_factory=list)
    topics: list[str] = field(default_factory=list)
