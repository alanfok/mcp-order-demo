// 假嘅「訂單 MCP server」
//
// MCP 底層其實只係：
//   HTTP POST /mcp  +  JSON-RPC 2.0 格式嘅 body
//
// 呢個 server 識 3 個 method：
//   initialize   → 打招呼，話畀 client 知我支援咩
//   tools/list   → 話畀 client 知我有咩 tools（好似 Swagger）
//   tools/call   → 真正執行一個 tool（好似 call 一個 endpoint）
//
// 行法：go run ./server
package main

import (
	"encoding/json"
	"fmt"
	"log"
	"net/http"
	"sort"
	"strings"
)

// ========== 1. 假資料庫 ==========

type Order struct {
	ID         string
	CustomerID string
	Item       string
	Status     string
}

var ordersDB = map[string]Order{
	"A123": {"A123", "alice", "機械鍵盤", "已出貨，預計 12 月 8 日送達"},
	"A124": {"A124", "alice", "無線滑鼠", "處理中"},
	"B999": {"B999", "bob", "27 吋顯示器", "已送達"},
}

// 假登入：token → 用戶。真系統會用 OAuth。
var tokens = map[string]string{
	"token-alice": "alice",
	"token-bob":   "bob",
}

// ========== 2. Tools 定義（tools/list 會回傳呢個） ==========
// LLM 只會睇到 name、description 同 inputSchema，睇唔到下面嘅 code。

var tools = []map[string]any{
	{
		"name":        "get_order_status",
		"description": "用訂單編號查詢訂單狀態",
		"inputSchema": map[string]any{
			"type": "object",
			"properties": map[string]any{
				"order_id": map[string]any{"type": "string", "description": "訂單編號，例如 A123"},
			},
			"required": []string{"order_id"},
		},
	},
	{
		"name":        "list_my_orders",
		"description": "列出目前登入用戶嘅所有訂單",
		"inputSchema": map[string]any{"type": "object", "properties": map[string]any{}},
	},
}

// ========== 3. JSON-RPC 格式 ==========

type rpcRequest struct {
	JSONRPC string          `json:"jsonrpc"`
	ID      json.RawMessage `json:"id,omitempty"` // 冇 id = notification，唔使回覆
	Method  string          `json:"method"`
	Params  json.RawMessage `json:"params,omitempty"`
}

type rpcError struct {
	Code    int    `json:"code"`
	Message string `json:"message"`
}

type rpcResponse struct {
	JSONRPC string          `json:"jsonrpc"`
	ID      json.RawMessage `json:"id"`
	Result  any             `json:"result,omitempty"`
	Error   *rpcError       `json:"error,omitempty"`
}

// ========== 4. HTTP handler：成個 MCP server 嘅入口 ==========

func handleMCP(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "只接受 POST", http.StatusMethodNotAllowed)
		return
	}

	// --- 認證：邊個用戶 call 緊？ ---
	token := strings.TrimPrefix(r.Header.Get("Authorization"), "Bearer ")
	user, ok := tokens[token]
	if !ok {
		http.Error(w, "未登入或 token 錯誤", http.StatusUnauthorized)
		return
	}

	var req rpcRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeJSON(w, rpcResponse{JSONRPC: "2.0", ID: json.RawMessage("null"),
			Error: &rpcError{-32700, "JSON 格式錯誤"}})
		return
	}
	log.Printf("收到 user=%-5s method=%-26s params=%s", user, req.Method, string(req.Params))

	// notification（例如 notifications/initialized）：唔使回覆內容
	if len(req.ID) == 0 {
		w.WriteHeader(http.StatusAccepted)
		return
	}

	// --- 好似 router：按 method 決定做咩 ---
	var result any
	var rerr *rpcError
	switch req.Method {
	case "initialize":
		var p struct {
			ProtocolVersion string `json:"protocolVersion"`
		}
		json.Unmarshal(req.Params, &p)
		if p.ProtocolVersion == "" {
			p.ProtocolVersion = "2025-06-18"
		}
		result = map[string]any{
			"protocolVersion": p.ProtocolVersion,
			"capabilities":    map[string]any{"tools": map[string]any{}},
			"serverInfo":      map[string]any{"name": "fake-order-server", "version": "0.1.0"},
		}
	case "ping":
		result = map[string]any{}
	case "tools/list":
		result = map[string]any{"tools": tools}
	case "tools/call":
		result, rerr = callTool(user, req.Params)
	default:
		rerr = &rpcError{-32601, "冇呢個 method: " + req.Method}
	}

	writeJSON(w, rpcResponse{JSONRPC: "2.0", ID: req.ID, Result: result, Error: rerr})
}

// ========== 5. 真正執行 tool（之前講嘅 switch 就喺呢度） ==========

func callTool(user string, raw json.RawMessage) (any, *rpcError) {
	var p struct {
		Name      string         `json:"name"`
		Arguments map[string]any `json:"arguments"`
	}
	if err := json.Unmarshal(raw, &p); err != nil {
		return nil, &rpcError{-32602, "參數錯誤"}
	}

	switch p.Name {
	case "get_order_status":
		// LLM 傳嚟嘅參數 = untrusted input，要 validate
		id, _ := p.Arguments["order_id"].(string)
		id = strings.ToUpper(strings.TrimSpace(id))
		if id == "" {
			return toolResult("請提供訂單編號", true), nil
		}

		order, found := ordersDB[id] // ← 「查 DB」
		if !found {
			return toolResult("搵唔到訂單 "+id, true), nil
		}
		// 權限檢查：用 token 嘅用戶判斷，唔好信 LLM
		if order.CustomerID != user {
			return toolResult("你冇權睇訂單 "+id, true), nil
		}
		return toolResult(fmt.Sprintf("訂單 %s（%s）：%s", order.ID, order.Item, order.Status), false), nil

	case "list_my_orders":
		var lines []string
		for _, o := range ordersDB {
			if o.CustomerID == user { // 只回傳自己嘅訂單
				lines = append(lines, fmt.Sprintf("%s（%s）：%s", o.ID, o.Item, o.Status))
			}
		}
		sort.Strings(lines)
		if len(lines) == 0 {
			return toolResult("你未有任何訂單", false), nil
		}
		return toolResult(strings.Join(lines, "\n"), false), nil

	default:
		return nil, &rpcError{-32602, "冇呢個 tool: " + p.Name}
	}
}

// MCP 規定 tool 結果嘅格式：content 係一個 list，入面可以有 text、image 等
func toolResult(text string, isError bool) map[string]any {
	return map[string]any{
		"content": []map[string]any{{"type": "text", "text": text}},
		"isError": isError,
	}
}

func writeJSON(w http.ResponseWriter, v any) {
	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(v)
}

func main() {
	http.HandleFunc("/mcp", handleMCP)
	log.Println("假 MCP server 行緊：http://localhost:8080/mcp")
	log.Fatal(http.ListenAndServe(":8080", nil))
}
