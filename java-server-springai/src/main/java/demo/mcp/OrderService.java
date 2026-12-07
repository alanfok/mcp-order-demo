package demo.mcp;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 業務邏輯 + 資料庫。
 *
 * 分層：
 *   OrderTools   → MCP 層：攞用戶、將結果轉做 CallToolResult
 *   OrderService → 業務層：validate、權限、規則、讀寫 DB（呢度）
 *   OrderRepository → 資料層：SQL
 *
 * 咁做嘅好處：唔用 MCP（例如將來加 REST API）都可以重用同一套規則。
 */
@Service
public class OrderService {

    /** 結果：文字 + 係咪錯誤 */
    public record Outcome(String text, boolean error) {
        static Outcome ok(String text) {
            return new Outcome(text, false);
        }

        static Outcome fail(String text) {
            return new Outcome(text, true);
        }
    }

    private static final int MAX_QUANTITY = 10;
    private static final int MAX_ITEM_NAME = 50;

    private final OrderRepository orders;

    public OrderService(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public Outcome getOrderStatus(String user, String rawId) {
        String id = normalize(rawId);
        if (id.isEmpty()) {
            return Outcome.fail("請提供訂單編號");
        }
        CustomerOrder order = orders.findById(id).orElse(null); // SELECT ... WHERE id = ?
        if (order == null) {
            return Outcome.fail("搵唔到訂單 " + id);
        }
        if (!order.getCustomerId().equals(user)) { // 權限：用 token 嘅用戶，唔信 LLM
            return Outcome.fail("你冇權睇訂單 " + id);
        }
        return Outcome.ok("訂單 %s（%s）：%s".formatted(order.getId(), order.itemsText(), order.getStatus()));
    }

    @Transactional(readOnly = true)
    public Outcome listMyOrders(String user) {
        List<CustomerOrder> mine = orders.findByCustomerIdOrderById(user); // 只攞自己嘅單
        if (mine.isEmpty()) {
            return Outcome.ok("你未有任何訂單");
        }
        return Outcome.ok(mine.stream()
                .map(o -> "%s（%s）：%s".formatted(o.getId(), o.itemsText(), o.getStatus()))
                .collect(Collectors.joining("\n")));
    }

    @Transactional
    public Outcome addItem(String user, String rawId, String rawItem, Integer quantity) {
        // --- 1. validate（schema 只係提示 LLM，呢度先係真正檢查）---
        String id = normalize(rawId);
        String itemName = rawItem == null ? "" : rawItem.trim();
        int qty = quantity == null ? 1 : quantity;
        if (id.isEmpty()) {
            return Outcome.fail("請提供訂單編號");
        }
        if (itemName.isEmpty()) {
            return Outcome.fail("請提供貨品名稱");
        }
        if (itemName.length() > MAX_ITEM_NAME) {
            return Outcome.fail("貨品名稱太長（最多 " + MAX_ITEM_NAME + " 個字）");
        }
        if (qty < 1 || qty > MAX_QUANTITY) {
            return Outcome.fail("數量要喺 1 至 " + MAX_QUANTITY + " 之間");
        }

        // --- 2. 搵單 + 權限 ---
        CustomerOrder order = orders.findById(id).orElse(null);
        if (order == null) {
            return Outcome.fail("搵唔到訂單 " + id);
        }
        if (!order.getCustomerId().equals(user)) {
            return Outcome.fail("你冇權改訂單 " + id);
        }

        // --- 3. 業務規則 ---
        if (!order.canModify()) {
            return Outcome.fail("訂單 %s 狀態係「%s」，唔可以再加貨品".formatted(id, order.getStatus()));
        }

        // --- 寫入 DB：transaction 完結時 Hibernate 自動 INSERT INTO order_items ---
        order.addItem(itemName, qty);
        orders.save(order);
        return Outcome.ok("已經喺訂單 %s 加咗 %s x%d。訂單而家有：%s"
                .formatted(id, itemName, qty, order.itemsText()));
    }

    private static String normalize(String orderId) {
        return orderId == null ? "" : orderId.trim().toUpperCase();
    }
}
