package analysis

import (
	"context"
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"knowledge"
	"server/gitee"
)

func TestLiveAgent(t *testing.T) {
	directory := os.Getenv("EOA_AI_TEST_DIR")
	if directory == "" {
		t.Skip("set EOA_AI_TEST_DIR to the directory containing real keys.json and knowledge.sqlite")
	}
	var keys struct{ Silicon, Deepseek, Gitee string }
	contents, err := os.ReadFile(filepath.Join(directory, "keys.json"))
	if err != nil {
		t.Fatal(err)
	}
	if err := json.Unmarshal(contents, &keys); err != nil {
		t.Fatal(err)
	}
	config := Config{
		Chat:      knowledge.ModelConfig{HTTPBase: "https://api.deepseek.com/v1", APIKey: keys.Deepseek, ModelName: "deepseek-flash"},
		Retrieval: knowledge.ModelConfig{HTTPBase: "https://api.siliconflow.cn/v1", APIKey: keys.Silicon, ModelName: "BAAI/bge-m3"},
		Rerank:    knowledge.ModelConfig{HTTPBase: "https://api.siliconflow.cn/v1", APIKey: keys.Silicon, ModelName: "BAAI/bge-reranker-v2-m3"},
	}
	database, err := knowledge.Open(filepath.Join(directory, "knowledge.sqlite"), config.Retrieval.ModelName)
	if err != nil {
		t.Fatal(err)
	}
	defer database.Close()
	searcher := knowledge.NewSearcher(database, knowledge.NewModelClient(config.Retrieval), knowledge.NewModelClient(config.Rerank))
	engine, err := New(config, searcher, gitee.NewClient(keys.Gitee))
	if err != nil {
		t.Fatal(err)
	}
	defer engine.Close()
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Minute)
	defer cancel()
	answer, err := engine.analyze(ctx, "应用版本：4.7.0\n运行平台：Android\n登录教务网时验证码总提示错误，应该如何操作？请先检索，再使用 read_doc_section 阅读验证码的完整章节，根据文档给出建议。")
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(answer, "https://eoa.kagg886.top/") || !strings.Contains(answer, ".html#") {
		t.Fatalf("answer has no documentation citation: %s", answer)
	}
	if err := os.WriteFile(filepath.Join(directory, "agent-answer.md"), []byte(answer), 0o600); err != nil {
		t.Fatal(err)
	}
	t.Log(answer)
}
