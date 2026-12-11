# Java + Claude 版 AI 客服 agent

同 `ollama-client` 做嘅嘢一樣：連 MCP server、攞 tools、行 agent loop。
分別係用 **Java** 寫，同埋用 **Claude（Anthropic API）** 做 LLM。

```
java-claude-client（agent）
  ├── ClaudeClient  → POST https://api.anthropic.com/v1/messages
  └── McpClient     → POST http://localhost:8080/mcp（Go、手寫 Java 或者 Spring AI server 都得）
```

## 設定 API key（唔好寫入 code，唔好 commit）

**IntelliJ**：Run → Edit Configurations → 揀 `Main` → **Environment variables**：

```
ANTHROPIC_API_KEY=sk-ant-你的key
```

**Program arguments**（可選）：`"已經拆封嘅耳機可唔可以退？"` 或者 `"我有咩訂單？" token-bob`

**Terminal**：

```bash
export ANTHROPIC_API_KEY=sk-ant-你的key
mvn -q compile exec:java -Dexec.args="'A124 去到邊？'"
```

## 可以改嘅環境變數

| 變數 | 預設 | 用途 |
|---|---|---|
| `ANTHROPIC_API_KEY` | （必須） | 你嘅 API key |
| `CLAUDE_MODEL` | `claude-haiku-5-5` | 想試 Sonnet：`claude-sonnet-5-5`（貴大約 20 倍） |
| `MCP_URL` | `http://localhost:8080/mcp` | MCP server 地址 |

## Anthropic API 同 Ollama / OpenAI 格式嘅分別

| | OpenAI / Ollama（`ollama-client`） | Anthropic（呢個 project） |
|---|---|---|
| System prompt | `messages` 入面 `role: system` | 獨立欄位 `system` |
| Tool 定義 | `{type: function, function: {parameters}}` | `{name, description, input_schema}` |
| LLM 想用 tool | `message.tool_calls`，arguments 係 **string** | `content` 入面 `type: tool_use`，input 係 **object** |
| 點知要用 tool | 有冇 `tool_calls` | `stop_reason == "tool_use"` |
| 送返 tool 結果 | `role: tool` 嘅 message | `role: user`，content 係 `type: tool_result` |
| Token 欄位 | `prompt_tokens` / `completion_tokens` | `input_tokens` / `output_tokens` |

## 安全

- API key 只從環境變數讀，log 只印頭尾幾個字
- 千祈唔好將 key 寫入 `application.properties`、code 或者 commit 上 GitHub
- 如果唔小心 commit 咗，即刻去 Anthropic Console 刪咗條 key，開過一條新嘅
