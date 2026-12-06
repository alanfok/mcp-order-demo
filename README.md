# 假 MCP server（學習用）

一個最簡單嘅「訂單 MCP server」，唔用任何 SDK，等你睇清楚 MCP 底層點運作。

## 檔案

```
fake-mcp/
├── server/main.go   ← MCP server（重點睇呢個）
└── client/main.go   ← 假 AI 客服 app + 假 LLM，逐步印出 8 個步驟
```

## 點樣行（需要 Go 1.21 或以上）

開兩個 terminal：

```bash
# Terminal 1：開 MCP server
go run ./server

# Terminal 2：行 client
go run ./client
```

## 試吓呢幾個情況

```bash
go run ./client                                # alice 問自己張單 A123 → 成功
go run ./client "我張單 B999 去到邊？"            # alice 問 bob 張單 → 冇權
go run ./client "我有咩訂單？"                    # 列出 alice 所有訂單
go run ./client "我有咩訂單？" token-bob          # 換做 bob
go run ./client "你好"                          # 唔需要 tool，LLM 直接答
```

每次行嘅時候，望住 Terminal 1，會見到 server 收到嘅 request。

## 唔用 client，直接用 curl 打 MCP server

MCP 只係 HTTP POST + JSON，所以 curl 都得：

```bash
# 有咩 tools？
curl -s -X POST localhost:8080/mcp \
  -H 'Authorization: Bearer token-alice' \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'

# 執行一個 tool
curl -s -X POST localhost:8080/mcp \
  -H 'Authorization: Bearer token-alice' \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"get_order_status","arguments":{"order_id":"A123"}}}'
```

## 用官方 MCP Inspector 測試（需要 Node.js）

```bash
npx @modelcontextprotocol/inspector
```
喺網頁揀 Transport 做 **Streamable HTTP**，URL 填 `http://localhost:8080/mcp`，
加 header `Authorization: Bearer token-alice`，就可以喺介面見到同試用兩個 tools。

## 重點對照

| 你見到嘅 | 意思 |
|---|---|
| `tools/list` | 好似 Swagger：話畀人知有咩 tools |
| `tools/call` | 好似 call 一個 endpoint |
| `callTool()` 入面嘅 `switch` | 之前講嘅「按 name 搵 method」 |
| `Authorization: Bearer ...` | 邊個用戶 call 緊，用嚟做權限檢查 |
| `order.CustomerID != user` | 唔信 LLM，用 token 判斷權限 |
| `fakeLLMDecide()` | 真 LLM 會讀 tool description 決定；呢度用規則扮 |

## 下一步可以做咩

1. 將 `fakeLLMDecide()` 換成真 LLM（Ollama 或者 Claude API），用 tool calling
2. 加一個新 tool，例如 `cancel_order`，諗吓要加咩權限檢查
3. 改用官方 MCP SDK（Go：`github.com/modelcontextprotocol/go-sdk`；Java：Spring AI MCP），比較同自己寫有咩分別
