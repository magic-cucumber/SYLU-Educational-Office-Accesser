package analysis

import (
	"context"
	"encoding/json"
	"fmt"
	"knowledge"
	"log/slog"
	"regexp"
	"strings"
	"sync"
	"time"

	"github.com/cloudwego/eino-ext/components/model/openai"
	"github.com/cloudwego/eino/compose"
	"github.com/cloudwego/eino/flow/agent/react"
	"github.com/cloudwego/eino/schema"
)

type CommentEditor interface {
	UpdateComment(context.Context, int64, string) error
}

type Engine struct {
	model    *openai.ChatModel
	searcher *knowledge.Searcher
	comments CommentEditor
	fallback string
	ctx      context.Context
	cancel   context.CancelFunc
	workers  chan struct{}
	tasks    sync.WaitGroup
}

func New(config Config, searcher *knowledge.Searcher, comments CommentEditor) (*Engine, error) {
	model, err := openai.NewChatModel(context.Background(), &openai.ChatModelConfig{
		BaseURL: strings.TrimRight(config.Chat.HTTPBase, "/"), APIKey: config.Chat.APIKey,
		Model: config.Chat.ModelName, Timeout: 60 * time.Second,
	})
	if err != nil {
		return nil, err
	}
	ctx, cancel := context.WithCancel(context.Background())
	return &Engine{
		model: model, searcher: searcher, comments: comments, fallback: config.FallbackMessage,
		ctx: ctx, cancel: cancel, workers: make(chan struct{}, 4),
	}, nil
}

func (e *Engine) Generate(commentID int64, message string) {
	e.tasks.Go(func() {
		started := time.Now()
		ctx, cancel := context.WithTimeout(e.ctx, 2*time.Minute)
		defer cancel()
		answer, err := e.analyze(ctx, message)
		if err != nil {
			slog.Error("AI analysis failed", "comment_id", commentID, "error", err)
			answer = e.fallback
		}
		// Publishing has its own deadline so analysis timeout still replaces loading.
		publishCtx, stop := context.WithTimeout(context.Background(), 15*time.Second)
		defer stop()
		if err := e.comments.UpdateComment(publishCtx, commentID, answer); err != nil {
			slog.Error("AI comment update failed", "comment_id", commentID, "error", err)
			return
		}
		slog.Info("AI comment updated", "comment_id", commentID, "elapsed", time.Since(started))
	})
}

// Close is called after HTTP shutdown, when no handler can start new work.
func (e *Engine) Close() {
	e.cancel()
	e.tasks.Wait()
}

func (e *Engine) analyze(ctx context.Context, message string) (string, error) {
	select {
	case e.workers <- struct{}{}:
		defer func() { <-e.workers }()
	case <-ctx.Done():
		return "", ctx.Err()
	}
	evidence := &evidence{searcher: e.searcher, sections: make(map[int64]knowledge.Section)}
	tools, err := evidence.tools()
	if err != nil {
		return "", err
	}
	agent, err := react.NewAgent(ctx, &react.AgentConfig{
		ToolCallingModel: e.model, ToolsConfig: compose.ToolsNodeConfig{Tools: tools}, MaxStep: 12,
	})
	if err != nil {
		return "", err
	}
	response, err := agent.Generate(ctx, []*schema.Message{
		schema.SystemMessage(systemPrompt), schema.UserMessage(knowledge.Truncate(message, 12000)),
	})
	if err != nil {
		return "", err
	}
	return evidence.render(response.Content)
}

var answerURL = regexp.MustCompile(`(?i)https?://|www\.|\]\(`)

func (e *evidence) render(content string) (string, error) {
	var reply struct {
		Answer    string  `json:"answer"`
		Citations []int64 `json:"citations"`
	}
	if err := json.Unmarshal([]byte(content), &reply); err != nil {
		return "", fmt.Errorf("invalid AI reply: %w", err)
	}
	if !e.searched || strings.TrimSpace(reply.Answer) == "" || answerURL.MatchString(reply.Answer) {
		return "", fmt.Errorf("AI reply must follow document search and contain text without links")
	}
	var links []string
	seen := make(map[int64]bool)
	for _, id := range reply.Citations {
		section, ok := e.sections[id]
		if !ok {
			return "", fmt.Errorf("AI cited an unread section: %d", id)
		}
		if seen[id] {
			continue
		}
		seen[id] = true
		title := strings.NewReplacer("[", "（", "]", "）", "\n", " ").Replace(section.Title)
		links = append(links, fmt.Sprintf("- [%s](%s)", title, section.URL))
	}
	answer := strings.TrimSpace(reply.Answer)
	if len(links) > 0 {
		answer += "\n\n相关使用说明：\n" + strings.Join(links, "\n")
	}
	return answer, nil
}
