package com.github.wordsless.galaxy.core.config;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.space.AdaptivityRagActivitySpace;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration for {@link AdaptivityRagActivitySpace}.
 *
 * <p>创建 AdaptiveRAG 活动空间，注入 {@link Retriever} 并设置默认的 query 拆分器。
 * querySplitter 默认为单查询模式（不对 query 做拆分）。
 */
@Configuration
public class AdaptivityRagConfig {

    @Bean
    @ConditionalOnMissingBean
    public AdaptivityRagActivitySpace adaptivityRagActivitySpace(final Retriever retriever) {
        AdaptivityRagActivitySpace space = new AdaptivityRagActivitySpace();
        space.setRetriever(retriever);
        // 默认 query 拆分器：将原始 query 作为唯一子查询
        // 外部可注入更复杂的实现，如基于 NER 或 LLM 的 query 拆分
        space.setQuerySplitter(query -> java.util.List.of(query));
        return space;
    }
}
