"""RaptorIndexer — chunk → cluster → LLM summary → recursive summary tree."""
from m42_core.indexer import DocumentIndexer
from m42_core.entity import Document
from m42_core.chat_model import ChatModelGenerateService


class RaptorIndexer(DocumentIndexer):
    """Recursive Abstractive Processing for Tree-Organized Retrieval (RAPTOR).

    Chunks documents, clusters by similarity, generates LLM summaries,
    then recursively builds a summary tree.
    """

    def __init__(self, llm: ChatModelGenerateService, max_depth: int = 3):
        self._llm = llm
        self._max_depth = max_depth
        self._summary_tree: list[list[Document]] = []  # layer 0 = leaves, N = root

    def index(self, documents: list[Document]):
        self._summary_tree = [documents]
        current_layer = documents

        for depth in range(self._max_depth - 1):
            clusters = self._cluster(current_layer)
            summaries = []
            for cluster in clusters:
                if cluster:
                    summary = self._summarize_cluster(cluster)
                    summaries.append(Document(
                        id=-1,
                        title=f"Summary L{depth+1}",
                        content=summary,
                    ))
            if not summaries:
                break
            self._summary_tree.append(summaries)
            current_layer = summaries

    def _cluster(self, documents: list[Document]) -> list[list[Document]]:
        if len(documents) <= 2:
            return [documents]
        mid = len(documents) // 2
        return [documents[:mid], documents[mid:]]

    def _summarize_cluster(self, documents: list[Document]) -> str:
        text = "\n\n".join(d.content[:300] for d in documents)
        return self._llm.generate(f"Summarize:\n{text}\n\nSummary:")

    @property
    def summary_tree(self) -> list[list[Document]]:
        return self._summary_tree
