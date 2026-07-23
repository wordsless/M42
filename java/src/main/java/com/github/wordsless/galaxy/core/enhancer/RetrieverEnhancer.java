package com.github.wordsless.galaxy.core.enhancer;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.List;

/**
 * RetrieverEnhancer — 检索增强器接口（Phase 3.2.2 Retriever-LLM Alignment）。
 *
 * <p>在检索完成后对结果进行增强处理，例如通过 LLM 调整查询表示、
 * 对文档进行偏好对齐重新排序、或过滤低质量片段。
 *
 * <p>可插入到 retrieve() 和 generate() 之间作为增强步骤。
 */
public interface RetrieverEnhancer {

    /**
     * 对检索结果进行增强处理。
     *
     * @param query 原始查询
     * @param docs  检索到的文档列表
     * @return 增强后的文档列表
     */
    List<Document> enhance(Query query, List<Document> docs);
}
