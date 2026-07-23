package com.github.wordsless.galaxy.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.TextEmbeddingService;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.indexer.RaptorIndexer;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

/**
 * Spring configuration for RAPTOR hierarchical indexer.
 */
@Configuration
public class RaptorIndexerConfig {

    private static final Logger log = Logger.getLogger(RaptorIndexerConfig.class.getName());

    @Resource
    private ResourceLoader resourceLoader;

    @Value("${raptor.chunk.size:500}")
    private int chunkSize;

    @Value("${raptor.cluster.threshold:0.75}")
    private double clusterThreshold;

    @Value("${raptor.target.level.size:5}")
    private int targetLevelSize;

    @Bean("raptorSummaryTemplate")
    public ChatModelRequestTemplate raptorSummaryTemplate(final ObjectMapper objectMapper) {
        var resource = resourceLoader.getResource("classpath:prompts/RAPTOR/Summary.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load RAPTOR/Summary.json: " + e.getMessage());
            return null;
        }
    }

    @Bean
    @ConditionalOnMissingBean(name = "raptorIndexer")
    public RaptorIndexer raptorIndexer(
            final TextEmbeddingService embeddingService,
            final ChatModelDelegator delegator,
            final ChatModelRequestTemplate raptorSummaryTemplate) {
        return new RaptorIndexer(embeddingService, delegator, raptorSummaryTemplate,
                chunkSize, clusterThreshold, targetLevelSize);
    }
}
