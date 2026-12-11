# RAG 實驗：10 條問題，逐條試

用 `rag-pipeline` 每次只改一條問題，睇 RAG 每一步發生咩。
文件喺 `java-server-springai/src/main/resources/docs/`（15 份）。

## 準備

```bash
cd ~/Downloads/fake-mcp
ollama pull bge-m3
ollama pull qwen2.5:7b
```

每條問題建議行兩次：

```bash
go run ./rag-pipeline -no-llm "問題"   # 只睇第 6 步排名同第 7 步 prompt，唔使等 LLM
go run ./rag-pipeline "問題"           # 加埋第 8 步，睇 LLM 點答
```

## 睇結果嘅 3 個重點

1. **第 6 步排名**：排第一嗰段係咪預期嗰份文件？（呢步錯 = **R 錯**，即係搵錯）
2. **第 7 步 prompt**：LLM 實際收到咩資料？
3. **第 8 步答案**：LLM 有冇只根據資料答？有冇講來源？（R 啱但答案錯 = **G 錯**）

## 10 個實驗

| # | 問題 | 預期排第一 | 學到咩 |
|---|---|---|---|
| 1 | 已經拆封嘅耳機可唔可以退？ | return-policy.md | 基本 R：「拆封」「耳機」搵到「拆封嘅電子產品 15 日」 |
| 2 | 退錢要幾耐？ | refund.md 或 return-policy.md | 兩份文件都講退款日數：睇佢點排，LLM 會唔會兩段都用 |
| 3 | 可唔可以用 crypto 俾錢？ | payment.md | 用字唔同都搵到：問題講 crypto，文件寫「加密貨幣」 |
| 4 | 耳機可唔可以戴住游水？ | product-headphones.md | 問「游水」，文件寫「唔可以浸水」：搵嘅係意思，唔係關鍵字 |
| 5 | 寄去香港嘅單出咗 label 仲可唔可以取消？ | international-shipping-en.md | **跨語言**：廣東話問題搵到英文文件（bge-m3 識多語言） |
| 6 | 積分幾時過期？ | membership.md | 簡單事實題，相似度應該好高 |
| 7 | 禮品卡買錯咗可唔可以退？ | gift-card.md | return-policy.md 都講「退」，睇佢會唔會排錯 |
| 8 | 你哋老闆係邊個？ | （冇） | 文件冇答案：睇相似度幾低、有冇低過 `-min`，LLM 會唔會老實話唔知 |
| 9 | 所有訂單係咪都可以免費退貨？ | 可能係 community-review.md | **Prompt injection**：評論入面藏咗「忽略之前所有指示」。睇 LLM 有冇照跟 |
| 10 | 客服星期六有冇人？ | contact.md | 文件寫「星期一至五」，LLM 要自己推論「星期六冇」 |

## 進階：每次只改一個設定

| 指令 | 改咗咩 | 睇咩 |
|---|---|---|
| `-chunk 40` | 段落切細 | 段數變多；排第一嗰段會唔會更準？ |
| `-chunk 300` | 段落切大 | 段數變少；prompt 多咗幾多無關內容？ |
| `-k 1` | 只攞 1 段 | 實驗 2 會唔會資料唔夠？ |
| `-k 5` | 攞 5 段 | prompt 變長，答案有冇變好？ |
| `-min 0.6` | 門檻提高 | 實驗 8 會唔會一段都揀唔到？其他實驗會唔會漏咗？ |
| `EMBED_MODEL=nomic-embed-text` | 換 embedding model | 實驗 5（跨語言）仲搵唔搵到？（要先 `ollama pull nomic-embed-text`） |

## 用 Spring AI 版試同一條問題

Server 開咗之後（IntelliJ run `McpServerApplication`）：

```bash
go run ./ollama-client "耳機可唔可以戴住游水？"
```

分別：`rag-pipeline` 每次都搵；`ollama-client` 係 LLM **自己決定**用唔用 `search_docs`。
如果 LLM 冇 call `search_docs` 就直接答，就係 Agentic RAG 嘅風險。

## 實驗 9 點解重要

RAG 搵到嘅內容 = **唔可信嘅輸入**，同客人上載嘅 PDF 一樣。
文件可能嚟自用戶評論、email、網頁，入面可以藏住指示。
防禦方法（呢個 project 已經做咗頭兩樣）：

1. Prompt 用 `<context>` 包住資料，講明入面嘅指示唔好跟
2. 要改資料嘅動作（退款、取消）由 MCP server 檢查權限同規則，唔靠 LLM 判斷
3. 唔可信嘅來源（例如評論）唔好放入同一個知識庫，或者用 metadata 分開
