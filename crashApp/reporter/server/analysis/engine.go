package analysis

import (
	"agent"
	"context"
	"fmt"
	"knowledge"
	"log/slog"
	"strings"
	"sync"
	"time"
)

type CommentEditor interface {
	UpdateComment(context.Context, int64, string) error
}

type Engine struct {
	model    *agent.Chat
	comments CommentEditor
	fallback string
	ctx      context.Context
	cancel   context.CancelFunc
	workers  chan struct{}
	tasks    sync.WaitGroup
}

func New(config Config, searcher *knowledge.Searcher, comments CommentEditor) (*Engine, error) {
	model, err := agent.NewChat(config.Chat, searcher, systemPrompt)
	if err != nil {
		return nil, err
	}
	ctx, cancel := context.WithCancel(context.Background())
	return &Engine{
		model: model, comments: comments, fallback: config.FallbackMessage,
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
	reply, err := e.model.Generate(ctx, nil, message)
	if err != nil {
		return "", err
	}
	return render(reply), nil
}

func render(reply agent.Reply) string {
	var links []string
	for _, section := range reply.Citations {
		title := strings.NewReplacer("[", "（", "]", "）", "\n", " ").Replace(section.Title)
		links = append(links, fmt.Sprintf("- [%s](%s)", title, section.URL))
	}
	answer := strings.TrimSpace(reply.Answer)
	if len(links) > 0 {
		answer += "\n\n相关使用说明：\n" + strings.Join(links, "\n")
	}
	return answer
}
