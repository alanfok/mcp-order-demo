#!/bin/bash
# 測試一個 MCP tool 嘅權限：用 alice 同 bob 各自 call 一次
# 用法：bash .claude/skills/add-mcp-tool/test-tool.sh <tool_name> [order_id]
# 例子：bash .claude/skills/add-mcp-tool/test-tool.sh cancel_order A124

TOOL=${1:?請提供 tool name，例如 cancel_order}
ORDER_ID=${2:-A123}
URL=${MCP_URL:-http://localhost:8080/mcp}

# 先確認 tool 有冇出現喺 tools/list
echo "== tools/list 有冇 $TOOL =="
if curl -s -X POST "$URL" \
     -H "Authorization: Bearer token-alice" -H "Content-Type: application/json" \
     -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}' | grep -q "\"$TOOL\""; then
  echo "有"
else
  echo "冇（server 有冇重開？）"
  exit 1
fi

# 用兩個用戶 call 同一張單
for TOKEN in token-alice token-bob; do
  echo
  echo "== $TOKEN call $TOOL($ORDER_ID) =="
  curl -s -X POST "$URL" \
    -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
    -d "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"$TOOL\",\"arguments\":{\"order_id\":\"$ORDER_ID\"}}}"
  echo
done
