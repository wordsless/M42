from dataclasses import dataclass


@dataclass
class Document:
    """Represents a document with id, title, and content."""
    id: int
    title: str
    content: str

    def __str__(self) -> str:
        return f"{self.id} {self.title} {self.content}"
