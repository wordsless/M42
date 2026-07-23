package com.github.wordsless.galaxy.core.engine;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonRawSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.exception.ChatModelInvokerException;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;

/**
 * Delegates LLM calls using a {@link ChatModelRequestTemplate} that provides
 * all prompt components (role, task, query, context, rules, constraints) and
 * generation parameters directly as fields.
 *
 * <p>The template is typically loaded from a JSON file and injected as a bean,
 * then cloned at call sites via Lombok {@code @With} to fill in runtime values
 * (query, context, etc.).
 */
public class ChatModelDelegator {

    private static final Logger log = Logger.getLogger(ChatModelDelegator.class.getName());

    protected final ChatModel chatModel;
    protected final ObjectMapper objectMapper;
    protected final int maxRetryCount;

    public ChatModelDelegator(final ChatModel chatModel,
                              final ObjectMapper objectMapper,
                              final int maxRetryCount) {
        this.chatModel = chatModel;
        this.objectMapper = objectMapper;
        this.maxRetryCount = Math.max(maxRetryCount, 1);
    }

    /**
     * Delegates an LLM call using the provided template.
     *
     * <p>The prompt is built from the template's {@code role}, {@code task},
     * {@code query}, {@code context}, {@code rules}, and {@code constraints}.
     * Generation parameters are taken from the template's own fields
     * (temperature, topP, maxTokens, etc.).
     *
     * @param request        the populated template (cloned via {@code @With})
     * @param typeReference  optional type reference for structured output parsing
     * @param <T>            return type
     * @return the LLM response text, or parsed structured output if typeReference is provided
     */
    @SuppressWarnings("unchecked")
    public <T> T delegate(final ChatModelRequestTemplate request,
                          final TypeReference<T> typeReference) {
        Objects.requireNonNull(chatModel, "ChatModel cannot be null");

        String prompt = buildPrompt(request);

        for (int attempt = 0; attempt < maxRetryCount; attempt++) {
            try {
                ChatRequest chatRequest = buildChatRequest(prompt, request);
                var response = chatModel.chat(chatRequest);
                if (response == null || response.aiMessage() == null || response.aiMessage().text().isBlank()) {
                    throw new ChatModelInvokerException("LLM returned empty response");
                }
                String msg = response.aiMessage().text();
                log.fine("LLM response received, length=" + msg.length());

                if (typeReference != null) {
                    try {
                        return objectMapper.readValue(msg, typeReference);
                    } catch (Exception ignored) {}
                }
                return (T) msg;

            } catch (Exception e) {
                if (attempt == maxRetryCount - 1) {
                    throw new ChatModelInvokerException(
                            "LLM call failed after " + maxRetryCount + " retries", e);
                }
                long backoff = (long) Math.pow(2, attempt) * 1000L + ThreadLocalRandom.current().nextLong(500);
                log.warning("LLM call attempt " + (attempt + 1) + " failed, retrying in " + backoff + "ms: " + e.getMessage());
                try {
                    Thread.sleep(backoff);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new ChatModelInvokerException("Retry interrupted", ie);
                }
            }
        }
        throw new ChatModelInvokerException("LLM call failed: max retries exhausted");
    }

    /**
     * Builds the final prompt string from the template's components.
     */
    protected String buildPrompt(ChatModelRequestTemplate template) {
        StringBuilder sb = new StringBuilder();

        if (template.getRole() != null && !template.getRole().isBlank()) {
            sb.append("Role: ").append(template.getRole()).append("\n\n");
        }
        if (template.getTask() != null && !template.getTask().isBlank()) {
            sb.append("Task: ").append(template.getTask()).append("\n\n");
        }

        Query query = template.getQuery();
        if (query != null && query.getText() != null && !query.getText().isBlank()) {
            sb.append("Query: ").append(query.getText()).append("\n\n");
        }

        Context context = template.getContext();
        if (context != null) {
            if (context.getRawQuery() != null && context.getRawQuery().getText() != null) {
                sb.append("Original Query: ").append(context.getRawQuery().getText()).append("\n");
            }
            if (context.getRewrittenQuery() != null && context.getRewrittenQuery().getText() != null) {
                sb.append("Rewritten Query: ").append(context.getRewrittenQuery().getText()).append("\n");
            }
            if (context.getReferences() != null && !context.getReferences().isEmpty()) {
                sb.append("\nRetrieved Documents:\n");
                int i = 1;
                for (var entry : context.getReferences().entrySet()) {
                    for (var doc : entry.getValue()) {
                        String title = doc.getTitle() != null ? doc.getTitle() : "(no title)";
                        sb.append("[").append(i++).append("] ")
                                .append(title).append(": ")
                                .append(doc.getContent()).append("\n");
                    }
                }
            }
            sb.append("\n");
        }

        if (template.getRules() != null && !template.getRules().isEmpty()) {
            sb.append("Rules:\n");
            for (String rule : template.getRules()) {
                sb.append("- ").append(rule).append("\n");
            }
            sb.append("\n");
        }

        if (template.getConstraints() != null && !template.getConstraints().isEmpty()) {
            sb.append("Constraints:\n");
            for (String constraint : template.getConstraints()) {
                sb.append("- ").append(constraint).append("\n");
            }
            sb.append("\n");
        }

        if (template.getOutputFormat() != null && !template.getOutputFormat().isBlank()) {
            sb.append("Output Format: ").append(template.getOutputFormat()).append("\n");
        }
        if (template.getOutputSchema() != null && !template.getOutputSchema().isBlank()) {
            sb.append("Output Schema: ").append(template.getOutputSchema()).append("\n");
        }

        return sb.toString().trim();
    }

    protected ChatRequest buildChatRequest(String prompt, ChatModelRequestTemplate request) {
        String modelName = request.getModel() != null ? request.getModel() : "gpt-4o-mini";
        double temperature = request.getTemperature() != null ? request.getTemperature() : 0.7;
        double topP = request.getTopP() != null ? request.getTopP() : 1.0;
        int maxTokens = request.getMaxTokens() != null ? request.getMaxTokens() : 384000;
        double presencePenalty = request.getPresencePenalty() != null ? request.getPresencePenalty() : 0.0;
        double frequencyPenalty = request.getFrequencyPenalty() != null ? request.getFrequencyPenalty() : 0.0;
        Integer seed = request.getSeed();
        Map<String, Integer> logitBias = request.getLogitBias();
        Integer topK = request.getTopK();

        var builder = OpenAiChatRequestParameters.builder()
                .modelName(modelName)
                .temperature(temperature)
                .topP(topP)
                .maxOutputTokens(maxTokens)
                .presencePenalty(presencePenalty)
                .frequencyPenalty(frequencyPenalty)
                .seed(seed)
                .logitBias(logitBias)
                .customParameters(Map.of("thinking", Map.of("type", "disabled")));

        if (topK != null && topK > 0) {
            builder.topK(topK);
        }

        String schema = request.getOutputSchema();
        if (schema != null && !schema.isBlank()) {
            builder.responseFormat(JsonSchema.builder()
                    .name("StructuredOutput")
                    .rootElement(JsonRawSchema.from(schema))
                    .build());
        }

        return ChatRequest.builder()
                .messages(new SystemMessage(prompt))
                .parameters(builder.build())
                .build();
    }
}
