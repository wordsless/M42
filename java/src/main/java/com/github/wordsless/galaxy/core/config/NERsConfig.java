package com.github.wordsless.galaxy.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import jakarta.annotation.Resource;
import java.util.logging.Logger;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.io.InputStream;

@Configuration
public class NERsConfig {

    private static final Logger log = Logger.getLogger(NERsConfig.class.getName());

    @Resource
    private ResourceLoader resourceLoader;

    @Bean("NamedEntityRecognizeRequestTemplate")
    public ChatModelRequestTemplate getNERsRequestTemplate(final ObjectMapper objectMapper) {
        var resource = resourceLoader.getResource("classpath:prompts/NER.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load NER.json prompt template: " + e.getMessage());
            return null;
        }
    }
}
