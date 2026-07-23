package com.github.wordsless.galaxy.core.rewriter;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * RQRewriter — RQ-RAG query rewriter.
 *
 * <p>Supports three rewriting strategies:
 * <ul>
 *   <li><b>SIMPLE</b> — basic reformulation using simple_query_rewriting.json</li>
 *   <li><b>PARALLEL</b> — multi-perspective parallel rewriting using parallel_query_rewriting.json</li>
 *   <li><b>VERTICAL</b> — hierarchical depth-oriented rewriting using vertical_query_rewriting.json</li>
 * </ul>
 *
 * <p>Uses refine_query_rewrite_action_select.json for dynamic strategy selection
 * when a strategy is not explicitly specified.
 */
public class RQRewriter implements QueryRewriter {

    private static final Logger log = Logger.getLogger(RQRewriter.class.getName());

    public enum Strategy { SIMPLE, PARALLEL, VERTICAL }

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate simpleTemplate;
    private final ChatModelRequestTemplate parallelTemplate;
    private final ChatModelRequestTemplate verticalTemplate;
    private final ChatModelRequestTemplate actionSelectTemplate;
    private final Strategy defaultStrategy;

    public RQRewriter(ChatModelDelegator delegator,
                      ChatModelRequestTemplate simpleTemplate,
                      ChatModelRequestTemplate parallelTemplate,
                      ChatModelRequestTemplate verticalTemplate,
                      ChatModelRequestTemplate actionSelectTemplate,
                      Strategy defaultStrategy) {
        this.delegator = delegator;
        this.simpleTemplate = simpleTemplate;
        this.parallelTemplate = parallelTemplate;
        this.verticalTemplate = verticalTemplate;
        this.actionSelectTemplate = actionSelectTemplate;
        this.defaultStrategy = defaultStrategy != null ? defaultStrategy : Strategy.SIMPLE;
    }

    @Override
    public List<String> rewrite(String query) {
        return rewrite(query, null);
    }

    public List<String> rewrite(String query, Strategy explicitStrategy) {
        if (query == null || query.isBlank()) return List.of();
        if (delegator == null) return List.of(query);

        Strategy strategy = explicitStrategy != null ? explicitStrategy : selectStrategy(query);

        return switch (strategy) {
            case SIMPLE -> simpleRewrite(query);
            case PARALLEL -> parallelRewrite(query);
            case VERTICAL -> verticalRewrite(query);
        };
    }

    private Strategy selectStrategy(String query) {
        if (actionSelectTemplate == null) return defaultStrategy;
        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query(query));
            String result = delegator.delegate(
                    actionSelectTemplate.withQuery(new Query(query)).withContext(ctx), null);
            if (result != null) {
                String upper = result.trim().toUpperCase();
                if (upper.contains("PARALLEL")) return Strategy.PARALLEL;
                if (upper.contains("VERTICAL")) return Strategy.VERTICAL;
            }
        } catch (Exception e) {
            log.warning("Strategy selection failed: " + e.getMessage());
        }
        return defaultStrategy;
    }

    private List<String> simpleRewrite(String query) {
        ChatModelRequestTemplate tmpl = simpleTemplate;
        if (tmpl == null) return List.of(query);
        return callLm(query, tmpl, 1);
    }

    private List<String> parallelRewrite(String query) {
        ChatModelRequestTemplate tmpl = parallelTemplate;
        if (tmpl == null) return List.of(query);
        return callLm(query, tmpl, 3);
    }

    private List<String> verticalRewrite(String query) {
        ChatModelRequestTemplate tmpl = verticalTemplate;
        if (tmpl == null) return List.of(query);
        return callLm(query, tmpl, 2);
    }

    private List<String> callLm(String query, ChatModelRequestTemplate template, int maxResults) {
        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query(query));
            String result = delegator.delegate(
                    template.withQuery(new Query(query)).withContext(ctx), null);
            if (result == null || result.isBlank()) return List.of(query);

            List<String> variants = parseVariants(result);
            List<String> output = new ArrayList<>();
            output.add(query);
            for (String v : variants) {
                if (output.size() >= maxResults + 1) break;
                if (!v.isBlank() && !output.contains(v)) output.add(v);
            }
            return output;
        } catch (Exception e) {
            log.warning("RQ rewrite failed: " + e.getMessage());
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
                    String v = node.has("rewritten_query") ? node.get("rewritten_query").asText()
                            : node.has("query") ? node.get("query").asText()
                            : node.asText();
                    if (!v.isBlank()) variants.add(v.trim());
                }
            } else if (tree.has("queries") && tree.get("queries").isArray()) {
                for (var node : tree.get("queries")) {
                    String v = node.isTextual() ? node.asText()
                            : node.has("query") ? node.get("query").asText() : "";
                    if (!v.isBlank()) variants.add(v.trim());
                }
            } else if (tree.has("rewritten_query")) {
                variants.add(tree.get("rewritten_query").asText().trim());
            }
        } catch (Exception ignored) {}
        return variants;
    }
}
