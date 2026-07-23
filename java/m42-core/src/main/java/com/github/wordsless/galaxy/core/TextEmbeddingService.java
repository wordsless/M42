package com.github.wordsless.galaxy.core;

/**
 * 文本嵌入服务接口
 * 将文本转换为向量表示
 */
public interface TextEmbeddingService {

    /**
     * 将单条文本转换为向量
     * @param text 输入文本
     * @return 浮点型向量数组
     */
    float[] embed(String text);

    /**
     * 批量将文本转换为向量
     * @param texts 输入文本列表
     * @return 向量列表
     */
    java.util.List<float[]> embed(java.util.List<String> texts);
}
