package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.space.NaiveRagActivitySpace;
import com.github.wordsless.galaxy.core.state.GenerateAnswerState;
import com.github.wordsless.galaxy.core.state.NaiveRetrieveStrategyState;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;

import java.util.Map;

public class NaiveRAG extends AbstractRagSolution {

    private final NaiveRagActivitySpace space;

    public NaiveRAG(final NaiveRagActivitySpace space) {
        this.space = space;
    }

    public NaiveRagActivitySpace getSpace() { return space; }

    @Override
    public void init() {
        sm.register(RawQueryRewriteState.class, space.getRawQueryRewrite());
        sm.register(NaiveRetrieveStrategyState.class, space.getNaiveRetrieve());
        sm.register(GenerateAnswerState.class, space.getAnswerGenerator());
    }

    @Override
    protected String doAnswer(Map<String, Object> ctx) {
        sm.next(NaiveRetrieveStrategyState.class, ctx);
        return sm.next(GenerateAnswerState.class, ctx);
    }
}
