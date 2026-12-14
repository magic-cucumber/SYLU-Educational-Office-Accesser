package main

import (
	"fmt"
	"knowledge"
	"strings"
	"time"

	"github.com/alecthomas/kong"
	kongtoml "github.com/alecthomas/kong-toml"
)

type config struct {
	ConfigFile kong.ConfigFlag `name:"config-file" short:"c" help:"path to config.toml"`
	QQBot      struct {
		Verbose   bool   `name:"verbose" help:"log QQ and AI requests, responses and processing details (includes chat content)"`
		AppID     string `name:"app-id"`
		AppSecret string `name:"app-secret"`
	} `embed:"" prefix:"qqbot-"`
	Session sessionConfig `embed:"" prefix:"session-"`
	AI      struct {
		DatabasePath string                `name:"database-path" default:"./knowledge.sqlite"`
		Judge        knowledge.ModelConfig `embed:"" prefix:"judge-"`
		Chat         knowledge.ModelConfig `embed:"" prefix:"chat-"`
		Retrieval    knowledge.ModelConfig `embed:"" prefix:"retrieval-"`
		Rerank       knowledge.ModelConfig `embed:"" prefix:"rerank-"`
	} `embed:"" prefix:"ai-"`
}

type sessionConfig struct {
	ChatDB        string `name:"chat-db" default:"./chat.sqlite"`
	HistoryLimit  int    `name:"history-limit" default:"10"`
	MaxTurns      int    `name:"max-turns" default:"5"`
	ExpireMinutes int    `name:"expire-minutes" default:"30"`
}

func parseConfig(args []string) (config, error) {
	var c config
	parser, err := kong.New(&c, kong.Name("qqbot"), kong.Configuration(kongtoml.Loader))
	if err != nil {
		return c, err
	}
	if _, err = parser.Parse(args); err != nil {
		return c, err
	}
	if strings.TrimSpace(c.QQBot.AppID) == "" || strings.TrimSpace(c.QQBot.AppSecret) == "" {
		return c, fmt.Errorf("qqbot.app-id and qqbot.app-secret are required")
	}
	if strings.TrimSpace(c.Session.ChatDB) == "" || c.Session.HistoryLimit < 0 || c.Session.HistoryLimit > 100 {
		return c, fmt.Errorf("session.chat-db is required and history-limit must be 0 to 100")
	}
	if c.Session.MaxTurns < 1 || c.Session.ExpireMinutes < 1 || int64(c.Session.ExpireMinutes) > int64((1<<63-1)/time.Minute) {
		return c, fmt.Errorf("invalid session.max-turns or session.expire-minutes")
	}
	if strings.TrimSpace(c.AI.DatabasePath) == "" {
		return c, fmt.Errorf("ai.database-path is required")
	}
	for name, model := range map[string]knowledge.ModelConfig{"judge": c.AI.Judge, "chat": c.AI.Chat, "retrieval": c.AI.Retrieval, "rerank": c.AI.Rerank} {
		if err := model.Check(); err != nil {
			return c, fmt.Errorf("ai.%s: %w", name, err)
		}
	}
	return c, nil
}
