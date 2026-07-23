"""Concrete State subclasses used by various RAG solutions."""
from m42_core.state import State


class RawQueryRewriteState(State):
    """State: rewrite the raw query before retrieval."""
    pass


class NaiveRetrieveState(State):
    """State: perform a single retrieval pass."""
    pass


class RerankState(State):
    """State: re-rank retrieved documents."""
    pass


class CompressState(State):
    """State: compress document list."""
    pass


class AdaptiveRagState(State):
    """State: adaptive retrieval decision."""
    pass


class SelfRagState(State):
    """State: self-reflective evaluation and re-retrieval."""
    pass


class EvoRagState(State):
    """State: evolving retrieval strategy routing."""
    pass
