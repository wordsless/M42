package com.github.wordsless.galaxy.core.rewriter;

import java.util.List;

/**
 * QueryRewriter — 查询重写接口。
 *
 * <p>将原始 query 重写为一个或多个优化后的查询变体，
 * 用于提升检索质量和覆盖率。
 */
public interface QueryRewriter {

    /**
     * 对输入查询执行重写，返回一个或多个重写后的查询文本。
     *
     * @param query 原始查询文本
     * @return 重写后的查询列表（至少包含原始查询的回退兜底）
     */
    List<String> rewrite(String query);
}
