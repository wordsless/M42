"""MilvusVectorDB — Milvus-backed vector store implementation."""
from m42_core.vectordb import VectorDB
from m42_core.entity import Document


class MilvusVectorDB(VectorDB):
    """Milvus vector database integration using pymilvus."""

    def __init__(self, host: str = "localhost", port: int = 19530, collection_name: str = "m42_documents"):
        self._host = host
        self._port = port
        self._collection_name = collection_name
        self._collection = None
        self._connected = False

    def _connect(self):
        if not self._connected:
            from pymilvus import connections, Collection
            connections.connect(host=self._host, port=self._port)
            self._collection = Collection(self._collection_name)
            self._collection.load()
            self._connected = True

    def search(self, vector: list[float], top_k: int = 10) -> list[Document]:
        self._connect()
        search_params = {"metric_type": "COSINE", "params": {"nprobe": 10}}
        results = self._collection.search(
            data=[vector],
            anns_field="vector",
            param=search_params,
            limit=top_k,
            output_fields=["id", "title", "content"],
        )
        docs = []
        for hits in results:
            for hit in hits:
                docs.append(Document(
                    id=int(hit.entity.get("id", 0)),
                    title=hit.entity.get("title", ""),
                    content=hit.entity.get("content", ""),
                ))
        return docs

    def insert(self, documents: list[Document], vectors: list[list[float]]):
        self._connect()
        entities = [
            [d.id for d in documents],
            [d.title for d in documents],
            [d.content for d in documents],
            vectors,
        ]
        self._collection.insert(entities)
        self._collection.flush()

    def delete(self, ids: list[int]):
        self._connect()
        expr = f"id in {ids}"
        self._collection.delete(expr)
