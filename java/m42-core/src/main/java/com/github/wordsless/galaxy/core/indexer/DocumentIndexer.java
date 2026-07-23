package com.github.wordsless.galaxy.core.indexer;

import com.github.wordsless.galaxy.core.entity.Document;

import java.util.List;

/**
 * DocumentIndexer — 文档索引器接口（3.4 索引增强核心接口）。
 *
 * <p>将原始文档集合处理为增强的索引结构，使得检索阶段可以获取更丰富的上下文。
 * 不同的实现对应不同的索引增强策略。
 */
public interface DocumentIndexer {

    /**
     * 对文档集合进行索引增强处理。
     *
     * @param documents 原始文档列表
     * @return 索引增强后的文档列表
     */
    List<Document> index(List<Document> documents);
}
