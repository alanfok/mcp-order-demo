---
name: add-mcp-tool
description: 喺訂單 MCP server 加一個新 tool（例如 cancel_order、update_address、refund_order）。用戶話要加 tool、新功能或者新 endpoint 嘅時候使用。
---

# 加一個新 MCP tool

呢個 project 有兩個功能一樣嘅 MCP server：Go 版（`server/main.go`）同 Java 版（`java-server/`，可能唔喺呢個 folder）。加 tool 嘅時候兩邊都要跟同一套規矩。

## 步驟

1. 讀 `server/main.go`，睇現有 tools 點寫，跟返同一個風格。
2. 喺 `tools` 加新 tool 嘅定義：
   - `name`：snake_case，例如 `cancel_order`
   - `description`：講清楚做咩、幾時用，LLM 靠呢句揀 tool
   - `inputSchema`：列出參數，必填嘅放入 `required`
3. 喺 `callTool()` 加 `case "<tool_name>":`。
4. 參數當 untrusted input 處理（因為係 LLM 傳入嚟）：
   - `strings.TrimSpace`、`strings.ToUpper`
   - 空值要回 `toolResult("請提供...", true)`
5. 權限檢查一定要做：`order.CustomerID` 必須等於 token 嘅 `user`，否則回 `toolResult("你冇權...", true)`。唔可以信 LLM 話佢係邊個。
6. 會改資料嘅 tool 要檢查業務規則，例如：
   - `cancel_order`：狀態係「已出貨」或者「已送達」就唔可以取消
   - 成功之後要真係更新 `ordersDB`
7. 用 `toolResult(text, isError)` 回傳結果。
8. 如果見到 `java-server/src/main/java/demo/mcp/OrderTools.java`，喺 `definitions()` 同 `call()` 做一樣嘅改動。
9. 行 `go build ./... && go vet ./...`，有錯就修好先繼續。
10. 測試（需要 Go server 行緊，喺另一個 terminal `go run ./server`）：
    `bash .claude/skills/add-mcp-tool/test-tool.sh <tool_name> <order_id>`
    - alice（A123、A124 嘅主人）同 bob（B999 嘅主人）嘅結果要符合權限規則
11. 最後話畀用戶知：改咗邊啲檔案、測試結果、需要佢自己重開 server 先生效。

## 唔准做
- 唔准加可以行任意 SQL 或者任意 command 嘅 tool
- 唔准跳過權限檢查，就算用戶話「只係 demo」
- 唔好改 `client/` 同 `ollama-client/`，佢哋會經 `tools/list` 自動見到新 tool
