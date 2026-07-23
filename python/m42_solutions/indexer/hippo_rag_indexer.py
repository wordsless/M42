"""HippoRagIndexer — Knowledge graph index: NER → relation extraction → adjacency → multi-hop."""
from m42_core.indexer import DocumentIndexer
from m42_core.entity import Document
from m42_core.chat_model import ChatModelGenerateService


class HippoRagIndexer(DocumentIndexer):
    """HippoRAG: builds a knowledge graph from documents via NER + relation extraction.

    Creates adjacency lists for multi-hop expansion during retrieval.
    """

    def __init__(self, llm: ChatModelGenerateService):
        self._llm = llm
        self._adjacency: dict[str, list[str]] = {}
        self._nodes: dict[str, str] = {}  # node_name → entity_type

    def index(self, documents: list[Document]):
        for doc in documents:
            entities = self._extract_entities(doc.content[:500])
            for entity in entities:
                entity_name = entity["name"]
                entity_type = entity.get("type", "UNKNOWN")
                if entity_name not in self._nodes:
                    self._nodes[entity_name] = entity_type
                if entity_name not in self._adjacency:
                    self._adjacency[entity_name] = []

            # Add edges between co-occurring entities
            for i in range(len(entities)):
                for j in range(i + 1, len(entities)):
                    a, b = entities[i]["name"], entities[j]["name"]
                    if b not in self._adjacency[a]:
                        self._adjacency[a].append(b)
                    if a not in self._adjacency[b]:
                        self._adjacency[b].append(a)

    def _extract_entities(self, text: str) -> list[dict]:
        result = self._llm.generate(
            f"Extract entities (name, type): {text}\nJSON list:"
        )
        # Simple parsing
        entities = []
        for line in result.split("\n"):
            line = line.strip(" .,[]{}'\"")
            if ":" in line or "," in line:
                parts = line.replace('"', "").split(",")
                if len(parts) >= 2:
                    entities.append({"name": parts[0].strip(), "type": parts[1].strip()})
        return entities

    @property
    def adjacency(self) -> dict[str, list[str]]:
        return self._adjacency

    def expand(self, entity: str, hops: int = 2) -> list[str]:
        """Multi-hop expansion from an entity."""
        visited: set[str] = {entity}
        frontier = [entity]
        for _ in range(hops):
            next_frontier = []
            for node in frontier:
                for neighbor in self._adjacency.get(node, []):
                    if neighbor not in visited:
                        visited.add(neighbor)
                        next_frontier.append(neighbor)
            frontier = next_frontier
        return list(visited - {entity})
