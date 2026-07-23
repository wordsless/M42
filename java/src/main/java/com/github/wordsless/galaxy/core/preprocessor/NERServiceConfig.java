package com.github.wordsless.galaxy.core.preprocessor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import jakarta.annotation.Resource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Logger;

/**
 * NERServiceConfig — Spring configuration for LLM-based NER service.
 *
 * <p>Loads prompts/NER.json as the NER template and injects it into
 * an {@link LLMNERService} bean. Uses @ConditionalOnMissingBean so
 * users can provide their own NERService implementation.
 */
@Configuration
public class NERServiceConfig {

    private static final Logger log = Logger.getLogger(NERServiceConfig.class.getName());

    @Resource
    private ResourceLoader resourceLoader;

    @Bean
    @ConditionalOnMissingBean(name = "llmNerService")
    public NERService llmNerService(final ChatModelDelegator delegator,
                                    final ObjectMapper objectMapper) {
        ChatModelRequestTemplate template = loadNerTemplate(objectMapper);
        if (template == null) {
            log.warning("NER template not loaded — LLMNERService will return empty results");
            return text -> java.util.List.of();
        }
        return new LLMNERService(delegator, template);
    }

    private ChatModelRequestTemplate loadNerTemplate(final ObjectMapper objectMapper) {
        var resource = resourceLoader.getResource("classpath:prompts/NER.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load prompts/NER.json: " + e.getMessage());
            return null;
        }
    }
}
