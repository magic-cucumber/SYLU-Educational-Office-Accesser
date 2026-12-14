package main

import (
	"context"
	"encoding/json"
	"testing"

	"github.com/tencent-connect/botgo/dto"
	"github.com/tencent-connect/botgo/event"
	"github.com/tencent-connect/botgo/openapi"
	"github.com/tencent-connect/botgo/openapi/options"
)

type mockQQ struct {
	openapi.OpenAPI
	route string
	reply *dto.MessageToCreate
}

func (m *mockQQ) PostGroupMessage(_ context.Context, id string, msg dto.APIMessage, _ ...options.Option) (*dto.Message, error) {
	m.route = "group:" + id
	m.reply = msg.(*dto.MessageToCreate)
	return nil, nil
}
func (m *mockQQ) PostC2CMessage(_ context.Context, id string, msg dto.APIMessage, _ ...options.Option) (*dto.Message, error) {
	m.route = "user:" + id
	m.reply = msg.(*dto.MessageToCreate)
	return nil, nil
}

func TestBotgoEvents(t *testing.T) {
	var messages []message
	intents := register("bot", func(m message) { messages = append(messages, m) })
	if intents != dto.IntentGroupMessages {
		t.Fatalf("intent: %v", intents)
	}
	for _, raw := range []string{
		`{"op":0,"t":"GROUP_AT_MESSAGE_CREATE","d":{"id":"5","author":{"member_openid":"u"},"group_openid":"g","content":"查询"}}`,
		`{"op":0,"t":"C2C_MESSAGE_CREATE","d":{"id":"6","author":{"user_openid":"u"},"content":"查询"}}`,
		`{"op":0,"t":"GROUP_AT_MESSAGE_CREATE","d":{"id":"1","author":{"id":"u"},"group_id":"g","content":"  查询 "}}`,
		`{"op":0,"t":"C2C_MESSAGE_CREATE","d":{"id":"2","author":{"id":"u"},"content":"查询"}}`,
		`{"op":0,"t":"GROUP_AT_MESSAGE_CREATE","d":{"id":"3","author":{"id":"u"},"content":"缺少群号"}}`,
		`{"op":0,"t":"C2C_MESSAGE_CREATE","d":{"id":"4","author":{"id":"u"},"content":" "}}`,
	} {
		p := dto.WSPayload{RawMessage: []byte(raw)}
		if err := json.Unmarshal(p.RawMessage, &p); err != nil {
			t.Fatal(err)
		}
		if err := event.ParseAndHandle(&p); err != nil {
			t.Fatal(err)
		}
	}
	if len(messages) != 4 {
		t.Fatal(messages)
	}
	api := &mockQQ{}
	for i, route := range []string{"group:g", "user:u", "group:g", "user:u"} {
		m := messages[i]
		if err := sender(api, nil)(t.Context(), m, outbound{text: "回答"}); err != nil {
			t.Fatal(err)
		}
		if m.text != "查询" || m.user != "u" || api.route != route || api.reply.MsgID != m.id || api.reply.MsgSeq != 1 || api.reply.Content != "回答" {
			t.Fatalf("invalid route or reply: %v %v", m, api)
		}
	}
}
