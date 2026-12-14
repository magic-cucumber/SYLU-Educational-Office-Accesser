package analysis

import (
	"agent"
	"knowledge"
	"testing"
)

func TestRender(t *testing.T) {
	reply := agent.Reply{Answer: "请刷新验证码。", Citations: []knowledge.Section{{Title: "登录", URL: "https://docs.example.com/login.html#登录"}}}
	if answer := render(reply); answer != "请刷新验证码。\n\n相关使用说明：\n- [登录](https://docs.example.com/login.html#登录)" {
		t.Fatal(answer)
	}
}
