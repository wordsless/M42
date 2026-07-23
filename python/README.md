# M42 Python — Modular RAG Framework

Python port of the M42 modular RAG framework. Implements 38 RAG enhancement algorithms
from pre-retrieval through LLM enhancement.

## Installation

```bash
pip install -e ".[dev]"
```

## Quick Start

```python
from m42_core.entity import Query
from m42_solutions.solution import NaiveRAG

rag = NaiveRAG()
answer = rag.answer(Query(text="What is RAG?"))
print(answer)
```

## Project Structure

```
python/
├── m42_core/          # Core abstractions (zero external deps)
│   ├── entity/        # Document, Query, Context, NER
│   ├── exception/     # Custom exceptions
│   ├── engine/        # StateMachine, Component, GenerationParams
│   ├── state/         # State marker base class
│   └── common/        # SnowflakeIdGenerator
├── m42_solutions/     # RAG algorithm implementations
│   ├── retriever/     # BM25, TF-IDF, BERT Dense, SPLADE, HyDe, Hybrid
│   ├── rewriter/      # RaFe, DMQR, RQ, BackTranslation, QOQA
│   ├── reranker/      # Model, Rule
│   ├── compressor/    # LLM Compressor
│   ├── indexer/       # RAPTOR, HippoRAG, GraphRAG, RAGtrans
│   ├── preprocessor/  # LLM NER, Semantic Graph
│   ├── enhancer/      # AAR, DPA
│   ├── solution/      # 16 RAG Solutions
│   ├── space/         # ActivitySpace implementations
│   └── state/         # State subclasses
├── tests/             # pytest test suite
└── resources/prompts/ # 35+ JSON prompt templates
```

## Development

```bash
# Run tests
pytest

# Lint
ruff check .

# Type check
mypy m42_core m42_solutions
```
