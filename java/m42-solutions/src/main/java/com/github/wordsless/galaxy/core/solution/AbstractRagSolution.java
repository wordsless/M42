package com.github.wordsless.galaxy.core.solution;

import com.github.wordsless.galaxy.core.engine.Component;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.state.RawQueryRewriteState;

import java.util.HashMap;
import java.util.Map;

public abstract class AbstractRagSolution extends Component {

    public String answer(String text) {
        Map<String, Object> ctx = new HashMap<>();
        ctx.put("rawQuery", new Query(text));

        Context context = sm.next(RawQueryRewriteState.class, ctx);
        if (context == null) {
            context = new Context();
            context.setRawQuery((Query) ctx.get("rawQuery"));
            context.setRewrittenQuery((Query) ctx.get("rawQuery"));
        }
        ctx.put("context", context);

        return doAnswer(ctx);
    }

    protected abstract String doAnswer(Map<String, Object> ctx);
}
