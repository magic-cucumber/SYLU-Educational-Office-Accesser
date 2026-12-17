package knowledge

import (
	"context"
	"crypto/sha256"
	"database/sql"
	"encoding/binary"
	"encoding/json"
	"fmt"
	"log/slog"
	"math"
	"net/url"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"time"

	_ "modernc.org/sqlite"
	_ "modernc.org/sqlite/vec"
)

const formatVersion = "1"

type Database struct {
	hasTerms  bool
	whitelist []string
	db        *sql.DB
	Dimension int
	Model     string
}

func databaseURI(path, mode string) (string, error) {
	absolute, err := filepath.Abs(path)
	if err != nil {
		return "", err
	}
	path = filepath.ToSlash(absolute)
	if !strings.HasPrefix(path, "/") {
		path = "/" + path
	}
	u := url.URL{Scheme: "file", Path: path}
	return u.String() + "?mode=" + mode, nil
}

func Open(path, model string) (*Database, error) {
	uri, err := databaseURI(path, "ro")
	if err != nil {
		return nil, err
	}
	db, err := sql.Open("sqlite", uri)
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(1)
	var version, storedModel string
	var dimension int
	err = db.QueryRow("SELECT version, model, dimension FROM metadata").Scan(&version, &storedModel, &dimension)
	if err == nil && (version != formatVersion || storedModel != model || dimension < 1) {
		err = fmt.Errorf("knowledge database format/model mismatch: format=%s model=%s dimension=%d; rebuild the database", version, storedModel, dimension)
	}
	if err != nil {
		db.Close()
		return nil, err
	}
	database := &Database{db: db, Dimension: dimension, Model: storedModel}
	if err := database.loadTerms(); err != nil {
		db.Close()
		return nil, err
	}
	return database, nil
}

func (d *Database) Close() error { return d.db.Close() }

func (d *Database) Section(ctx context.Context, id int64) (Section, error) {
	var section Section
	var related string
	err := d.db.QueryRowContext(ctx,
		"SELECT id, path, title, url, body, previous_id, next_id, related FROM sections WHERE id = ?", id,
	).Scan(&section.ID, &section.Path, &section.Title, &section.URL, &section.Body, &section.Previous, &section.Next, &related)
	if err != nil {
		return Section{}, err
	}
	err = json.Unmarshal([]byte(related), &section.Related)
	return section, err
}

func Build(ctx context.Context, path string, sections []Section, chunks []Chunk, embedding *ModelClient, whitelist ...string) error {
	if len(chunks) == 0 {
		return fmt.Errorf("no document chunks found")
	}
	cache, err := loadEmbeddingCache(path, embedding.config.ModelName)
	if err != nil {
		return err
	}
	vectors := make([][]float32, len(chunks))
	var pending []int
	for i, chunk := range chunks {
		if vector, ok := cache[embeddingHash(chunk)]; ok {
			vectors[i] = vector
		} else {
			pending = append(pending, i)
		}
	}
	slog.Info("embedding plan", "chunks", len(chunks), "reused", len(chunks)-len(pending), "new", len(pending))
	for offset := 0; offset < len(pending); offset += 16 {
		started := time.Now()
		indices := pending[offset:min(offset+16, len(pending))]
		inputs := make([]string, len(indices))
		for i, index := range indices {
			inputs[i] = chunks[index].EmbeddingText()
		}
		batch, err := embedding.Embed(ctx, inputs)
		if err != nil {
			return fmt.Errorf("embedding batch at chunk %d (%s): %w", indices[0]+1, sections[chunks[indices[0]].SectionID-1].Path, err)
		}
		for i, index := range indices {
			vectors[index] = batch[i]
		}
		slog.Info("embedding batch completed", "completed", min(offset+16, len(pending)), "total", len(pending), "elapsed", time.Since(started))
	}
	dimension := len(vectors[0])
	for i, vector := range vectors {
		if len(vector) != dimension {
			return fmt.Errorf("chunk %d has dimension %d, expected %d", i+1, len(vector), dimension)
		}
	}
	return writeDatabase(ctx, path, sections, chunks, vectors, embedding.config.ModelName, dimension, whitelist)
}

func embeddingHash(chunk Chunk) string {
	return fmt.Sprintf("%x", sha256.Sum256([]byte(chunk.EmbeddingText())))
}

func loadEmbeddingCache(path, model string) (map[string][]float32, error) {
	cache := make(map[string][]float32)
	if _, err := os.Stat(path); os.IsNotExist(err) {
		return cache, nil
	} else if err != nil {
		return nil, err
	}
	db, err := Open(path, model)
	if err != nil {
		slog.Info("existing index cannot be reused; rebuilding", "error", err)
		return cache, nil
	}
	defer db.Close()
	rows, err := db.db.Query("SELECT embedding_hash, embedding FROM chunks")
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	for rows.Next() {
		var hash string
		var blob []byte
		if err := rows.Scan(&hash, &blob); err != nil {
			return nil, err
		}
		if len(blob) != db.Dimension*4 {
			return nil, fmt.Errorf("invalid cached embedding %s", hash)
		}
		vector := make([]float32, db.Dimension)
		for i := range vector {
			vector[i] = math.Float32frombits(binary.LittleEndian.Uint32(blob[i*4:]))
		}
		cache[hash] = vector
	}
	return cache, rows.Err()
}

func writeDatabase(ctx context.Context, path string, sections []Section, chunks []Chunk, vectors [][]float32, model string, dimension int, whitelist []string) error {
	if err := os.MkdirAll(filepath.Dir(path), 0o750); err != nil {
		return err
	}
	file, err := os.CreateTemp(filepath.Dir(path), ".knowledge-*.sqlite")
	if err != nil {
		return err
	}
	temporary := file.Name()
	file.Close()
	defer os.Remove(temporary)
	uri, err := databaseURI(temporary, "rw")
	if err != nil {
		return err
	}
	db, err := sql.Open("sqlite", uri)
	if err != nil {
		return err
	}
	defer db.Close()
	db.SetMaxOpenConns(1)
	tx, err := db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	_, err = tx.ExecContext(ctx, `
CREATE TABLE metadata (version TEXT NOT NULL, model TEXT NOT NULL, dimension INTEGER NOT NULL);
CREATE TABLE sections (id INTEGER PRIMARY KEY, path TEXT NOT NULL, title TEXT NOT NULL, url TEXT NOT NULL, body TEXT NOT NULL, previous_id INTEGER NOT NULL, next_id INTEGER NOT NULL, related TEXT NOT NULL);
CREATE TABLE chunks (id INTEGER PRIMARY KEY, section_id INTEGER NOT NULL REFERENCES sections(id), body TEXT NOT NULL, embedding_hash TEXT NOT NULL, embedding BLOB NOT NULL);
CREATE INDEX chunks_section ON chunks(section_id);
CREATE TABLE term_whitelist (term TEXT PRIMARY KEY) WITHOUT ROWID;
CREATE TABLE exact_terms (term TEXT NOT NULL, chunk_id INTEGER NOT NULL REFERENCES chunks(id), in_title INTEGER NOT NULL, PRIMARY KEY(term, chunk_id)) WITHOUT ROWID;
CREATE VIRTUAL TABLE keywords USING fts5(terms);
CREATE VIRTUAL TABLE vectors USING vec0(embedding float[`+strconv.Itoa(dimension)+`] distance_metric=cosine);`)
	if err != nil {
		return err
	}
	if _, err := tx.ExecContext(ctx, "INSERT INTO metadata VALUES (?, ?, ?)", formatVersion, model, dimension); err != nil {
		return err
	}
	for _, section := range sections {
		related, err := json.Marshal(section.Related)
		if err != nil {
			return err
		}
		if _, err := tx.ExecContext(ctx, "INSERT INTO sections VALUES (?, ?, ?, ?, ?, ?, ?, ?)", section.ID, section.Path, section.Title, section.URL, section.Body, section.Previous, section.Next, string(related)); err != nil {
			return err
		}
	}
	for i, chunk := range chunks {
		blob := vectorBlob(vectors[i])
		if _, err := tx.ExecContext(ctx, "INSERT INTO chunks VALUES (?, ?, ?, ?, ?)", chunk.ID, chunk.SectionID, chunk.Body, embeddingHash(chunk), blob); err != nil {
			return err
		}
		if _, err := tx.ExecContext(ctx, "INSERT INTO vectors(rowid, embedding) VALUES (?, ?)", chunk.ID, blob); err != nil {
			return err
		}
		if _, err := tx.ExecContext(ctx, "INSERT INTO keywords(rowid, terms) VALUES (?, ?)", chunk.ID, keywords(chunk.EmbeddingText())); err != nil {
			return err
		}
	}
	if err := indexTerms(ctx, tx, chunks, whitelist); err != nil {
		return err
	}
	if err := tx.Commit(); err != nil {
		return err
	}
	if err := db.Close(); err != nil {
		return err
	}
	// DELETE journal mode and a closed connection leave one portable SQLite file.
	return os.Rename(temporary, path)
}

func vectorBlob(vector []float32) []byte {
	blob := make([]byte, len(vector)*4)
	for i, value := range vector {
		binary.LittleEndian.PutUint32(blob[i*4:], math.Float32bits(value))
	}
	return blob
}
