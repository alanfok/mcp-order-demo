package demo.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Call Anthropic Messages API（POST /v1/messages）。
 *
 * 同 Ollama / OpenAI 格式嘅主要分別：
 *   - system prompt 係獨立欄位 "system"，唔喺 messages 入面
 *   - tool 定義用 "input_schema"（OpenAI 係 "parameters"）
 *   - 回覆係一串 content blocks：{"type":"text"} 或者 {"type":"tool_use"}
 *   - 用 stop_reason 判斷：「tool_use」= 想用 tool；「end_turn」= 答完
 */
public class ClaudeClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))   // 連唔到就快啲放棄
            .build();

    private final String apiKey;
    private final String baseUrl = Main.env("ANTHROPIC_BASE_URL", "https://api.anthropic.com");
    final String model = Main.env("CLAUDE_MODEL", "claude-haiku-5-5");

    public ClaudeClient(String apiKey) {
        this.apiKey = apiKey;
    }

    public JsonNode createMessage(String system, ArrayNode messages, ArrayNode tools)
            throws IOException, InterruptedException {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model);
        body.put("max_tokens", 1024);   // 答案最多幾長（output tokens 上限）
        body.put("system", system);
        body.set("messages", messages);
        body.set("tools", tools);

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/messages"))
                .timeout(Duration.ofSeconds(60))    // LLM 慢，但都要有上限
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException(explain(response.statusCode(), response.body()));
        }
        return JSON.readTree(response.body());
    }

    /** 將常見嘅 HTTP 錯誤翻譯做人睇得明嘅說話 */
    private static String explain(int status, String body) {
        String hint = switch (status) {
            case 400 -> "request 格式有問題（例如 model 名錯、tool schema 唔啱）";
            case 401 -> "API key 錯或者已經失效，檢查 ANTHROPIC_API_KEY";
            case 403 -> "呢個 API key 冇權用呢個 model 或者功能";
            case 404 -> "搵唔到，可能係 model 名錯（CLAUDE_MODEL）";
            case 429 -> "太多 request 或者用晒額度（rate limit / credits），等一陣再試";
            case 500, 502, 503 -> "Anthropic server 出錯，等一陣再試";
            case 529 -> "Anthropic 太忙（overloaded），等一陣再試";
            default -> "未知錯誤";
        };
        return "Claude API 錯誤 " + status + "：" + hint + "\n" + body;
    }
}
