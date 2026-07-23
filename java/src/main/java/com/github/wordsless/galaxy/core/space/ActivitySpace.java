package com.github.wordsless.galaxy.core.space;

import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.Map;
import java.util.function.Function;

public abstract class ActivitySpace<T> {

    protected Function<Map<String, ?>, Context> rawQueryRewrite = (args) -> {
        Query rawQuery = arg(args, "rawQuery", Query.class);
        if (rawQuery == null) return null;
        Context ctx = new Context();
        ctx.setRawQuery(rawQuery);
        ctx.setRewrittenQuery(rawQuery);
        return ctx;
    };

    public Function<Map<String, ?>, Context> getRawQueryRewrite() { return rawQueryRewrite; }
    public void setRawQueryRewrite(Function<Map<String, ?>, Context> rawQueryRewrite) { this.rawQueryRewrite = rawQueryRewrite; }

    public abstract Function<Map<String, ?>, T> getAnswerGenerator();

    @SuppressWarnings("unchecked")
    protected static <T> T arg(Map<String, ?> args, String key, Class<T> type) {
        Object val = args.get(key);
        if (val == null) return null;
        if (type.isInstance(val)) return (T) val;
        return null;
    }
}
