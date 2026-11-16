package analysis

import (
	"fmt"
	"knowledge"
)

type Config struct {
	Enabled         bool                  `name:"enabled" help:"enable AI feedback analysis"`
	DatabasePath    string                `name:"database-path" default:"./knowledge.sqlite" help:"read-only knowledge database"`
	LoadingMessage  string                `name:"loading-message" default:"AI 正在分析，请稍候……" help:"initial issue comment"`
	FallbackMessage string                `name:"fallback-message" default:"AI 分析暂时失败，请等待维护者处理。" help:"comment on analysis failure"`
	Chat            knowledge.ModelConfig `embed:"" prefix:"chat-"`
	Rerank          knowledge.ModelConfig `embed:"" prefix:"rerank-"`
	Retrieval       knowledge.ModelConfig `embed:"" prefix:"retrieval-"`
}

func (c Config) Check() error {
	for _, model := range []struct {
		name   string
		config knowledge.ModelConfig
	}{{"chat", c.Chat}, {"rerank", c.Rerank}, {"retrieval", c.Retrieval}} {
		if err := model.config.Check(); err != nil {
			return fmt.Errorf("ai.%s: %w", model.name, err)
		}
	}
	if c.LoadingMessage == "" || c.FallbackMessage == "" {
		return fmt.Errorf("AI loading-message and fallback-message cannot be empty")
	}
	return nil
}
