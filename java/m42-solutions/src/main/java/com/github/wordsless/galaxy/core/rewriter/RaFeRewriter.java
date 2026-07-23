package com.github.wordsless.galaxy.core.rewriter;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * RaFeRewriter — RaFe (Retrieval-augmented Feedback) query rewriter.
 *
 * <p>Uses ChatModelDelegator with the ReFe/RaFeQueryRewrite.json prompt
 * template to generate multiple rewritten versions of the input query.
 * Each variant aims to improve recall by rephrasing, expanding, or
 * decomposing the original query from different perspectives.
 */
public class RaFeRewriter implements QueryRewriter {

    private static final Logger log = Logger.getLogger(RaFeRewriter.class.getName());

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate rewriteTemplate;
    private final int maxVariants;

    public RaFeRewriter(ChatModelDelegator delegator,
                        ChatModelRequestTemplate rewriteTemplate,
                        int maxVariants) {
        this.delegator = delegator;
        this.rewriteTemplate = rewriteTemplate;
        this.maxVariants = Math.max(maxVariants, 1);
    }

    public RaFeRewriter(ChatModelDelegator delegator,
                        ChatModelRequestTemplate rewriteTemplate) {
        this(delegator, rewriteTemplate, 3);
    }

    @Override
    public List<String> rewrite(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        if (delegator == null || rewriteTemplate == null) {
            log.fine("RaFeRewriter: delegator or template is null, returning original query");
            return List.of(query);
        }

        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query(query));

            ChatModelRequestTemplate request = rewriteTemplate
                    .withQuery(new Query(query))
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result == null || result.isBlank()) {
                return List.of(query);
            }

            List<String> variants = parseVariants(result);
            if (variants.isEmpty()) {
                return List.of(query);
            }

            // Ensure we don't exceed maxVariants, and always include the original
            List<String> output = new ArrayList<>();
            output.add(query);
            for (String v : variants) {
                if (output.size() >= maxVariants + 1) break;
                if (!v.isBlank() && !output.contains(v)) {
                    output.add(v);
                }
            }
            return output;
        } catch (Exception e) {
            log.warning("RaFe rewrite failed: " + e.getMessage());
            return List.of(query);
        }
    }

    private List<String> parseVariants(String text) {
        List<String> variants = new ArrayList<>();
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var tree = mapper.readTree(text);
            if (tree.isArray()) {
                for (var node : tree) {
                    String v = node.has("query") ? node.get("query").asText()
                            : node.has("rewritten_query") ? node.get("rewritten_query").asText()
                            : node.asText();
                    if (!v.isBlank()) variants.add(v.trim());
                }
            } else if (tree.has("rewritten_queries") && tree.get("rewritten_queries").isArray()) {
                for (var node : tree.get("rewritten_queries")) {
                    String v = node.has("query") ? node.get("query").asText() : node.asText();
                    if (!v.isBlank()) variants.add(v.trim());
                }
            }
        } catch (Exception ignored) {}
        return variants;
    }
}
