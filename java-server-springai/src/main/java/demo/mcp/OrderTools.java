package demo.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * MCP 層：只負責「MCP 嘅嘢」，業務規則同 DB 喺 OrderService。
 *
 *   @McpTool 嘅 name / description、@McpToolParam → tools/list 嘅內容（LLM 睇到）
 *   method body → 攞用戶、叫 OrderService、轉做 CallToolResult（LLM 睇唔到）
 *
 * 參數名用 order_id（snake_case）係刻意嘅：Spring AI 用 Java 參數名做 inputSchema 嘅 key，
 * 而 @McpToolParam 冇 name 屬性；咁 Go client 傳 {"order_id": "A123"} 先用得。
 */
@Component
public class OrderTools {

    private final OrderService service;
    private final DocSearchService docs;

    public OrderTools(OrderService service, DocSearchService docs) {
        this.service = service;
        this.docs = docs;
    }

    @McpTool(name = "search_docs",
            description = "搜尋公司政策文件（退貨、運費、送貨時間、保養、取消訂單）。"
                    + "回答任何政策問題之前都要用呢個 tool，答案要講明引用咗邊份文件。")
    public CallToolResult searchDocs(
            @McpToolParam(description = "要搵嘅問題或者關鍵字，例如：已拆封嘅耳機可唔可以退", required = true)
            String query) {
        return toResult(docs.search(query));
    }

    @McpTool(name = "get_order_status", description = "用訂單編號查詢訂單狀態同入面嘅貨品")
    public CallToolResult getOrderStatus(
            McpTransportContext context,
            @McpToolParam(description = "訂單編號，例如 A123", required = true) String order_id) {
        String user = currentUser(context);
        return user == null ? noUser() : toResult(service.getOrderStatus(user, order_id));
    }

    @McpTool(name = "list_my_orders", description = "列出目前登入用戶嘅所有訂單")
    public CallToolResult listMyOrders(McpTransportContext context) {
        String user = currentUser(context);
        return user == null ? noUser() : toResult(service.listMyOrders(user));
    }

    @McpTool(name = "add_item",
            description = "喺一張已經存在、仲係「處理中」嘅訂單加一件貨品。唔會開新訂單；已出貨或者已送達嘅訂單唔可以加。")
    public CallToolResult addItem(
            McpTransportContext context,
            @McpToolParam(description = "現有訂單嘅編號，例如 A124", required = true) String order_id,
            @McpToolParam(description = "貨品名稱，例如 滑鼠墊", required = true) String item,
            @McpToolParam(description = "數量，1 至 10，預設 1", required = false) Integer quantity) {
        String user = currentUser(context);
        return user == null ? noUser() : toResult(service.addItem(user, order_id, item, quantity));
    }

    // ========== helpers ==========

    /** McpTransportConfig 喺每個 request 將 user 放咗入 context */
    private static String currentUser(McpTransportContext context) {
        Object user = context == null ? null : context.get("user");
        return user instanceof String s ? s : null;
    }

    private static CallToolResult noUser() {
        return CallToolResult.builder().addTextContent("攞唔到登入用戶，請檢查 server 設定").isError(true).build();
    }

    private static CallToolResult toResult(OrderService.Outcome outcome) {
        return CallToolResult.builder().addTextContent(outcome.text()).isError(outcome.error()).build();
    }
}
