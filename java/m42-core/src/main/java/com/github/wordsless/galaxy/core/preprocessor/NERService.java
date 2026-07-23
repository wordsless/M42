package com.github.wordsless.galaxy.core.preprocessor;

import com.github.wordsless.galaxy.core.entity.NER;

import java.util.List;

/**
 * NERService — 命名实体识别服务（README 3.1.1 输入增强）。
 *
 * <p>从文本中提取命名实体，用于后续的查询增强和索引构建。
 */
public interface NERService {

    /**
     * 从给定文本中提取命名实体。
     *
     * @param text 输入文本
     * @return 实体列表
     */
    List<NER> extract(String text);
}
