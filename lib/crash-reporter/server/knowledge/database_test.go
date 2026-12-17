package knowledge

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
)

func TestPortableIndexSearchAndIncrementalBuild(t *testing.T) {
	var inputs atomic.Int32
	api := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Authorization") != "Bearer test-key" {
			t.Error("missing API authentication")
		}
		switch r.URL.Path {
		case "/embeddings":
			var request struct{ Input []string }
			if err := json.NewDecoder(r.Body).Decode(&request); err != nil {
				t.Error(err)
				return
			}
			inputs.Add(int32(len(request.Input)))
			var data []map[string]any
			for i, text := range request.Input {
				vector := []float32{0, 1}
				if strings.Contains(text, "验证码") {
					vector = []float32{1, 0}
				}
				data = append(data, map[string]any{"index": i, "embedding": vector})
			}
			json.NewEncoder(w).Encode(map[string]any{"data": data})
		case "/rerank":
			var request struct{ Documents []string }
			json.NewDecoder(r.Body).Decode(&request)
			var ranks []Rank
			for i, document := range request.Documents {
				if strings.Contains(document, "验证码") {
					ranks = append(ranks, Rank{Index: i, Score: 1})
				}
			}
			json.NewEncoder(w).Encode(map[string]any{"results": ranks})
		default:
			http.NotFound(w, r)
		}
	}))
	defer api.Close()
	ctx := context.Background()
	root := t.TempDir()
	if err := os.WriteFile(filepath.Join(root, "login.md"), []byte("# 登录\n\n验证码错误时请刷新验证码。\n\n## 网络\n\n检查网络连接。"), 0o600); err != nil {
		t.Fatal(err)
	}
	sections, chunks, err := LoadDocuments(root, "https://docs.example.com")
	if err != nil {
		t.Fatal(err)
	}
	client := NewModelClient(ModelConfig{HTTPBase: api.URL, APIKey: "test-key", ModelName: "test-model"})
	path := filepath.Join(root, "knowledge.sqlite")
	for i := 0; i < 2; i++ {
		if err := Build(ctx, path, sections, chunks, client); err != nil {
			t.Fatal(err)
		}
	}
	if int(inputs.Load()) != len(chunks) {
		t.Fatalf("unchanged chunks were embedded again: %d inputs for %d chunks", inputs.Load(), len(chunks))
	}
	if _, err := Open(path, "another-model"); err == nil {
		t.Fatal("accepted mismatched embedding model")
	}
	database, err := Open(path, "test-model")
	if err != nil {
		t.Fatal(err)
	}
	searcher := NewSearcher(database, client, client)
	hits, err := searcher.Search(ctx, "验证码一直不正确")
	if err != nil || len(hits) == 0 || !strings.Contains(hits[0].Excerpt, "刷新验证码") {
		t.Fatalf("Chinese retrieval failed: hits=%+v, error=%v", hits, err)
	}
	if _, err := database.db.Exec("DELETE FROM sections"); err == nil {
		t.Fatal("server database is writable")
	}
	if err := database.Close(); err != nil {
		t.Fatal(err)
	}
	entries, err := os.ReadDir(root)
	if err != nil {
		t.Fatal(err)
	}
	for _, entry := range entries {
		if entry.Name() != "login.md" && entry.Name() != "knowledge.sqlite" {
			t.Fatalf("index requires an extra artifact: %s", entry.Name())
		}
	}
}
