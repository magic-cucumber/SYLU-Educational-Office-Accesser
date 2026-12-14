package main

import (
	"knowledge"
	"strings"

	"github.com/tencent-connect/botgo/dto"
	"github.com/tencent-connect/botgo/event"
)

const helpText = `EOA 使用助手

私聊我，或在群里 @我 提问。
例如：怎么导入课表？

想核实一句话？回复那条消息并 @我，说“核实一下”。
想帮别人提问？回复对方的消息并 @我，说“解答一下”。

你也可以继续追问。发送 /help 查看用法。`

const missingQuote = "我没看到被引用的原文，请把要核实或解答的文字直接发给我。"

// botgo v0.2.1 does not expose the full group/C2C payload on dto.Message.
type incoming struct {
	ID      string `json:"id"`
	Content string `json:"content"`
	Group   string `json:"group_openid"`
	GroupID string `json:"group_id"`
	Author  struct {
		ID     string `json:"id"`
		User   string `json:"user_openid"`
		Member string `json:"member_openid"`
		Bot    bool   `json:"bot"`
	} `json:"author"`
	Mentions []struct {
		Self bool `json:"is_you"`
	} `json:"mentions"`
	Type  int `json:"message_type"`
	Scene struct {
		Ext []string `json:"ext"`
	} `json:"message_scene"`
	Reference *dto.MessageReference `json:"message_reference"`
	Elements  []struct {
		Index   string `json:"msg_idx"`
		Content string `json:"content"`
	} `json:"msg_elements"`
}

func (in incoming) parse(kind dto.EventType, appID string) (message, bool) {
	m := message{id: in.ID, text: strings.TrimSpace(in.Content)}
	if in.Author.Bot || m.id == "" {
		return m, false
	}
	if kind == dto.EventC2CMessageCreate {
		m.user = in.Author.User
	} else {
		m.group = in.Group
		if m.group == "" {
			m.group = in.GroupID
		}
		if m.group == "" {
			return m, false
		}
		m.user = in.Author.Member
		mentioned := kind == dto.EventGroupAtMessageCreate
		for _, mention := range in.Mentions {
			mentioned = mentioned || mention.Self
		}
		for _, marker := range []string{"<@!" + appID + ">", "<@" + appID + ">"} {
			if strings.Contains(m.text, marker) {
				mentioned = true
				m.text = strings.TrimSpace(strings.ReplaceAll(m.text, marker, ""))
			}
		}
		m.recordOnly = !mentioned
	}
	if m.user == "" {
		m.user = in.Author.ID
	}
	if m.user == "" || m.text == "" {
		return m, false
	}
	m.text = knowledge.Truncate(m.text, 12000)
	for _, entry := range in.Scene.Ext {
		key, val, ok := strings.Cut(entry, "=")
		if !ok {
			continue
		}
		switch strings.TrimSpace(key) {
		case "msg_idx":
			m.index = strings.TrimSpace(val)
		case "ref_msg_idx":
			m.parent = strings.TrimSpace(val)
		}
	}
	if in.Reference != nil {
		m.parentID = in.Reference.MessageID
	}
	m.quoted = in.Type == 103 || m.parent != "" || m.parentID != ""
	if in.Type == 0 && len(in.Elements) == 1 && in.Elements[0].Index != "" {
		m.quoted = true
	}
	// Forwarded chat records (102) are not replies. Prefer the quoted element's
	// own index over the one in message_scene.ext for type 103.
	if m.quoted && len(in.Elements) > 0 {
		el := in.Elements[0]
		if (in.Type == 103 || m.parent == "") && el.Index != "" {
			m.parent = el.Index
		}
		m.quote = knowledge.Truncate(strings.TrimSpace(el.Content), 12000)
	}
	return m, true
}

func register(appID string, submit func(message)) dto.Intent {
	receive := func(p *dto.WSPayload) error {
		var in incoming
		if err := event.ParseData(p.RawMessage, &in); err != nil {
			return err
		}
		if m, ok := in.parse(p.Type, appID); ok {
			submit(m)
		}
		return nil
	}
	return event.RegisterHandlers(
		event.GroupATMessageEventHandler(func(p *dto.WSPayload, _ *dto.WSGroupATMessageData) error { return receive(p) }),
		event.C2CMessageEventHandler(func(p *dto.WSPayload, _ *dto.WSC2CMessageData) error { return receive(p) }),
		event.PlainEventHandler(func(p *dto.WSPayload, _ []byte) error {
			if p.Type == "GROUP_MESSAGE_CREATE" {
				return receive(p)
			}
			return nil
		}),
	)
}
