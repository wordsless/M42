# M42 — Modular RAG Framework

[![Java](https://img.shields.io/badge/Java-26-blue)](java/)
[![Python](https://img.shields.io/badge/Python-3.11+-green)](python/)
[![Tests](https://img.shields.io/badge/tests-440%20passed-brightgreen)]()
[![License](https://img.shields.io/badge/license-MIT-lightgrey)]()

**M42** is a modular RAG framework with dual Java and Python implementations. It provides a complete pipeline of 38 RAG enhancement algorithms — from pre-retrieval query rewriting to post-generation self-reflection.

```
M42/
├── java/         ← Java 26 + Spring Boot 4    (310 files, 399 tests)
├── python/       ← Python 3.11 + LangChain     (101 py files, 41 tests)
└── README.md
```

## ✨ Features

- **38 RAG Algorithms** — Implemented in both Java and Python, covering the full RAG pipeline
- **StateMachine Engine** — Generic, type-safe pipeline orchestration with register/next/unregister
- **ActivitySpace** — Functional cluster abstraction for composable RAG strategies
- **Zero-dependency Core** — `m42-core` has no external dependencies; all integrations live in `m42-solutions`
- **Dual Language** — Identical architecture in Java and Python; choose the right tool for the job

## 🚀 Quick Start

### Java

```bash
cd java
mvn compile          # build
mvn test             # 399 tests
```

### Python

```bash
cd python
python -m venv .venv && source .venv/bin/activate
pip install -e ".[dev]"
pytest               # 41 tests
```

```python
from m42_solutions.solution import NaiveRAG

rag = NaiveRAG(retriever=my_retriever, llm=my_llm)
answer = rag.answer("What is RAG?")
```

## 🏗 Architecture

```
┌────────────────────────────────────────────────────────┐
│                  RAG Solutions (16)                     │
│   Naive │ Adaptive │ Self │ Auto │ ReAct │ FLARE ...    │
└──────────────────────┬─────────────────────────────────┘
                       │ extends
┌──────────────────────▼─────────────────────────────────┐
│                   StateMachine                          │
│           register(state, handler) → next(states, ctx)   │
└──────────┬────────────────────────────┬────────────────┘
           │                            │
┌──────────▼──────────┐   ┌─────────────▼───────────────┐
│     Components       │   │      ActivitySpace          │
│  Retriever/Reranker/  │   │  SelfRag / AdaptiveRag /    │
│  Compressor/Rewriter  │   │  AdaptivityRag              │
└─────────────────────┘   └─────────────────────────────┘
```

## 📦 38 RAG Algorithms

| Category | Count | Algorithms |
|----------|:-----:|------------|
| **Pre-Retrieval** | 10 | LLMNER, SemanticGraph, RaFe, DMQR (5 strategies), RQ (3 strategies), BackTranslation, QOQA, HyDe, AT-RAG, EVO-RAG |
| **Retriever** | 7 | BM25, TF-IDF, BERT-Dense (DPR/ColBERT/Contriever/BGE), SPLADE v3, Generative (ListGR/PAG), Hybrid, HyDe |
| **Retrieval Strategy** | 11 | Naive, Auto, Air (MCTS), HIRO, Self, Open, Adaptive, CtrlA, Blended, Conv, Evolving |
| **Indexing** | 4 | RAPTOR, HippoRAG (KG), GraphRAG, RAGtrans |
| **Post-Retrieval** | 3 | ModelReranker, RuleReranker, LLMCompressor |
| **LLM Enhancement** | 3 | FLARE, ReAct, RAT |

## 📊 Test Coverage

| Module | Language | Tests | Status |
|--------|----------|:-----:|--------|
| `m42-core` | Java | 8 | ✅ |
| `m42-solutions` | Java | 391 | ✅ |
| `m42-core` | Python | 22 | ✅ |
| `m42-solutions` | Python | 19 | ✅ |
| **Total** | | **440** | ✅ |

## 🔧 Tech Stack

| Layer | Java | Python |
|-------|------|--------|
| Language | Java 26 (Records, Pattern Matching) | Python 3.11+ (dataclass, Protocol) |
| DI | Spring Boot 4 | Manual factory |
| LLM | LangChain4j | LangChain + OpenAI |
| Vector DB | Milvus Java SDK | pymilvus |
| Serialization | Jackson | Pydantic / dataclasses |
| Test | JUnit 5 + Mockito + AssertJ | pytest + pytest-mock |

## 📄 License

MIT
