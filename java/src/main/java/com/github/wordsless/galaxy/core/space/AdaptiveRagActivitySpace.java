package com.github.wordsless.galaxy.core.space;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * AdaptiveRagActivitySpace — 自适应 RAG 活动空间。
 *
 * <p>实现 README 3.3.2 的 Adaptive-RAG 策略：
 * <ol>
 *   <li><b>复杂度判断</b> — 用 LLM 判断 query 的复杂度（simple / moderate / complex）</li>
 *   <li><b>简单路径</b> — 单次检索后直接生成回答</li>
 *   <li><b>迭代路径</b> — 多步检索，逐步扩展证据</li>
 * </ol>
 *
 * <p>所有 LLM 调用均通过 {@link ChatModelRequestTemplate} 实例的 {@code @With}
 * 克隆方式构建，模板由 Config 注入。
 */
public class AdaptiveRagActivitySpace extends ActivitySpace<String> {

    private static final Logger log = Logger.getLogger(AdaptiveRagActivitySpace.class.getName());

    private Retriever retriever;
    private ChatModelDelegator delegator;
    private int maxIterations = 4;

    /** 从 Config 注入的模板实例 */
    private ChatModelRequestTemplate complexityJudgeTemplate;
    private ChatModelRequestTemplate subQueryTemplate;

    public Retriever getRetriever() { return retriever; }
    public void setRetriever(Retriever retriever) { this.retriever = retriever; }
    public ChatModelDelegator getDelegator() { return delegator; }
    public void setDelegator(ChatModelDelegator delegator) { this.delegator = delegator; }
    public int getMaxIterations() { return maxIterations; }
    public void setMaxIterations(int maxIterations) { this.maxIterations = maxIterations; }
    public ChatModelRequestTemplate getComplexityJudgeTemplate() { return complexityJudgeTemplate; }
    public void setComplexityJudgeTemplate(ChatModelRequestTemplate complexityJudgeTemplate) { this.complexityJudgeTemplate = complexityJudgeTemplate; }
    public ChatModelRequestTemplate getSubQueryTemplate() { return subQueryTemplate; }
    public void setSubQueryTemplate(ChatModelRequestTemplate subQueryTemplate) { this.subQueryTemplate = subQueryTemplate; }

    // ==================== 复杂度判断 ====================

    private final Function<Map<String, ?>, String> complexityJudge = (args) -> {
        if (delegator == null) return "MODERATE";

        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || ctx.getRawQuery() == null) return "MODERATE";

        String question = ctx.getRawQuery().getText();
        if (question == null || question.isBlank()) return "MODERATE";

        if (complexityJudgeTemplate != null) {
            try {
                String response = delegator.delegate(
                        complexityJudgeTemplate.withQuery(ctx.getRawQuery()).withContext(ctx), null);
                if (response != null) {
                    String upper = response.trim().toUpperCase();
                    if (upper.contains("SIMPLE")) return "SIMPLE";
                    if (upper.contains("COMPLEX")) return "COMPLEX";
                }
            } catch (Exception e) {
                log.warning("Complexity judge failed: " + e.getMessage());
            }
        }

        return "MODERATE";
    };

    // ==================== 简单路径 ====================

    private final Function<Map<String, ?>, String> naivePath = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || retriever == null) return "";

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        if (query == null || query.getText() == null || query.getText().isBlank()) return "";

        List<Document> docs = retriever.retrieve(query);
        ctx.getReferences().put(query, docs);

        return buildAnswer(query.getText(), docs);
    };

    // ==================== 迭代路径 ====================

    @SuppressWarnings("unchecked")
    private final Function<Map<String, ?>, String> iterativePath = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || retriever == null) return "";

        Query originalQuery = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        if (originalQuery == null || originalQuery.getText() == null || originalQuery.getText().isBlank()) return "";

        // 使用原始 Map 避免 Java 26 通配符捕获问题
        Map<String, Object> rawArgs = (Map<String, Object>) (Map<?, ?>) args;

        Object rawSub = rawArgs.get("adaptiveSubQueries");
        List<String> subQueries = rawSub instanceof List ? (List<String>) rawSub : new ArrayList<>();

        Object rawDocs = rawArgs.get("adaptiveAllDocs");
        List<Document> allDocs = rawDocs instanceof List ? (List<Document>) rawDocs : new ArrayList<>();

        Object rawIter = rawArgs.get("adaptiveIteration");
        int iteration = rawIter instanceof Integer ? (Integer) rawIter : 0;

        while (iteration < maxIterations) {
            rawArgs.put("adaptiveIteration", iteration);
            String currentQueryText;
            if (iteration == 0) {
                currentQueryText = originalQuery.getText();
            } else {
                currentQueryText = generateSubQuery(originalQuery.getText(), allDocs, iteration);
                if (currentQueryText == null || currentQueryText.isBlank()) break;
            }

            Query subQuery = new Query(currentQueryText);
            List<Document> docs = retriever.retrieve(subQuery);
            subQueries.add(currentQueryText);
            ctx.getReferences().put(subQuery, docs);

            Set<Long> seenIds = new HashSet<>();
            for (Document d : allDocs) seenIds.add(d.getId());
            for (Document d : docs) {
                if (seenIds.add(d.getId())) {
                    allDocs.add(d);
                }
            }

            if (iteration >= 1 || delegator == null) {
                break;
            }

            iteration++;
        }

        rawArgs.put("adaptiveSubQueries", subQueries);
        rawArgs.put("adaptiveAllDocs", allDocs);

        return buildAnswer(originalQuery.getText() + " (iterative, " + allDocs.size() + " docs)", allDocs);
    };

    private String generateSubQuery(String originalQuery, List<Document> previousDocs, int iteration) {
        if (delegator == null || subQueryTemplate == null) return null;

        // 构建包含检索结果的 context
        Context ctx = new Context();
        StringBuilder contextText = new StringBuilder();
        for (int i = 0; i < Math.min(previousDocs.size(), 5); i++) {
            Document d = previousDocs.get(i);
            contextText.append("[").append(i + 1).append("] ")
                    .append(d.getContent()).append("\n");
        }
        ctx.setRawQuery(new Query(originalQuery));
        Query refQuery = new Query("context_documents: " + contextText.toString());
        ctx.setRewrittenQuery(refQuery);

        try {
            String response = delegator.delegate(
                    subQueryTemplate.withQuery(new Query(originalQuery)).withContext(ctx), null);
            return response != null ? response.trim() : null;
        } catch (Exception e) {
            log.warning("Sub-query generation failed: " + e.getMessage());
            return null;
        }
    }

    @Override
    public Function<Map<String, ?>, String> getAnswerGenerator() {
        return daFunction;
    }

    private final Function<Map<String, ?>, String> daFunction = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null) return "";

        Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
        List<Document> docs = ctx.getReferences().values().stream()
                .flatMap(List::stream)
                .toList();
        return buildAnswer(query != null ? query.getText() : "", docs);
    };

    public Function<Map<String, ?>, String> getComplexityJudge() { return complexityJudge; }
    public Function<Map<String, ?>, String> getNaivePath() { return naivePath; }
    public Function<Map<String, ?>, String> getIterativePath() { return iterativePath; }

    private static String buildAnswer(String queryLabel, List<Document> docs) {
        StringBuilder sb = new StringBuilder();
        sb.append("[AdaptiveRAG Answer for: ").append(queryLabel).append("]\n");
        if (docs.isEmpty()) {
            sb.append("\nNo relevant documents found.");
        } else {
            sb.append("\n--- Retrieved Documents ---\n");
            for (int i = 0; i < docs.size(); i++) {
                Document d = docs.get(i);
                String title = d.getTitle() != null ? d.getTitle() : "(no title)";
                sb.append("[").append(i + 1).append("] ")
                        .append(title).append("\n")
                        .append(d.getContent()).append("\n\n");
            }
        }
        return sb.toString();
    }
}
