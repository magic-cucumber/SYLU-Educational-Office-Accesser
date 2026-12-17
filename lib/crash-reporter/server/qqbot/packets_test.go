package main

import (
	"bytes"
	"io"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestVerboseConfig(t *testing.T) {
	sample, err := os.ReadFile("config.example.toml")
	if err != nil {
		t.Fatal(err)
	}
	for _, value := range []string{"", "verbose = false", "verbose = true"} {
		path := filepath.Join(t.TempDir(), "config.qqbot.toml")
		if err := os.WriteFile(path, bytes.Replace(sample, []byte("verbose = false"), []byte(value), 1), 0600); err != nil {
			t.Fatal(err)
		}
		c, err := parseConfig([]string{"-c", path})
		if err != nil || c.QQBot.Verbose != (value == "verbose = true") {
			t.Fatalf("%s: enabled=%v err=%v", value, c.QQBot.Verbose, err)
		}
	}
}

func TestPacketLogging(t *testing.T) {
	var buf bytes.Buffer
	l := sdkLogger{}
	const receive = "%s receive %s message, %s"
	const event = `{"op":0,"d":{"id":1234567890123456789,"msg_elements":[{"content":"原文 100%"}]}}`
	l.Infof(receive, nil, "Event", event)
	l.Debugf("access token:%v traceID:%v", `{"access_token":"hidden"}`, "id")
	if buf.Len() != 0 {
		t.Fatal("unexpected packet")
	}
	l.packets = log.New(&buf, "", 0)
	l.Infof(receive, nil, "Event", event)
	l.Infof("%s write %s message, %v", nil, "Identity", `{"op":2,"d":{"token":"hidden","session_id":"hidden","intents":33554432}}`)
	l.Infof(receive, nil, "HeartbeatAck", `{"op":11}`)
	l.Debugf("token:%+v ", "hidden")
	l.Debugf("retrieve access token URL:%v req:%v", "https://example.org", `{"clientSecret":"hidden","appId":"123"}`)
	l.Debugf("access token:%v traceID:%v", `{"access_token":"hidden","expires_in":"7200"}`, "id")
	const body = `{"content":"回答, resp: 100%","msg_id":"id1"}`
	req, err := http.NewRequest("POST", "https://example.org/messages", strings.NewReader(body))
	if err != nil {
		t.Fatal(err)
	}
	req.Header.Set("Authorization", "hidden")
	if err = l.request(req, nil); err != nil {
		t.Fatal(err)
	}
	original, err := io.ReadAll(req.Body)
	if err != nil || string(original) != body {
		t.Fatal("request modified")
	}
	l.Infof("%v", `[OPENAPI]POST https://example.org/messages, traceID:abcd, status:200 OK, elapsed:1ms req: `+body+`, resp: {"id":"sent"}`)
	got := buf.String()
	for _, want := range []string{"[QQ WS IN] Event " + event, "[QQ WS OUT] Identity", "HeartbeatAck", "[QQ AUTH OUT]", "[QQ AUTH IN]", "[QQ HTTP OUT]", body, "[QQ HTTP IN]", `{"id":"sent"}`, "33554432", "7200"} {
		if !strings.Contains(got, want) {
			t.Errorf("missing %s in %s", want, got)
		}
	}
	if strings.Contains(got, "hidden") || strings.Count(got, body) != 1 {
		t.Fatal("credential leaked or request logged twice")
	}
}
