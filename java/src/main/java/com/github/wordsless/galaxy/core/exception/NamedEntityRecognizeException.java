package com.github.wordsless.galaxy.core.exception;

public class NamedEntityRecognizeException extends RuntimeException {
    private final int retryCount;
    private final String finalPrompt;

    public NamedEntityRecognizeException(String message, int retryCount, String finalPrompt) {
        super(message);
        this.retryCount = retryCount;
        this.finalPrompt = finalPrompt;
    }

    public NamedEntityRecognizeException(String message, Throwable cause, int retryCount, String finalPrompt) {
        super(message, cause);
        this.retryCount = retryCount;
        this.finalPrompt = finalPrompt;
    }

    public int getRetryCount() { return retryCount; }
    public String getFinalPrompt() { return finalPrompt; }
}
