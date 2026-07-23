package com.github.wordsless.galaxy.core.compressor;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.List;

/**
 * Compressor — 检索结果压缩接口。
 *
 * <p>将多个检索到的文档合并/压缩为精简上下文，
 * 避免超出 LLM context window，同时保留最关键的信息。
 *
 * <p>接口设计为 {@code List<Document> → String} 的转换，
 * 可插入到任意 solution 的重排序后、生成前步骤。
 */
public interface Compressor {

    /**
     * 压缩文档列表为精简的上下文字符串。
     *
     * @param query  原始查询
     * @param docs   待压缩的文档列表
     * @return 压缩后的上下文字符串（通常比原始文档列表短得多）
     */
    String compress(Query query, List<Document> docs);
}
