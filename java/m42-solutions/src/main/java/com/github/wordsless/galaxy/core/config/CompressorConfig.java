package com.github.wordsless.galaxy.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.compressor.Compressor;
import com.github.wordsless.galaxy.core.compressor.LLMCompressor;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Logger;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

/**
 * Spring configuration for Compressor components.
 */
@Configuration
public class CompressorConfig {

    private static final Logger log = Logger.getLogger(CompressorConfig.class.getName());

    @Resource
    private ResourceLoader resourceLoader;

    @Bean("compressTemplate")
    public ChatModelRequestTemplate compressTemplate(final ObjectMapper objectMapper) {
        var resource = resourceLoader.getResource("classpath:prompts/Compressor/Compress.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load Compressor/Compress.json: " + e.getMessage());
            return null;
        }
    }

    @Bean
    @ConditionalOnMissingBean(Compressor.class)
    public Compressor llmCompressor(final ChatModelDelegator delegator,
                                    final ChatModelRequestTemplate compressTemplate) {
        return new LLMCompressor(delegator, compressTemplate, 2000);
    }
}
