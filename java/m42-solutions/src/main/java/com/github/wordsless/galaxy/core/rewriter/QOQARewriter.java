package com.github.wordsless.galaxy.core.rewriter;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * QOQARewriter — QOQA (Query-Oriented Query Augmentation) rewriter.
 *
 * <p>Generates multiple optimized sub-queries from different perspectives
 * to improve retrieval coverage and diversity. Uses prompts/QOQA/qoqa_query_rewrite.json
 * as the prompt template.
 */
public class QOQARewriter implements QueryRewriter {

    private static final Logger log = Logger.getLogger(QOQARewriter.class.getName());

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate rewriteTemplate;
    private final int maxSubQueries;

    public QOQARewriter(ChatModelDelegator delegator,
                        ChatModelRequestTemplate rewriteTemplate,
                        int maxSubQueries) {
        this.delegator = delegator;
        this.rewriteTemplate = rewriteTemplate;
        this.maxSubQueries = Math.max(maxSubQueries, 2);
    }

    public QOQARewriter(ChatModelDelegator delegator,
                        ChatModelRequestTemplate rewriteTemplate) {
        this(delegator, rewriteTemplate, 4);
    }

    @Override
    public List<String> rewrite(String query) {
        if (query == null || query.isBlank()) return List.of();
        if (delegator == null || rewriteTemplate == null) {
            return List.of(query);
        }

        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query(query));

            ChatModelRequestTemplate request = rewriteTemplate
                    .withQuery(new Query(query))
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result == null || result.isBlank()) return List.of(query);

            List<String> subQueries = parseSubQueries(result);
            List<String> output = new ArrayList<>();
            output.add(query);
            for (String sq : subQueries) {
                if (output.size() >= maxSubQueries) break;
                if (!sq.isBlank() && !output.contains(sq)) output.add(sq);
            }
            return output;
        } catch (Exception e) {
            log.warning("QOQA rewrite failed: " + e.getMessage());
            return List.of(query);
        }
    }

    private List<String> parseSubQueries(String text) {
        List<String> subQueries = new ArrayList<>();
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var tree = mapper.readTree(text);
            if (tree.isArray()) {
                for (var node : tree) {
                    String v = node.has("sub_query") ? node.get("sub_query").asText()
                            : node.has("query") ? node.get("query").asText()
                            : node.asText();
                    if (!v.isBlank()) subQueries.add(v.trim());
                }
            } else if (tree.has("sub_queries") && tree.get("sub_queries").isArray()) {
                for (var node : tree.get("sub_queries")) {
                    String v = node.has("sub_query") ? node.get("sub_query").asText()
                            : node.isTextual() ? node.asText()
                            : node.has("query") ? node.get("query").asText() : "";
                    if (!v.isBlank()) subQueries.add(v.trim());
                }
            } else if (tree.has("queries") && tree.get("queries").isArray()) {
                for (var node : tree.get("queries")) {
                    String v = node.isTextual() ? node.asText()
                            : node.has("query") ? node.get("query").asText() : "";
                    if (!v.isBlank()) subQueries.add(v.trim());
                }
            }
        } catch (Exception ignored) {}
        return subQueries;
    }
}
