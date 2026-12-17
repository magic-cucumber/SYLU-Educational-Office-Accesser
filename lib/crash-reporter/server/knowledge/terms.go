package knowledge

import (
	"context"
	"database/sql"
	"regexp"
	"strings"
)

// Keep punctuation inside identifiers. FTS5's default tokenizer would
// split them even if we passed the original string as a single term.
var identifier = regexp.MustCompile(`[a-z0-9]+(?:[._+-][a-z0-9]+)+`)

func wordByte(c byte) bool {
	return c >= 'a' && c <= 'z' || c >= '0' && c <= '9'
}

func wholeTerms(text string, whitelist []string) map[string]bool {
	text = strings.ToLower(text)
	terms := make(map[string]bool)
	for _, id := range identifier.FindAllString(text, -1) {
		terms[id] = true
	}
	for _, term := range whitelist {
		// Latin names require word boundaries, but can touch Chinese text.
		for start := 0; start < len(text); {
			offset := strings.Index(text[start:], term)
			if offset < 0 {
				break
			}
			i := start + offset
			end := i + len(term)
			if (i == 0 || !wordByte(term[0]) || !wordByte(text[i-1])) &&
				(end == len(text) || !wordByte(term[len(term)-1]) || !wordByte(text[end])) {
				terms[term] = true
				break
			}
			start = i + 1
		}
	}
	return terms
}

func indexTerms(ctx context.Context, tx *sql.Tx, chunks []Chunk, whitelist []string) error {
	var names []string
	seen := map[string]bool{}
	for _, name := range whitelist {
		term := strings.ToLower(strings.TrimSpace(name))
		if term == "" || seen[term] {
			continue
		}
		seen[term] = true
		names = append(names, term)
		if _, err := tx.ExecContext(ctx, "INSERT INTO term_whitelist(term) VALUES (?)", term); err != nil {
			return err
		}
	}
	stmt, err := tx.PrepareContext(ctx, "INSERT INTO exact_terms(term, chunk_id, in_title) VALUES (?, ?, ?)")
	if err != nil {
		return err
	}
	defer stmt.Close()
	for _, chunk := range chunks {
		title := wholeTerms(chunk.Title, names)
		terms := wholeTerms(chunk.Body, names)
		for term := range title {
			terms[term] = true
		}
		for term := range terms {
			if _, err := stmt.ExecContext(ctx, term, chunk.ID, title[term]); err != nil {
				return err
			}
		}
	}
	return nil
}

// Older indexes have no whole-term channel. They remain usable as
// embedding caches and can still serve ordinary hybrid searches.
func (d *Database) loadTerms() error {
	if err := d.db.QueryRow("SELECT EXISTS(SELECT 1 FROM sqlite_master WHERE type='table' AND name='term_whitelist')").Scan(&d.hasTerms); err != nil || !d.hasTerms {
		return err
	}
	rows, err := d.db.Query("SELECT term FROM term_whitelist")
	if err != nil {
		return err
	}
	defer rows.Close()
	for rows.Next() {
		var term string
		if err := rows.Scan(&term); err != nil {
			return err
		}
		if term != "" {
			d.whitelist = append(d.whitelist, term)
		}
	}
	return rows.Err()
}

func (d *Database) exactMatches(ctx context.Context, query string) (map[int64]float64, error) {
	if !d.hasTerms {
		return nil, nil
	}
	terms := wholeTerms(query, d.whitelist)
	if len(terms) == 0 {
		return nil, nil
	}
	args := make([]any, 0, len(terms))
	for term := range terms {
		args = append(args, term)
	}
	// Count each distinct term once. Title matches carry twice the weight
	// of body matches. Apply the cutoff after fusion so equal matches
	// are ranked by relevance instead of document order.
	marks := strings.TrimSuffix(strings.Repeat("?,", len(args)), ",")
	rows, err := d.db.QueryContext(ctx, `SELECT chunk_id, sum(1 + in_title) AS strength
 FROM exact_terms WHERE term IN (`+marks+`) GROUP BY chunk_id`, args...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	matches := make(map[int64]float64)
	for rows.Next() {
		var id int64
		var strength float64
		if err := rows.Scan(&id, &strength); err != nil {
			return nil, err
		}
		matches[id] = strength / float64(2*len(terms))
	}
	return matches, rows.Err()
}
