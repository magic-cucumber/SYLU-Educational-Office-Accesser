package knowledge

import (
	"regexp"
	"strings"
)

var (
	frontMatter  = regexp.MustCompile("(?s)^---\\r?\\n.*?\\n---(?:\\r?\\n|$)")
	pageMarkup   = regexp.MustCompile(`(?s)<script\b[^>]*>.*?</script>|<!--.*?-->|</?DocGrid\b[^>]*>`)
	markdownLink = regexp.MustCompile(`!?\[([^\]]*)\]\([^)]*\)`)
	webAddress   = regexp.MustCompile(`https?://[a-zA-Z0-9./?&%_#=:+~-]+`)
	layoutTag    = regexp.MustCompile(`</?(?:div|span)\b[^>]*>`)
	docCard      = regexp.MustCompile(`<DocCard title="([^"]+)" desc="([^"]+)"[^>]*link="([^"]+)" */>`)
)

func pageContent(source []byte) []byte {
	source = pageMarkup.ReplaceAll(frontMatter.ReplaceAll(source, nil), nil)
	return docCard.ReplaceAll(source, []byte("- [$1]($3)：$2"))
}

// Keep section Markdown for reading and link resolution. Only the search
// excerpts, embeddings and FTS terms use the simplified text.
func retrievalChunks(body string) []string {
	var chunks, lines []string
	var tab, question, intro string
	flush := func() {
		text := strings.TrimSpace(strings.Join(lines, "\n"))
		lines = nil
		if text == "" {
			return
		}
		prefix := strings.TrimSpace(strings.Join([]string{intro, tab, question}, "\n"))
		for _, part := range splitChunks(text) {
			if prefix != "" {
				part = prefix + "\n" + part
			}
			chunks = append(chunks, part)
		}
	}
	fenced := false
	for _, line := range strings.Split(body, "\n") {
		t := strings.TrimSpace(line)
		if strings.HasPrefix(t, "```") {
			fenced = !fenced
			lines = append(lines, line)
			continue
		}
		if fenced {
			lines = append(lines, line)
			continue
		}
		switch {
		case strings.HasPrefix(t, "::::tabs"):
			// Carry the immediate instruction into each tab, without repeating
			// preceding tables or unrelated paragraphs.
			if len(lines) > 0 {
				last := strings.TrimSpace(strings.Join(lines, "\n"))
				before, tail := lastParagraph(last)
				if strings.HasSuffix(tail, "：") && len([]rune(tail)) <= 160 {
					lines = []string{before}
					flush()
					intro = tail
				}
			}
			flush()
		case strings.HasPrefix(t, "=== "):
			flush()
			tab = strings.TrimSpace(t[4:])
		case t == "::::":
			flush()
			tab, intro = "", ""
		case strings.HasPrefix(t, "::: details "):
			flush()
			question = strings.TrimPrefix(t, "::: details ")
		case t == ":::":
			if question != "" {
				flush()
				question = ""
			}
		default:
			line = layoutTag.ReplaceAllString(line, "")
			line = markdownLink.ReplaceAllString(line, "$1")
			line = webAddress.ReplaceAllString(line, "")
			line = strings.ReplaceAll(line, "**", "")
			if strings.HasPrefix(line, "完整的更新日志") {
				continue
			}
			if strings.HasPrefix(line, "::: ") {
				kind, title, _ := strings.Cut(line[4:], " ")
				line = map[string]string{"warning": "警告", "danger": "危险", "tip": "提示", "info": "说明"}[kind] + "：" + title
			}
			lines = append(lines, line)
		}
	}
	flush()
	return chunks
}

func lastParagraph(text string) (string, string) {
	i := strings.LastIndex(text, "\n\n")
	if i < 0 {
		return "", text
	}
	return text[:i], text[i+2:]
}
