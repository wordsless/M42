package com.github.wordsless.galaxy.core.rewriter;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.List;
import java.util.logging.Logger;

/**
 * BackTranslationRewriter — Back-translation query rewriter.
 *
 * <p>Translates the original query into an intermediary language (e.g., Chinese)
 * and then back to the original language, producing a paraphrased version that
 * can improve retrieval recall by capturing alternative phrasings.
 *
 * <p>Uses prompts/BackTranslation/back_translate.json as the prompt template.
 */
public class BackTranslationRewriter implements QueryRewriter {

    private static final Logger log = Logger.getLogger(BackTranslationRewriter.class.getName());

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate backTranslateTemplate;

    public BackTranslationRewriter(ChatModelDelegator delegator,
                                   ChatModelRequestTemplate backTranslateTemplate) {
        this.delegator = delegator;
        this.backTranslateTemplate = backTranslateTemplate;
    }

    @Override
    public List<String> rewrite(String query) {
        if (query == null || query.isBlank()) return List.of();
        if (delegator == null || backTranslateTemplate == null) {
            log.fine("BackTranslationRewriter: delegator or template is null, returning original");
            return List.of(query);
        }

        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query(query));

            ChatModelRequestTemplate request = backTranslateTemplate
                    .withQuery(new Query(query))
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result == null || result.isBlank()) return List.of(query);

            String rewritten = extractRewrittenQuery(result);
            if (rewritten == null || rewritten.isBlank() || rewritten.equalsIgnoreCase(query.trim())) {
                return List.of(query);
            }

            // Return both original and back-translated version
            return List.of(query, rewritten);
        } catch (Exception e) {
            log.warning("Back-translation rewrite failed: " + e.getMessage());
            return List.of(query);
        }
    }

    private String extractRewrittenQuery(String text) {
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var tree = mapper.readTree(text);
            if (tree.has("back_translated_query")) {
                return tree.get("back_translated_query").asText().trim();
            }
            if (tree.has("rewritten_query")) {
                return tree.get("rewritten_query").asText().trim();
            }
            if (tree.has("translated_query")) {
                return tree.get("translated_query").asText().trim();
            }
        } catch (Exception ignored) {}
        // Fallback: return the raw text if it looks like a query (not JSON)
        return text.trim();
    }
}
