# 预处理环节 PPT 大纲

## 1. 为什么需要预处理

- 原始用户查询与文档在语义空间上存在差异（词汇鸿沟、表述模糊）
- 原始文档结构松散，缺乏语义关联，直接检索效果受限
- 预处理环节的目标：缩小查询与文档的语义差距，提升检索召回率和精准度

## 2. M42 预处理体系总览

- M42 预处理环节覆盖三大维度：
  - **查询重写**（Query Rewriting）：原始查询 → 多重优化查询变体
  - **输入增强**（Input Enhancement）：NER 实体识别 → 语义层次图构建
  - **索引增强**（Index Enhancement）：文档预索引 → 多层级结构化知识库
- 全部以插拔式接口驱动，各实现可独立替换和组合

## 3. 查询重写（Query Rewriting）

### 3.1 核心接口：`QueryRewriter`

- 输入：原始查询字符串
- 输出：一个或多个重写后的查询变体
- 保障：至少包含原始查询作为回退

### 3.2 RQ-RAG 细化查询重写

- 动态策略选择：SIMPLE（基础改写）/ PARALLEL（多视角并行）/ VERTICAL（层级递进）
- LLM 自动选择最优策略（`refine_query_rewrite_action_select` 模板）
- 适用场景：查询语义模糊时的多角度探索

### 3.3 DMQR-RAG 多样多查询重写

- 支持五种策略：
  - **CCE** — 上下文清晰度增强
  - **GQR** — 生成式查询重构
  - **KWR** — 关键词聚焦重写
  - **PAR** — 释义性增强
  - **ADAPTIVE** — LLM 自适应选择
- 适用场景：复杂查询需要从不同视角拆解

### 3.4 RaFe 检索增强反馈重写

- 通过 LLM 生成多个不同表述的查询变体
- 核心目标：提高检索覆盖率（Recall）
- 适用场景：高召回率要求的知识密集型任务

### 3.5 QOQA 多视角子查询生成

- 从不同维度分解原始查询，生成多个优化子查询
- 提升检索结果的多样性和覆盖率
- 适用场景：宽泛查询的全面检索

### 3.6 Back Translation 回译扩展

- 将查询翻译为中介语言再翻译回原文
- 利用语义等价变换获得自然改写
- 适用场景：单语同义表述挖掘

### 3.7 HyDE 假设文档检索

- 用 LLM 根据查询生成"假设文档"（Hypothetical Document）
- 用假设文档的文本进行向量检索，缩短 query-doc 语义差距
- 适用场景：embedding 空间中查询与文档分布差异较大的场景

## 4. 输入增强（Input Enhancement）

### 4.1 NER 命名实体识别

- **核心接口**：`NERService.extract(text)` → 实体列表
- 两种实现：
  - **LLMNERService**：通过 ChatModelRequestTemplate 调用 LLM 抽取命名实体
  - 用户可自实现 `NERService` 替换（`@ConditionalOnMissingBean`）
- 抽取结果包含实体名称、类型、位置
- 输出注入 `Query.NERs` 字段，供下游使用

### 4.2 语义层次图构建（SemanticGraphExtractor）

- 基于 NER 结果构建三层语义层次图：
  - **Level 0 「核心主题」** — 高频繁共现实体（频率≥50%阈值且≥2个共现实体）
  - **Level 1 「子主题」** — 中频繁共现实体
  - **Level 2 「细节」** — 低频/独立实体
- 共现关系通过滑动窗口（5个词窗口）检测
- 应用：查询理解、上下文扩展、主题识别

## 5. 索引增强（Index Enhancement）

### 5.1 核心接口：`DocumentIndexer`

- 输入：原始文档列表
- 输出：增强后的文档列表（附加索引上下文）
- 不同实现对应不同的索引增强策略

### 5.2 RAPTOR 分层摘要树索引

- **流程**：文档分块 → 向量聚类 → LLM 摘要 → 递归构建多层摘要树
- 聚类策略：Cos 相似度贪心聚类（默认阈值 0.75）
- 底层为原始文档块，上层为递归摘要节点
- 检索策略：先检索摘要树顶层，再从相关叶节点取全文
- 适用场景：大规模语料库的层级检索

### 5.3 HippoRAG 知识图谱索引

- **流程**：LLM NER 提取实体 → LLM 提取三元组关系 → 构建邻接表
- 支持查询时的多跳图谱扩展（1-2 跳）
- 输出为 `[KG] 实体 —[关系]→ 目标` 格式的上下文
- 适用场景：需要实体关系推理的知识密集型问答

### 5.4 Graph RAG 实体关系图索引

- **流程**：NER → 文档级共现图 → 关系模式提取 → 图上下文注入
- 记录实体频率、共现关系和显式关系三元组
- 支持 `queryGraph(seedEntities, maxHops)` 多跳查询
- 适用场景：文档间存在复杂关系的领域（如多源知识库）

### 5.5 RAGtrans 文档间语义关联

- **流程**：TF 向量化 → Cosine 相似度矩阵 → 跨文档引用
- 基于词频向量计算文档间相似度（支持阈值过滤）
- 为每个文档注入 Top-K 最相似文档的引用上下文
- 适用场景：文档主题间存在强关联的知识库

## 6. 检索后增强（作为预处理到生成的可选中间环节）

### 6.1 Retriever Enhancer（检索增强器）

- **核心接口**：`RetrieverEnhancer.enhance(query, docs)`
- **AAR Enhancer**：LLM 自适应调整查询表示后重新检索
- **DPA Enhancer**：LLM 对每个文档评估相关性+有用性双维度评分，过滤低质量片段

### 6.2 Reranker（重排序）

- **核心接口**：`Reranker.rerank(query, docs)`
- **Model Reranker**：LLM 逐文档 0-10 评分后降序重排
- **Rule Reranker**：基于位置、关键词匹配度、文档长度等规则加权

### 6.3 Compressor（上下文压缩）

- **核心接口**：`Compressor.compress(query, docs)`
- **LLMCompressor**：LLM 合并压缩多个文档为精简上下文
- 防止超出 LLM context window，保留最关键信息

## 7. 预处理在 M42 架构中的集成模式

- 基于 StateMachine 的链式编排：`RawQueryRewrite → Retrieve → Generate`
- `AbstractRagSolution.answer(text)` 入口管线
- `Context` 贯穿全流程：承载 rawQuery → rewrittenQuery → references 流转
- 查询重写结果写入 `Context.rewrittenQuery`，检索器以重写后查询为输入
- NER 结果附着于 `Query.NERs`，语义图由 `SemanticGraphExtractor` 用于查询理解
- 索引增强在文档侧完成，检索前已持久化到向量库/知识图谱中
- 各组件均提供接口和默认实现，可插拔替换

## 8. 总结与最佳实践

- 预处理是决定 RAG 系统效果上限的关键环节
- M42 覆盖了预处理的全链路：查询层（重写）→ 输入层（NER/语义图）→ 存储层（索引增强）→ 后处理层（增强/重排/压缩）
- 不同场景推荐：
  - **高召回率需求** → RaFe / QOQA / 多查询并行
  - **多步推理需求** → EVO-RAG 的 Route → SR/BT/ST 子查询重写
  - **复杂实体关系** → HippoRAG / Graph RAG 的知识图谱索引
  - **大规模语料库** → RAPTOR 分层摘要树 + RAGtrans 文档关联
  - **低延迟场景** → RQ-RAG SIMPLE 单次改写 + Rule Reranker
- 预处理组件可自由组合（如 QRewriter + NER + GraphRAGIndexer），由 M42 的插拔接口和 StateMachine 编排驱动
