"""RAGtransIndexer — cross-document semantic association indexing."""
from m42_core.indexer import DocumentIndexer
from m42_core.entity import Document
from m42_core.text_embedding import TextEmbeddingService


class RAGtransIndexer(DocumentIndexer):
    """Builds semantic associations between documents for enhanced retrieval.

    Uses embedding similarity to link related documents across the corpus.
    """

    def __init__(self, embedding_service: TextEmbeddingService, similarity_threshold: float = 0.8):
        self._embedding_service = embedding_service
        self._threshold = similarity_threshold
        self._documents: list[Document] = []
        self._cross_refs: dict[int, list[int]] = {}  # doc_id → related doc_ids

    def index(self, documents: list[Document]):
        self._documents = documents
        self._cross_refs.clear()
        if len(documents) < 2:
            return
        vectors = self._embedding_service.embed_batch([d.content[:300] for d in documents])
        for i, vec_i in enumerate(vectors):
            refs = []
            for j, vec_j in enumerate(vectors):
                if i == j:
                    continue
                sim = self._cosine_similarity(vec_i, vec_j)
                if sim >= self._threshold:
                    refs.append(documents[j].id)
            if refs:
                self._cross_refs[documents[i].id] = refs

    def _cosine_similarity(self, a: list[float], b: list[float]) -> float:
        dot = sum(x * y for x, y in zip(a, b))
        norm_a = sum(x * x for x in a) ** 0.5
        norm_b = sum(x * x for x in b) ** 0.5
        if norm_a == 0 or norm_b == 0:
            return 0.0
        return dot / (norm_a * norm_b)

    def get_related(self, doc_id: int) -> list[int]:
        return self._cross_refs.get(doc_id, [])

    @property
    def cross_refs(self) -> dict[int, list[int]]:
        return self._cross_refs
