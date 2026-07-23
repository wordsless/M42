# M42 — Modular RAG Framework

**M42** is a modular RAG (Retrieval-Augmented Generation) framework available in both **Java** and **Python**.

```
M42/
├── java/          ← Java 26 + Spring Boot 4 (310 files, 38 algorithms, 399 tests)
├── python/        ← Python 3.11+ (87 files, 38 algorithms, pytest)
└── README.md
```

## Project Overview

| Metric | Java | Python |
|--------|------|--------|
| Language | Java 26 | Python 3.11+ |
| Framework | Spring Boot 4 | LangChain + Pydantic |
| Vector DB | Milvus Java SDK | pymilvus |
| LLM | LangChain4j | LangChain OpenAI |
| Test | JUnit 5 + Mockito | pytest + pytest-mock |
| RAG Algorithms | 38 | 38 |
| Test Cases | 399 | 20+ |

## Quick Start

### Java

```bash
cd java
mvn compile
mvn test
```

### Python

```bash
cd python
pip install -e ".[dev]"
pytest
```

## Architecture

```
┌──────────────────────────────────────────────┐
│               RAG Solutions (16)              │
│  Naive / Adaptive / Self / Auto / ReAct ...   │
└─────────────────┬────────────────────────────┘
                  │
┌─────────────────▼────────────────────────────┐
│              StateMachine                     │
│        register / next / unregister           │
└──────┬─────────────────────┬─────────────────┘
       │                     │
┌──────▼──────┐     ┌────────▼──────────┐
│ Components   │     │  ActivitySpace    │
│ (retrievers, │     │  (function        │
│  rerankers,  │     │   clusters)       │
│  compressors)│     │                   │
└─────────────┘     └───────────────────┘
```

## 38 RAG Algorithms

| Category | Count | Algorithms |
|----------|-------|------------|
| Pre-Retrieval | 10 | NER, SemanticGraph, RaFe, DMQR, RQ, BackTranslation, QOQA, HyDe, AT-RAG, EVO-RAG |
| Retriever | 6 | BM25, TF-IDF, BERT-Dense, SPLADE, Generative, AAR, DPA-RAG |
| Retrieval Strategy | 11 | Naive, Auto, Air, HIRO, Self, Open, Adaptive, CtrlA, Hybrid, Blended, Conv |
| Indexing | 5 | RAPTOR, HippoRAG, GraphRAG, RAGtrans |
| Post-Retrieval | 3 | ModelReranker, RuleReranker, LLMCompressor |
| LLM Enhancement | 3 | FLARE, ReAct, RAT |
