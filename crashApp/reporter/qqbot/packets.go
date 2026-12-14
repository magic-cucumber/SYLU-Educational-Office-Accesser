package main

import (
	"encoding/json"
	"io"
	"log"
	"net/http"
	"strings"

	botlog "github.com/tencent-connect/botgo/log"
	"github.com/tencent-connect/botgo/openapi"
)

// Only relay packet records from botgo v0.2.1. Other SDK debug statements
// can include the entire access token object, even outside a JSON packet.
type sdkLogger struct {
	botlog.Logger
	packets *log.Logger
}

func configureLogging(show bool) {
	l := sdkLogger{Logger: botlog.DefaultLogger}
	if show {
		l.packets = log.Default()
		openapi.RegisterReqFilter("qqbot-packets", l.request)
	}
	botlog.DefaultLogger = l
}

func (l sdkLogger) Debug(...any) {}
func (l sdkLogger) Info(...any)  {}

func (l sdkLogger) Debugf(format string, args ...any) {
	if l.packets == nil || len(args) != 2 {
		return
	}
	switch format {
	case "retrieve access token URL:%v req:%v":
		l.packets.Printf("[QQ AUTH OUT] POST %v %s", args[0], packetBody(args[1]))
	case "access token:%v traceID:%v":
		l.packets.Printf("[QQ AUTH IN] traceID=%v %s", args[1], packetBody(args[0]))
	}
}

func (l sdkLogger) Infof(format string, args ...any) {
	if l.packets == nil {
		return
	}
	switch format {
	case "%s write %s message, %v", "%s receive %s message, %s":
		if len(args) != 3 {
			return
		}
		dir := "IN"
		if strings.Contains(format, " write ") {
			dir = "OUT"
		}
		l.packets.Printf("[QQ WS %s] %v %s", dir, args[1], packetBody(args[2]))
	case "%v":
		// botgo's respInfo combines the request JSON and response. Decode one
		// JSON value so a literal ", resp: " in chat text cannot split the packet.
		if len(args) != 1 {
			return
		}
		line, ok := args[0].(string)
		if !ok || !strings.HasPrefix(line, "[OPENAPI]") {
			return
		}
		meta, rest, ok := strings.Cut(strings.TrimPrefix(line, "[OPENAPI]"), " req: ")
		if !ok {
			return
		}
		dec := json.NewDecoder(strings.NewReader(rest))
		var request json.RawMessage
		if dec.Decode(&request) != nil {
			return
		}
		body, ok := strings.CutPrefix(rest[dec.InputOffset():], ", resp: ")
		if ok {
			l.packets.Printf("[QQ HTTP IN] %s %s", meta, packetBody(body))
		}
	}
}

// Read a copy before transmission so a failed request is visible too.
// Never log authorization headers or consume the actual request body.
func (l sdkLogger) request(req *http.Request, _ *http.Response) error {
	body := ""
	if req.GetBody != nil {
		copyBody, err := req.GetBody()
		if err != nil {
			body = "[unavailable]"
		} else if copyBody != nil {
			defer copyBody.Close()
			b, err := io.ReadAll(copyBody)
			if err != nil {
				body = "[unavailable]"
			} else {
				body = packetBody(string(b))
			}
		}
	}
	l.packets.Printf("[QQ HTTP OUT] %s %s %s", req.Method, req.URL.Redacted(), body)
	return nil
}

func packetBody(value any) string {
	raw, ok := value.(string)
	if !ok || raw == "" {
		return ""
	}
	dec := json.NewDecoder(strings.NewReader(raw))
	dec.UseNumber()
	var data any
	if dec.Decode(&data) != nil || dec.Decode(new(any)) != io.EOF {
		return "[invalid JSON omitted]"
	}
	if !maskSecrets(data) {
		return raw
	}
	b, _ := json.Marshal(data)
	return string(b)
}

func maskSecrets(value any) bool {
	changed := false
	switch obj := value.(type) {
	case map[string]any:
		for k, v := range obj {
			switch strings.ToLower(k) {
			case "token", "access_token", "refresh_token", "clientsecret", "client_secret", "appsecret", "app_secret", "authorization", "api_key", "session_id":
				obj[k] = "***"
				changed = true
			default:
				if maskSecrets(v) {
					changed = true
				}
			}
		}
	case []any:
		for _, v := range obj {
			if maskSecrets(v) {
				changed = true
			}
		}
	}
	return changed
}
