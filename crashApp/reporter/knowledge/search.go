package knowledge

import (
	"context"
	"fmt"
	"sort"
	"strings"
)

const (
	recallCount = 24
	resultCount = 6
)

type Searcher struct {
	database  *Database
	embedding *ModelClient
	reranker  *ModelClient
}

func NewSearcher(database *Database, embedding, reranker *ModelClient) *Searcher {
	return &Searcher{database: database, embedding: embedding, reranker: reranker}
}

type Hit struct {
	SectionID int64  `json:"section_id"`
	Title     string `json:"title"`
	Path      string `json:"path"`
	Excerpt   string `json:"excerpt"`
}

func (s *Searcher) Search(ctx context.Context, query string) ([]Hit, error) {
	if strings.TrimSpace(query) == "" {
		return nil, fmt.Errorf("search query is empty")
	}
	vectors, err := s.embedding.Embed(ctx, []string{query})
	if err != nil {
		return nil, err
	}
	if len(vectors[0]) != s.database.Dimension {
		return nil, fmt.Errorf("query vector dimension differs from database; rebuild the database")
	}
	dense, err := s.vectorCandidates(ctx, vectors[0])
	if err != nil {
		return nil, err
	}
	lexical, err := s.keywordCandidates(ctx, query)
	if err != nil {
		return nil, err
	}
	ids := fuse(dense, lexical)
	if len(ids) == 0 {
		return []Hit{}, nil
	}
	hits := make([]Hit, len(ids))
	documents := make([]string, len(ids))
	for i, id := range ids {
		err := s.database.db.QueryRowContext(ctx, `SELECT s.id, s.title, s.path, c.body
FROM chunks c JOIN sections s ON s.id = c.section_id WHERE c.id = ?`, id).
			Scan(&hits[i].SectionID, &hits[i].Title, &hits[i].Path, &hits[i].Excerpt)
		if err != nil {
			return nil, err
		}
		documents[i] = hits[i].Title + "\n" + hits[i].Excerpt
	}
	ranks, err := s.reranker.Rerank(ctx, query, documents, min(len(documents), resultCount*2))
	if err != nil {
		return nil, err
	}
	var result []Hit
	seen := make(map[int64]bool)
	for _, rank := range ranks {
		hit := hits[rank.Index]
		if seen[hit.SectionID] {
			continue
		}
		seen[hit.SectionID] = true
		hit.Excerpt = Truncate(hit.Excerpt, 1600)
		result = append(result, hit)
		if len(result) == resultCount {
			break
		}
	}
	return result, nil
}

func (s *Searcher) Section(ctx context.Context, id int64) (Section, error) {
	return s.database.Section(ctx, id)
}

func (s *Searcher) vectorCandidates(ctx context.Context, vector []float32) ([]int64, error) {
	rows, err := s.database.db.QueryContext(ctx,
		"SELECT rowid FROM vectors WHERE embedding MATCH ? AND k = ? ORDER BY distance", vectorBlob(vector), recallCount)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var ids []int64
	for rows.Next() {
		var id int64
		if err := rows.Scan(&id); err != nil {
			return nil, err
		}
		ids = append(ids, id)
	}
	return ids, rows.Err()
}

func (s *Searcher) keywordCandidates(ctx context.Context, query string) ([]int64, error) {
	terms := strings.Fields(keywords(query))
	if len(terms) == 0 {
		return nil, nil
	}
	for i, term := range terms {
		terms[i] = `"` + term + `"`
	}
	rows, err := s.database.db.QueryContext(ctx,
		"SELECT rowid FROM keywords WHERE terms MATCH ? ORDER BY rank LIMIT ?", strings.Join(terms, " OR "), recallCount)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var ids []int64
	for rows.Next() {
		var id int64
		if err := rows.Scan(&id); err != nil {
			return nil, err
		}
		ids = append(ids, id)
	}
	return ids, rows.Err()
}

func fuse(rankings ...[]int64) []int64 {
	scores := make(map[int64]float64)
	for _, ranking := range rankings {
		for position, id := range ranking {
			scores[id] += 1 / float64(60+position+1)
		}
	}
	ids := make([]int64, 0, len(scores))
	for id := range scores {
		ids = append(ids, id)
	}
	sort.Slice(ids, func(i, j int) bool {
		if scores[ids[i]] == scores[ids[j]] {
			return ids[i] < ids[j]
		}
		return scores[ids[i]] > scores[ids[j]]
	})
	return ids[:min(len(ids), recallCount)]
}

func Truncate(value string, limit int) string {
	runes := []rune(value)
	if len(runes) > limit {
		return string(runes[:limit]) + "\n[内容已截断]"
	}
	return value
}
