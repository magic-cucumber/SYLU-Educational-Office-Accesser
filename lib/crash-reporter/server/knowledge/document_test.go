package knowledge

import (
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestDocumentsPreserveStructureAndHTMLReferences(t *testing.T) {
	root := t.TempDir()
	documents := map[string]string{
		"index.md": "# 首页\n\n介绍。\n",
		"login.md": "# 登录\n\n使用教务账号。\n\n## 1. 验证码\n\n刷新验证码。参见[帮助](./help.md#故障)。\n\n```text\n# 这不是标题\n```\n\n## 1. 验证码\n\n再次刷新。\n",
		"help.md":  "# 帮助\n\n## 故障\n\n请附带错误截图。\n",
	}
	for name, contents := range documents {
		if err := os.WriteFile(filepath.Join(root, name), []byte(contents), 0o600); err != nil {
			t.Fatal(err)
		}
	}
	sections, chunks, err := LoadDocuments(root, "https://docs.example.com/eoa")
	if err != nil {
		t.Fatal(err)
	}
	var captcha []Section
	var helpID int64
	for _, section := range sections {
		u, err := url.Parse(section.URL)
		if err != nil {
			t.Fatal(err)
		}
		if section.Path != "index.md" && !strings.HasSuffix(u.Path, ".html") {
			t.Fatalf("non-HTML citation: %s", section.URL)
		}
		if section.Path == "index.md" && u.Path != "/eoa/" {
			t.Fatalf("wrong home URL: %s", section.URL)
		}
		if section.Title == "登录 / 1. 验证码" {
			captcha = append(captcha, section)
		}
		if section.Title == "帮助 / 故障" {
			helpID = section.ID
		}
	}
	if len(captcha) != 2 {
		t.Fatalf("expected two captcha sections, got %d", len(captcha))
	}
	first, _ := url.Parse(captcha[0].URL)
	second, _ := url.Parse(captcha[1].URL)
	if first.Fragment != "_1-验证码" || second.Fragment != "_1-验证码-1" {
		t.Fatalf("incorrect duplicate anchors: %s, %s", first.Fragment, second.Fragment)
	}
	if len(captcha[0].Related) != 1 || captcha[0].Related[0] != helpID || captcha[0].Next != captcha[1].ID {
		t.Fatalf("document relationships were lost: %+v", captcha[0])
	}
	var foundCode bool
	for _, chunk := range chunks {
		foundCode = foundCode || strings.Contains(chunk.Body, "```text\n# 这不是标题\n```")
	}
	if !foundCode {
		t.Fatal("fenced code was not preserved")
	}
}
