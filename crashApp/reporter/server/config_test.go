package main

import (
	"os"
	"path/filepath"
	"testing"

	"github.com/alecthomas/kong"
	kongtoml "github.com/alecthomas/kong-toml"
	"server/router"
)

func TestNestedAIConfigAndCommandLineOverride(t *testing.T) {
	file := filepath.Join(t.TempDir(), "config.toml")
	if err := os.WriteFile(file, []byte(`
[ai]
enabled = true
database-path = "./docs.sqlite"
loading-message = "loading"
fallback-message = "fallback"
[ai.chat]
http-base = "https://chat.example.com/v1"
api-key = "chat-key"
model-name = "chat-model"
[ai.rerank]
http-base = "https://rank.example.com/v1"
api-key = "rank-key"
model-name = "rank-model"
[ai.retrieval]
http-base = "https://embed.example.com/v1"
api-key = "embed-key"
model-name = "embed-model"
`), 0o600); err != nil {
		t.Fatal(err)
	}
	var config router.CommandLineConfig
	parser, err := kong.New(&config, kong.Configuration(kongtoml.Loader))
	if err != nil {
		t.Fatal(err)
	}
	if _, err := parser.Parse([]string{"--config-file", file, "--ai-chat-model-name", "override"}); err != nil {
		t.Fatal(err)
	}
	if !config.AI.Enabled || config.AI.DatabasePath != "./docs.sqlite" || config.AI.Chat.ModelName != "override" || config.AI.Chat.APIKey != "chat-key" || config.AI.Rerank.ModelName != "rank-model" || config.AI.Retrieval.ModelName != "embed-model" {
		t.Fatal("nested AI configuration or CLI override was not applied")
	}
	if err := config.AI.Check(); err != nil {
		t.Fatal(err)
	}
}

func TestAIIsOptional(t *testing.T) {
	var config router.CommandLineConfig
	parser, err := kong.New(&config, kong.Configuration(kongtoml.Loader))
	if err != nil {
		t.Fatal(err)
	}
	if _, err := parser.Parse(nil); err != nil {
		t.Fatal(err)
	}
	if config.AI.Enabled {
		t.Fatal("AI must be disabled by default")
	}
}
