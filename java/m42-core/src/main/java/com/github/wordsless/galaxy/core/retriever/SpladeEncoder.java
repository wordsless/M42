package com.github.wordsless.galaxy.core.retriever;

import java.util.Map;

public interface SpladeEncoder {
    Map<String, Float> encode(String text);
}
