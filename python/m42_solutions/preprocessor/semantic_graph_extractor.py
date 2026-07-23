"""SemanticGraphExtractor — NER entities → co-occurrence → 3-layer semantic graph."""
from dataclasses import dataclass, field

from m42_core.preprocessor import NERService
from m42_core.entity import Query, NER


@dataclass
class SemanticNode:
    entity: str
    entity_type: str
    weight: float = 1.0


@dataclass
class SemanticEdge:
    source: str
    target: str
    weight: float = 1.0


@dataclass
class SemanticGraph:
    nodes: list[SemanticNode] = field(default_factory=list)
    edges: list[SemanticEdge] = field(default_factory=list)

    def add_node(self, entity: str, entity_type: str, weight: float = 1.0):
        if not any(n.entity == entity for n in self.nodes):
            self.nodes.append(SemanticNode(entity=entity, entity_type=entity_type, weight=weight))

    def add_edge(self, source: str, target: str, weight: float = 1.0):
        if not any(e.source == source and e.target == target for e in self.edges):
            self.edges.append(SemanticEdge(source=source, target=target, weight=weight))


class SemanticGraphExtractor:
    """Builds a 3-layer semantic graph from NER entities and co-occurrence.

    Layer 1: Entity nodes (NER results)
    Layer 2: Entity-type clusters
    Layer 3: Co-occurrence edges between entities
    """

    def __init__(self, ner_service: NERService):
        self._ner_service = ner_service

    def extract(self, query: Query) -> SemanticGraph:
        graph = SemanticGraph()
        entities = self._ner_service.extract(query)

        # Layer 1 & 2: Entity nodes and type clusters
        entity_types: dict[str, list[NER]] = {}
        for ner in entities:
            graph.add_node(entity=ner.text, entity_type=ner.entity)
            if ner.entity not in entity_types:
                entity_types[ner.entity] = []
            entity_types[ner.entity].append(ner)

        # Layer 3: Co-occurrence edges (nearby entities in text)
        for i in range(len(entities)):
            for j in range(i + 1, len(entities)):
                distance = abs(entities[j].start - entities[i].end)
                if distance < 20:  # within 20 chars
                    weight = 1.0 / (1.0 + distance)
                    graph.add_edge(entities[i].text, entities[j].text, weight)

        return graph
