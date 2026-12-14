package main

import (
	"agent"
	"knowledge"
	"testing"

	"github.com/tencent-connect/botgo/dto"
)

func TestOutboundMarkdown(t *testing.T) {
	reply := agent.Reply{Answer: "回答", Citations: []knowledge.Section{
		{Title: "课程管理", URL: "https://example.org/course#a"},
		{Title: "重复", URL: "https://example.org/course#a"},
		{Title: "新建课程", URL: "https://example.org/course#b"},
	}}
	out := markdownReply(reply)
	got := out.payload()
	want := "回答\n\n- [课程管理](https://example.org/course#a)\n- [新建课程](https://example.org/course#b)"
	if out.text != "回答" || got.MsgType != dto.MarkdownMsg || got.Content != "" || got.Markdown == nil || got.Markdown.Content != want {
		t.Fatalf("unexpected reply: %+v", out)
	}
	reply.Citations = nil
	if markdownReply(reply) != (outbound{}) {
		t.Fatal("uncited answer must be suppressed")
	}
}

func TestOutboundCancel(t *testing.T) {
	got := outbound{cancelInput: true}.payload()
	if got.MsgType != dto.InputNotifyMsg || got.InputNotify == nil || got.InputNotify.InputType != 2 || got.Markdown != nil || got.Content != "" {
		t.Fatalf("invalid input notification: %+v", got)
	}
}
