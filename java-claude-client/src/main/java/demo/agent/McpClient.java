package demo.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * MCP client：同 Go 版 ollama-client 入面嘅 MCPClient 一樣，
 * 用 JSON-RPC 2.0 call MCP server 嘅 initialize、tools/list、tools/call。
 */
public class McpClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Tool 執行結果：文字 + 係咪錯誤 */
    public record ToolResult(String text, boolean isError) {}

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    private final String url;
    private final String token;
    private int nextId = 0;

    public McpClient(String url, String token) {
        this.url = url;
        this.token = token;
    }

    public void initialize() throws IOException, InterruptedException {
        call("initialize", Map.of(
                "protocolVersion", "2025-06-18",
                "capabilities", Map.of(),
                "clientInfo", Map.of("name", "java-claude-client", "version", "0.1.0")));
        notify("notifications/initialized");
    }

    /** 回傳 MCP 格式嘅 tools：[{name, description, inputSchema}] */
    public JsonNode listTools() throws IOException, InterruptedException {
        return call("tools/list", null).path("tools");
    }

    public ToolResult callTool(String name, JsonNode arguments) throws IOException, InterruptedException {
        JsonNode result = call("tools/call", Map.of("name", name, "arguments", arguments));
        StringBuilder text = new StringBuilder();
        for (JsonNode c : result.path("content")) {
            if ("text".equals(c.path("type").asText())) {
                text.append(c.path("text").asText());
            }
        }
        return new ToolResult(text.toString(), result.path("isError").asBoolean(false));
    }

    // ==================== JSON-RPC ====================

    private JsonNode call(String method, Object params) throws IOException, InterruptedException {
        ObjectNode req = JSON.createObjectNode();
        req.put("jsonrpc", "2.0");
        req.put("id", ++nextId);
        req.put("method", method);
        if (params != null) {
            req.set("params", JSON.valueToTree(params));
        }
        JsonNode resp = JSON.readTree(post(req));
        if (resp.has("error")) {
            throw new IOException("MCP error：" + resp.path("error").path("message").asText());
        }
        return resp.path("result");
    }

    /** Notification：冇 id，唔使等回覆內容 */
    private void notify(String method) throws IOException, InterruptedException {
        ObjectNode req = JSON.createObjectNode();
        req.put("jsonrpc", "2.0");
        req.put("method", method);
        post(req);
    }

    private String post(JsonNode body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .header("Authorization", "Bearer " + token)   // 代表邊個用戶
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (ConnectException e) {
            throw new IOException("連唔到 MCP server（" + url + "），記得先開 server", e);
        }
        if (response.statusCode() == 401) {
            throw new IOException("MCP server 拒絕：token 錯誤");
        }
        return response.body();
    }
}
