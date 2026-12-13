package knowledge

import (
	"context"
	"database/sql"
	"fmt"
	"sort"
	"strings"
)

const (
	recallCount = 24
	resultCount = 6
	// Apply a soft source prior at both ranking stages. A highly relevant
	// release note can still outrank a less relevant guide.
	changelogWeight = 0.7
	rrfOffset       = 60
	exactWeight     = 0.35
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
	scores, err := s.candidates(ctx, query)
	if err != nil {
		return nil, err
	}
	exact, err := s.database.exactMatches(ctx, query)
	if err != nil {
		return nil, err
	}
	// A full title match contributes as much as two first-place RRF hits.
	for id, coverage := range exact {
		scores[id] += 2 * coverage / (rrfOffset + 1)
	}
	if len(scores) == 0 {
		return []Hit{}, nil
	}

	type candidate struct {
		Hit
		id     int64
		score  float64
		weight float64
	}
	hits := make([]candidate, 0, len(scores))
	for id, score := range scores {
		hit := candidate{id: id, score: score, weight: 1}
		err := s.database.db.QueryRowContext(ctx, `SELECT s.id, s.title, s.path, c.body
FROM chunks c JOIN sections s ON s.id = c.section_id WHERE c.id = ?`, id).
			Scan(&hit.SectionID, &hit.Title, &hit.Path, &hit.Excerpt)
		if err != nil {
			return nil, err
		}
		if hit.Path == "update.md" {
			hit.weight = changelogWeight
		}
		hit.score *= hit.weight
		hits = append(hits, hit)
	}
	sort.Slice(hits, func(i, j int) bool {
		if hits[i].score == hits[j].score {
			return hits[i].id < hits[j].id
		}
		return hits[i].score > hits[j].score
	})
	hits = hits[:min(len(hits), recallCount)]
	documents := make([]string, len(hits))
	for i, hit := range hits {
		documents[i] = hit.Title + "\n" + hit.Excerpt
	}
	ranks, err := s.reranker.Rerank(ctx, query, documents, len(documents))
	if err != nil {
		return nil, err
	}
	for i, r := range ranks {
		hit := hits[r.Index]
		if len(exact) > 0 {
			ranks[i].Score = (1-exactWeight)*r.Score + exactWeight*exact[hit.id]
		}
		ranks[i].Score *= hit.weight
	}
	sort.SliceStable(ranks, func(i, j int) bool { return ranks[i].Score > ranks[j].Score })
	var result []Hit
	seen := make(map[int64]bool)

	for _, rank := range ranks {
		hit := hits[rank.Index].Hit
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

func (s *Searcher) candidates(ctx context.Context, query string) (map[int64]float64, error) {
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
	return fuse(dense, lexical), nil
}

func (s *Searcher) vectorCandidates(ctx context.Context, vector []float32) ([]int64, error) {
	rows, err := s.database.db.QueryContext(ctx,
		"SELECT rowid FROM vectors WHERE embedding MATCH ? AND k = ? ORDER BY distance", vectorBlob(vector), recallCount)
	if err != nil {
		return nil, err
	}
	return readIDs(rows)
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
	return readIDs(rows)
}

func readIDs(rows *sql.Rows) ([]int64, error) {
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

func fuse(rankings ...[]int64) map[int64]float64 {
	scores := make(map[int64]float64)
	for _, ranking := range rankings {
		for position, id := range ranking {
			scores[id] += 1 / float64(rrfOffset+position+1)
		}
	}
	return scores
}

func Truncate(value string, limit int) string {
	runes := []rune(value)
	if len(runes) > limit {
		return string(runes[:limit]) + "\n[内容已截断]"
	}
	return value
}
