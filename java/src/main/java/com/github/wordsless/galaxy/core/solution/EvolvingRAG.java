package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.space.EvolvingRagActivitySpace;
import com.github.wordsless.galaxy.core.state.NaiveRetrieveStrategyState;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;
import com.github.wordsless.galaxy.core.state.evo.BT;
import com.github.wordsless.galaxy.core.state.evo.DETECT;
import com.github.wordsless.galaxy.core.state.evo.RJ;
import com.github.wordsless.galaxy.core.state.evo.SR;
import com.github.wordsless.galaxy.core.state.evo.ST;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class EvolvingRAG extends AbstractRagSolution {

    private final EvolvingRagActivitySpace space = new EvolvingRagActivitySpace();

    public EvolvingRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(DETECT.class, space.getRoute());
        sm.register(SR.class, space.getSubQueryRewrite());
        sm.register(BT.class, space.getBackTranslate());
        sm.register(NaiveRetrieveStrategyState.class, space.getRetrieve());
        sm.register(ST.class, space.getAnswerGenerator());
        sm.register(RJ.class, space.getRejectOrAccept());
    }

    @SuppressWarnings("unchecked")
    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        if (space.getDelegator() == null) {
            return fallbackNaive(ctx);
        }

        List<String> historySubQueries = new ArrayList<>();
        List<String> evidencePoolText = new ArrayList<>();
        int stepT = 0;

        ctx.put("historySubQueries", historySubQueries);
        ctx.put("evidencePool", evidencePoolText);
        ctx.put("stepT", stepT);

        while (stepT < space.getMaxSteps()) {
            ctx.put("stepT", stepT);
            ctx.put("phase", stepT < space.getMaxSteps() / 2 ? "DISCOVERY" : "REFINEMENT");

            String action = sm.next(DETECT.class, ctx);
            if (action == null) action = "ST";

            String routeContent = (String) ctx.get("routeContent");

            switch (action) {
                case "SR" -> {
                    String subQuery = sm.next(SR.class, ctx);
                    if (subQuery != null && !subQuery.isBlank()) {
                        historySubQueries.add(subQuery);
                        ctx.put("subQuery", subQuery);
                        List<Document> docs = sm.next(NaiveRetrieveStrategyState.class, ctx);
                        if (docs != null) {
                            for (Document d : docs) {
                                evidencePoolText.add("[" + (d.getTitle() != null ? d.getTitle() : "(no title)") + "] " + d.getContent());
                            }
                        }
                    }
                    stepT++;
                }
                case "BT" -> {
                    if (stepT > 0) {
                        String btQuery = sm.next(BT.class, ctx);
                        if (btQuery != null && !btQuery.isBlank()) {
                            if (!historySubQueries.isEmpty()) {
                                historySubQueries.set(historySubQueries.size() - 1, btQuery);
                            }
                            ctx.put("subQuery", btQuery);
                            List<Document> docs = sm.next(NaiveRetrieveStrategyState.class, ctx);
                            if (docs != null) {
                                for (Document d : docs) {
                                    evidencePoolText.add("[BT] [" + (d.getTitle() != null ? d.getTitle() : "(no title)") + "] " + d.getContent());
                                }
                            }
                        }
                    }
                    stepT++;
                }
                case "ST" -> {
                    ctx.put("historySubQueries", historySubQueries);
                    ctx.put("evidencePool", evidencePoolText);
                    if (routeContent != null && !routeContent.isBlank()) {
                        return routeContent;
                    }
                    return sm.next(ST.class, ctx);
                }
                case "RJ" -> {
                    ctx.put("historySubQueries", historySubQueries);
                    ctx.put("evidencePool", evidencePoolText);
                    if (routeContent != null && !routeContent.isBlank()) {
                        return routeContent;
                    }
                    return sm.next(RJ.class, ctx);
                }
                default -> {
                    ctx.put("historySubQueries", historySubQueries);
                    ctx.put("evidencePool", evidencePoolText);
                    return sm.next(ST.class, ctx);
                }
            }

            ctx.put("historySubQueries", historySubQueries);
            ctx.put("evidencePool", evidencePoolText);
        }

        ctx.put("historySubQueries", historySubQueries);
        ctx.put("evidencePool", evidencePoolText);
        return sm.next(ST.class, ctx);
    }

    @SuppressWarnings("unchecked")
    protected String fallbackNaive(Map<String, Object> ctx) {
        com.github.wordsless.galaxy.core.entity.Context context = (com.github.wordsless.galaxy.core.entity.Context) ctx.get("context");
        if (context == null) return "[EVO-RAG] No context available (fallback)";

        Query query = context.getRewrittenQuery() != null ? context.getRewrittenQuery() : context.getRawQuery();
        List<Document> docs = context.getReferences().values().stream()
                .flatMap(List::stream)
                .toList();
        StringBuilder sb = new StringBuilder();
        sb.append("[EVO-RAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
        sb.append("\n--- Retrieved Documents ---\n");
        for (int i = 0; i < docs.size(); i++) {
            Document d = docs.get(i);
            sb.append("[").append(i + 1).append("] ")
              .append(d.getTitle() != null ? d.getTitle() : "(no title)").append("\n")
              .append(d.getContent()).append("\n\n");
        }
        return sb.toString();
    }
}
