from dataclasses import dataclass, field


@dataclass
class GenerationParams:
    """Parameters for LLM text generation."""
    temperature: float = 0.7
    max_tokens: int = 2048
    top_p: float = 1.0
    top_k: int = 0
    stop_sequences: list[str] = field(default_factory=list)
    seed: int | None = None
    model: str = ""
