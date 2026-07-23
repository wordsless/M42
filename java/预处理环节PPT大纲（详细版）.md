# 预处理环节 PPT 大纲（详细版）

---

## Slide 1 封面

**M42 模块化 RAG 框架 — 预处理环节详解**

- M42 框架：Java 26 + Spring Boot 4，~27,000 行 Java 代码，16 种 RAG Solution，38 个 RAG 增强算法
- 预处理范围：从原始用户查询到达最终检索之间的所有增强步骤
- 核心原则：插拔式接口驱动，组件可独立替换、自由组合



## Slide 2 预处理环节在 M42 架构中的位置

```
用户输入
    │
    ▼
┌─────────────────────────────────────────────────────────────┐
│  预处理环节 (Pre-Processing Pipeline)                        │
│                                                             │
│  ┌──────────────┐  ┌───────────────┐  ┌───────────────────┐│
│  │ 查询重写      │  │ 输入增强       │  │ 索引增强           ││
│  │ QueryRewriter│  │ NERService    │  │ DocumentIndexer   ││
│  │ (6种实现)     │  │ SemGraphExtr  │  │ (4种实现)          ││
│  └──────┬───────┘  └───────┬───────┘  └────────┬──────────┘│
│         │                  │                    │           │
│         └────────┬─────────┴────────┬──────────┘           │
│                  │                  │                      │
│          rewrittenQuery          enhancedDocs              │
└──────────────────┼──────────────────┼──────────────────────┘
                   │                  │
                   ▼                  ▼
              ┌─────────────────────────────┐
              │    检索器 (Retriever)        │
              │   BM25 / BERT / SPLADE /    │
              │   Hybrid / Generative / HyDE │
              └─────────────┬───────────────┘
                            │
                            ▼
              ┌─────────────────────────────┐
              │    检索后增强                 │
              │  Enhancer → Reranker →      │
              │  Compressor                  │
              └─────────────┬───────────────┘
                            │
                            ▼
              ┌─────────────────────────────┐
              │    生成器 (LLM)              │
              └─────────────────────────────┘
```

---

## Slide 3 状态机编排：预处理如何集成到 Solution 管线

核心编排引擎：**`StateMachine`**（手写泛型状态机）

```java
// StateMachine — 泛型状态机
// Key: State 子类  Value: Function<Map, ?> 活动函数
// sm.next(StateClass, args) 执行并自动将结果存入 args
```

**标准 Solution 入口流程（AbstractRagSolution）：**

```
answer(text)
    │
    ├─ 1. ctx.put("rawQuery", new Query(text))
    │
    ├─ 2. sm.next(RawQueryRewriteState.class, ctx)
    │      → ActivitySpace.getRawQueryRewrite() 创建 Context
    │      → Context 承载: rawQuery → rewrittenQuery → references
    │
    ├─ 3. sm.next(NaiveRetrieveStrategyState.class, ctx)
    │      → 检索器以 rewrittenQuery 为输入
    │
    └─ 4. sm.next(GenerateAnswerState.class, ctx)
```

**数据流模型（Context）：**

```
Context
  ├── rawQuery: Query        ← 原始用户输入
  ├── rewrittenQuery: Query  ← 预处理重写后查询
  ├── conversations: List    ← 对话历史
  └── references: Map<Query, List<Document>>  ← 检索结果
```

**生命周期：** `answer()` → `Context` 贯穿全流程 → Solution 可任意插拔 State



## Slide 4-1 查询重写：QueryRewriter 接口与体系

**核心接口** — `m42-core/rewriter/QueryRewriter.java`：

```java
public interface QueryRewriter {
    List<String> rewrite(String query);
}
```

- 输入：原始查询字符串
- 输出：一个或多个重写后的查询变体
- 保障：至少包含原始查询作为回退
- M42 实现了 **6 种**不同的查询重写策略



## Slide 4-2 RQ-RAG 细化查询重写

**文件**：`rewriter/RQRewriter.java`

**三种策略（由 prompts 模板驱动）：**

| 策略 | 模板 | 效果 |
|------|------|------|
| **SIMPLE** | `simple_query_rewriting.json` | 基础改写，产生 1 个变体 |
| **PARALLEL** | `parallel_query_rewriting.json` | 多视角并行，产生 3 个变体 |
| **VERTICAL** | `vertical_query_rewriting.json` | 层级深度递进，产生 2 个变体 |

**动态策略选择**：通过 `refine_query_rewrite_action_select.json` 模板让 LLM 自动判断最优策略

```
selectStrategy("explain transformer attention mechanism")
    → LLM 分析: 需要多角度理解 → 返回 PARALLEL
    → 输出: [原文, "How does self-attention work in transformers?",
             "What are the key components of transformer attention?",
             "Explain scaled dot-product attention in detail"]
```

**适用场景**：查询语义模糊、需要多角度探索的开放式问题



## Slide 4-3 DMQR-RAG 多样多查询重写

**文件**：`rewriter/DMQRRewriter.java`

**五种策略：**

| 策略 | 全称 | 作用 |
|------|------|------|
| **CCE** | Contextual Clarity Enhancement | 上下文清晰度增强：补充丢失的语境信息 |
| **GQR** | Generative Query Reformulation | 生成式查询重构：用 LLM 重新组织查询 |
| **KWR** | Keyword-focused Rewriting | 关键词聚焦：提取和强化核心关键词 |
| **PAR** | Paraphrase-based Augmentation | 释义性增强：同义表述扩展 |
| **ADAPTIVE** | (默认) | LLM 自适应选择最优策略 |

**实现特点：**
- 每个策略对应一个独立的 prompts JSON 模板
- 默认启用量最大 4 个变体（含原始查询）
- 通过 `adaptive_template` 让 LLM 动态决策

**适用场景**：复杂查询需从不同视角拆解，如多实体交叉问题



## Slide 4-4 RaFe 检索增强反馈重写

**文件**：`rewriter/RaFeRewriter.java`

- 通过 `prompts/ReFe/RaFeQueryRewrite.json` 模板驱动
- LLM 生成多个不同表述的查询变体
- 默认最大变体数：3（含原始查询）

```
输入: "What causes acid rain?"
输出: ["What causes acid rain?",
      "What are the main causes of acid rain?",
      "What pollutants are responsible for acid rain?",
      "Explain the chemical process that causes acid rain."]
```

**核心目标**：提高检索覆盖率（Recall）
**适用场景**：高召回率要求的知识密集型任务



## Slide 4-5 QOQA 多视角子查询生成

**文件**：`rewriter/QOQARewriter.java`

- 从不同维度分解原始查询，生成多个优化子查询
- 通过 `prompts/QOQA/qoqa_query_rewrite.json` 驱动
- 默认最大子查询数：4

```
输入: "气候变化对经济的影响"
输出: ["气候变化对经济的影响",
      "气候变化导致的农业经济损失",
      "极端天气事件的经济成本",
      "碳减排政策对GDP的影响",
      "气候风险对金融市场的冲击"]
```

**适用场景**：宽泛查询需要全面覆盖多个子维度



## Slide 4-6 Back Translation 回译扩展

**文件**：`rewriter/BackTranslationRewriter.java`

- 通过 `prompts/BackTranslation/back_translate.json` 模板驱动
- 流程：原始查询 → LLM 翻译为中介语言 → LLM 翻译回原文 → 获得自然改写
- 输出始终包含 `[原始查询, 回译版本]`

```
输入: "The impact of artificial intelligence on healthcare"
步骤1: 翻译为中文 → "人工智能对医疗保健的影响"
步骤2: 翻译回英文 → "How artificial intelligence is transforming healthcare"
输出: ["The impact of artificial intelligence on healthcare",
      "How artificial intelligence is transforming healthcare"]
```

**适用场景**：单语同义表述挖掘、跨语言场景的查询增强



## Slide 4-7 HyDE 假设文档检索

**文件**：`retriever/HyDRetriever.java`

- 查询增强策略（归类在 Retriever 层，本质是预处理）
- **不是 QueryRewriter 接口的实现**，而是 Retriever 的一种包装

**流程：**
```
query("What is RAG?")
    │
    ├─ 1. LLM 生成假设文档
    │      "Retrieval-Augmented Generation (RAG) is an AI framework..."
    │
    ├─ 2. 用假设文档文本进行向量检索
    │      (而非直接用 query 原文)
    │
    └─ 3. 返回检索结果
```

**核心思想**：假设文档的 embedding 比原始 query 更接近真实文档的 embedding 分布
**降级策略**：无 LLM 可用时退化为普通稠密检索



## Slide 4-8 EVO-RAG 中的子查询重写

**文件**：`solution/EvolvingRAG.java` + `space/EvolvingRagActivitySpace.java`

EVO-RAG 状态机中，预处理内嵌在 Route → 行动循环的每个步骤：

```
DETECT(路由决策)
    ├─ SR (SubQuery Rewrite) — 子查询重写: 基于当前证据生成新的子查询
    ├─ BT (Back Translate) — 回译扩展: 对已有查询进行同义转换
    ├─ ST (Stop) — 停止检索，直接生成答案
    └─ RJ (Reject) — 拒绝回答（证据不足）

执行流程：
while (stepT < maxSteps) {
    action = sm.next(DETECT.class, ctx);  // LLM 路由决策
    switch (action) {
        case "SR" → 子查询重写 → 检索 → 证据累积
        case "BT" → 回译扩展 → 检索 → 证据累积
        case "ST" → 生成最终答案
        case "RJ" → 拒绝回答
    }
}
```

- `maxSteps` 默认 6 步
- 前一半步骤为 DISCOVERY 阶段，后一半为 REFINEMENT 阶段



## Slide 5-1 输入增强：NER 实体识别

**核心接口** — `m42-core/preprocessor/NERService.java`：

```java
public interface NERService {
    List<NER> extract(String text);
}
```

**NER 实体模型** — `entity/NER.java`：

```java
public class NER {
    private String text;      // 实体文本（如 "Albert Einstein"）
    private String entity;    // 实体类型（如 "PERSON", "LOCATION", "ORGANIZATION"）
    private int start;        // 在原文中的起始位置
    private int end;          // 在原文中的结束位置
}
```

**LLMNERService 实现** — `preprocessor/LLMNERService.java`：

- 通过 `ChatModelRequestTemplate` 克隆方式调用 LLM（模板：`prompts/NER.json`）
- 调用链：`NERService.extract(text)` → `LLMNERService.extract(text)` → `delegator.delegate(template)` → 解析 JSON 结果
- 支持两种 JSON 格式的 LLM 响应
  - 数组格式：`[{"name":"...","type":"..."}, ...]`
  - 嵌套格式：`{"entities":[{"name":"...","type":"..."}, ...]}`
- 空安全：null/blank 输入返回 `List.of()`
- NER 结果注入 `Query.NERs` 字段，供下游 `SemanticGraphExtractor` 或 `GraphRAGIndexer` 使用

**Spring Boot 自动配置** — `preprocessor/NERServiceConfig.java`：
- `@ConditionalOnMissingBean`：用户可提供自己的 `NERService` 实现
- `prompts/NER.json` 从 classpath 加载

**Query 实体关联：**

```java
public class Query {
    private List<NER> NERs;     // ← NER 结果存储于此
    private List<String> topics; // ← 主题标签
}
```



## Slide 5-2 输入增强：语义层次图构建

**文件**：`preprocessor/SemanticGraphExtractor.java`

基于 NER 结果构建**三层语义层次图**：

```
输入文本 + NER 实体列表
    │
    ├─ 1. 统计实体频率 (freq map)
    ├─ 2. 滑动窗口共现检测 (window=20 tokens)
    ├─ 3. 按频率+共现度分层
    │
    ▼
SemanticGraph
  ├── source: 原始文本
  └── levels:
      ├── Level 0 「核心主题」— 频率≥50%阈值 且 ≥2个共现实体
      │     例: {name:"quantum computing", type:"FIELD", freq:5, related:[AI, algorithm]}
      │
      ├── Level 1 「子主题」— 频率≥25%阈值 或 ≥1个共现实体
      │     例: {name:"quantum entanglement", type:"CONCEPT", freq:2, related:[qubit]}
      │
      └── Level 2 「细节」— 低频/独立实体
            例: {name:"Bell's inequality", type:"TERM", freq:1, related:[]}
```

**共现检测算法**：`buildCooccurrence()` 方法
- 将文本按空格分割为 words
- 记录每个实体的所有出现位置（word index）
- 任意两个实体若在 20 个 word 窗口内同时出现，则标记为共现
- 复杂度：O(n²)，n = 实体数（通常 < 100）

**应用**：查询理解、上下文扩展、主题识别、GraphRAG 的实体关系构建



## Slide 6-1 索引增强：DocumentIndexer 接口与体系

**核心接口** — `m42-core/indexer/DocumentIndexer.java`：

```java
public interface DocumentIndexer {
    List<Document> index(List<Document> documents);
}
```

- 输入：原始文档列表
- 输出：增强后文档列表（在检索前完成）
- M42 实现了 **4 种**不同的索引增强策略



## Slide 6-2 RAPTOR 分层摘要树索引

**文件**：`indexer/RaptorIndexer.java`

**算法流程：**

```
原始文档列表
    │
    ├─ 1. 分块 (chunkSize 默认 500 字符)
    │      → List<IndexNode> 叶节点
    │
    ├─ 2. 向量化 (TextEmbeddingService.embed)
    │      → 每个节点获得 float[] embedding
    │
    ├─ 3. 贪心聚类 (Cosine 相似度 ≥ clusterThreshold=0.75)
    │      → 将相似节点归入同一簇
    │
    ├─ 4. LLM 摘要生成 (summaryTemplate)
    │      → 每簇生成一个摘要父节点
    │
    └─ 5. 递归 (直到当前层节点数 ≤ targetLevelSize=5)
           → 输出多层级树结构
```

**文档展示格式**：
```
L0:1 quantum_computing_intro (chunk) — 原始分块
L1:C1 Cluster 1_C1 — 聚类摘要
L2:C2 Cluster 2_C2 — 更高层摘要
```

**聚类算法**：简单贪心（非 K-means）
- 对未分配的节点，以其为锚点
- 收集 cosine ≥ threshold 的节点为一簇
- 簇 embedding = 成员 embedding 均值

**降级策略**：LLM 调用失败时截取摘要文本前 `chunkSize*2` 字符

**适用场景**：大规模语料库需要层级化快速定位相关文档



## Slide 6-3 HippoRAG 知识图谱索引

**文件**：`indexer/HippoRagIndexer.java`

**索引构建流程：**

```
文档列表
    │
    ├─ 1. LLM NER 提取实体
    │      → 实体集合 (大小写+专有名词兜底)
    │      → 建立 实体↔文档 双向索引
    │
    ├─ 2. LLM 关系提取
    │      → subject —[relation]→ object 三元组
    │      → 构建邻接表: Map<实体, Map<关系, Set<目标实体>>>
    │
    └─ 3. 文档增强：注入 KG 上下文
           → 在文档内容前附加 "[KG] Einstein —[works_at]→ IAS
                                            Einstein —[developed]→ Relativity"
```

**查询时扩展**：
```java
// queryKgContext(Query query)
// 1. 从查询中提取实体（字符串包含匹配）
// 2. 沿邻接表多跳扩展（hopCount 默认 1）
// 3. 返回格式: "Einstein —[works_at]→ IAS\nEinstein —[developed]→ Relativity"
```

**内部数据结构**：
```
knowledgeGraph: Map<String, Map<String, Set<String>>>
  // 实体 → { 关系 → [目标实体列表] }
  // 例: "Einstein" → { "works_at" → ["IAS", "Patent Office"],
  //                     "developed" → ["Relativity", "Photoelectric Effect"] }

docEntities: Map<Long, Set<String>>
  // 文档 ID → 该文档包含的实体集

entityDocs: Map<String, Set<Long>>
  // 实体 → 包含该实体的文档 ID 集合
```

**适用场景**：需要实体关系推理的知识密集型问答、多实体交叉查询



## Slide 6-4 GraphRAG 实体关系图索引

**文件**：`indexer/GraphRAGIndexer.java`

**与 HippoRAG 的区别**：
- HippoRAG 使用 LLM 进行显式关系提取（subject-relation-object 三元组）
- GraphRAG 更侧重共现图 + 模式匹配

**索引流程：**
```
文档列表
    │
    ├─ 1. NER 实体提取（通过 NERService）
    │      → docEntities + entityDocs 双向索引
    │      → entityFrequency: 实体跨文档出现次数
    │
    ├─ 2. 共现图构建
    │      → 同一文档的所有实体两两连接 "co_occurs_with"
    │      → 例: Einstein —[co_occurs_with]→ Relativity
    │
    ├─ 3. 关系模式提取
    │      → 200 字符窗口内检测关系词
    │      → 内置关系词表: is_a, part_of, located_in, contains, related_to,
    │                       works_at, studies, develops, creates, manages, uses
    │      → 匹配不到则默认 "related_to"
    │
    ├─ 4. 文档增强：图上下文注入
    │      → "[Graph Context]\nEinstein —[works_at]→ IAS\n...\n\n[原文]"
    │      → 同时附加实体频率信息
    │
    └─ 5. 提供 queryGraph() 接口
           → queryGraph(seedEntities, maxHops) 返回多跳扩展实体集
```

**统计信息（getStats）**：
```json
{"entities": 128, "relations": 452, "documents": 50, "indexed": true}
```

**适用场景**：文档间存在复杂关系的领域（多源知识库、科研文献、百科条目）



## Slide 6-5 RAGtrans 文档间语义关联增强

**文件**：`indexer/RAGtransIndexer.java`

**算法流程：**
```
文档列表
    │
    ├─ 1. TF 词频向量化
    │      → Map<term, frequency> 去除停用词（≤2字符过滤）
    │
    ├─ 2. Cosine 相似度矩阵
    │      → 两两计算文档间相似度
    │      → 过滤低于 threshold=0.3 的弱关联
    │
    ├─ 3. 跨文档引用
    │      → 每个文档选取 Top-K 最相似文档（默认 5 篇）
    │      → 按相似度降序排列
    │
    └─ 4. 文档增强：注入引用上下文
           → "[原文]\n\n[Cross References]\n[1] 标题: 内容摘要(截断200字)\n[2] ..."
```

**长度控制**：引用内容截断到 200 字符

**适用场景**：文档主题间存在强关联的企业知识库、技术文档集合



## Slide 7-1 检索后增强：RetrieverEnhancer（增强器）

**核心接口** — `m42-core/enhancer/RetrieverEnhancer.java`：

```java
public interface RetrieverEnhancer {
    List<Document> enhance(Query query, List<Document> docs);
}
```

### AAR Enhancer — 自适应查询调整增强

**文件**：`enhancer/AAREnhancer.java`

流程：
```
原始检索结果 docs
    │
    ├─ 1. LLM 自适应调整查询表示
    │      → 输出 adaptedQuery
    │
    ├─ 2. 用 adaptedQuery 执行二次检索
    │      → 获得 adaptedDocs
    │
    └─ 3. 合并去重
           → adaptedDocs 优先，原始 docs 补充
           → LinkedHashSet 保留顺序
```

查询调整的 JSON 格式：
```json
{"adapted_query": "What are the economic impacts of climate change on agriculture?"}
```



## Slide 7-2 DPA Enhancer — 双偏好对齐增强

**文件**：`enhancer/DPAEnhancer.java`

**核心逻辑**：
```java
// 每个文档评估两个维度
relevance: 0-10  (与查询的相关性)
helpfulness: 0-10 (对回答的有用性)

// 过滤条件: relevance ≥ 0.5 且 helpfulness ≥ 0.5

// 排序: relevance * 0.6 + helpfulness * 0.4 降序
```

**LLM 评分响应解析**：
```json
{"relevance": 8, "helpfulness": 7}
// 或
{"relevance_score": 8.5, "helpfulness_score": 6.0}
```

**降级策略**：非 JSON 响应时提取 high/medium/low 关键词
- high → relevance=0.8, helpfulness=0.8
- medium → 0.5, 0.5
- low → 0.2, 0.2

**效果**：可配置阈值过滤低质量片段，保留高价值上下文



## Slide 8-1 检索后增强：Reranker（重排序）

### Model Reranker — LLM 评分重排序

**文件**：`reranker/ModelReranker.java`

```
输入: query + 文档列表
    │
    ├─ 对每个文档:
    │      → 构建 prompt: "Document: 标题 — 内容..."
    │      → LLM 返回 0-10 分数
    │      → 规范化: 分数 0-10 或 0-100 均自动归一化
    │
    └─ 按分数降序重排
```

**分数解析**：支持纯数字、`{"score": 8.5}`、`{"relevance_score": 9}` 三种格式



## Slide 8-2 Rule Reranker — 规则重排序

**文件**：`reranker/RuleReranker.java`

**评分模型**（无需 LLM 调用，亚毫秒级）：

| 维度 | 权重 | 说明 |
|------|------|------|
| 位置偏差 | 0.3 | 越靠前的文档原始分越高（滑动窗口前 10 个） |
| 关键词匹配 | 0.4 | 查询关键词在文档内容+标题中的出现次数（标题匹配双倍计分） |
| 长度评分 | 0.1 | 50-2000 字符为最佳范围，过长或过短均惩罚 |
| 标题加分 | 0.2 | 有标题的文档加分（默认都有） |

**关键词提取规则**：转小写 → 去除非字母数字 → 过滤 ≤2 字符的短词

**适用场景**：需要快速、低成本、确定性重排序的延迟敏感场景



## Slide 9 检索后增强：LLM Compressor（压缩）

**文件**：`compressor/LLMCompressor.java`

**核心接口** — `m42-core/compressor/Compressor.java`：

```java
public interface Compressor {
    String compress(Query query, List<Document> docs);
}
```

**LLMCompressor 流程**：
```
多个检索文档
    │
    ├─ 1. 拼接上下文
    │      "Query: ...\n\nRetrieved Documents:\n[1] 标题: 内容\n[2] ..."
    │
    ├─ 2. LLM 合并压缩
    │      → 保留关键信息，显著缩短文本长度
    │      → 压缩比可从日志观察: "压缩前 5000 chars → 压缩后 800 chars"
    │
    ├─ 3. 长度控制 (maxCompressedLength 默认 2000 字)
    │      → 超过时截断 + "...[truncated]"
    │
    └─ 返回精简上下文字符串
```

**降级策略**：无 LLM 时简单截断到最大长度

**适用场景**：防止超出 LLM context window、减少 LLM 调用成本



## Slide 10 各环节组合模式与决策树

```
                    ┌──────────────────┐
                    │  用户输入查询      │
                    └────────┬─────────┘
                             │
              ┌──────────────┴──────────────┐
              │     查询复杂度判断            │
              │  (Adaptive-RAG / Auto-RAG)    │
              └──────┬──────────────┬──────┘
                     │              │
              简单问题          复杂问题
                     │              │
              ┌──────▼──────┐ ┌─────▼──────────────────┐
              │ 单次检索     │ │ 查询重写               │
              │ (NaiveRAG)  │ │ RQ/DMQR/RaFe/QOQA/回译 │
              └──────┬──────┘ └─────┬──────────────────┘
                     │              │
                     └──────┬───────┘
                            │
              ┌─────────────▼────────────┐
              │   检索器 (Retriever)      │
              │   BM25 / BERT / SPLADE / │
              │   Hybrid / Generative    │
              │   + HyDE 预处理增强       │
              └─────────────┬────────────┘
                            │
              ┌─────────────▼────────────┐
              │   检索后增强               │
              │   AAR/DPA Enhancer        │
              │   → Model/Rule Reranker   │
              │   → LLM Compressor        │
              └─────────────┬────────────┘
                            │
              ┌─────────────▼────────────┐
              │   LLM 生成最终答案         │
              └──────────────────────────┘
```

**索引增强在不同时间介入的差异**：

```
         离线索引阶段                        在线查询阶段
    ┌──────────────────────┐         ┌──────────────────────┐
    │ RAPTOR 构建摘要树     │         │ 查询重写 (6种)        │
    │ HippoRAG 构建KG      │         │ NER → 语义图         │
    │ GraphRAG 构建关系图   │         │ 检索后增强(Enhancer/  │
    │ RAGtrans 文档关联     │         │   Reranker/Compressor)│
    └──────────────────────┘         └──────────────────────┘
              │                               │
              └───────────────┬───────────────┘
                              │
                     ┌───────▼───────┐
                     │  向量库/KG     │
                     │  (Milvus)     │
                     └───────────────┘
```



## Slide 11 场景推荐速查表

| 需求场景 | 推荐预处理组合 | 延迟权衡 |
|----------|---------------|----------|
| 低延迟简单问答 | RQ-RAG SIMPLE + NaiveRAG | 最低 |
| 高召回率知识问答 | RaFe + QOQA + HyDE + HybridRetriever | 中等 |
| 复杂实体关系推理 | HippoRAG + GraphRAG + DMQR | 较高 |
| 大规模语料层级检索 | RAPTOR + RAGtrans | 中等（离线索引） |
| 多步推理+证据累积 | EVO-RAG (SR/BT 循环) | 最高 |
| 质量敏感的精确回答 | Self-RAG + ModelReranker + DPA + Compressor | 高 |
| 通用高性价比 | Adaptive-RAG + DMQR | 自适应 |



## Slide 12 总结：预处理在 M42 中的设计哲学

```
                       插拔式接口体系
         ┌────────────┬────────────┬──────────────┐
         │QueryRewriter│ NERService  │DocumentIndexer│
         │Reranker     │ Compressor  │RetrieverEnhancer│
         └────────────┴────────────┴──────────────┘
                │            │              │
         ┌──────┴───┐  ┌────┴────┐  ┌──────┴──────┐
         │ 6种实现  │  │ 2种实现 │  │ 4种实现      │
         └──────────┘  └─────────┘  └─────────────┘
                │            │              │
                └────────────┴──────────────┘
                           │
                    StateMachine 编排
                           │
                      Solution 层
                (NaiveRAG / EvolvingRAG /
                 AdaptiveRAG / SelfRAG / AutoRAG / AT-RAG ...)
```

**六大设计原则：**

1. **接口优先**：每个环节定义清晰接口，实现可插拔替换
2. **模板驱动**：所有 LLM 调用通过 JSON prompt 模板配置（35+ 模板），无硬编码
3. **状态机编排**：预处理步骤作为 State 注册，执行顺序在 Solution 中显式控制
4. **多层兜底**：每个预处理组件都有降级策略（LLM 不可用时不崩溃）
5. **上下文物联**：Context 对象贯穿全流程，rawQuery → rewrittenQuery → NERs → references 逐步丰富
6. **测试覆盖**：399 个测试用例全覆盖，接口和实现均有对应单元测试
