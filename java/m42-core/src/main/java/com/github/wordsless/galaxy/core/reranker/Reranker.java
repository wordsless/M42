package com.github.wordsless.galaxy.core.reranker;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.List;

/**
 * Reranker — 检索结果重排序接口。
 *
 * <p>对检索返回的文档列表重新打分排序，将最相关的文档排在前面。
 * 实现方式可以是基于 Cross-Encoder 模型、LLM 评分、或规则加权。
 *
 * <p>接口设计为 {@code List<Document> → List<Document>} 的转换，
 * 可插入到任意 solution 的检索和生成步骤之间。
 */
public interface Reranker {

    /**
     * 对文档列表重新排序。
     *
     * @param query  原始查询
     * @param docs   待重排序的文档列表
     * @return 按相关性降序排列的文档列表
     */
    List<Document> rerank(Query query, List<Document> docs);
}
