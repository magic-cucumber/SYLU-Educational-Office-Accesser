package main

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"knowledge"
	"os"
	"path/filepath"
	"time"

	_ "modernc.org/sqlite"
)

const retention = 7 * 24 * time.Hour

type chatDB struct {
	*sql.DB
	app string
}

func openChatDB(path, app string) (*chatDB, error) {
	path, err := filepath.Abs(path)
	if err != nil {
		return nil, err
	}
	if err = os.MkdirAll(filepath.Dir(path), 0700); err != nil {
		return nil, err
	}
	f, err := os.OpenFile(path, os.O_CREATE|os.O_RDWR, 0600)
	if err != nil {
		return nil, err
	}
	if err = f.Close(); err != nil {
		return nil, err
	}
	db, err := sql.Open("sqlite", path)
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(1)
	var foreignTables int
	err = db.QueryRow("SELECT count(*) FROM sqlite_master WHERE type='table' AND name NOT IN ('messages','sqlite_sequence')").Scan(&foreignTables)
	if err == nil && foreignTables > 0 {
		err = fmt.Errorf("use a separate chat database, not the knowledge index")
	}
	if err == nil {
		_, err = db.Exec(`PRAGMA busy_timeout=1500;
 CREATE TABLE IF NOT EXISTS messages (
 app TEXT NOT NULL, scope TEXT NOT NULL, id TEXT NOT NULL, idx TEXT NOT NULL,
 sender TEXT NOT NULL, bot INTEGER NOT NULL, body TEXT NOT NULL,
 parent_idx TEXT NOT NULL, parent_id TEXT NOT NULL, quoted_text TEXT NOT NULL,
 created INTEGER NOT NULL, PRIMARY KEY(app,scope,id));
 CREATE INDEX IF NOT EXISTS by_idx ON messages(app,scope,idx);
 CREATE INDEX IF NOT EXISTS by_time ON messages(created);
 CREATE INDEX IF NOT EXISTS by_quote ON messages(app,scope,parent_idx) WHERE quoted_text<>'';`)
	}
	store := &chatDB{db, app}
	if err == nil {
		err = store.prune(time.Now())
	}
	if err != nil {
		db.Close()
		return nil, err
	}
	return store, nil
}

func (c conversation) scope() string {
	if c.group != "" {
		return "group:" + c.group
	}
	return "user:" + c.user
}

func (db *chatDB) prune(now time.Time) error {
	_, err := db.Exec("DELETE FROM messages WHERE created < ?", now.Add(-retention).Unix())
	return err
}

func (db *chatDB) save(ctx context.Context, m message, bot bool) error {
	sender := m.user
	if bot {
		sender = db.app
	}
	index := m.index
	if index == "" {
		index = m.id
	}
	_, err := db.ExecContext(ctx, `INSERT INTO messages
 (app,scope,id,idx,sender,bot,body,parent_idx,parent_id,quoted_text,created)
 VALUES (?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(app,scope,id) DO NOTHING`,
		db.app, m.scope(), m.id, index, sender, bot, m.text, m.parent, m.parentID, m.quote, time.Now().Unix())
	return err
}

// Indexes and message IDs are different namespaces. Always constrain both to
// this bot and chat, even for references sent by a different group member.
func (db *chatDB) parent(ctx context.Context, m message) (message, error) {
	p := message{conversation: m.conversation}
	for _, lookup := range []struct{ column, key string }{{"idx", m.parent}, {"id", m.parentID}} {
		if lookup.key == "" {
			continue
		}
		err := db.QueryRowContext(ctx, `SELECT id,body,parent_idx,parent_id,quoted_text FROM messages
 WHERE app=? AND scope=? AND `+lookup.column+`=? ORDER BY rowid DESC LIMIT 1`, db.app, m.scope(), lookup.key).
			Scan(&p.id, &p.text, &p.parent, &p.parentID, &p.quote)
		if !errors.Is(err, sql.ErrNoRows) {
			return p, err
		}
	}
	// An earlier reply may be our only copy of a message the gateway never
	// delivered separately. Use its inline text, never the replier's words.
	if m.parent != "" {
		err := db.QueryRowContext(ctx, `SELECT quoted_text FROM messages
 WHERE app=? AND scope=? AND parent_idx=? AND quoted_text<>'' ORDER BY rowid DESC LIMIT 1`,
			db.app, m.scope(), m.parent).Scan(&p.text)
		if err == nil {
			p.id = m.parent
			return p, nil
		}
		if !errors.Is(err, sql.ErrNoRows) {
			return message{}, err
		}
	}
	return message{}, nil
}

// Follow only the referenced thread. Never substitute an unrelated recent
// group message for a missing quote, or override an inline quote with old text.
func (db *chatDB) resolve(ctx context.Context, m *message, limit int) error {
	if !m.quoted || m.quote != "" {
		return nil
	}
	seen := map[string]bool{m.id: true}
	current := *m
	for depth := 0; depth <= limit; depth++ {
		if current.quote != "" {
			m.ancestors = append(m.ancestors, knowledge.Truncate(current.quote, 500))
			break
		}
		p, err := db.parent(ctx, current)
		if err != nil {
			return err
		}
		if p.id == "" || seen[p.id] {
			break
		}
		seen[p.id] = true
		if depth == 0 {
			m.quote = p.text
		} else {
			m.ancestors = append(m.ancestors, knowledge.Truncate(p.text, 500))
		}
		current = p
	}
	return nil
}
