package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.state.GenerateAnswerState;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * BlendedRAG — Blended RAG solution.
 *
 * <p>Combines multiple retrieval results with adaptive weighting. Uses multiple
 * retrievers and blends their results using learned or heuristic weights.
 * Uses ChatModelDelegator for answer generation.
 */
public class BlendedRAG extends AbstractRagSolution {

    private static final Logger log = Logger.getLogger(BlendedRAG.class.getName());

    private final BlendedRagActivitySpace space;

    public BlendedRAG(BlendedRagActivitySpace space) {
        this.space = space;
    }

    public BlendedRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(BlendedRetrieveState.class, space.getBlendedRetrieve());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        sm.next(BlendedRetrieveState.class, ctx);
        return sm.next(GenerateAnswerState.class, ctx);
    }

    // ==================== Custom States ====================

    public static class BlendedRetrieveState extends com.github.wordsless.galaxy.core.state.State {}

    // ==================== ActivitySpace ====================

    public static class BlendedRagActivitySpace extends com.github.wordsless.galaxy.core.space.ActivitySpace<String> {

        private static final Logger log = Logger.getLogger(BlendedRagActivitySpace.class.getName());

        private List<Retriever> retrievers;
        private List<Double> weights;
        private ChatModelDelegator delegator;
        private ChatModelRequestTemplate generateTemplate;

        public List<Retriever> getRetrievers() { return retrievers; }
        public void setRetrievers(List<Retriever> retrievers) { this.retrievers = retrievers; }
        public List<Double> getWeights() { return weights; }
        public void setWeights(List<Double> weights) { this.weights = weights; }
        public ChatModelDelegator getDelegator() { return delegator; }
        public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
        public ChatModelRequestTemplate getGenerateTemplate() { return generateTemplate; }
        public void setGenerateTemplate(ChatModelRequestTemplate template) { this.generateTemplate = template; }

        // ==================== Blended Retrieve ====================

        private final Function<Map<String, ?>, List<Document>> blendedRetrieve = (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null || retrievers == null || retrievers.isEmpty()) return List.of();

            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            if (query == null) return List.of();

            List<Document> merged = new ArrayList<>();
            Set<Long> seen = new LinkedHashSet<>();

            for (int i = 0; i < retrievers.size(); i++) {
                Retriever retriever = retrievers.get(i);
                if (retriever == null) continue;

                try {
                    List<Document> docs = retriever.retrieve(query);
                    if (docs == null) continue;

                    double weight = (weights != null && i < weights.size()) ? weights.get(i) : 1.0;
                    int keepCount = Math.max(1, (int) (docs.size() * weight));

                    for (int j = 0; j < Math.min(keepCount, docs.size()); j++) {
                        Document doc = docs.get(j);
                        if (seen.add(doc.getId())) {
                            merged.add(doc);
                        }
                    }
                } catch (Exception e) {
                    log.warning("Blended retrieve failed for retriever " + i + ": " + e.getMessage());
                }
            }

            ctx.getReferences().put(query, merged);
            log.fine("BlendedRAG: merged " + merged.size() + " documents from " + retrievers.size() + " retrievers");
            return merged;
        };

        public Function<Map<String, ?>, List<Document>> getBlendedRetrieve() { return blendedRetrieve; }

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
                        log.warning("BlendedRAG generation failed: " + e.getMessage());
                    }
                }

                List<Document> docs = ctx.getReferences().values().stream()
                        .flatMap(List::stream)
                        .toList();
                StringBuilder sb = new StringBuilder();
                sb.append("[BlendedRAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
                sb.append("\n--- Blended Documents ---\n");
                for (int i = 0; i < docs.size(); i++) {
                    Document d = docs.get(i);
                    sb.append("[").append(i + 1).append("] ")
                            .append(d.getTitle() != null ? d.getTitle() : "(no title)").append("\n")
                            .append(d.getContent()).append("\n\n");
                }
                return sb.toString();
            };
        }
    }
}
