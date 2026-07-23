package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.space.AdaptiveRagActivitySpace;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;
import com.github.wordsless.galaxy.core.state.adaptive.ComplexityJudgeState;
import com.github.wordsless.galaxy.core.state.adaptive.IterativePathState;
import com.github.wordsless.galaxy.core.state.adaptive.NaivePathState;

import java.util.Map;

/**
 * AdaptiveRAG — 自适应 RAG 方案（README 3.3.2）。
 *
 * <p>根据 query 复杂度自动选择检索策略：
 * <ul>
 *   <li>SIMPLE → NaivePathState: 单次检索后直接生成</li>
 *   <li>MODERATE/COMPLEX → IterativePathState: 多步迭代检索</li>
 * </ul>
 */
public class AdaptiveRAG extends AbstractRagSolution {

    private final AdaptiveRagActivitySpace space;

    public AdaptiveRAG(AdaptiveRagActivitySpace space) {
        this.space = space;
    }

    public AdaptiveRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(ComplexityJudgeState.class, space.getComplexityJudge());
        sm.register(NaivePathState.class, space.getNaivePath());
        sm.register(IterativePathState.class, space.getIterativePath());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        String complexity = sm.next(ComplexityJudgeState.class, ctx);

        return switch (complexity != null ? complexity : "MODERATE") {
            case "SIMPLE" -> sm.next(NaivePathState.class, ctx);
            default -> sm.next(IterativePathState.class, ctx);
        };
    }
}
