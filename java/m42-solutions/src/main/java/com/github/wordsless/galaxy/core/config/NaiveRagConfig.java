package com.github.wordsless.galaxy.core.config;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.solution.NaiveRAG;
import com.github.wordsless.galaxy.core.space.NaiveRagActivitySpace;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NaiveRagConfig {

    @Bean
    public NaiveRagActivitySpace getNaiveRagActivitySpace(final Retriever retriever) {
        NaiveRagActivitySpace space = new NaiveRagActivitySpace();
        space.setRetriever(retriever);
        return space;
    }

    @Bean
    public NaiveRAG getNaiveRAG(final NaiveRagActivitySpace space) {
        return new NaiveRAG(space);
    }
}
