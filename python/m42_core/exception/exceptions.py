class ChatModelInvokerError(Exception):
    """Exception thrown when LLM invocation fails."""
    pass


class EmbeddingError(Exception):
    """Exception thrown when text embedding fails."""
    pass


class NamedEntityRecognizeError(Exception):
    """Exception thrown when NER processing fails."""
    pass


class PromptBuildError(Exception):
    """Exception thrown when prompt template building fails."""
    pass


class RetrievalStrategyScheduleError(Exception):
    """Exception thrown when retrieval strategy scheduling fails."""
    pass


class UnableMeetRequirementsPromptError(Exception):
    """Exception thrown when unable to meet prompt requirements."""
    pass
