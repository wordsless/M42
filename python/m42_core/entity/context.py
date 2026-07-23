from dataclasses import dataclass, field
from enum import Enum

from .query import Query
from .document import Document


class ConversationType(Enum):
    NORMAL = "NORMAL"
    SUMMARY = "SUMMARY"


@dataclass
class Conversation:
    """A single conversation turn."""
    timestamp: int = 0
    role: str = ""
    content: str = ""
    type: ConversationType = ConversationType.NORMAL


@dataclass
class Context:
    """Execution context holding query info, conversation history, and references."""
    raw_query: Query | None = None
    rewritten_query: Query | None = None
    conversations: list[Conversation] = field(default_factory=list)
    references: dict[str, list[Document]] = field(default_factory=dict)
