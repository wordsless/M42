"""Basic configuration for M42 Solutions."""
from dataclasses import dataclass, field


@dataclass
class BasicConfig:
    """Core configuration shared across all RAG solutions."""

    openai_api_key: str = ""
    openai_base_url: str = "https://api.openai.com/v1"
    model_name: str = "gpt-4o"
    embedding_model: str = "text-embedding-3-small"
    milvus_host: str = "localhost"
    milvus_port: int = 19530
    milvus_collection: str = "m42_documents"
    top_k: int = 5
    temperature: float = 0.0
    max_tokens: int = 2048
    prompt_dir: str = "resources/prompts"
