package com.github.wordsless.galaxy.core.state.selfrag;

import com.github.wordsless.galaxy.core.state.State;

/**
 * ReflectState — Self-RAG 反射评估状态。
 *
 * <p>评估每个检索片段的 {@code relevance}（相关性）和 {@code usefulness}（有用性），
 * 过滤掉低质量片段后再进入生成阶段。如果所有片段都被过滤，触发重新检索。
 */
public class ReflectState extends State {
}
