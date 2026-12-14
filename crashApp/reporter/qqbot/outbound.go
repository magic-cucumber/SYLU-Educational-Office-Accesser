package main

import (
	"agent"
	"net/url"
	"strings"

	"github.com/tencent-connect/botgo/dto"
)

type outbound struct {
	text        string // Plain text for chat history and quoted messages.
	markdown    string
	notice      bool // Fixed notices are excluded from AI history.
	cancelInput bool
}

var escapeLabel = strings.NewReplacer("\\", "\\\\", "[", "\\[", "]", "\\]", "\r", " ", "\n", " ")
var escapeTarget = strings.NewReplacer("(", "%28", ")", "%29", " ", "%20")

func markdownReply(reply agent.Reply) outbound {
	seen := make(map[string]bool)
	var links []string
	for _, section := range reply.Citations {
		u, err := url.Parse(section.URL)
		if err != nil || u.Hostname() == "" || (u.Scheme != "https" && u.Scheme != "http") {
			continue
		}
		target := escapeTarget.Replace(u.String())
		if seen[target] {
			continue
		}
		seen[target] = true
		title := strings.TrimSpace(section.Title)
		if title == "" {
			title = "参考文档"
		}
		links = append(links, "- ["+escapeLabel.Replace(title)+"]("+target+")")
	}
	if len(links) == 0 {
		return outbound{}
	}
	return outbound{text: reply.Answer, markdown: reply.Answer + "\n\n" + strings.Join(links, "\n")}
}

func (out outbound) payload() *dto.MessageToCreate {
	switch {
	case out.cancelInput:
		return &dto.MessageToCreate{MsgType: dto.InputNotifyMsg, InputNotify: &dto.InputNotify{InputType: 2}}
	case out.markdown != "":
		return &dto.MessageToCreate{MsgType: dto.MarkdownMsg, Markdown: &dto.Markdown{Content: out.markdown}}
	default:
		return &dto.MessageToCreate{Content: out.text}
	}
}
