package com.github.wordsless.galaxy.core.state;

/**
 * CompressState — 信息压缩状态，对应 {@link com.github.wordsless.galaxy.core.compressor.Compressor} 的处理步骤。
 *
 * <p>注册一个 {@code Function<Map<String, ?>, String>} 活动，
 * 接收检索后的文档列表，返回压缩后的精简上下文字符串。
 * Solution 可选择在 Rerank 后、Generate 前插入此状态。
 */
public class CompressState extends State {
}
