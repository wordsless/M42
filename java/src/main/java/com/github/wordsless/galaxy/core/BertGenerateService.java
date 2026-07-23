package com.github.wordsless.galaxy.core;

/**
 * BertGenerateService — BERT 生成式检索服务接口。
 *
 * <p>基于 BERT 模型的 QA/生成能力，从文本生成相关文档或答案。
 * 适用于 ListGR、PAG、MVDR-GR 等生成式检索模式。
 */
public interface BertGenerateService {

    /**
     * 根据问题和可选的上下文生成答案或文档内容。
     *
     * @param question 输入问题或查询
     * @param context  可选的参考上下文
     * @return 生成的答案或文档文本
     */
    String generate(String question, String context);
}
