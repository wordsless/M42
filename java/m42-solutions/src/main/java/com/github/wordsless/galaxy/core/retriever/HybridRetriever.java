package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.logging.Logger;

/**
 * HybridRetriever — 混合检索器（README 3.3.3 混合检索）。
 *
 * <p>组合多个 {@link Retriever} 的结果，按权重融合后去重排序输出。
 * 默认使用稠密（BERTDenseRetriever）和稀疏（BM25Retriever）的等权混合。
 *
 * <p><b>融合策略：</b>
 * <ol>
 *   <li>每个 retriever 独立检索</li>
 *   <li>按文档 ID 去重合并</li>
 *   <li>按 retriever 权重计算综合分数，降序排列</li>
 * </ol>
 */
@Component
public class HybridRetriever implements Retriever {

    private static final Logger log = Logger.getLogger(HybridRetriever.class.getName());

    private final List<WeightedRetriever> retrievers;

    /**
     * 带权重的检索器。
     *
     * @param retriever 检索器
     * @param weight    权重（0.0 ~ 1.0），所有权重之和不必为 1
     */
    public record WeightedRetriever(Retriever retriever, double weight) {}

    /**
     * 直接用权重数组构造。两个检索器分别对应稠密和稀疏。
     *
     * @param denseRetriever  稠密检索器
     * @param sparseRetriever 稀疏检索器
     * @param denseWeight     稠密权重
     * @param sparseWeight    稀疏权重
     */
    public HybridRetriever(
            Retriever denseRetriever,
            Retriever sparseRetriever,
            double denseWeight,
            double sparseWeight) {
        this.retrievers = List.of(
                new WeightedRetriever(
                        Objects.requireNonNull(denseRetriever, "denseRetriever must not be null"),
                        denseWeight),
                new WeightedRetriever(
                        Objects.requireNonNull(sparseRetriever, "sparseRetriever must not be null"),
                        sparseWeight)
        );
    }

    /**
     * 直接注入检索器列表。
     */
    public HybridRetriever(List<WeightedRetriever> retrievers) {
        this.retrievers = Objects.requireNonNull(retrievers, "retrievers must not be null");
    }

    @Override
    public List<Document> retrieve(Query query) {
        if (query == null || query.getText() == null || query.getText().isBlank()) {
            return List.of();
        }

        // 每个 retriever 独立检索，按 ID 聚合
        Map<Long, MutableScoredDoc> merged = new LinkedHashMap<>();

        for (WeightedRetriever wr : retrievers) {
            List<Document> docs = wr.retriever().retrieve(query);
            if (docs == null) continue;

            double rankScore = 1.0;
            double step = 1.0 / Math.max(docs.size(), 1);

            for (Document doc : docs) {
                MutableScoredDoc existing = merged.get(doc.getId());
                if (existing != null) {
                    existing.score += rankScore * wr.weight();
                } else {
                    merged.put(doc.getId(), new MutableScoredDoc(doc, rankScore * wr.weight()));
                }
                rankScore -= step;
            }
        }

        // 按综合分数降序排列
        List<MutableScoredDoc> scoredList = new ArrayList<>(merged.values());
        scoredList.sort((a, b) -> Double.compare(b.score, a.score));

        List<Document> result = scoredList.stream()
                .map(sd -> sd.doc)
                .toList();

        log.fine("HybridRetriever: " + retrievers.size() + " retrievers, " + result.size() + " results");
        return result;
    }

    private static class MutableScoredDoc {
        final Document doc;
        double score;

        MutableScoredDoc(Document doc, double score) {
            this.doc = doc;
            this.score = score;
        }
    }
}
