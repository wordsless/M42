"""M42 Core — Zero-dependency RAG framework core abstractions."""

from .entity import Document, Query, NER, Context, Conversation, ConversationType
from .exception import (
    ChatModelInvokerError,
    EmbeddingError,
    NamedEntityRecognizeError,
    PromptBuildError,
    RetrievalStrategyScheduleError,
    UnableMeetRequirementsPromptError,
)
from .engine import StateMachine, Component, GenerationParams, ChatModelRequestTemplate
from .state import State
from .common import SnowflakeIdGenerator
from .retriever import Retriever
from .reranker import Reranker
from .compressor import Compressor
from .rewriter import QueryRewriter
from .indexer import DocumentIndexer
from .preprocessor import NERService
from .enhancer import RetrieverEnhancer
from .vectordb import VectorDB
from .splade_encoder import SpladeEncoder
from .text_embedding import TextEmbeddingService
from .chat_model import ChatModelGenerateService
from .bert_generate import BertGenerateService
from .space import ActivitySpace

__all__ = [
    # Entity
    "Document", "Query", "NER", "Context", "Conversation", "ConversationType",
    # Exceptions
    "ChatModelInvokerError", "EmbeddingError", "NamedEntityRecognizeError",
    "PromptBuildError", "RetrievalStrategyScheduleError", "UnableMeetRequirementsPromptError",
    # Engine
    "StateMachine", "Component", "GenerationParams", "ChatModelRequestTemplate",
    # State
    "State",
    # Common
    "SnowflakeIdGenerator",
    # Interfaces
    "Retriever", "Reranker", "Compressor", "QueryRewriter", "DocumentIndexer",
    "NERService", "RetrieverEnhancer", "VectorDB", "SpladeEncoder",
    "TextEmbeddingService", "ChatModelGenerateService", "BertGenerateService",
    # Space
    "ActivitySpace",
]
