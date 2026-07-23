package com.github.wordsless.galaxy.core.state;

/**
 * RerankState — 重排序状态，对应 {@link com.github.wordsless.galaxy.core.reranker.Reranker} 的处理步骤。
 *
 * <p>注册一个 {@code Function<Map<String, ?>, List<Document>>} 活动，
 * 接收检索后的文档列表，返回重排序后的文档列表。
 * Solution 可选择在 Retrieve 和 Generate 之间插入此状态。
 */
public class RerankState extends State {
}
