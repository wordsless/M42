package com.github.wordsless.galaxy.core.exception;

/**
 * 向量嵌入服务异常
 */
public class EmbeddingException extends RuntimeException {

    public EmbeddingException(String message) {
        super(message);
    }

    public EmbeddingException(String message, Throwable cause) {
        super(message, cause);
    }
}
