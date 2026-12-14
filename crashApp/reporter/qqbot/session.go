package main

import (
	"agent"
	"context"
	"log/slog"
	"sync"
	"time"
)

type conversation struct{ group, user string }
type message struct {
	conversation
	id, text                string
	index, parent, parentID string
	recordOnly, quoted      bool
	quote                   string
	ancestors               []string
}

type messageKey struct{ scope, id string }

type session struct {
	history []agent.Turn
	expires time.Time
	tail    chan struct{}
}

type dispatcher struct {
	verbose  bool
	cfg      sessionConfig
	records  *chatDB
	answer   func(context.Context, []agent.Turn, message) (outbound, error)
	send     func(context.Context, message, outbound) error
	workers  chan struct{}
	mu       sync.Mutex
	sessions map[conversation]*session
	seen     map[messageKey]time.Time
	tasks    sync.WaitGroup
	pending  int
}

func newDispatcher(cfg sessionConfig, a *assistant, send func(context.Context, message, outbound) error) *dispatcher {
	return &dispatcher{cfg: cfg, answer: a.answer, send: send, workers: make(chan struct{}, 4),
		sessions: make(map[conversation]*session), seen: make(map[messageKey]time.Time)}
}

// Link tasks in arrival order. Waiting for a previous turn never occupies a worker.
func (d *dispatcher) submit(ctx context.Context, m message) {
	d.mu.Lock()
	defer d.mu.Unlock()
	now := time.Now()
	if ctx.Err() != nil {
		return
	}
	if d.verbose {
		ctx = context.WithValue(ctx, traceKey{}, m.id)
		trace(ctx, "received group=%t quoted=%t inline=%t record_only=%t", m.group != "", m.quoted, m.quote != "", m.recordOnly)
	}
	// Persist before the next WebSocket event can refer to this message.
	if d.records != nil {
		if err := d.records.save(ctx, m, false); err != nil {
			slog.Error("record QQ message", "error", err)
		}
	}
	key := messageKey{m.scope(), m.id}
	if m.recordOnly || now.Before(d.seen[key]) {
		trace(ctx, "skip record_only=%t duplicate=%t", m.recordOnly, now.Before(d.seen[key]))
		return
	}
	if d.pending >= 128 {
		slog.Warn("QQ message queue full")
		return
	}
	d.seen[key] = now.Add(10 * time.Minute)
	if m.text == "/help" {
		trace(ctx, "help")
		d.pending++
		d.tasks.Go(func() {
			defer func() { d.mu.Lock(); d.pending--; d.mu.Unlock() }()
			task, cancel := context.WithTimeout(ctx, 10*time.Second)
			defer cancel()
			if err := d.send(task, m, outbound{text: helpText}); err != nil {
				slog.Error("QQ help failed", "error", err)
			}
		})
		return
	}
	s := d.sessions[m.conversation]
	if s == nil {
		s = &session{}
		d.sessions[m.conversation] = s
	}
	previous, done := s.tail, make(chan struct{})
	s.tail = done
	d.pending++
	d.tasks.Go(func() {
		defer func() {
			d.mu.Lock()
			defer d.mu.Unlock()
			close(done)
			d.pending--
			if s.tail == done {
				s.tail = nil
				if !time.Now().Before(s.expires) {
					delete(d.sessions, m.conversation)
				}
			}
		}()
		// Do not break the ordering chain when a queued task expires.
		if previous != nil {
			<-previous
		}
		task, cancel := context.WithDeadline(ctx, now.Add(120*time.Second))
		defer cancel()
		select {
		case d.workers <- struct{}{}:
			defer func() { <-d.workers }()
		case <-task.Done():
			return
		}
		if task.Err() != nil {
			return
		}
		if !time.Now().Before(s.expires) {
			s.history = nil
		}
		if m.quoted && m.quote == "" && d.records != nil {
			if err := d.records.resolve(task, &m, d.cfg.HistoryLimit); err != nil {
				slog.Error("resolve QQ quote", "error", err)
			}
		}
		trace(task, "context history=%d quote_found=%t ancestors=%d queued_for=%s", len(s.history), m.quote != "", len(m.ancestors), time.Since(now))
		if m.quoted && m.quote == "" {
			if err := d.send(task, m, outbound{text: missingQuote}); err != nil {
				slog.Error("QQ quote notice failed", "error", err)
			}
			return
		}
		answer, err := d.answer(task, s.history, m)
		if err != nil {
			trace(task, "assistant failed elapsed=%s", time.Since(now))
			slog.Error("QQ assistant failed", "error", err)
		}
		if answer.notice && ctx.Err() == nil {
			// The judge may have exhausted the task deadline.
			notify, stop := context.WithTimeout(ctx, 5*time.Second)
			defer stop()
			if sendErr := d.send(notify, m, answer); sendErr != nil {
				slog.Error("QQ notice failed", "error", sendErr)
			}
			return
		}
		if err != nil || answer.text == "" || task.Err() != nil {
			trace(task, "no reply elapsed=%s error=%v", time.Since(now), task.Err())
			if m.group == "" && ctx.Err() == nil {
				// The AI deadline may have passed. Keep shutdown cancellation.
				notify, stop := context.WithTimeout(ctx, 5*time.Second)
				defer stop()
				if err := d.send(notify, m, outbound{cancelInput: true}); err != nil {
					slog.Warn("QQ cancel input failed", "error", err)
				} else {
					trace(ctx, "cancel input sent")
				}
			}
			return
		}
		if err := d.send(task, m, answer); err != nil {
			slog.Error("QQ reply failed", "error", err)
			return
		}
		trace(task, "reply sent elapsed=%s", time.Since(now))
		s.history = append(s.history, agent.Turn{Question: m.question(), Answer: answer.text})
		if len(s.history) > d.cfg.MaxTurns {
			s.history[0] = agent.Turn{}
			s.history = s.history[1:]
		}
		s.expires = time.Now().Add(time.Duration(d.cfg.ExpireMinutes) * time.Minute)
	})
}

func (d *dispatcher) cleanup(now time.Time) {
	if d.records != nil {
		if err := d.records.prune(now); err != nil {
			slog.Error("prune chat database", "error", err)
		}
	}
	d.mu.Lock()
	defer d.mu.Unlock()
	for id, until := range d.seen {
		if !now.Before(until) {
			delete(d.seen, id)
		}
	}
	for key, s := range d.sessions {
		if s.tail == nil && !now.Before(s.expires) {
			delete(d.sessions, key)
		}
	}
}

func (d *dispatcher) wait() {
	// Synchronize with any submission already in progress when the context was canceled.
	d.mu.Lock()
	d.mu.Unlock()
	d.tasks.Wait()
}
