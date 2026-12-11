# Spring AI 版 MCP server（加 RAG + pgvector）

功能：
- 訂單 tools：`get_order_status`、`list_my_orders`、`add_item`（同手寫版 `java-server` 一樣）
- RAG tool：`search_docs`，搜尋 `src/main/resources/docs/` 入面嘅公司政策文件

## 第一次行之前

```bash
# 1. Docker（未有就裝 Docker Desktop 或者 OrbStack）
cd java-server-springai
docker compose up -d          # 開 PostgreSQL + pgvector 同 Adminer

# 2. Embedding model（約 1.2GB，只需要下載一次）
ollama pull bge-m3
```

然後喺 IntelliJ：Maven 面板撳 🔄 Reload → run `demo.mcp.McpServerApplication`。
啟動 log 應該見到：`RAG：已經將 4 份文件切成 N 段，存入 pgvector`

⚠️ 一次只可以開一個 MCP server（Go、手寫 Java、Spring AI 都用 8080）。

## 測試（喺 fake-mcp folder）

```bash
go run ./client "我張單 A124 去到邊？"                    # 訂單 tool
go run ./ollama-client "已經拆封嘅耳機可唔可以退？"         # RAG：應該 call search_docs
go run ./ollama-client "寄去香港要幾耐？幾錢？"
go run ./ollama-client "A123 可唔可以取消？"               # 訂單 + 政策一齊用
```

直接用 curl 試 RAG：

```bash
curl -s -X POST localhost:8080/mcp \
  -H "Authorization: Bearer token-alice" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"search_docs","arguments":{"query":"拆封耳機退貨"}}}'
```

## 用瀏覽器睇 DB（Adminer）

打開 http://localhost:8081：
- **System**：PostgreSQL
- **Server**：`pgvector`
- **Username / Password**：`app` / `app`
- **Database**：`orders`

```sql
-- 訂單
SELECT o.id, o.customer_id, o.status, i.name, i.quantity
FROM orders o JOIN order_items i ON i.order_id = o.id ORDER BY o.id, i.id;

-- RAG：每段文件、來源、向量長度
SELECT metadata->>'source' AS source, left(content, 40) AS content, vector_dims(embedding) AS dims
FROM vector_store;

-- 睇一個向量嘅頭 5 個數字
SELECT metadata->>'source', (embedding::real[])[1:5] FROM vector_store LIMIT 3;

-- 用 SQL 做相似度搜尋：搵同 shipping.md 第一段最似嘅段落（<=> 係 cosine 距離，越細越似）
SELECT metadata->>'source' AS source, round((1 - (embedding <=> (
         SELECT embedding FROM vector_store WHERE metadata->>'source' = 'shipping.md' LIMIT 1)))::numeric, 3) AS similarity
FROM vector_store ORDER BY similarity DESC;
```

## 檔案

```
docker-compose.yml               ← PostgreSQL + pgvector、Adminer
src/main/java/demo/mcp/
├── OrderTools.java              ← MCP 層：4 個 @McpTool（包括 search_docs）
├── OrderService.java            ← 訂單業務邏輯 + @Transactional
├── DocIngestor.java             ← RAG 第一步：啟動時切段 → embedding → 存入 pgvector
├── DocSearchService.java        ← RAG 第二步：問題 → embedding → 搵最近嘅段落
├── OrderRepository.java / CustomerOrder.java / OrderItem.java  ← JPA
├── AuthFilter.java / McpTransportConfig.java                   ← 認證
src/main/resources/
├── application.properties       ← Postgres、Ollama embedding、pgvector 設定
├── data.sql                     ← 訂單測試資料
└── docs/*.md                    ← 4 份政策文件（退貨、運費、保養、取消）
```

## 手寫版 vs Spring AI 版

| | 手寫版（java-server） | Spring AI 版 |
|---|---|---|
| JSON-RPC、initialize、routing | 自己寫 `McpController` | Spring AI 自動處理 |
| Tool 定義 | `tools.yaml` | `@McpTool`、`@McpToolParam` |
| 資料 | `ConcurrentHashMap` | PostgreSQL（JPA） |
| RAG | 冇 | `search_docs` + pgvector |
| 權限、業務規則 | 自己寫 | **一樣要自己寫** |
