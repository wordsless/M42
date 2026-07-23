package com.github.wordsless.galaxy.core.retriever;

import com.github.wordsless.galaxy.core.ChatModelGenerateService;
import com.github.wordsless.galaxy.core.Retriever;
import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.vectordb.VectorDB;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * HyDRetriever — 假设文档检索（Hypothetical Document Embeddings）。
 *
 * <p>HyDE 是一种查询增强技术（详见 README 3.1.2）：
 * <ol>
 *   <li>使用 LLM（通过 {@link ChatModelGenerateService}）将用户查询生成为一个"假设文档"</li>
 *   <li>使用假设文档的文本进行稠密向量检索</li>
 * </ol>
 *
 * <p>核心思想：让嵌入空间中 query 和 document 的分布更接近。
 * 假设文档可能不够精确，但它的 embedding 往往比原始 query 的 embedding 更接近真实文档。
 *
 * <p>{@link ChatModelGenerateService} 为可选注入，当无可用 LLM 时退化为直接使用 query 原文进行稠密检索。
 */
@Component
public class HyDRetriever implements Retriever {

    private static final Logger log = Logger.getLogger(HyDRetriever.class.getName());

    private static final String HYDE_PROMPT_TEMPLATE = """
            Please write a passage that answers the question directly and factually.
            The passage should be 2-3 sentences and contain specific details.
            
            Question: %s
            """;

    private final VectorDB vectorDB;
    private final Optional<ChatModelGenerateService> chatModelGenerateService;

    @Autowired
    public HyDRetriever(
            VectorDB vectorDB,
            @Qualifier("chatModelGenerateService")
            @Autowired(required = false) ChatModelGenerateService chatModelGenerateService) {
        this.vectorDB = vectorDB;
        this.chatModelGenerateService = Optional.ofNullable(chatModelGenerateService);
    }

    @Override
    public List<Document> retrieve(Query query) {
        if (query == null || query.getText() == null || query.getText().isBlank()) {
            return List.of();
        }
        return retrieve(query.getText());
    }

    /**
     * 执行 HyDE 检索。
     *
     * <p>当 {@link ChatModelGenerateService} 可用时，先生成假设文档再检索。
     * 不可用时，直接用 query 文本进行稠密检索（降级为普通稠密检索）。
     *
     * @param queryText 用户查询文本
     * @return 检索到的文档列表
     */
    public List<Document> retrieve(String queryText) {
        if (queryText == null || queryText.isBlank()) return List.of();

        String searchText = chatModelGenerateService
                .map(service -> generateHypoDoc(queryText, service))
                .orElse(queryText);

        if (searchText.isBlank()) {
            searchText = queryText;
        }

        log.fine("HyDE retrieve" + (searchText != queryText ? " (using hypo-doc)" : "") + ": " + truncate(searchText, 80));
        return vectorDB.search(searchText, true);
    }

    /**
     * 使用 LLM 生成假设文档。
     */
    private static String generateHypoDoc(String queryText, ChatModelGenerateService service) {
        String prompt = HYDE_PROMPT_TEMPLATE.formatted(queryText);
        String hypoDoc = service.generate(prompt, "");
        return hypoDoc != null ? hypoDoc.trim() : "";
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) return "";
        return text.length() <= maxLen ? text : text.substring(0, maxLen) + "...";
    }
}
