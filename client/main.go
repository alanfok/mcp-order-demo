// 假嘅「AI 客服 app」：扮演你嘅 backend（MCP client）+ 一個假 LLM
//
// 會逐步印出之前流程圖嘅 8 個步驟，等你睇到每一步傳緊咩。
// 假 LLM 用簡單規則代替真模型，所以唔使 API key。
//
// 行法：
//
//	go run ./client                          # 預設：alice 問 A123
//	go run ./client "我張單 B999 去到邊？"      # alice 問 bob 張單 → 冇權
//	go run ./client "我有咩訂單？"
//	go run ./client "我有咩訂單？" token-bob    # 換做 bob
//
// 上載 PDF（-pdf 一定要放喺問題前面）：
//
//	go run ./client -pdf samples/order-A124.pdf "呢張單去到邊？"
package main

import (
	"bytes"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"net/http"
	"os"
	"regexp"
	"strings"

	"fakemcp/pdftext"
)

const mcpURL = "http://localhost:8080/mcp"

// ========== MCP client：負責同 MCP server 講嘢 ==========

type MCPClient struct {
	token  string
	nextID int
}

// 送一個 JSON-RPC request，攞返 result
func (c *MCPClient) Call(method string, params any) (json.RawMessage, error) {
	c.nextID++
	body := map[string]any{"jsonrpc": "2.0", "id": c.nextID, "method": method}
	if params != nil {
		body["params"] = params
	}
	raw, err := c.post(body)
	if err != nil {
		return nil, err
	}
	var resp struct {
		Result json.RawMessage `json:"result"`
		Error  *struct {
			Message string `json:"message"`
		} `json:"error"`
	}
	if err := json.Unmarshal(raw, &resp); err != nil {
		return nil, err
	}
	if resp.Error != nil {
		return nil, fmt.Errorf("MCP error: %s", resp.Error.Message)
	}
	return resp.Result, nil
}

// notification：冇 id，唔等回覆內容
func (c *MCPClient) Notify(method string) error {
	_, err := c.post(map[string]any{"jsonrpc": "2.0", "method": method})
	return err
}

func (c *MCPClient) post(body any) ([]byte, error) {
	b, _ := json.Marshal(body)
	req, _ := http.NewRequest(http.MethodPost, mcpURL, bytes.NewReader(b))
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json, text/event-stream")
	req.Header.Set("Authorization", "Bearer "+c.token) // 代表「邊個用戶」
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		return nil, fmt.Errorf("連唔到 MCP server，記得先行 go run ./server：%w", err)
	}
	defer resp.Body.Close()
	if resp.StatusCode == http.StatusUnauthorized {
		return nil, fmt.Errorf("MCP server 拒絕：token 錯誤")
	}
	return io.ReadAll(resp.Body)
}

// ========== 假 LLM ==========
// 真 LLM 會讀 tool 嘅 description 嚟決定用邊個 tool。
// 呢度用簡單規則扮，重點係睇佢「輸出咩」：只係一段 JSON，自己唔會執行任何嘢。

type ToolCall struct {
	Name      string         `json:"name"`
	Arguments map[string]any `json:"arguments"`
}

var orderIDPattern = regexp.MustCompile(`[A-Za-z]\d{3}`)

func fakeLLMDecide(question, document string) *ToolCall {
	// 先睇問題有冇單號，冇就去上載嘅文件度搵
	// （假 LLM 只識用 regex，所以文件入面嘅惡意指示騙唔到佢；真 LLM 就要小心）
	id := orderIDPattern.FindString(question)
	if id == "" {
		id = orderIDPattern.FindString(document)
	}
	if id != "" {
		return &ToolCall{Name: "get_order_status", Arguments: map[string]any{"order_id": id}}
	}
	if strings.Contains(question, "訂單") || strings.Contains(strings.ToLower(question), "order") {
		return &ToolCall{Name: "list_my_orders", Arguments: map[string]any{}}
	}
	return nil // 唔需要 tool，直接答
}

func fakeLLMAnswer(toolText string, isError bool) string {
	if isError {
		return "唔好意思，" + toolText + "。如果有疑問，可以聯絡人工客服。"
	}
	return "幫你查到喇：\n" + toolText
}

// ========== 主流程：對應流程圖 8 步 ==========

func main() {
	pdfPath := flag.String("pdf", "", "上載嘅訂單 PDF（可選）")
	flag.Parse()
	args := flag.Args()

	question := "我張單 A123 去到邊？"
	token := "token-alice"
	if len(args) > 0 {
		question = args[0]
	}
	if len(args) > 1 {
		token = args[1]
	}

	// 有上載 PDF 就先抽文字（喺 client 做，唔經 MCP）
	document := ""
	if *pdfPath != "" {
		text, err := pdftext.Extract(*pdfPath)
		if err != nil {
			fail(err)
		}
		document = text
	}

	mcp := &MCPClient{token: token}

	// 第 0 步：同 MCP server 握手（app 啟動時做一次）
	if _, err := mcp.Call("initialize", map[string]any{
		"protocolVersion": "2025-06-18",
		"capabilities":    map[string]any{},
		"clientInfo":      map[string]any{"name": "fake-chat-app", "version": "0.1.0"},
	}); err != nil {
		fail(err)
	}
	mcp.Notify("notifications/initialized")

	if document == "" {
		step(1, "客人發問", question)
	} else {
		step(1, "客人發問 + 上載 PDF（client 抽出嘅文字會一齊送去 LLM）",
			question+"\n\n"+pdftext.Wrap(document))
	}

	// 問 MCP server 有咩 tools，再交畀 LLM
	toolsJSON, err := mcp.Call("tools/list", nil)
	if err != nil {
		fail(err)
	}
	step(2, "Backend 第 1 次 call LLM（送：問題 + tools/list 攞到嘅 tools）", pretty(toolsJSON))

	tc := fakeLLMDecide(question, document)
	if tc == nil {
		step(3, "LLM 直接回答（唔需要 tool）", "我係訂單客服，可以幫你查訂單狀態。")
		return
	}
	tcJSON, _ := json.Marshal(tc)
	step(3, "LLM 回覆 tool_call（只係 JSON，自己做唔到嘢）", pretty(tcJSON))

	step(4, "Backend 轉交 MCP server：tools/call", "（睇 server 個 terminal，會見到佢收到 request）")
	resultJSON, err := mcp.Call("tools/call", map[string]any{"name": tc.Name, "arguments": tc.Arguments})
	if err != nil {
		fail(err)
	}

	var result struct {
		Content []struct {
			Text string `json:"text"`
		} `json:"content"`
		IsError bool `json:"isError"`
	}
	json.Unmarshal(resultJSON, &result)
	text := ""
	if len(result.Content) > 0 {
		text = result.Content[0].Text
	}
	step(5, "MCP server 回傳結果（佢已經檢查權限同查咗 DB）", pretty(resultJSON))

	step(6, "Backend 第 2 次 call LLM（送：之前對話 + tool 結果）", text)

	answer := fakeLLMAnswer(text, result.IsError)
	step(7, "LLM 寫最終答案", answer)

	step(8, "Backend 回覆客人", answer)
}

func step(n int, title, detail string) {
	fmt.Printf("\n===== 第 %d 步：%s =====\n%s\n", n, title, detail)
}

func pretty(raw []byte) string {
	var buf bytes.Buffer
	if json.Indent(&buf, raw, "", "  ") != nil {
		return string(raw)
	}
	return buf.String()
}

func fail(err error) {
	fmt.Println("出錯：", err)
	os.Exit(1)
}
