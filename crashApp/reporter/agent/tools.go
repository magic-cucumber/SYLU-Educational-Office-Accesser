package agent

import (
	"context"
	"fmt"
	"knowledge"
	"log/slog"
	"sync"
	"time"

	"github.com/cloudwego/eino/components/tool"
	"github.com/cloudwego/eino/components/tool/utils"
)

type evidence struct {
	searcher *knowledge.Searcher
	mu       sync.Mutex
	searched bool
	sections map[int64]knowledge.Section
}

type searchArgs struct {
	Query string `json:"query" jsonschema:"description=描述需要查找的信息或用户遇到的问题"`
}

type readArgs struct {
	ID     int64 `json:"id" jsonschema:"description=工具返回的章节 ID"`
	Offset int   `json:"offset,omitempty" jsonschema:"description=正文字符偏移，首次读取为 0"`
}

type sectionPage struct {
	knowledge.Section
	NextOffset int `json:"next_offset,omitempty"`
}

func (e *evidence) tools() ([]tool.BaseTool, error) {
	search, err := utils.InferTool("search_docs", searchDescription, e.search)
	if err != nil {
		return nil, err
	}
	read, err := utils.InferTool("read_doc_section", readDescription, e.read)
	if err != nil {
		return nil, err
	}
	return []tool.BaseTool{search, read}, nil
}

func (e *evidence) search(ctx context.Context, args *searchArgs) ([]knowledge.Hit, error) {
	started := time.Now()
	if args.Query == "" || len([]rune(args.Query)) > 1000 {
		return nil, fmt.Errorf("query must contain 1 to 1000 characters")
	}
	hits, err := e.searcher.Search(ctx, args.Query)
	if err != nil {
		return nil, err
	}
	e.mu.Lock()
	defer e.mu.Unlock()
	e.searched = true
	for _, hit := range hits {
		section, err := e.searcher.Section(ctx, hit.SectionID)
		if err != nil {
			return nil, err
		}
		e.sections[section.ID] = section
	}
	slog.InfoContext(ctx, "AI document search completed", "results", len(hits), "elapsed", time.Since(started))
	return hits, nil
}

func (e *evidence) read(ctx context.Context, args *readArgs) (*sectionPage, error) {
	section, err := e.searcher.Section(ctx, args.ID)
	if err != nil {
		return nil, err
	}
	body := []rune(section.Body)
	if args.Offset < 0 || args.Offset > len(body) {
		return nil, fmt.Errorf("offset is outside this section")
	}
	e.mu.Lock()
	e.sections[section.ID] = section
	e.mu.Unlock()
	end := min(args.Offset+4000, len(body))
	section.Body = string(body[args.Offset:end])
	page := &sectionPage{Section: section}
	if end < len(body) {
		page.NextOffset = end
	}
	slog.InfoContext(ctx, "AI document section read", "section_id", args.ID, "offset", args.Offset, "next_offset", page.NextOffset)
	return page, nil
}

const searchDescription = "按自然语言意图搜索 EOA 用户文档，返回相关章节 ID、标题和证据片段。可以改写查询并多次调用；引用使用返回的章节 ID。"
const readDescription = "读取指定文档章节，并返回相邻及关联章节 ID。正文过长时使用 next_offset 继续读取。只能依据实际读取的内容回答。"
