package agent

import (
	"knowledge"
	"testing"
)

func TestAnswerReferencesOnlyRetrievedSections(t *testing.T) {
	evidence := &evidence{searched: true, sections: map[int64]knowledge.Section{
		7: {ID: 7, Title: "登录", URL: "https://docs.example.com/login.html#登录"},
	}}
	answer, err := evidence.validate(`{"answer":"请刷新验证码。","citations":[7,7]}`)
	if err != nil || len(answer.Citations) != 1 || answer.Citations[0].ID != 7 {
		t.Fatalf("citation rendering failed: %v, %v", answer, err)
	}
	for _, reply := range []string{
		`{"answer":"请刷新验证码。","citations":[8]}`,
		`{"answer":"参见 https://invented.example.com。","citations":[]}`,
	} {
		if _, err := evidence.validate(reply); err == nil {
			t.Fatalf("accepted unsupported citation: %s", reply)
		}
	}
	evidence.searched = false
	if _, err := evidence.validate(`{"answer":"未经检索的回答","citations":[]}`); err == nil {
		t.Fatal("accepted an answer without tool use")
	}
}
