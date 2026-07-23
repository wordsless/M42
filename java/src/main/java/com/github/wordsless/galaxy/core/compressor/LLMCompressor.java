package com.github.wordsless.galaxy.core.compressor;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;

import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * LLMCompressor — 基于 LLM 的检索结果压缩实现。
 *
 * <p>将多个检索文档拼接为原始上下文，交给 LLM 合并/压缩为精简版本，
 * 保留关键信息的同时显著缩短文本长度。
 *
 * <p>通过 {@link ChatModelRequestTemplate} 实例的 {@code @With} 克隆方式构建请求。
 * 当 {@code delegator} 为 null 或模板为 null 时，执行简单截断式压缩。
 */
public class LLMCompressor implements Compressor {

    private static final Logger log = Logger.getLogger(LLMCompressor.class.getName());

    private final ChatModelDelegator delegator;
    private final ChatModelRequestTemplate compressTemplate;

    /** 压缩后目标最大字符数，超过时截断 */
    private final int maxCompressedLength;

    public LLMCompressor(ChatModelDelegator delegator,
                         ChatModelRequestTemplate compressTemplate,
                         int maxCompressedLength) {
        this.delegator = delegator;
        this.compressTemplate = compressTemplate;
        this.maxCompressedLength = maxCompressedLength > 0 ? maxCompressedLength : 2000;
    }

    @Override
    public String compress(Query query, List<Document> docs) {
        if (docs == null || docs.isEmpty()) {
            return "";
        }

        // 构建原始上下文
        String originalContext = buildContext(query, docs);

        if (delegator == null || compressTemplate == null) {
            log.fine("LLMCompressor: delegator or template is null, using truncation");
            return truncate(originalContext, maxCompressedLength);
        }

        try {
            Context ctx = new Context();
            ctx.setRawQuery(query);
            ctx.setRewrittenQuery(new Query("context: " + originalContext));

            ChatModelRequestTemplate request = compressTemplate
                    .withQuery(query)
                    .withContext(ctx);

            String result = delegator.delegate(request, null);
            if (result != null && !result.isBlank()) {
                log.fine("Compressed from " + originalContext.length() + " chars to " + result.length() + " chars");
                return truncate(result.trim(), maxCompressedLength);
            }
        } catch (Exception e) {
            log.warning("LLM compression failed: " + e.getMessage());
        }

        return truncate(originalContext, maxCompressedLength);
    }

    /**
     * 将文档列表拼接为统一的上下文字符串。
     */
    private static String buildContext(Query query, List<Document> docs) {
        StringBuilder sb = new StringBuilder();
        sb.append("Query: ").append(query != null ? query.getText() : "").append("\n\n");
        sb.append("Retrieved Documents:\n");
        int i = 1;
        for (Document doc : docs) {
            String title = doc.getTitle() != null ? doc.getTitle() : "(no title)";
            sb.append("[").append(i++).append("] ")
                    .append(title).append("\n")
                    .append(doc.getContent()).append("\n\n");
        }
        return sb.toString().trim();
    }

    /**
     * 简单截断式压缩：保留文档标题，截断内容到合适长度。
     */
    static String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text != null ? text : "";
        }
        return text.substring(0, maxLength) + "\n...[truncated]";
    }
}
