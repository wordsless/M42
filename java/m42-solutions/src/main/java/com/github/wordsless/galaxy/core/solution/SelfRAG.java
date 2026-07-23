package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.space.SelfRagActivitySpace;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;
import com.github.wordsless.galaxy.core.state.selfrag.GenerateState;
import com.github.wordsless.galaxy.core.state.selfrag.ReflectState;
import com.github.wordsless.galaxy.core.state.selfrag.RetrieveState;

import java.util.List;
import java.util.Map;

/**
 * SelfRAG — Self-RAG 方案（README 3.3.2）。
 *
 * <p>检索后通过 LLM 反射评估每个文档的相关性和有用性，过滤低质量片段再生成。
 * 当所有文档都被过滤时自动重新检索，最多重试 {@code maxRetries} 次。
 */
public class SelfRAG extends AbstractRagSolution {

    private final SelfRagActivitySpace space;

    public SelfRAG(SelfRagActivitySpace space) {
        this.space = space;
    }

    public SelfRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(RetrieveState.class, space.getRetrieveFunc());
        sm.register(ReflectState.class, space.getReflectFunc());
        sm.register(GenerateState.class, space.getAnswerGenerator());
    }

    @Override
    @SuppressWarnings("unchecked")
    protected String doAnswer(Map<String, Object> ctx) {
        // 执行检索
        sm.next(RetrieveState.class, ctx);

        // 反射评估（可能触发重新检索）
        List<Document> filtered = sm.next(ReflectState.class, ctx);
        int maxRetries = space.getMaxRetries();

        while (filtered == null) {
            // 反射返回 null 表示需要重新检索
            int retryCount = (int) ctx.getOrDefault("selfragRetryCount", 0);
            if (retryCount > maxRetries) break;

            // 清空上一次的 references，重新检索
            ctx.put("context", ctx.get("context"));

            sm.next(RetrieveState.class, ctx);
            filtered = sm.next(ReflectState.class, ctx);
        }

        return sm.next(GenerateState.class, ctx);
    }
}
