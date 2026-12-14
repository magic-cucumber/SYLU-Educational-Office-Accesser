// Package agent provides document-grounded chat for reporter clients.
package agent

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"knowledge"
	"regexp"
	"strings"
	"time"

	"github.com/cloudwego/eino-ext/components/model/openai"
	"github.com/cloudwego/eino/compose"
	"github.com/cloudwego/eino/flow/agent/react"
	"github.com/cloudwego/eino/schema"
)

type Turn struct{ Question, Answer string }
type Reply struct {
	Answer    string
	Citations []knowledge.Section
}

type Chat struct {
	model    *openai.ChatModel
	searcher *knowledge.Searcher
	prompt   string
}

func NewModel(config knowledge.ModelConfig) (*openai.ChatModel, error) {
	return newModel(config, nil)
}

func NewJSONModel(config knowledge.ModelConfig) (*openai.ChatModel, error) {
	return newModel(config, &openai.ChatCompletionResponseFormat{
		Type: openai.ChatCompletionResponseFormatTypeJSONObject,
	})
}

func newModel(config knowledge.ModelConfig, format *openai.ChatCompletionResponseFormat) (*openai.ChatModel, error) {
	return openai.NewChatModel(context.Background(), &openai.ChatModelConfig{
		ResponseFormat: format,
		BaseURL:        strings.TrimRight(config.HTTPBase, "/"), APIKey: config.APIKey,
		Model: config.ModelName, Timeout: 60 * time.Second, HTTPClient: config.HTTPClient,
	})
}

func NewChat(config knowledge.ModelConfig, searcher *knowledge.Searcher, prompt string) (*Chat, error) {
	model, err := NewJSONModel(config)
	if err != nil {
		return nil, err
	}
	return &Chat{model: model, searcher: searcher, prompt: prompt}, nil
}

var errInvalidReplyJSON = errors.New("invalid AI reply")

type replyJSON struct {
	Answer    string  `json:"answer"`
	Citations []int64 `json:"citations"`
}

const retryPrompt = `上次回复无法解析为 JSON。请重新检索，最终仅输出一个 JSON 对象，例如 {"answer":"答复正文","citations":[1]}。引用 ID 仅来自本次检索，无依据时用空数组。不要输出纯文本、代码围栏或空白回复。`

func (c *Chat) Generate(ctx context.Context, history []Turn, question string) (Reply, error) {
	reply, err := c.GenerateAttempt(ctx, history, question, nil)
	if errors.Is(err, errInvalidReplyJSON) && ctx.Err() == nil {
		// Start with fresh evidence so citations cannot leak across attempts.
		return c.GenerateAttempt(ctx, history, question, err)
	}
	return reply, err
}

// GenerateAttempt runs one independent tool loop for callers managing their own retries.
func (c *Chat) GenerateAttempt(ctx context.Context, history []Turn, question string, previous error) (Reply, error) {
	prompt := c.prompt
	if errors.Is(previous, errInvalidReplyJSON) {
		prompt += "\n" + retryPrompt
	}
	evidence := &evidence{searcher: c.searcher, sections: make(map[int64]knowledge.Section)}
	tools, err := evidence.tools()
	if err != nil {
		return Reply{}, err
	}
	runner, err := react.NewAgent(ctx, &react.AgentConfig{
		ToolCallingModel: c.model, ToolsConfig: compose.ToolsNodeConfig{Tools: tools}, MaxStep: 12,
	})
	if err != nil {
		return Reply{}, err
	}
	messages := []*schema.Message{schema.SystemMessage(prompt)}
	for _, turn := range history {
		content, err := json.Marshal(replyJSON{Answer: turn.Answer, Citations: []int64{}})
		if err != nil {
			return Reply{}, fmt.Errorf("marshal chat history: %w", err)
		}
		messages = append(messages, schema.UserMessage(turn.Question), schema.AssistantMessage(string(content), nil))
	}
	messages = append(messages, schema.UserMessage(knowledge.Truncate(question, 12000)))
	response, err := runner.Generate(ctx, messages)
	if err != nil {
		return Reply{}, err
	}
	return evidence.validate(response.Content)
}

var answerURL = regexp.MustCompile(`(?i)https?://|www\.|\]\(`)

func (e *evidence) validate(content string) (Reply, error) {
	var raw replyJSON
	if err := json.Unmarshal([]byte(content), &raw); err != nil {
		return Reply{}, fmt.Errorf("%w: %w", errInvalidReplyJSON, err)
	}
	result := Reply{Answer: strings.TrimSpace(raw.Answer)}
	if !e.searched || result.Answer == "" || answerURL.MatchString(raw.Answer) {
		return Reply{}, fmt.Errorf("AI reply must follow document search and contain text without links")
	}
	seen := make(map[int64]bool)
	for _, id := range raw.Citations {
		section, ok := e.sections[id]
		if !ok {
			return Reply{}, fmt.Errorf("AI cited an unread section: %d", id)
		}
		if !seen[id] {
			result.Citations = append(result.Citations, section)
			seen[id] = true
		}
	}
	return result, nil
}
