package main

import (
	"agent"
	"context"
	"encoding/json"
	"errors"
	"path/filepath"
	"slices"
	"testing"
	"time"

	"github.com/tencent-connect/botgo/dto"
	"github.com/tencent-connect/botgo/errs"
	"github.com/tencent-connect/botgo/event"
	"github.com/tencent-connect/botgo/openapi/options"
)

func push(t *testing.T, raw string) {
	t.Helper()
	p := dto.WSPayload{RawMessage: []byte(raw)}
	if err := json.Unmarshal(p.RawMessage, &p); err != nil {
		t.Fatal(err)
	}
	if err := event.ParseAndHandle(&p); err != nil {
		t.Fatal(err)
	}
}

func TestQuoteRouting(t *testing.T) {
	ctx := t.Context()
	path := filepath.Join(t.TempDir(), "chat.sqlite")
	records, err := openChatDB(path, "bot")
	if err != nil {
		t.Fatal(err)
	}
	var calls []message
	var replies []string
	d := newDispatcher(sessionConfig{MaxTurns: 5, ExpireMinutes: 30, HistoryLimit: 10}, &assistant{}, func(_ context.Context, _ message, out outbound) error {
		replies = append(replies, out.text)
		return nil
	})
	d.records = records
	d.answer = func(_ context.Context, _ []agent.Turn, m message) (outbound, error) {
		calls = append(calls, m)
		return outbound{text: "回答"}, nil
	}
	register("bot", func(m message) { d.submit(ctx, m) })
	push(t, `{"op":0,"t":"GROUP_MESSAGE_CREATE","d":{"id":"1","group_openid":"g","author":{"member_openid":"a"},"message_scene":{"ext":["msg_idx=i1"]},"content":"课表"}}`)
	push(t, `{"op":0,"t":"GROUP_MESSAGE_CREATE","d":{"id":"2","group_openid":"g","author":{"member_openid":"a"},"message_scene":{"ext":["msg_idx=i2","ref_msg_idx=i1"]},"content":"怎么更新？"}}`)
	d.wait()
	if len(calls)+len(replies) != 0 {
		t.Fatal("unmentioned event triggered response")
	}
	if err = records.Close(); err != nil {
		t.Fatal(err)
	}
	records, err = openChatDB(path, "bot")
	if err != nil {
		t.Fatal(err)
	}
	defer records.Close()
	d.records = records
	push(t, `{"op":0,"t":"GROUP_AT_MESSAGE_CREATE","d":{"id":"3","group_id":"g","author":{"id":"b"},"message_type":103,"message_scene":{"ext":["ref_msg_idx=i1"]},"msg_elements":[{"msg_idx":"i2","content":"新原文"}],"content":"<@!bot> 核实一下"}}`)
	push(t, `{"op":0,"t":"GROUP_AT_MESSAGE_CREATE","d":{"id":"4","group_id":"g","author":{"id":"b"},"message_type":103,"msg_elements":[{"msg_idx":"i2","content":"  "}],"content":"解答一下"}}`)
	push(t, `{"op":0,"t":"GROUP_MESSAGE_CREATE","d":{"id":"5","group_id":"g","author":{"id":"b"},"mentions":[{"is_you":true}],"message_reference":{"message_id":"1"},"content":"这是真的吗"}}`)
	d.wait()
	if len(calls) != 3 || calls[0].quote != "新原文" || calls[0].text != "核实一下" || calls[0].parent != "i2" || calls[1].quote != "怎么更新？" || !slices.Equal(calls[1].ancestors, []string{"课表"}) || calls[2].quote != "课表" {
		t.Fatalf("calls: %+v", calls)
	}
	push(t, `{"op":0,"t":"GROUP_AT_MESSAGE_CREATE","d":{"id":"6","group_id":"other","author":{"id":"b"},"message_scene":{"ext":["ref_msg_idx=i1"]},"content":"核实一下"}}`)
	d.wait()
	if len(replies) != 4 || replies[3] != missingQuote {
		t.Fatal(replies)
	}
	push(t, `{"op":0,"t":"GROUP_AT_MESSAGE_CREATE","d":{"id":"7","group_id":"g","author":{"id":"b"},"content":"<@bot> /help"}}`)
	d.wait()
	push(t, `{"op":0,"t":"C2C_MESSAGE_CREATE","d":{"id":"8","author":{"user_openid":"b"},"content":"/help"}}`)
	d.wait()
	if len(calls) != 3 || !slices.Equal(replies[4:], []string{helpText, helpText}) || len(d.sessions) != 1 || len(d.sessions[conversation{"g", "b"}].history) != 3 {
		t.Fatal("command or missing quote entered the AI conversation")
	}
}

func TestChatDBIsolationAndRetention(t *testing.T) {
	db, err := openChatDB(filepath.Join(t.TempDir(), "chat.sqlite"), "bot")
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	ctx := t.Context()
	m := message{conversation: conversation{user: "u"}, id: "1", index: "i", text: "private"}
	if err = db.save(ctx, m, false); err != nil {
		t.Fatal(err)
	}
	for _, tc := range []struct{ app, group, user, want string }{
		{"bot", "", "other", ""}, {"bot", "u", "u", ""}, {"other", "", "u", ""}, {"bot", "", "u", "private"},
	} {
		store := chatDB{db.DB, tc.app}
		ref := message{conversation: conversation{tc.group, tc.user}, id: "2", parent: "i", quoted: true}
		if err = store.resolve(ctx, &ref, 0); err != nil || ref.quote != tc.want {
			t.Fatalf("%+v: %v", ref, err)
		}
	}
	if err = db.prune(time.Now().Add(retention + time.Minute)); err != nil {
		t.Fatal(err)
	}
	var count int
	if err = db.QueryRow("SELECT count(*) FROM messages").Scan(&count); err != nil || count != 0 {
		t.Fatalf("count %d: %v", count, err)
	}
}

func TestQuotedCopyAndReplyChain(t *testing.T) {
	db, err := openChatDB(filepath.Join(t.TempDir(), "chat.sqlite"), "bot")
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	ctx := t.Context()
	c := conversation{"g", "u"}
	// The unseen original was only ever delivered inside a previous quote.
	first := message{conversation: c, id: "first", parent: "unseen", quoted: true, quote: "原话", text: "请核实"}
	if err = db.save(ctx, first, false); err != nil {
		t.Fatal(err)
	}
	api := &rejectReply{rejection: errs.New(400, `{"message":"回复消息msg_id已过期"}`)}
	if err = sender(api, db)(ctx, first, outbound{text: "已核实"}); err != nil {
		t.Fatal(err)
	}
	for _, tc := range []struct {
		idx, want string
		limit     int
		context   []string
	}{
		{"unseen", "原话", 10, nil},
		{"reply", "已核实", 0, nil},
		{"reply", "已核实", 1, []string{"请核实"}},
		{"reply", "已核实", 10, []string{"请核实", "原话"}},
	} {
		ref := message{conversation: c, id: "next", parent: tc.idx, quoted: true}
		if err := db.resolve(ctx, &ref, tc.limit); err != nil || ref.quote != tc.want || !slices.Equal(ref.ancestors, tc.context) {
			t.Fatalf("lookup %s: %+v %v", tc.idx, ref, err)
		}
	}
}

type rejectReply struct {
	mockQQ
	rejection error
	ids       []string
}

func (api *rejectReply) PostGroupMessage(_ context.Context, _ string, msg dto.APIMessage, _ ...options.Option) (*dto.Message, error) {
	id := msg.(*dto.MessageToCreate).MsgID
	api.ids = append(api.ids, id)
	if id != "" {
		return nil, api.rejection
	}
	return &dto.Message{ID: "reply"}, nil
}

func TestProactiveFallback(t *testing.T) {
	for _, tc := range []struct {
		err   error
		retry bool
	}{
		{errs.New(400, `{"message":"回复消息msg_id已过期"}`), true},
		{errs.New(400, `{"message":"消息重复"}`), false},
		{errs.New(401, `{"message":"令牌已过期"}`), false},
		{errors.New("network timeout"), false},
	} {
		api := &rejectReply{rejection: tc.err}
		err := sender(api, nil)(t.Context(), message{conversation: conversation{group: "g"}, id: "1"}, outbound{text: "回答"})
		want := []string{"1"}
		if tc.retry {
			want = append(want, "")
		}
		if !slices.Equal(api.ids, want) || (err == nil) != tc.retry {
			t.Fatalf("sent %v: %v", api.ids, err)
		}
	}
}
