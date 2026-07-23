package com.github.wordsless.galaxy.core.config;

import com.github.wordsless.galaxy.core.BertGenerateService;
import com.github.wordsless.galaxy.core.ChatModelGenerateService;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration for generate service default implementations.
 *
 * <p>Both {@link BertGenerateService} and {@link ChatModelGenerateService}
 * delegate to the {@link ChatModelDelegator} with different inline prompt templates,
 * simulating BERT-style generation and LLM-style chat generation respectively.
 *
 * <p>Each bean is annotated with {@code @ConditionalOnMissingBean} so that
 * external modules can override with specialized implementations.
 */
@Configuration
public class GenerateServiceConfig {

    @Bean("bertGenerateService")
    @ConditionalOnMissingBean(name = "bertGenerateService")
    public BertGenerateService bertGenerateService(final ChatModelDelegator delegator) {
        return new DefaultBertGenerateService(delegator);
    }

    @Bean("chatModelGenerateService")
    @ConditionalOnMissingBean(name = "chatModelGenerateService")
    public ChatModelGenerateService chatModelGenerateService(final ChatModelDelegator delegator) {
        return new DefaultChatModelGenerateService(delegator);
    }

    // ==================== Default Implementations ====================

    static class DefaultBertGenerateService implements BertGenerateService {

        private static final String ROLE = "You are a BERT-based passage generator.";
        private static final String TASK = "Given a question and context, generate a concise, factual document passage (2-3 sentences) that directly answers or relates to the question. Do not add meta-commentary.";

        private final ChatModelDelegator delegator;

        DefaultBertGenerateService(ChatModelDelegator delegator) {
            this.delegator = delegator;
        }

        @Override
        public String generate(String question, String context) {
            var template = new ChatModelRequestTemplate();
            template.setRole(ROLE);
            template.setTask(TASK);
            template.setQuery(new Query(question != null ? question : ""));
            Context ctx = new Context();
            ctx.setRawQuery(new Query(question != null ? question : ""));
            ctx.setRewrittenQuery(new Query(context != null ? context : ""));
            template.setContext(ctx);
            template.setTemperature(0.3);
            template.setMaxTokens(512);
            return delegator.delegate(template, null);
        }
    }

    static class DefaultChatModelGenerateService implements ChatModelGenerateService {

        private static final String ROLE = "You are a document generator.";
        private static final String TASK = "Based on the user's query and any provided context, generate a relevant document or answer. Be concise and factual.";

        private final ChatModelDelegator delegator;

        DefaultChatModelGenerateService(ChatModelDelegator delegator) {
            this.delegator = delegator;
        }

        @Override
        public String generate(String query, String context) {
            var template = new ChatModelRequestTemplate();
            template.setRole(ROLE);
            template.setTask(TASK);
            template.setQuery(new Query(query != null ? query : ""));
            Context ctx = new Context();
            ctx.setRawQuery(new Query(query != null ? query : ""));
            ctx.setRewrittenQuery(new Query(context != null ? context : ""));
            template.setContext(ctx);
            template.setTemperature(0.7);
            template.setMaxTokens(1024);
            return delegator.delegate(template, null);
        }
    }
}
