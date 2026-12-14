package main

import (
	"bytes"
	"context"
	"fmt"
	"io"
	"knowledge"
	"log"
	"net/http"
	"strings"
	"sync/atomic"
	"time"
)

type traceKey struct{}

func trace(ctx context.Context, format string, args ...any) {
	if id, ok := ctx.Value(traceKey{}).(string); ok {
		log.Printf("[QQ FLOW] msg_id=%s %s", id, fmt.Sprintf(format, args...))
	}
}

// Install transports only on this bot's model clients, never on the process-wide
// HTTP transport used by other services.
func configureVerboseAI(c *config) {
	if !c.QQBot.Verbose {
		return
	}
	var pairs []string
	for _, key := range []string{c.QQBot.AppSecret, c.AI.Judge.APIKey, c.AI.Chat.APIKey, c.AI.Retrieval.APIKey, c.AI.Rerank.APIKey} {
		if key != "" {
			pairs = append(pairs, key, "***")
		}
	}
	redact := strings.NewReplacer(pairs...)
	for role, model := range map[string]*knowledge.ModelConfig{
		"JUDGE": &c.AI.Judge, "CHAT": &c.AI.Chat, "EMBEDDING": &c.AI.Retrieval, "RERANK": &c.AI.Rerank,
	} {
		model.HTTPClient = &http.Client{Timeout: 60 * time.Second, Transport: &modelTransport{role: role, redact: redact}}
	}
}

type modelTransport struct {
	role     string
	redact   *strings.Replacer
	sequence atomic.Uint64
}

const maxLogBody = 32 << 20

type replayBody struct {
	io.Reader
	io.Closer
}

// The non-streaming clients may discard error bodies. Capture them before
// parsing and replay exactly the same bytes, including any unlogged tail.
func (t *modelTransport) capture(body *io.ReadCloser) (string, error) {
	if *body == nil || *body == http.NoBody {
		return "", nil
	}
	original := *body
	data, err := io.ReadAll(io.LimitReader(original, maxLogBody+1))
	if err != nil {
		original.Close()
		return "", err
	}
	*body = replayBody{io.MultiReader(bytes.NewReader(data), original), original}
	if len(data) > maxLogBody {
		return "[body exceeds 32 MiB]", nil
	}
	return t.redact.Replace(packetBody(string(data))), nil
}

func (t *modelTransport) RoundTrip(req *http.Request) (*http.Response, error) {
	id, _ := req.Context().Value(traceKey{}).(string)
	label := fmt.Sprintf("msg_id=%s request=%s-%d", id, t.role, t.sequence.Add(1))
	// RoundTrip must not mutate the caller's request.
	r := req.Clone(req.Context())
	body, err := t.capture(&r.Body)
	if err != nil {
		return nil, err
	}
	start := time.Now()
	log.Printf("[AI %s OUT] %s %s %s://%s%s %s", t.role, label, r.Method, r.URL.Scheme, r.URL.Host, r.URL.EscapedPath(), body)
	resp, err := http.DefaultTransport.RoundTrip(r)
	if err != nil {
		log.Printf("[AI %s IN] %s elapsed=%s error=%s", t.role, label, time.Since(start), t.redact.Replace(err.Error()))
		return nil, err
	}
	body, err = t.capture(&resp.Body)
	if err != nil {
		log.Printf("[AI %s IN] %s status=%d elapsed=%s read_error=%s", t.role, label, resp.StatusCode, time.Since(start), t.redact.Replace(err.Error()))
		return nil, err
	}
	log.Printf("[AI %s IN] %s status=%d elapsed=%s %s", t.role, label, resp.StatusCode, time.Since(start), body)
	return resp, nil
}
