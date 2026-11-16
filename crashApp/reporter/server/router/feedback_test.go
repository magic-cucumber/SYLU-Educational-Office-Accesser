package router

import (
	"context"
	"encoding/json"
	"io"
	"knowledge"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"server/analysis"
	"server/gitee"
	"server/util"
)

type transportFunc func(*http.Request) (*http.Response, error)

func (f transportFunc) RoundTrip(r *http.Request) (*http.Response, error) { return f(r) }

func TestFeedbackCommentLifecycle(t *testing.T) {
	for _, outcome := range []string{"success", "fallback", "loading-error"} {
		t.Run(outcome, func(t *testing.T) {
			loadingStarted := make(chan struct{})
			releaseLoading := make(chan struct{})
			chatStarted := make(chan struct{}, 1)
			releaseAI := make(chan struct{})
			updated := make(chan string, 1)
			api := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				switch r.URL.Path {
				case "/embeddings":
					io.WriteString(w, `{"data":[{"index":0,"embedding":[1,0]}]}`)
				case "/rerank":
					io.WriteString(w, `{"results":[{"index":0,"relevance_score":1}]}`)
				case "/chat/completions":
					var request struct {
						Messages []struct {
							Role string `json:"role"`
						} `json:"messages"`
					}
					json.NewDecoder(r.Body).Decode(&request)
					if outcome == "fallback" || request.Messages[len(request.Messages)-1].Role == "tool" {
						chatStarted <- struct{}{}
						select {
						case <-releaseAI:
						case <-r.Context().Done():
							return
						}
						if outcome == "fallback" {
							http.Error(w, "model unavailable", 400)
							return
						}
						io.WriteString(w, `{"choices":[{"index":0,"finish_reason":"stop","message":{"role":"assistant","content":"{\"answer\":\"请刷新验证码后重试。\",\"citations\":[1]}"}}]}`)
						return
					}
					io.WriteString(w, `{"choices":[{"index":0,"finish_reason":"tool_calls","message":{"role":"assistant","tool_calls":[{"id":"search-1","type":"function","function":{"name":"search_docs","arguments":"{\"query\":\"验证码错误\"}"}}]}}]}`)
				default:
					http.NotFound(w, r)
				}
			}))
			defer api.Close()
			root := t.TempDir()
			if err := os.WriteFile(filepath.Join(root, "login.md"), []byte("# 登录\n\n验证码错误时请刷新验证码。"), 0o600); err != nil {
				t.Fatal(err)
			}
			sections, chunks, err := knowledge.LoadDocuments(root, "https://docs.example.com")
			if err != nil {
				t.Fatal(err)
			}
			model := knowledge.ModelConfig{HTTPBase: api.URL, APIKey: "test-key", ModelName: "test-model"}
			path := filepath.Join(root, "knowledge.sqlite")
			if err := knowledge.Build(context.Background(), path, sections, chunks, knowledge.NewModelClient(model)); err != nil {
				t.Fatal(err)
			}
			database, err := knowledge.Open(path, model.ModelName)
			if err != nil {
				t.Fatal(err)
			}
			defer database.Close()
			original := http.DefaultTransport
			http.DefaultTransport = transportFunc(func(r *http.Request) (*http.Response, error) {
				if r.URL.Host != "gitee.com" {
					return original.RoundTrip(r)
				}
				w := httptest.NewRecorder()
				switch r.Method + " " + r.URL.Path {
				case "POST /api/v5/repos/kagg886/issues":
					io.WriteString(w, `{"number":"I123","html_url":"https://gitee.com/example/issues/I123"}`)
				case "POST /api/v5/repos/kagg886/sylu-educational-office-accesser/issues/I123/comments":
					close(loadingStarted)
					select {
					case <-releaseLoading:
					case <-r.Context().Done():
						return nil, r.Context().Err()
					}
					if outcome == "loading-error" {
						w.WriteHeader(500)
					} else {
						io.WriteString(w, `{"id":42}`)
					}
				case "PATCH /api/v5/repos/kagg886/sylu-educational-office-accesser/issues/comments/42":
					var body struct {
						Body string `json:"body"`
					}
					if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
						return nil, err
					}
					updated <- body.Body
					io.WriteString(w, `{}`)
				default:
					w.WriteHeader(404)
				}
				return w.Result(), nil
			})
			defer func() { http.DefaultTransport = original }()
			config := CommandLineConfig{AI: analysis.Config{Enabled: true, LoadingMessage: "loading", FallbackMessage: "fallback", Chat: model}}
			client := gitee.NewClient("test-token")
			searcher := knowledge.NewSearcher(database, knowledge.NewModelClient(model), knowledge.NewModelClient(model))
			engine, err := analysis.New(config.AI, searcher, client)
			if err != nil {
				t.Fatal(err)
			}
			defer engine.Close()
			reports := util.NewReportStore(10, time.Minute)
			token, err := reports.GetOrCreateToken("device", func() ([]byte, error) { return make([]byte, 32), nil })
			if err != nil {
				t.Fatal(err)
			}
			router := New(config, CommandLineConfigExtra{Reports: reports, Gitee: client, Engine: engine})
			ctx, cancel := context.WithCancel(context.Background())
			defer cancel()
			request := httptest.NewRequest(http.MethodPost, "/feedback", strings.NewReader(`{"content":"验证码错误","token":"`+token+`","system":"Android","version":"4.7"}`)).WithContext(ctx)
			request.Header.Set("Content-Type", "application/json")
			response := httptest.NewRecorder()
			returned := make(chan struct{})
			go func() {
				router.ServeHTTP(response, request)
				close(returned)
			}()
			select {
			case <-loadingStarted:
			case <-time.After(5 * time.Second):
				t.Fatal("loading comment was not created")
			}
			select {
			case <-returned:
				t.Fatal("feedback returned before loading creation completed")
			default:
			}
			close(releaseLoading)
			select {
			case <-returned:
			case <-time.After(5 * time.Second):
				t.Fatal("feedback waited for AI completion")
			}
			cancel()
			if response.Code != 200 || !strings.Contains(response.Body.String(), "https://gitee.com/example/issues/I123") {
				t.Fatalf("feedback failed: %s", response.Body.String())
			}
			if outcome == "loading-error" {
				engine.Close()
				select {
				case <-chatStarted:
					t.Fatal("AI started despite loading creation failure")
				default:
				}
				return
			}
			select {
			case <-chatStarted:
			case <-time.After(5 * time.Second):
				t.Fatal("AI did not continue after feedback returned")
			}
			close(releaseAI)
			select {
			case body := <-updated:
				if outcome == "success" && (!strings.Contains(body, "请刷新验证码") || !strings.Contains(body, "login.html#")) {
					t.Fatalf("missing answer or HTML citation: %s", body)
				}
				if outcome == "fallback" && body != "fallback" {
					t.Fatalf("missing fallback: %s", body)
				}
			case <-time.After(5 * time.Second):
				t.Fatal("loading comment was not updated")
			}
		})
	}
}
