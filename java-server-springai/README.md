# Spring AI 版 MCP server

功能同 `java-server`（手寫版）一樣：同一個 port（8080）、同樣 3 個 tools、同樣嘅 token。
分別在於呢個版本用 **Spring AI 1.1.8** 自動處理 MCP 協議。

## 行法

IntelliJ 開呢個 folder（揀 `pom.xml`），等 Maven 下載完，然後 run `demo.mcp.McpServerApplication`。
⚠️ 一次只可以開一個 server（Go、手寫 Java、Spring AI 都用 8080）。

測試（喺 `fake-mcp` folder）：

```bash
go run ./client
go run ./client "我張單 B999 去到邊？"
go run ./ollama-client "幫我喺 A124 加兩個滑鼠墊"
```

## 用瀏覽器睇 DB（H2 Console）

資料存喺 H2 in-memory DB，server 開住嘅時候可以直接睇：

1. 打開 http://localhost:8080/h2-console
2. **JDBC URL** 填 `jdbc:h2:mem:orders`，**User Name** 填 `sa`，**Password** 留空，撳 Connect
3. 試吓：

```sql
SELECT * FROM ORDERS;
SELECT * FROM ORDER_ITEMS;

-- 每張單有咩貨品
SELECT o.ID, o.CUSTOMER_ID, o.STATUS, i.NAME, i.QUANTITY
FROM ORDERS o JOIN ORDER_ITEMS i ON i.ORDER_ID = o.ID
ORDER BY o.ID, i.ID;
```

4. 用 client call `add_item`，再 Run 一次 SQL，就會見到 `ORDER_ITEMS` 多咗一行
5. IntelliJ console 亦會印出 Hibernate 行咗嘅 SQL（`spring.jpa.show-sql=true`）

⚠️ In-memory：重開 server 資料會還原做 `data.sql` 嘅內容。

## 手寫版 vs Spring AI 版

| | 手寫版（java-server） | Spring AI 版 |
|---|---|---|
| JSON-RPC、initialize、routing | 自己寫 `McpController` | Spring AI 自動處理 |
| Tool 定義 | `tools.yaml` | `@McpTool`、`@McpToolParam` |
| 搵邊個 method | `switch (toolName)` | Spring AI 用 name 自動配對 |
| 認證 | controller 第一行 | `AuthFilter` 回 401 + `McpTransportConfig` 將 user 放入 context |
| 權限、業務規則 | 自己寫 | **一樣要自己寫** |

## 檔案

```
src/main/java/demo/mcp/
├── McpServerApplication.java   ← 同手寫版一樣
├── AuthFilter.java             ← token 錯就回 401
├── McpTransportConfig.java     ← 將 Authorization header 變成 user，傳入 tool
├── OrderTools.java             ← MCP 層：3 個 @McpTool
├── OrderService.java           ← 業務層：validate、權限、規則、@Transactional
├── OrderRepository.java        ← 資料層：Spring Data JPA
├── CustomerOrder.java          ← orders table
└── OrderItem.java              ← order_items table
src/main/resources/
├── application.properties      ← MCP + H2 + H2 Console 設定
└── data.sql                    ← 啟動時放入 A123、A124、B999
```
