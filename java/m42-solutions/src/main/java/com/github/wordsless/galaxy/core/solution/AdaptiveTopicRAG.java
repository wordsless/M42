package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.space.AdaptiveTopicRagActivitySpace;
import com.github.wordsless.galaxy.core.state.GenerateAnswerState;
import com.github.wordsless.galaxy.core.state.State;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;

import java.util.*;
import java.util.logging.Logger;

/**
 * AdaptiveTopicRAG — 自适应主题 RAG 方案 (AT-RAG)。
 *
 * <p>根据原始论文 "Adaptive Topic RAG" 实现：
 * <ol>
 *   <li><b>Topic Decomposition</b> — 将复杂查询分解为多个子主题</li>
 *   <li><b>Iterative Topic Retrieval &amp; Filtering</b> — 对每个主题进行检索和相关性过滤</li>
 *   <li><b>Evidence Accumulation</b> — 跨迭代累积并去重证据</li>
 *   <li><b>Answer Generation</b> — 基于累积的证据库生成最终回答</li>
 * </ol>
 */
public class AdaptiveTopicRAG extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(AdaptiveTopicRAG.class.getName());

    private final AdaptiveTopicRagActivitySpace space;
    private final int maxIterations;

    public AdaptiveTopicRAG(AdaptiveTopicRagActivitySpace space, int maxIterations) {
        this.space = space;
        this.maxIterations = maxIterations > 0 ? maxIterations : 3;
    }

    public AdaptiveTopicRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(TopicDecomposeState.class, space.getTopicDecompose());
        sm.register(TopicRetrieveState.class, space.getTopicRetrieve());
        sm.register(TopicFilterState.class, space.getTopicFilter());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @SuppressWarnings("unchecked")
    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[AdaptiveTopicRAG] No context available";

        Query originalQuery = context.getRewrittenQuery() != null ? context.getRewrittenQuery() : context.getRawQuery();
        if (originalQuery == null) return "[AdaptiveTopicRAG] No query available";

        // Step 1: Topic Decomposition — 将查询分解为多个子主题
        List<String> topics = sm.next(TopicDecomposeState.class, ctx);
        if (topics == null || topics.isEmpty()) {
            topics = List.of(originalQuery.getText());
        }
        ctx.put("adaptiveTopicList", topics);
        ctx.put("adaptiveTopicEvidencePool", new ArrayList<Document>());

        log.fine("AdaptiveTopicRAG decomposed into " + topics.size() + " topics: " + topics);

        // Step 2: Iterative Topic Retrieval & Filtering — 逐主题检索和过滤
        int iterationCount = Math.min(topics.size(), maxIterations);
        for (int i = 0; i < iterationCount; i++) {
            String currentTopic = topics.get(i);
            ctx.put("adaptiveTopicCurrent", currentTopic);
            ctx.put("adaptiveTopicIteration", i);

            log.fine("AdaptiveTopicRAG iteration " + i + " processing topic: " + currentTopic);

            // 2a. Retrieve documents for current topic
            Object docsObj = sm.next(TopicRetrieveState.class, ctx);
            List<Document> docs = docsObj instanceof List ? (List<Document>) docsObj : null;
            if (docs == null || docs.isEmpty()) continue;

            log.fine("AdaptiveTopicRAG retrieved " + docs.size() + " docs for topic: " + currentTopic);

            // 2b. Filter documents by relevance to query and topic
            Object filteredObj = sm.next(TopicFilterState.class, ctx);
            List<Document> filtered = filteredObj instanceof List ? (List<Document>) filteredObj : null;
            if (filtered == null || filtered.isEmpty()) continue;

            log.fine("AdaptiveTopicRAG filtered " + filtered.size() + " relevant docs for topic: " + currentTopic);

            // 2c. Accumulate evidence into pool with dedup by document ID
            List<Document> pool = (List<Document>) ctx.get("adaptiveTopicEvidencePool");
            Set<Long> seenIds = new HashSet<>();
            for (Document d : pool) seenIds.add(d.getId());
            for (Document d : filtered) {
                if (seenIds.add(d.getId())) {
                    pool.add(d);
                }
            }
        }

        log.fine("AdaptiveTopicRAG accumulated " + ((List<Document>) ctx.get("adaptiveTopicEvidencePool")).size() + " docs in evidence pool");

        // Step 3: Answer Generation — 基于证据库生成最终回答
        return sm.next(GenerateAnswerState.class, ctx);
    }

    // ==================== Custom States ====================

    public static class TopicDecomposeState extends State {}
    public static class TopicRetrieveState extends State {}
    public static class TopicFilterState extends State {}
}
