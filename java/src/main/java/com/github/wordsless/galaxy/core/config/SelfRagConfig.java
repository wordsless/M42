package com.github.wordsless.galaxy.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.solution.SelfRAG;
import com.github.wordsless.galaxy.core.space.SelfRagActivitySpace;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Logger;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

@Configuration
public class SelfRagConfig {

    private static final Logger log = Logger.getLogger(SelfRagConfig.class.getName());

    @Resource
    private ResourceLoader resourceLoader;

    @Bean
    public SelfRagActivitySpace selfRagActivitySpace(
            final Retriever retriever,
            final ChatModelDelegator delegator,
            final ChatModelRequestTemplate reflectTemplate) {
        SelfRagActivitySpace space = new SelfRagActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setReflectTemplate(reflectTemplate);
        return space;
    }

    @Bean
    public SelfRAG selfRAG(final SelfRagActivitySpace space) {
        return new SelfRAG(space);
    }

    @Bean("selfRagReflectTemplate")
    public ChatModelRequestTemplate selfRagReflectTemplate(final ObjectMapper objectMapper) {
        var resource = resourceLoader.getResource("classpath:prompts/SelfRAG/Reflect.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load SelfRAG/Reflect.json prompt template: " + e.getMessage());
            return null;
        }
    }
}
