package com.github.wordsless.galaxy.core.preprocessor;

import com.fasterxml.jackson.core.type.TypeReference;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.NER;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * LLMNERService — 基于 LLM 的命名实体识别服务。
 *
 * <p>通过 {@link ChatModelRequestTemplate} 克隆调用 LLM 提取命名实体。
 */
public class LLMNERService implements NERService {

    private static final Logger log = Logger.getLogger(LLMNERService.class.getName());

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate nerTemplate;

    public LLMNERService(ChatModelDelegator delegator, ChatModelRequestTemplate nerTemplate) {
        this.delegator = delegator;
        this.nerTemplate = nerTemplate;
    }

    @Override
    public List<NER> extract(String text) {
        if (text == null || text.isBlank()) return List.of();
        if (delegator == null || nerTemplate == null) return List.of();

        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query(text));

            ChatModelRequestTemplate request = nerTemplate
                    .withQuery(new Query(text))
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result == null || result.isBlank()) return List.of();

            return parseNerResult(result);
        } catch (Exception e) {
            log.warning("NER extraction failed: " + e.getMessage());
            return List.of();
        }
    }

    private List<NER> parseNerResult(String json) {
        List<NER> entities = new ArrayList<>();
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var tree = mapper.readTree(json);
            if (tree.isArray()) {
                for (var node : tree) {
                    String name = node.has("name") ? node.get("name").asText() : node.asText();
                    String type = node.has("type") ? node.get("type").asText() : "ENTITY";
                    if (!name.isBlank()) {
                        entities.add(new NER(name.trim(), type.trim(), 0, 0));
                    }
                }
            } else if (tree.has("entities") && tree.get("entities").isArray()) {
                for (var node : tree.get("entities")) {
                    String name = node.has("name") ? node.get("name").asText() : node.asText();
                    String type = node.has("type") ? node.get("type").asText() : "ENTITY";
                    if (!name.isBlank()) {
                        entities.add(new NER(name.trim(), type.trim(), 0, 0));
                    }
                }
            }
        } catch (Exception ignored) {}
        return entities;
    }
}
