package com.github.wordsless.galaxy.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.reranker.ModelReranker;
import com.github.wordsless.galaxy.core.reranker.Reranker;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Logger;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

/**
 * Spring configuration for Reranker components.
 */
@Configuration
public class RerankerConfig {

    private static final Logger log = Logger.getLogger(RerankerConfig.class.getName());

    @Resource
    private ResourceLoader resourceLoader;

    @Bean("rerankTemplate")
    public ChatModelRequestTemplate rerankTemplate(final ObjectMapper objectMapper) {
        var resource = resourceLoader.getResource("classpath:prompts/Reranker/Rerank.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load Reranker/Rerank.json: " + e.getMessage());
            return null;
        }
    }

    @Bean
    @ConditionalOnMissingBean(Reranker.class)
    public Reranker modelReranker(final ChatModelDelegator delegator,
                                  final ChatModelRequestTemplate rerankTemplate) {
        return new ModelReranker(delegator, rerankTemplate);
    }
}
