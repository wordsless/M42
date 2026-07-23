package com.github.wordsless.galaxy.core;

/**
 * ChatModelGenerateService — LLM 生成式检索服务接口。
 *
 * <p>基于大语言模型（如 DeepSeek、GPT）的生成能力，从查询直接生成相关文档或答案。
 * 与 {@link BertGenerateService} 的区别在于背靠 ChatModel（LLM）而非 BERT。
 */
public interface ChatModelGenerateService {

    /**
     * 根据查询和可选上下文生成相关文档或答案。
     *
     * @param query   输入查询
     * @param context 可选的参考上下文
     * @return 生成的文本内容
     */
    String generate(String query, String context);
}
