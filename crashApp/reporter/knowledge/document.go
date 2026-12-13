package knowledge

import (
	"bytes"
	"fmt"
	"io/fs"
	"net/url"
	"os"
	"path"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"
	"unicode"

	"github.com/yuin/goldmark"
	"github.com/yuin/goldmark/ast"
	"github.com/yuin/goldmark/text"
	"golang.org/x/text/unicode/norm"
)

const chunkSize = 1200

type Section struct {
	parentAnchors []string
	ID            int64   `json:"id"`
	Path          string  `json:"path"`
	Title         string  `json:"title"`
	URL           string  `json:"-"`
	Body          string  `json:"body"`
	Previous      int64   `json:"previous_id,omitempty"`
	Next          int64   `json:"next_id,omitempty"`
	Related       []int64 `json:"related_ids,omitempty"`
}

type Chunk struct {
	ID        int64
	SectionID int64
	Title     string
	Body      string
}

func (c Chunk) EmbeddingText() string { return c.Title + "\n" + c.Body }

func LoadDocuments(root, baseURL string) ([]Section, []Chunk, error) {
	base, err := url.Parse(baseURL)
	if err != nil || base.Host == "" || (base.Scheme != "https" && base.Scheme != "http") {
		return nil, nil, fmt.Errorf("docs-base-url must be an HTTP(S) URL")
	}
	var sections []Section
	var chunks []Chunk
	err = filepath.WalkDir(root, func(path string, entry fs.DirEntry, walkErr error) error {
		if walkErr != nil {
			return walkErr
		}
		if entry.IsDir() {
			if strings.HasPrefix(entry.Name(), ".") && path != root {
				return filepath.SkipDir
			}
			return nil
		}
		if filepath.Ext(path) != ".md" {
			return nil
		}
		source, err := os.ReadFile(path)
		if err != nil {
			return err
		}
		relative, err := filepath.Rel(root, path)
		if err != nil {
			return err
		}
		relative = filepath.ToSlash(relative)
		pageURL := strings.TrimRight(baseURL, "/") + "/" + strings.TrimSuffix(relative, ".md") + ".html"
		if relative == "index.md" || strings.HasSuffix(relative, "/index.md") {
			pageURL = strings.TrimSuffix(pageURL, "index.html")
		}
		source = pageContent(source)
		parsed := parseSections(relative, pageURL, source)
		for i := range parsed {
			parsed[i].ID = int64(len(sections) + 1)
			if i > 0 {
				parsed[i].Previous = parsed[i].ID - 1
				sections[len(sections)-1].Next = parsed[i].ID
			}
			sections = append(sections, parsed[i])
			for _, body := range retrievalChunks(parsed[i].Body) {
				chunks = append(chunks, Chunk{ID: int64(len(chunks) + 1), SectionID: parsed[i].ID, Title: parsed[i].Title, Body: body})
			}
		}
		return nil
	})
	if err != nil {
		return nil, nil, err
	}
	if len(chunks) == 0 {
		return nil, nil, fmt.Errorf("no Markdown content in %s", root)
	}
	connectSections(sections)
	return sections, chunks, nil
}

func connectSections(sections []Section) {
	targets := make(map[string]int64)
	for _, section := range sections {
		if targets[section.Path] == 0 {
			targets[section.Path] = section.ID
		}
		u, _ := url.Parse(section.URL)
		targets[section.Path+"#"+u.Fragment] = section.ID
		// A heading without body text points to its first readable child.
		for _, anchor := range section.parentAnchors {
			key := section.Path + "#" + anchor
			if anchor != "" && targets[key] == 0 {
				targets[key] = section.ID
			}
		}
		for _, match := range inlineAnchor.FindAllStringSubmatch(section.Body, -1) {
			targets[section.Path+"#"+match[1]] = section.ID
		}
	}
	for i := range sections {
		section := &sections[i]
		source := []byte(section.Body)
		doc := goldmark.DefaultParser().Parse(text.NewReader(source))
		seen := make(map[int64]bool)
		_ = ast.Walk(doc, func(node ast.Node, entering bool) (ast.WalkStatus, error) {
			link, ok := node.(*ast.Link)
			if !entering || !ok {
				return ast.WalkContinue, nil
			}
			u, err := url.Parse(string(link.Destination))
			if err != nil || u.IsAbs() || u.Host != "" {
				return ast.WalkContinue, nil
			}
			target := section.Path
			if u.Path != "" {
				if strings.HasPrefix(u.Path, "/") {
					target = strings.TrimPrefix(u.Path, "/")
				} else {
					target = path.Join(path.Dir(section.Path), u.Path)
				}
				if path.Ext(target) == ".html" {
					target = strings.TrimSuffix(target, ".html") + ".md"
				} else if path.Ext(target) == "" {
					target += ".md"
				}
			}
			if u.Fragment != "" {
				target += "#" + u.Fragment
			}
			if id := targets[target]; id != 0 && id != section.ID && !seen[id] {
				section.Related = append(section.Related, id)
				seen[id] = true
			}
			return ast.WalkContinue, nil
		})
	}
}

func parseSections(path, pageURL string, source []byte) []Section {
	doc := goldmark.DefaultParser().Parse(text.NewReader(source))
	var sections []Section
	var titles, anchors [6]string
	slugs := make(map[string]bool)
	current := Section{Path: path, Title: strings.TrimSuffix(path, ".md"), URL: pageURL}
	start := 0
	for node := doc.FirstChild(); node != nil; node = node.NextSibling() {
		heading, ok := node.(*ast.Heading)
		if !ok {
			continue
		}
		segment := heading.Lines().At(0)
		headingStart := bytes.LastIndexByte(source[:segment.Start], '\n') + 1
		current.Body = strings.TrimSpace(string(source[start:headingStart]))
		if current.Body != "" {
			sections = append(sections, current)
		}
		title := inlineText(heading, source)
		anchor := explicitAnchor.FindStringSubmatch(title)
		if anchor != nil {
			title = strings.TrimSpace(strings.TrimSuffix(title, anchor[0]))
		}
		titles[heading.Level-1] = title
		for i := heading.Level; i < len(titles); i++ {
			titles[i] = ""
			anchors[i] = ""
		}
		var parents []string
		for _, parent := range titles {
			if parent != "" {
				parents = append(parents, parent)
			}
		}
		slug := slugify(title)
		if anchor != nil {
			slug = anchor[1]
		}
		unique := slug
		for suffix := 1; slugs[unique]; suffix++ {
			unique = slug + "-" + strconv.Itoa(suffix)
		}
		slugs[unique] = true
		anchors[heading.Level-1] = unique
		current = Section{Path: path, Title: strings.Join(parents, " / "), URL: pageURL + "#" + url.PathEscape(unique),
			parentAnchors: append([]string(nil), anchors[:heading.Level-1]...)}
		start = heading.Lines().At(heading.Lines().Len() - 1).Stop
		// Setext headings include a separate underline that is not part of the AST text.
		if !bytes.HasPrefix(bytes.TrimSpace(source[headingStart:]), []byte("#")) {
			if start > 0 && source[start-1] != '\n' {
				start = bytes.IndexByte(source[start:], '\n') + start + 1
			}
			if end := bytes.IndexByte(source[start:], '\n'); end >= 0 {
				start += end + 1
			} else {
				start = len(source)
			}
		}
	}
	current.Body = strings.TrimSpace(string(source[start:]))
	if current.Body != "" {
		sections = append(sections, current)
	}
	return sections
}

func inlineText(node ast.Node, source []byte) string {
	var result strings.Builder
	_ = ast.Walk(node, func(n ast.Node, entering bool) (ast.WalkStatus, error) {
		if entering {
			switch n := n.(type) {
			case *ast.Text:
				result.Write(n.Segment.Value(source))
			case *ast.String:
				result.Write(n.Value)
			}
		}
		return ast.WalkContinue, nil
	})
	return result.String()
}

var inlineAnchor = regexp.MustCompile(`<span id="([^"]+)"`)
var explicitAnchor = regexp.MustCompile(`\{#([^{}\s]+)\}\s*$`)
var slugSpecial = regexp.MustCompile("[\\s~`!@#$%^&*()\\-_+=[\\]{}|\\\\;:\"'“”‘’<>,.?/]+")

func slugify(title string) string {
	title = strings.Map(func(r rune) rune {
		if r < 32 || (r >= '\u0300' && r <= '\u036f') {
			return -1
		}
		return r
	}, norm.NFKD.String(title))
	title = strings.ToLower(strings.Trim(slugSpecial.ReplaceAllString(title, "-"), "-"))
	if len(title) > 0 && title[0] >= '0' && title[0] <= '9' {
		title = "_" + title
	}
	return title
}

func splitChunks(body string) []string {
	source := []byte(body)
	doc := goldmark.DefaultParser().Parse(text.NewReader(source))
	var chunks []string
	var current string
	for block := doc.FirstChild(); block != nil; block = block.NextSibling() {
		start, end := len(source), 0
		_ = ast.Walk(block, func(n ast.Node, entering bool) (ast.WalkStatus, error) {
			if entering && n.Type() == ast.TypeBlock {
				for i := 0; i < n.Lines().Len(); i++ {
					line := n.Lines().At(i)
					start = min(start, line.Start)
					end = max(end, line.Stop)
				}
			}
			return ast.WalkContinue, nil
		})
		if end <= start {
			continue
		}
		// Goldmark list item line ranges start after the first marker.
		if _, ok := block.(*ast.List); ok {
			start = bytes.LastIndexByte(source[:start], '\n') + 1
		}
		part := strings.TrimSpace(string(source[start:end]))
		if code, ok := block.(*ast.FencedCodeBlock); ok {
			part = "```" + string(code.Language(source)) + "\n" + part + "\n```"
		}
		if current != "" && len([]rune(current))+2+len([]rune(part)) > chunkSize {
			chunks = append(chunks, current)
			current = ""
		}
		if current != "" {
			current += "\n\n"
		}
		current += part
	}
	if current != "" {
		chunks = append(chunks, current)
	}
	return chunks
}

// Chinese bigrams and Latin words share an FTS index without an external tokenizer.
func keywords(value string) string {
	var terms []string
	var word []rune
	var previous rune
	flush := func() {
		if len(word) > 0 {
			terms = append(terms, string(word))
			word = nil
		}
	}
	for _, r := range strings.ToLower(value) {
		if unicode.Is(unicode.Han, r) {
			flush()
			terms = append(terms, string(r))
			if previous != 0 {
				terms = append(terms, string([]rune{previous, r}))
			}
			previous = r
		} else {
			previous = 0
			if unicode.IsLetter(r) || unicode.IsDigit(r) {
				word = append(word, r)
			} else {
				flush()
			}
		}
	}
	flush()
	return strings.Join(terms, " ")
}
