package com.github.wordsless.galaxy.core;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.List;

public interface Retriever {

    List<Document> retrieve(final Query query);
}
