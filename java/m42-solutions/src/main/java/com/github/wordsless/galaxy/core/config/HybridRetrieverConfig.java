package com.github.wordsless.galaxy.core.config;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.retriever.BM25Retriever;
import com.github.wordsless.galaxy.core.retriever.BERTDenseRetriever;
import com.github.wordsless.galaxy.core.retriever.HybridRetriever;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * HybridRetrieverConfig — 混合检索器配置。
 *
 * <p>组合稠密检索器（{@link BERTDenseRetriever}）和稀疏检索器（{@link BM25Retriever}），
 * 默认稠密/稀疏权重各 0.5。
 *
 * <p>将该 bean 标记为 {@code @Primary}，使其成为默认注入的 Retriever。
 */
@Configuration
public class HybridRetrieverConfig {

    @Bean
    @Primary
    @ConditionalOnMissingBean(name = "hybridRetriever")
    public HybridRetriever hybridRetriever(
            @Qualifier("bERTDenseRetriever") final Retriever denseRetriever,
            @Qualifier("bM25Retriever") final Retriever sparseRetriever) {
        return new HybridRetriever(denseRetriever, sparseRetriever, 0.5, 0.5);
    }
}
