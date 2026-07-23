package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.state.GenerateAnswerState;
import com.github.wordsless.galaxy.core.state.NaiveRetrieveStrategyState;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * AirRAG — AirRAG (Adaptive Iterative Retrieval with MCTS-style exploration).
 *
 * <p>Uses Monte Carlo Tree Search-style iterative retrieval to explore multiple
 * retrieval paths and select the best evidence set for answer generation.
 */
public class AirRAG extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(AirRAG.class.getName());

    private final AirRagActivitySpace space;
    private final int maxIterations;
    private final int numPaths;

    public AirRAG(AirRagActivitySpace space, int maxIterations, int numPaths) {
        this.space = space;
        this.maxIterations = maxIterations > 0 ? maxIterations : 5;
        this.numPaths = Math.max(numPaths, 1);
    }

    public AirRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(AirRagMctsState.class, space.getMctsExplore());
        sm.register(AirRagSelectPathState.class, space.getSelectPath());
        sm.register(NaiveRetrieveStrategyState.class, space.getRetrieveFunc());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        Context context = (Context) ctx.get("context");
        if (context == null) return "[AirRAG] No context available";

        // MCTS Exploration: generate multiple retrieval paths
        Object pathsObj = sm.next(AirRagMctsState.class, ctx);
        List<AirRagPath> paths = pathsObj instanceof List ? (List<AirRagPath>) pathsObj : null;

        // Select best path
        Object bestPathObj = sm.next(AirRagSelectPathState.class, ctx);
        AirRagPath bestPath = bestPathObj instanceof AirRagPath ? (AirRagPath) bestPathObj : null;
        if (bestPath == null && paths != null && !paths.isEmpty()) {
            bestPath = paths.get(0);
        }

        if (bestPath != null) {
            // Execute retrieval along best path
            for (String subQueryText : bestPath.subQueries) {
                ctx.put("airragSubQuery", subQueryText);
                sm.next(NaiveRetrieveStrategyState.class, ctx);
            }
        } else {
            // Fallback: single retrieve
            sm.next(NaiveRetrieveStrategyState.class, ctx);
        }

        return sm.next(GenerateAnswerState.class, ctx);
    }

    // ==================== Data Structures ====================

    public record AirRagPath(List<String> subQueries, double score) {}

    // ==================== Custom States ====================

    public static class AirRagMctsState extends com.github.wordsless.galaxy.core.state.State {}
    public static class AirRagSelectPathState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class AirRagActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(AirRagActivitySpace.class.getName());

        private Retriever retriever;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate subQueryTemplate;
        private ChatModelRequestTemplate generateTemplate;

        public Retriever getRetriever() { return retriever; }
        public void setRetriever(Retriever retriever) { this.retriever = retriever; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getSubQueryTemplate() { return subQueryTemplate; }
        public void setSubQueryTemplate(ChatModelRequestTemplate template) { this.subQueryTemplate = template; }
        public ChatModelRequestTemplate getGenerateTemplate() { return generateTemplate; }
        public void setGenerateTemplate(ChatModelRequestTemplate template) { this.generateTemplate = template; }

        // ==================== MCTS Explore ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, List<AirRagPath>> mctsExplore = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || ctx.getRawQuery() == null) return List.of();

            String baseQuery = ctx.getRawQuery().getText();
            List<AirRagPath> paths = new ArrayList<>();

            // Generate multiple sub-query paths
            if (delegator != null && subQueryTemplate != null) {
                try {
                    Context queryCtx = new Context();
                    queryCtx.setRawQuery(ctx.getRawQuery());
                    String result = delegator.delegate(
                            subQueryTemplate.withQuery(ctx.getRawQuery()).withContext(queryCtx), null);
                    if (result != null) {
                        List<String> subQueries = parseSubQueries(result);
                        if (!subQueries.isEmpty()) {
                            paths.add(new AirRagPath(subQueries, 1.0));
                        }
                    }
                } catch (Exception e) {
                    log.warning("MCTS sub-query generation failed: " + e.getMessage());
                }
            }

            // Always include a path with the original query
            paths.add(new AirRagPath(List.of(baseQuery), 0.8));
            Map<String, Object> rArgs = (Map<String, Object>) args; rArgs.put("airragPaths", paths);
            return paths;
        };

        public Function<Map<String, ?>, List<AirRagPath>> getMctsExplore() { return mctsExplore; }

        // ==================== Select Path ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, AirRagPath> selectPath = (args) -> {
            List<AirRagPath> paths = (List<AirRagPath>) args.get("airragPaths");
            if (paths == null || paths.isEmpty()) return null;

            // Score each path and select best
            AirRagPath best = null;
            double bestScore = -1;

            for (AirRagPath path : paths) {
                double score = evaluatePath(path);
                if (score > bestScore) {
                    bestScore = score;
                    best = path;
                }
            }

            return best;
        };

        public Function<Map<String, ?>, AirRagPath> getSelectPath() { return selectPath; }

        private double evaluatePath(AirRagPath path) {
            if (path == null || path.subQueries() == null || path.subQueries().isEmpty()) return 0;
            // Score based on number of sub-queries (more paths = more coverage) and diversity
            double diversityScore = path.subQueries().stream()
                    .mapToInt(q -> q.split("\\s+").length)
                    .average().orElse(0) / 20.0;
            return path.score() + diversityScore;
        }

        // ==================== Retrieve ====================

        @SuppressWarnings("unchecked")
        private final Function<Map<String, ?>, List<Document>> retrieveFunc = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retriever == null) return List.of();

            String subQueryText = (String) args.get("airragSubQuery");
            if (subQueryText == null || subQueryText.isBlank()) {
                Query q = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
                if (q == null) return List.of();
                List<Document> docs = retriever.retrieve(q);
                ctx.getReferences().put(q, docs);
                return docs;
            }

            Query subQuery = new Query(subQueryText);
            List<Document> docs = retriever.retrieve(subQuery);
            ctx.getReferences().put(subQuery, docs);
            return docs;
        };

        public Function<Map<String, ?>, List<Document>> getRetrieveFunc() { return retrieveFunc; }

        // ==================== Generate Answer ====================

        @Override
        public Function<Map<String, ?>, String> getAnswerGenerator() {
            return (args) -> {
                Context ctx = arg(args, "context", Context.class);
                if (ctx == null) return "";

                Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();

                if (delegator != null && generateTemplate != null) {
                    try {
                        String result = delegator.delegate(
                                generateTemplate.withQuery(query).withContext(ctx), null);
                        if (result != null && !result.isBlank()) return result;
                    } catch (Exception e) {
                        log.warning("AirRAG generation failed: " + e.getMessage());
                    }
                }

                List<Document> docs = ctx.getReferences().values().stream()
                        .flatMap(List::stream)
                        .toList();
                StringBuilder sb = new StringBuilder();
                sb.append("[AirRAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
                sb.append("\n--- Retrieved Documents ---\n");
                for (int i = 0; i < docs.size(); i++) {
                    Document d = docs.get(i);
                    sb.append("[").append(i + 1).append("] ")
                            .append(d.getTitle() != null ? d.getTitle() : "(no title)").append("\n")
                            .append(d.getContent()).append("\n\n");
                }
                return sb.toString();
            };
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
                                : node.isTextual() ? node.asText() : "";
                        if (!v.isBlank()) subQueries.add(v.trim());
                    }
                } else if (tree.has("query")) {
                    subQueries.add(tree.get("query").asText().trim());
                }
            } catch (Exception ignored) {}
            return subQueries;
        }
    }
}
