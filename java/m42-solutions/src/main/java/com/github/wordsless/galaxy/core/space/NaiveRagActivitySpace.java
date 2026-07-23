package com.github.wordsless.galaxy.core.space;

import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class NaiveRagActivitySpace extends ActivitySpace<String> {

    private Retriever retriever;

    public Retriever getRetriever() { return retriever; }
    public void setRetriever(Retriever retriever) { this.retriever = retriever; }

    private final Function<Map<String, ?>, List<Document>> naiveRetrieve = (args) -> {
        Context ctx = arg(args, "context", Context.class);
        if (ctx == null || retriever == null) return List.of();
        Query query = ctx.getRewrittenQuery();
        if (query == null) return List.of();
        List<Document> docs = retriever.retrieve(query);
        ctx.getReferences().put(query, docs);
        return docs;
    };

    public Function<Map<String, ?>, List<Document>> getNaiveRetrieve() { return naiveRetrieve; }

    @Override
    public Function<Map<String, ?>, String> getAnswerGenerator() {
        return (args) -> {
            Context ctx = arg(args, "context", Context.class);
            if (ctx == null) return "";
            Query query = ctx.getRewrittenQuery() != null ? ctx.getRewrittenQuery() : ctx.getRawQuery();
            List<Document> docs = ctx.getReferences().values().stream()
                    .flatMap(List::stream)
                    .toList();
            StringBuilder sb = new StringBuilder();
            sb.append("[NaiveRAG Answer for: ").append(query != null ? query.getText() : "").append("]\n");
            sb.append("\n--- Retrieved Documents ---\n");
            for (int i = 0; i < docs.size(); i++) {
                Document d = docs.get(i);
                String title = d.getTitle() != null ? d.getTitle() : "(no title)";
                sb.append("[").append(i + 1).append("] ")
                  .append(title).append("\n")
                  .append(d.getContent()).append("\n\n");
            }
            return sb.toString();
        };
    }
}
