"""ActivitySpace — abstract base for functional clusters."""
from abc import ABC


class ActivitySpace(ABC):
    """A cluster of related functions/activities in the RAG pipeline.

    Subclasses group together related operations (rewriting, retrieval,
    reranking, etc.) as a cohesive unit within a Solution.
    """
    pass
