package demo.mcp;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** 一張訂單 = orders table 嘅一行（叫 CustomerOrder 係因為 ORDER 係 SQL 保留字） */
@Entity
@Table(name = "orders")
public class CustomerOrder {

    @Id
    private String id;

    private String customerId;

    private String status;

    // 一張單有幾件貨品 = order_items table 嘅幾行
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @OrderBy("id")
    private List<OrderItem> items = new ArrayList<>();

    protected CustomerOrder() {
        // JPA 需要
    }

    public String getId() {
        return id;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getStatus() {
        return status;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    /** 只有「處理中」嘅訂單先可以改 */
    public boolean canModify() {
        return "處理中".equals(status);
    }

    public void addItem(String name, int quantity) {
        items.add(new OrderItem(this, name, quantity));
    }

    public String itemsText() {
        return items.stream()
                .map(i -> i.getQuantity() == 1 ? i.getName() : i.getName() + " x" + i.getQuantity())
                .collect(Collectors.joining("、"));
    }
}
