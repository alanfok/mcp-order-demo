package demo.mcp;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * RAG 第二步：用問題搵最相關嘅文件段落。
 *
 *   問題 → embedding → pgvector 搵最近嘅向量（cosine）→ 回傳段落 + 來源 + 相似度
 *
 * 呢個 service 只負責「搵」；用段落寫答案係 LLM（client 嗰邊）嘅工作。
 */
@Service
public class DocSearchService {

    private static final int MAX_QUERY = 200;
    private static final int TOP_K = 3;
    // 相似度低過呢個就當無關。太高會搵唔到嘢，太低會塞無關內容畀 LLM；要用 eval 調
    private static final double MIN_SIMILARITY = 0.3;

    private final VectorStore vectorStore;

    public DocSearchService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    public OrderService.Outcome search(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            return OrderService.Outcome.fail("請提供要搜尋嘅問題");
        }
        if (query.length() > MAX_QUERY) {
            return OrderService.Outcome.fail("問題太長（最多 " + MAX_QUERY + " 個字）");
        }

        List<Document> hits = vectorStore.similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(TOP_K)
                .similarityThreshold(MIN_SIMILARITY)
                .build());

        if (hits.isEmpty()) {
            return OrderService.Outcome.ok("公司文件入面搵唔到相關內容");
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hits.size(); i++) {
            Document d = hits.get(i);
            Double score = d.getScore();
            sb.append("[%d] 來源：%s（相似度 %s）\n".formatted(
                    i + 1,
                    d.getMetadata().getOrDefault("source", "未知"),
                    score == null ? "?" : "%.2f".formatted(score)));
            sb.append(d.getText().trim()).append("\n\n");
        }
        return OrderService.Outcome.ok(sb.toString().trim());
    }
}
