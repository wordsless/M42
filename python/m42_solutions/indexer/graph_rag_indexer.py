"""GraphRAGIndexer — entity-relation graph construction and query context expansion."""
from m42_core.indexer import DocumentIndexer
from m42_core.entity import Document
from m42_core.chat_model import ChatModelGenerateService


class GraphRAGIndexer(DocumentIndexer):
    """Builds an entity-relation graph from documents, enabling query-side context expansion."""

    def __init__(self, llm: ChatModelGenerateService):
        self._llm = llm
        self._triples: list[tuple[str, str, str]] = []  # (subject, relation, object)
        self._documents: list[Document] = []

    def index(self, documents: list[Document]):
        self._documents = documents
        for doc in documents:
            triples = self._extract_triples(doc.content[:500])
            self._triples.extend(triples)

    def _extract_triples(self, text: str) -> list[tuple[str, str, str]]:
        result = self._llm.generate(
            f"Extract (subject, relation, object) triples:\n{text}\nOne per line:"
        )
        triples = []
        for line in result.split("\n"):
            line = line.strip(" .,()[]")
            parts = line.split(",")
            if len(parts) >= 3:
                triples.append((parts[0].strip(), parts[1].strip(), parts[2].strip()))
        return triples

    def expand_context(self, entity: str) -> list[str]:
        """Find all related entities for context expansion."""
        related: set[str] = set()
        for subj, rel, obj in self._triples:
            if entity.lower() in (subj.lower(), obj.lower()):
                related.add(subj)
                related.add(obj)
        return list(related - {entity})

    @property
    def triples(self) -> list[tuple[str, str, str]]:
        return self._triples
