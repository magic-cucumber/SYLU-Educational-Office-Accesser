package main

import (
	"agent"
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"knowledge"
	"log"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
)

func TestConfig(t *testing.T) {
	c, err := parseConfig([]string{"-c", "config.example.toml", "--session-max-turns=3"})
	if err != nil {
		t.Fatal(err)
	}
	if c.Session.MaxTurns != 3 || c.Session.ExpireMinutes != 30 || c.Session.ChatDB != "./chat.sqlite" || c.Session.HistoryLimit != 10 || c.QQBot.AppID != "<APP_ID>" || c.AI.Judge.APIKey != "<JUDGE_KEY>" || c.AI.Chat.APIKey != "<CHAT_KEY>" {
		t.Fatal("unexpected config")
	}
	for _, flag := range []string{"--session-expire-minutes=0", "--ai-chat-http-base=bad", "--qqbot-app-secret=", "--session-history-limit=-1", "--session-chat-db="} {
		if _, err := parseConfig([]string{"-c", "config.example.toml", flag}); err == nil {
			t.Errorf("accepted %s", flag)
		}
	}
}

// Exercise both model clients, the ReAct loop and a real temporary SQLite index.
func TestJudgeAndChat(t *testing.T) {
	for _, verbose := range []bool{false, true} {
		t.Run(fmt.Sprintf("verbose=%t", verbose), func(t *testing.T) { testJudgeAndChat(t, verbose) })
	}
}
func testJudgeAndChat(t *testing.T, verbose bool) {
	var logs bytes.Buffer
	old := log.Writer()
	log.SetOutput(&logs)
	defer log.SetOutput(old)
	var judges, chats, searches atomic.Int32
	var malformed, retryStart atomic.Int32
	var noDocs atomic.Bool
	api := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		switch r.URL.Path {
		case "/embeddings":
			fmt.Fprint(w, `{"data":[{"index":0,"embedding":[1,0]}]}`)
		case "/rerank":
			searches.Add(1)
			fmt.Fprint(w, `{"results":[{"index":0,"relevance_score":1}]}`)
		case "/chat/completions":
			var request struct {
				Model          string
				ResponseFormat *struct{ Type string } `json:"response_format"`
				Messages       []struct{ Role, Content string }
			}
			if err := json.NewDecoder(r.Body).Decode(&request); err != nil {
				t.Error(err)
				return
			}
			last := request.Messages[len(request.Messages)-1]
			msg := map[string]any{"role": "assistant"}
			finish := "stop"
			if request.Model == "judge" {
				if request.ResponseFormat == nil || request.ResponseFormat.Type != "json_object" {
					t.Error("judge must request JSON mode")
				}
				judges.Add(1)
				switch {
				case strings.Contains(last.Content, "核实一下"), strings.Contains(last.Content, "解答一下"):
					if !strings.Contains(last.Content, "验证码永远不能刷新") || !strings.Contains(last.Content, "这是上文") {
						t.Error("judge lost the quoted claim or context")
					}
					intent := "verify"
					if strings.Contains(last.Content, "解答一下") {
						intent = "answer"
					}
					msg["content"] = fmt.Sprintf(`{"should_reply":true,"intent":"%s","question":"验证码能否刷新","reason":"引用请求"}`, intent)
				case strings.Contains(last.Content, "谢谢"):
					msg["content"] = `{"should_reply":false,"question":"","reason":"致谢"}`
				case strings.Contains(last.Content, "异常"):
					msg["content"] = "{\"should_reply\":false}```"
				default:
					if !strings.Contains(last.Content, "登录失败") || !strings.Contains(last.Content, "验证码错误时请刷新") {
						t.Error("judge did not receive history and hits")
					}
					content := `{"should_reply":true,"intent":"question","question":"如何刷新验证码","reason":"追问"}`
					if verbose {
						content += "\n</answer>不应直接发送的正文"
					}
					msg["content"] = content
				}
			} else {
				if request.ResponseFormat == nil || request.ResponseFormat.Type != "json_object" {
					t.Error("chat must request JSON mode")
				}
				call := chats.Add(1)
				step := (call-1)%3 + 1
				if call == 1 && (len(request.Messages) != 4 || last.Content != "如何刷新验证码" ||
					request.Messages[2].Role != "assistant" || request.Messages[2].Content != `{"answer":"验证码错误","citations":[]}`) {
					t.Error("chat did not receive history and rewritten question")
				}
				if step == 1 {
					prompt := request.Messages[0].Content
					if retryStart.Load() > 0 && call >= retryStart.Load() {
						if !strings.HasPrefix(prompt, chatPrompt) || !strings.Contains(prompt, "上次回复无法解析为 JSON") {
							t.Error("missing JSON correction on retry")
						}
					} else if prompt != chatPrompt {
						t.Error("unexpected change to initial chat prompt")
					}
				}
				if step == 1 && call > 1 && call <= 9 {
					var task struct{ Intent, Message, Quote, Question string }
					want := "verify"
					if call == 7 {
						want = "answer"
					}
					if json.Unmarshal([]byte(last.Content), &task) != nil || task.Intent != want || task.Quote != "验证码永远不能刷新" || task.Question != "验证码能否刷新" {
						t.Errorf("chat lost quote task: %s", last.Content)
					}
				}
				if step <= 2 {
					name, args := "search_docs", `{"query":"验证码"}`
					if step == 2 {
						name, args = "read_doc_section", `{"id":1}`
					}
					finish = "tool_calls"
					msg["tool_calls"] = []any{map[string]any{"id": fmt.Sprint(step), "type": "function", "function": map[string]any{"name": name, "arguments": args}}}
				} else {
					if last.Role != "tool" || !strings.Contains(last.Content, "验证码错误时请刷新") {
						t.Errorf("missing tool evidence: %v", last)
					}
					msg["content"] = `{"answer":"请刷新验证码。","citations":[1]}`
					if noDocs.Load() {
						msg["content"] = `{"answer":"不知道","citations":[]}`
					}
					if malformed.Load() > 0 {
						malformed.Add(-1)
						msg["content"] = "我是 EOA 助手"
						if call+1 == retryStart.Load() {
							msg["content"] = "  \n  "
						}
					}
				}
			}
			json.NewEncoder(w).Encode(map[string]any{"choices": []any{map[string]any{"index": 0, "message": msg, "finish_reason": finish}}})
		default:
			http.NotFound(w, r)
		}
	}))
	defer api.Close()
	cfg := knowledge.ModelConfig{HTTPBase: api.URL, APIKey: "test", ModelName: "embed"}
	client := knowledge.NewModelClient(cfg)
	path := filepath.Join(t.TempDir(), "test.sqlite")
	ctx := t.Context()
	body := "验证码错误时请刷新"
	err := knowledge.Build(ctx, path, []knowledge.Section{{ID: 1, Path: "login.md", Title: "登录", Body: body, URL: "https://example.org/login"}}, []knowledge.Chunk{{ID: 1, SectionID: 1, Title: "登录", Body: body}}, client)
	if err != nil {
		t.Fatal(err)
	}
	db, err := knowledge.Open(path, cfg.ModelName)
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	var c config
	c.QQBot.Verbose = verbose
	cfg.APIKey = "test-model-key"
	c.AI.Judge, c.AI.Chat, c.AI.Retrieval, c.AI.Rerank = cfg, cfg, cfg, cfg
	c.AI.Judge.ModelName = "judge"
	c.AI.Chat.ModelName = "chat"
	configureVerboseAI(&c)
	if verbose {
		ctx = context.WithValue(ctx, traceKey{}, "mock-qq")
	}
	searcher := knowledge.NewSearcher(db, knowledge.NewModelClient(c.AI.Retrieval), knowledge.NewModelClient(c.AI.Rerank))
	judge, err := agent.NewJSONModel(c.AI.Judge)
	if err != nil {
		t.Fatal(err)
	}
	chat, err := agent.NewChat(c.AI.Chat, searcher, chatPrompt)
	if err != nil {
		t.Fatal(err)
	}
	a := assistant{search: searcher.Search, judge: judge, chat: chat}
	for _, text := range []string{"谢谢", "异常"} {
		answer, err := a.answer(ctx, nil, message{text: text})
		if text == "异常" && (err == nil || answer.text != judgeFailure || !answer.notice) || text == "谢谢" && (answer.text != "" || err != nil) {
			t.Fatalf("%q %v", answer.text, err)
		}
	}
	if searches.Load() != 2 || judges.Load() != 22 || chats.Load() != 0 {
		t.Fatal("expected one search per message and 20 retries only for malformed JSON")
	}
	answer, err := a.answer(ctx, []agent.Turn{{Question: "登录失败", Answer: "验证码错误"}}, message{text: "怎么刷新？"})
	if err != nil || answer.text != "请刷新验证码。" || searches.Load() != 4 || judges.Load() != 23 || chats.Load() != 3 {
		t.Fatalf("answer=%q err=%v searches=%d judges=%d chats=%d", answer.text, err, searches.Load(), judges.Load(), chats.Load())
	}
	a.search = func(ctx context.Context, query string) ([]knowledge.Hit, error) {
		if !strings.Contains(query, "验证码永远不能刷新") {
			t.Error("search ignored quote")
		}
		return searcher.Search(ctx, query)
	}
	for _, text := range []string{"核实一下", "解答一下"} {
		reply, err := a.answer(ctx, nil, message{text: text, quoted: true, quote: "验证码永远不能刷新", ancestors: []string{"这是上文"}})
		if err != nil || reply.text != "请刷新验证码。" {
			t.Fatalf("%q: %v", reply.text, err)
		}
	}
	if searches.Load() != 8 || chats.Load() != 9 || judges.Load() != 25 {
		t.Fatal("unexpected quoted retrieval count")
	}
	for _, failures := range []int32{20, 21} {
		malformed.Store(failures)
		before := chats.Load()
		retryStart.Store(before + 4)
		reply, err := a.answer(ctx, nil, message{text: "解答一下", quoted: true, quote: "验证码永远不能刷新", ancestors: []string{"这是上文"}})
		if calls := chats.Load() - before; calls != 63 {
			t.Fatalf("expected 21 three-step attempts, got %d calls", calls)
		}
		if failures == 20 && (err != nil || reply.text != "请刷新验证码。") {
			t.Fatalf("retry failed: %v, %v", reply, err)
		}
		if failures == 21 && (err == nil || !strings.Contains(err.Error(), "invalid AI reply")) {
			t.Fatalf("expected JSON error after retries, got %v", err)
		}
	}
	retryStart.Store(0)
	noDocs.Store(true)
	before := chats.Load()
	notice, err := a.answer(ctx, nil, message{text: "解答一下", quoted: true, quote: "验证码永远不能刷新", ancestors: []string{"这是上文"}})
	if err != nil || notice.text != noEvidence || !notice.notice || chats.Load()-before != 3 {
		t.Fatalf("unexpected no evidence reply: %v, %v", notice, err)
	}
	judgeCount := judges.Load()
	a.search = func(context.Context, string) ([]knowledge.Hit, error) { return nil, nil }
	if answer, err := a.answer(ctx, nil, message{text: "空"}); answer.text != "" || err != nil || judges.Load() != judgeCount {
		t.Fatal("empty search must stop")
	}
	for _, marker := range []string{"[QQ FLOW] msg_id=mock-qq", "judge JSON parse failed", "```", "[AI JUDGE IN] msg_id=mock-qq", "[AI JUDGE OUT] msg_id=mock-qq", "[AI CHAT OUT] msg_id=mock-qq", "[AI CHAT IN] msg_id=mock-qq", "[AI EMBEDDING IN] msg_id=mock-qq", "[AI RERANK IN] msg_id=mock-qq", "status=200 elapsed="} {
		if strings.Contains(logs.String(), marker) != verbose {
			t.Errorf("unexpected log visibility for %q", marker)
		}
	}
	if strings.Contains(logs.String(), "test-model-key") {
		t.Fatal("model key leaked")
	}
}
