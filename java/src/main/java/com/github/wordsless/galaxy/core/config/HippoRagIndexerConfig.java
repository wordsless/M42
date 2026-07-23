package com.github.wordsless.galaxy.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.indexer.HippoRagIndexer;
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
 * Spring configuration for HippoRAG knowledge graph indexer.
 */
@Configuration
public class HippoRagIndexerConfig {

    private static final Logger log = Logger.getLogger(HippoRagIndexerConfig.class.getName());

    @Resource
    private ResourceLoader resourceLoader;

    @Value("${hipporag.hop.count:1}")
    private int hopCount;

    @Bean("hipporagNerTemplate")
    public ChatModelRequestTemplate hipporagNerTemplate(final ObjectMapper objectMapper) {
        var resource = resourceLoader.getResource("classpath:prompts/HippoRAG/NER.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load HippoRAG/NER.json: " + e.getMessage());
            return null;
        }
    }

    @Bean("hipporagRelationTemplate")
    public ChatModelRequestTemplate hipporagRelationTemplate(final ObjectMapper objectMapper) {
        var resource = resourceLoader.getResource("classpath:prompts/HippoRAG/Relation.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load HippoRAG/Relation.json: " + e.getMessage());
            return null;
        }
    }

    @Bean
    @ConditionalOnMissingBean(name = "hippoRagIndexer")
    public HippoRagIndexer hippoRagIndexer(
            final ChatModelDelegator delegator,
            final ChatModelRequestTemplate hipporagNerTemplate,
            final ChatModelRequestTemplate hipporagRelationTemplate) {
        return new HippoRagIndexer(delegator, hipporagNerTemplate, hipporagRelationTemplate, hopCount);
    }
}
