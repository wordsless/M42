package com.github.wordsless.galaxy.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.solution.AdaptiveRAG;
import com.github.wordsless.galaxy.core.space.AdaptiveRagActivitySpace;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Logger;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

@Configuration
public class AdaptiveRagConfig {

    private static final Logger log = Logger.getLogger(AdaptiveRagConfig.class.getName());

    @Resource
    private ResourceLoader resourceLoader;

    @Bean
    public AdaptiveRagActivitySpace adaptiveRagActivitySpace(
            final Retriever retriever,
            final ChatModelDelegator delegator,
            final ChatModelRequestTemplate complexityJudgeTemplate,
            final ChatModelRequestTemplate subQueryTemplate) {
        AdaptiveRagActivitySpace space = new AdaptiveRagActivitySpace();
        space.setRetriever(retriever);
        space.setDelegator(delegator);
        space.setComplexityJudgeTemplate(complexityJudgeTemplate);
        space.setSubQueryTemplate(subQueryTemplate);
        return space;
    }

    @Bean
    public AdaptiveRAG adaptiveRAG(final AdaptiveRagActivitySpace space) {
        return new AdaptiveRAG(space);
    }

    @Bean("adaptiveComplexityJudgeTemplate")
    public ChatModelRequestTemplate adaptiveComplexityJudgeTemplate(final ObjectMapper objectMapper) {
        return loadTemplate(objectMapper, "classpath:prompts/AdaptiveRAG/ComplexityJudge.json", "AdaptiveRAG/ComplexityJudge.json");
    }

    @Bean("adaptiveSubQueryTemplate")
    public ChatModelRequestTemplate adaptiveSubQueryTemplate(final ObjectMapper objectMapper) {
        return loadTemplate(objectMapper, "classpath:prompts/AdaptiveRAG/SubQuery.json", "AdaptiveRAG/SubQuery.json");
    }

    private ChatModelRequestTemplate loadTemplate(ObjectMapper objectMapper, String classpath, String label) {
        var resource = resourceLoader.getResource(classpath);
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, ChatModelRequestTemplate.class);
        } catch (IOException e) {
            log.severe("Failed to load " + label + " prompt template: " + e.getMessage());
            return null;
        }
    }
}
