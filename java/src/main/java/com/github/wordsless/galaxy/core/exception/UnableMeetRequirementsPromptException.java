package com.github.wordsless.galaxy.core.exception;

public class UnableMeetRequirementsPromptException extends RuntimeException {
    private final String prompt;
    private final int retryNumber;

    public UnableMeetRequirementsPromptException(String prompt, int retryNumber) {
        super("\u7ecf\u8fc7" + retryNumber + "\u6b21\u91cd\u8bd5\u540e\uff0c\u63d0\u793a\u8bcd\u4ecd\u65e0\u6cd5\u6ee1\u8db3Schema\u8981\u6c42\uff1a" + prompt);
        this.prompt = prompt;
        this.retryNumber = retryNumber;
    }

    public String getPrompt() { return prompt; }
    public int getRetryNumber() { return retryNumber; }
}
