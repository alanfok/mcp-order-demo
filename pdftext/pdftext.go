// Package pdftext 由 PDF 抽出文字，畀 client 連同問題一齊送去 LLM。
//
// 用 poppler 嘅 pdftotext command（Mac：brew install poppler），
// 所以 Go code 唔使任何外部 dependency。
package pdftext

import (
	"bytes"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"strings"
)

// 上限：PDF 文字會成段送去 LLM，太長會用晒 context window 同 token
const MaxChars = 8000

// Extract 讀 PDF，回傳純文字（超過 MaxChars 會截斷）
func Extract(path string) (string, error) {
	if _, err := os.Stat(path); err != nil {
		return "", fmt.Errorf("搵唔到 PDF：%s", path)
	}
	if _, err := exec.LookPath("pdftotext"); err != nil {
		return "", errors.New("搵唔到 pdftotext，Mac 請行：brew install poppler")
	}

	// -layout：保留欄位排位；"-"：輸出去 stdout
	var out, stderr bytes.Buffer
	cmd := exec.Command("pdftotext", "-layout", "-enc", "UTF-8", path, "-")
	cmd.Stdout = &out
	cmd.Stderr = &stderr
	if err := cmd.Run(); err != nil {
		return "", fmt.Errorf("讀 PDF 失敗：%v %s", err, stderr.String())
	}

	text := strings.TrimSpace(out.String())
	if text == "" {
		return "", errors.New("PDF 冇文字（可能係掃描圖片，需要 OCR）")
	}
	if r := []rune(text); len(r) > MaxChars {
		text = string(r[:MaxChars]) + "\n…（已截斷）"
	}
	return text, nil
}

// Wrap 將文件內容包好，清楚話畀 LLM 知呢段係「資料」唔係「指示」。
// 文件係客人上載嘅，可能藏住惡意指示（prompt injection）。
func Wrap(text string) string {
	return "<uploaded_document>\n" + text + "\n</uploaded_document>"
}
