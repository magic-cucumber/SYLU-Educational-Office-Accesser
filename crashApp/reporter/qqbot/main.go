package main

import (
	"agent"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"knowledge"
	"log/slog"
	"os"
	"os/signal"
	"strings"
	"syscall"
	"time"

	"github.com/tencent-connect/botgo"
	"github.com/tencent-connect/botgo/dto"
	"github.com/tencent-connect/botgo/errs"

	"github.com/tencent-connect/botgo/openapi"
	"github.com/tencent-connect/botgo/token"
)

func main() {
	if err := run(os.Args[1:]); err != nil {
		slog.Error("qqbot stopped", "error", err)
		os.Exit(1)
	}
}

func run(args []string) error {
	c, err := parseConfig(args)
	if err != nil {
		return err
	}
	db, err := knowledge.Open(c.AI.DatabasePath, c.AI.Retrieval.ModelName)
	if err != nil {
		return fmt.Errorf("open knowledge database: %w", err)
	}
	defer db.Close()
	records, err := openChatDB(c.Session.ChatDB, c.QQBot.AppID)
	if err != nil {
		return fmt.Errorf("open chat database: %w", err)
	}
	defer records.Close()
	configureVerboseAI(&c)
	searcher := knowledge.NewSearcher(db, knowledge.NewModelClient(c.AI.Retrieval), knowledge.NewModelClient(c.AI.Rerank))
	judge, err := agent.NewJSONModel(c.AI.Judge)
	if err != nil {
		return err
	}
	chat, err := agent.NewChat(c.AI.Chat, searcher, chatPrompt)
	if err != nil {
		return err
	}
	a := &assistant{search: searcher.Search, judge: judge, chat: chat}
	configureLogging(c.QQBot.Verbose)
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	source := token.NewQQBotTokenSource(&token.QQBotCredentials{AppID: c.QQBot.AppID, AppSecret: c.QQBot.AppSecret})
	if err := token.StartRefreshAccessToken(ctx, source); err != nil {
		return fmt.Errorf("QQ token: %w", err)
	}
	api := botgo.NewOpenAPI(c.QQBot.AppID, source).WithTimeout(10 * time.Second)
	gateway, err := api.WS(ctx, nil, "")
	if err != nil {
		return fmt.Errorf("QQ WebSocket gateway: %w", err)
	}
	if gateway == nil || gateway.URL == "" || gateway.Shards == 0 {
		return fmt.Errorf("invalid QQ WebSocket gateway")
	}
	d := newDispatcher(c.Session, a, sender(api, records))
	d.records = records
	d.verbose = c.QQBot.Verbose
	defer func() { stop(); d.wait() }()
	intents := register(c.QQBot.AppID, func(m message) { d.submit(ctx, m) })
	result := make(chan error, 1)
	go func() { result <- botgo.NewSessionManager().Start(gateway, source, &intents) }()
	slog.Info("starting QQ WebSocket", "shards", gateway.Shards)
	ticker := time.NewTicker(time.Minute)
	defer ticker.Stop()
	for {
		select {
		case <-ctx.Done():
			return nil
		case err := <-result:
			return fmt.Errorf("QQ WebSocket manager stopped: %v", err)
		case now := <-ticker.C:
			d.cleanup(now)
		}
	}
}

// botgo wraps the HTTP status and raw QQ response in errs.Err. Only an
// explicit rejection for an expired reply permits one standalone send.
func expiredReply(err error) bool {
	var apiErr *errs.Err
	if !errors.As(err, &apiErr) || apiErr.Code() != 400 {
		return false
	}
	var body struct {
		Message string `json:"message"`
	}
	if json.Unmarshal([]byte(apiErr.Text()), &body) != nil {
		return false
	}
	msg := strings.ToLower(strings.ReplaceAll(body.Message, " ", ""))
	return strings.Contains(msg, "msg_id已过期") || strings.Contains(msg, "msg_idexpired") || strings.Contains(msg, "msg_idhasexpired")
}

func sender(api openapi.OpenAPI, records *chatDB) func(context.Context, message, outbound) error {
	// botgo shares mutable request settings and lastTraceID on the API client.
	sending := make(chan struct{}, 1)
	return func(ctx context.Context, m message, out outbound) error {
		select {
		case sending <- struct{}{}:
			defer func() { <-sending }()
		case <-ctx.Done():
			return ctx.Err()
		}
		post := func(reply *dto.MessageToCreate) (*dto.Message, error) {
			if m.group != "" {
				return api.PostGroupMessage(ctx, m.group, reply)
			}
			return api.PostC2CMessage(ctx, m.user, reply)
		}
		payload := out.payload()
		payload.MsgID, payload.MsgSeq = m.id, 1
		sent, err := post(payload)
		if out.cancelInput {
			return err
		}
		if expiredReply(err) && ctx.Err() == nil {
			sent, err = post(out.payload())
		}
		if err == nil && sent != nil && sent.ID != "" && records != nil {
			record := message{conversation: m.conversation, id: sent.ID, text: out.text, parentID: m.id}
			if saveErr := records.save(ctx, record, true); saveErr != nil {
				slog.Error("record QQ reply", "error", saveErr)
			}
		}
		return err
	}
}
