package main

import (
	"context"
	"fmt"
	"log/slog"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/alecthomas/kong"
	kongtoml "github.com/alecthomas/kong-toml"
	"knowledge"
)

type Config struct {
	ConfigFile    kong.ConfigFlag       `name:"config-file" short:"c" help:"TOML configuration file"`
	SourceDir     string                `name:"source-dir" default:"../../../../docs/doc" help:"Markdown source directory"`
	Output        string                `name:"output" default:"./knowledge.sqlite" help:"SQLite output file"`
	DocsBaseURL   string                `name:"docs-base-url" required:"" help:"published documentation root URL"`
	LogFile       string                `name:"log-file" help:"append JSON logs to this file; defaults to stderr"`
	TermWhitelist []string              `name:"term-whitelist" help:"Terms to index as complete identifiers"`
	Retrieval     knowledge.ModelConfig `embed:"" prefix:"retrieval-"`
}

func main() {
	if err := run(os.Args[1:]); err != nil {
		fmt.Fprintln(os.Stderr, "index build failed:", err)
		os.Exit(1)
	}
}

func run(args []string) (runErr error) {
	var config Config
	parser, err := kong.New(&config, kong.Name("eoa-indexer"), kong.Configuration(kongtoml.Loader))
	if err != nil {
		return err
	}
	if _, err := parser.Parse(args); err != nil {
		return err
	}
	writer := os.Stderr
	if config.LogFile != "" {
		writer, err = os.OpenFile(config.LogFile, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o600)
		if err != nil {
			return fmt.Errorf("open log file: %w", err)
		}
		defer writer.Close()
	}
	slog.SetDefault(slog.New(slog.NewJSONHandler(writer, nil)))
	defer func() {
		if runErr != nil {
			slog.Error("index build failed", "error", runErr)
		}
	}()
	if err := config.Retrieval.Check(); err != nil {
		return fmt.Errorf("retrieval configuration: %w", err)
	}
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	started := time.Now()
	slog.Info("index build started", "source", config.SourceDir, "output", config.Output, "model", config.Retrieval.ModelName)
	sections, chunks, err := knowledge.LoadDocuments(config.SourceDir, config.DocsBaseURL)
	if err != nil {
		return fmt.Errorf("parse documents: %w", err)
	}
	files := make(map[string]int)
	for _, section := range sections {
		files[section.Path]++
	}
	for path, count := range files {
		slog.Info("document parsed", "path", path, "sections", count)
	}
	if err := knowledge.Build(ctx, config.Output, sections, chunks, knowledge.NewModelClient(config.Retrieval), config.TermWhitelist...); err != nil {
		return err
	}
	slog.Info("index build completed", "files", len(files), "sections", len(sections), "chunks", len(chunks), "elapsed", time.Since(started))
	return nil
}
