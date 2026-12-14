package main

import (
	"agent"
	"context"
	"errors"
	"slices"
	"testing"
	"time"
)

func TestSessionOrderingAndIsolation(t *testing.T) {
	ctx := t.Context()
	var sent []string
	d := newDispatcher(sessionConfig{MaxTurns: 2, ExpireMinutes: 30}, &assistant{}, func(_ context.Context, m message, _ outbound) error {
		if m.text == "fail" {
			return errors.New("mock send failure")
		}
		sent = append(sent, m.id)
		return nil
	})
	d.answer = func(_ context.Context, h []agent.Turn, m message) (outbound, error) {
		text := m.text
		if text == "skip" {
			return outbound{}, nil
		}
		if text == "second" && (len(h) != 1 || h[0].Question != "first") {
			t.Errorf("unexpected history: %v", h)
		}
		if text == "new" && len(h) != 0 {
			t.Error("history leaked")
		}
		return outbound{text: "ok"}, nil
	}
	key := conversation{"group", "user"}
	for _, m := range []message{{conversation: key, id: "1", text: "first"}, {conversation: key, id: "1", text: "duplicate"}, {conversation: key, id: "2", text: "skip"}, {conversation: key, id: "3", text: "fail"}, {conversation: key, id: "4", text: "second"}, {conversation: key, id: "5", text: "third"}} {
		d.submit(ctx, m)
	}
	d.wait()
	if !slices.Equal(sent, []string{"1", "4", "5"}) {
		t.Fatal(sent)
	}
	if h := d.sessions[key].history; len(h) != 2 || h[0].Question != "second" || h[1].Question != "third" {
		t.Fatal(h)
	}
	for _, m := range []message{{conversation: conversation{"", "user"}, id: "6", text: "new"}, {conversation: conversation{"group", "other"}, id: "7", text: "new"}, {conversation: conversation{"other", "user"}, id: "8", text: "new"}} {
		d.submit(ctx, m)
		d.wait()
	}
	if len(d.sessions) != 4 {
		t.Fatal("session collision")
	}
	d.cleanup(time.Now().Add(31 * time.Minute))
	if len(d.sessions)+len(d.seen) != 0 {
		t.Fatal("expired data retained")
	}
}

func TestWorkerLimit(t *testing.T) {
	ctx := t.Context()
	started := make(chan struct{}, 5)
	release := make(chan struct{})
	d := newDispatcher(sessionConfig{MaxTurns: 2, ExpireMinutes: 30}, &assistant{}, func(context.Context, message, outbound) error { return nil })
	d.answer = func(context.Context, []agent.Turn, message) (outbound, error) {
		started <- struct{}{}
		<-release
		return outbound{}, nil
	}
	for _, id := range []string{"1", "2", "3", "4", "5"} {
		d.submit(ctx, message{conversation: conversation{"", id}, id: id, text: "question"})
	}
	for range 4 {
		select {
		case <-started:
		case <-time.After(2 * time.Second):
			close(release)
			t.Fatal("workers blocked")
		}
	}
	if len(d.workers) != 4 || cap(d.workers) != 4 {
		t.Error("expected four workers")
	}
	close(release)
	d.wait()
	if len(started) != 1 {
		t.Fatal("lost queued task")
	}
}

func TestFixedNotices(t *testing.T) {
	var sent []string
	d := newDispatcher(sessionConfig{MaxTurns: 2}, &assistant{}, func(ctx context.Context, _ message, out outbound) error {
		if ctx.Err() != nil || out.cancelInput || out.markdown != "" {
			t.Errorf("invalid notice: %+v", out)
		}
		sent = append(sent, out.text)
		return nil
	})
	d.answer = func(_ context.Context, h []agent.Turn, m message) (outbound, error) {
		if len(h) != 0 {
			t.Error("notice leaked into history")
		}
		if m.id == "1" {
			return outbound{notice: true, text: judgeFailure}, context.DeadlineExceeded
		}
		return outbound{notice: true, text: noEvidence}, nil
	}
	for _, id := range []string{"1", "2"} {
		d.submit(t.Context(), message{conversation: conversation{"", "user"}, id: id, text: "问题"})
	}
	d.wait()
	if !slices.Equal(sent, []string{"这个问题我没法回答，您可以换一个问题吗？", "这个问题我不知道该怎么回答，您可以换一种问法吗？"}) {
		t.Fatal(sent)
	}
}
