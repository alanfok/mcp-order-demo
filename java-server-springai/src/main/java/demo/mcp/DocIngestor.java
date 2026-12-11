package demo.mcp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * RAG 第一步：啟動時將 resources/docs/*.md 放入 pgvector。
 *
 *   讀文件 → 切段（chunking）→ 每段轉做 embedding（Ollama bge-m3）→ 存入 vector_store table
 *
 * 每段都記低 source（檔名），之後答案先可以講引用咗邊份文件。
 */
@Component
public class DocIngestor implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DocIngestor.class);

    private final VectorStore vectorStore;

    public DocIngestor(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:docs/*.md");

        // 段太長，搵到都有好多無關內容；段太短，就會失去上文下理
        // 最後一個參數：喺邊啲標點之後先切。預設只有英文標點，加埋中文標點，避免中文句子被切斷
        TokenTextSplitter splitter = new TokenTextSplitter(
                120,    // 每段目標 tokens（細啲，每段講少啲嘢，搜尋結果冇咁多無關內容）
                50,     // 每段最少幾多字先會喺標點切
                5,      // 少過呢個長度嘅段唔做 embedding
                1000,   // 最多幾多段
                true,   // 保留換行
                List.of('.', '?', '!', '\n', '。', '？', '！', '；'));

        List<Document> chunks = new ArrayList<>();
        for (Resource file : files) {
            TextReader reader = new TextReader(file);
            reader.setCharset(StandardCharsets.UTF_8);
            reader.getCustomMetadata().put("source", file.getFilename());
            String title = firstHeading(file);

            for (Document chunk : splitter.apply(reader.get())) {
                // Contextual chunking：被切開嘅段落可能冇咗標題（例如淨係得「- 已出貨但未收到…」），
                // 補返文件標題，單獨睇都知講緊咩，搜尋亦會準啲
                String text = chunk.getText();
                if (title != null && !text.startsWith("# ")) {
                    text = "# " + title + "\n" + text;
                }
                chunks.add(new Document(text, chunk.getMetadata()));
            }
        }

        vectorStore.add(chunks); // ← 呢度會 call Ollama 計 embedding，再 INSERT 入 vector_store
        log.info("RAG：已經將 {} 份文件切成 {} 段，存入 pgvector", files.length, chunks.size());
    }

    /** 搵文件第一個「# 標題」 */
    private static String firstHeading(Resource file) throws java.io.IOException {
        for (String line : file.getContentAsString(StandardCharsets.UTF_8).split("\n")) {
            if (line.startsWith("# ")) {
                return line.substring(2).trim();
            }
        }
        return null;
    }
}
