package com.github.wordsless.galaxy.core.rewriter;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * DMQRRewriter — DMQR-RAG (Diverse Multi-Query Rewriting) rewriter.
 *
 * <p>Supports multiple rewriting strategies for diverse query generation:
 * <ul>
 *   <li><b>CCE</b> — Contextual Clarity Enhancement</li>
 *   <li><b>GQR</b> — Generative Query Reformulation</li>
 *   <li><b>KWR</b> — Keyword-focused Rewriting</li>
 *   <li><b>PAR</b> — Paraphrase-based Augmentation</li>
 *   <li><b>adaptive_strategy_selection</b> — LLM chooses best strategy</li>
 * </ul>
 */
public class DMQRRewriter implements QueryRewriter {

    private static final Logger log = Logger.getLogger(DMQRRewriter.class.getName());

    public enum Strategy { CCE, GQR, KWR, PAR, ADAPTIVE }

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate cceTemplate;
    private final ChatModelRequestTemplate gqrTemplate;
    private final ChatModelRequestTemplate kwrTemplate;
    private final ChatModelRequestTemplate parTemplate;
    private final ChatModelRequestTemplate adaptiveTemplate;
    private final Strategy defaultStrategy;

    public DMQRRewriter(ChatModelDelegator delegator,
                        ChatModelRequestTemplate cceTemplate,
                        ChatModelRequestTemplate gqrTemplate,
                        ChatModelRequestTemplate kwrTemplate,
                        ChatModelRequestTemplate parTemplate,
                        ChatModelRequestTemplate adaptiveTemplate,
                        Strategy defaultStrategy) {
        this.delegator = delegator;
        this.cceTemplate = cceTemplate;
        this.gqrTemplate = gqrTemplate;
        this.kwrTemplate = kwrTemplate;
        this.parTemplate = parTemplate;
        this.adaptiveTemplate = adaptiveTemplate;
        this.defaultStrategy = defaultStrategy != null ? defaultStrategy : Strategy.ADAPTIVE;
    }

    @Override
    public List<String> rewrite(String query) {
        return rewrite(query, null);
    }

    public List<String> rewrite(String query, Strategy explicitStrategy) {
        if (query == null || query.isBlank()) return List.of();
        if (delegator == null) return List.of(query);

        Strategy strategy = explicitStrategy != null ? explicitStrategy
                : (defaultStrategy == Strategy.ADAPTIVE ? selectStrategy(query) : defaultStrategy);

        return switch (strategy) {
            case CCE -> callLm(query, cceTemplate, "CCE");
            case GQR -> callLm(query, gqrTemplate, "GQR");
            case KWR -> callLm(query, kwrTemplate, "KWR");
            case PAR -> callLm(query, parTemplate, "PAR");
            case ADAPTIVE -> callLm(query, adaptiveTemplate, "ADAPTIVE");
        };
    }

    private Strategy selectStrategy(String query) {
        if (adaptiveTemplate == null) return Strategy.GQR;
        try {
            Context ctx = new Context();
            ctx.setRawQuery(new Query(query));
            String result = delegator.delegate(
                    adaptiveTemplate.withQuery(new Query(query)).withContext(ctx), null);
            if (result != null) {
                String upper = result.trim().toUpperCase();
                if (upper.contains("CCE")) return Strategy.CCE;
                if (upper.contains("KWR")) return Strategy.KWR;
                if (upper.contains("PAR")) return Strategy.PAR;
            }
        } catch (Exception e) {
            log.warning("Adaptive strategy selection failed: " + e.getMessage());
        }
        return Strategy.GQR;
    }

    private List<String> callLm(String query, ChatModelRequestTemplate template, String strategyLabel) {
        if (template == null) return List.of(query);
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
                if (output.size() >= 4) break;
                if (!v.isBlank() && !output.contains(v)) output.add(v);
            }
            return output;
        } catch (Exception e) {
            log.warning("DMQR " + strategyLabel + " rewrite failed: " + e.getMessage());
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
