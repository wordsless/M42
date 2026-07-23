/*
 * MIT License
 *
 * Copyright (c) ${YEAR} Qiang Li (李强)
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package com.github.wordsless.galaxy.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration for {@link ChatModelDelegator} and related LLM beans.
 */
@Configuration
public class ChatModelDelegatorConfig {

    @Value("${decision.api.key:${DECISION_API_KEY}}")
    private String decisionApiKey;

    @Value("${decision.base.url:https://api.deepseek.com}")
    private String decisionBaseUrl;

    @Value("${decision.model.name:deepseek-v4-pro}")
    private String decisionModelName;

    @Value("${decision.model.temperature:0.7}")
    private Double decisionModelTemperature;

    @Value("${chat_model.request.retry:3}")
    private int chatModelRequestRetryCount;

    private ChatModel createBaseChatModel() {
        return OpenAiChatModel.builder()
                .baseUrl(decisionBaseUrl)
                .apiKey(decisionApiKey)
                .modelName(decisionModelName)
                .temperature(decisionModelTemperature)
                .logRequests(true)
                .logResponses(true)
                .build();
    }

    @Bean("DecisionModel")
    public ChatModel getDecisionChatModel() {
        return createBaseChatModel();
    }

    @Bean("ReFeRewriteChatMode")
    public ChatModel getReFeRewriteChatMode() {
        return createBaseChatModel();
    }

    @Bean("RefineQueryChatMode")
    public ChatModel getRefineQueryChatMode() {
        return createBaseChatModel();
    }

    @Bean
    public ChatModelDelegator chatModelDelegator(
            @Qualifier("DecisionModel") final ChatModel chatModel,
            final ObjectMapper objectMapper) {
        return new ChatModelDelegator(chatModel, objectMapper, chatModelRequestRetryCount);
    }
}
