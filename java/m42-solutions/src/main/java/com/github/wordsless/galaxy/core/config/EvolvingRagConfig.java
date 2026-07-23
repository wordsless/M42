package com.github.wordsless.galaxy.core.config;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.StateMachine;
import com.github.wordsless.galaxy.core.solution.EvolvingRAG;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EvolvingRagConfig {

    @Bean
    public StateMachine stateMachine() {
        return new StateMachine();
    }

    @Bean
    public EvolvingRAG evolvingRAG(
            final StateMachine sm,
            final Retriever retriever,
            final ChatModelDelegator delegator) {
        EvolvingRAG rag = new EvolvingRAG();
        rag.setSm(sm);
        rag.getSpace().setRetriever(retriever);
        rag.getSpace().setDelegator(delegator);
        rag.init();
        return rag;
    }
}
