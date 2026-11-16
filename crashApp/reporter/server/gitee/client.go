package gitee

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strconv"
	"time"
)

const repository = "sylu-educational-office-accesser"

type Client struct {
	token   string
	baseURL string
	http    *http.Client
}

func NewClient(token string) *Client {
	return &Client{token: token, baseURL: "https://gitee.com/api/v5", http: &http.Client{Timeout: 15 * time.Second}}
}

type Issue struct {
	Number  string `json:"number"`
	HTMLURL string `json:"html_url"`
}

func (c *Client) CreateIssue(ctx context.Context, body string) (Issue, error) {
	var issue Issue
	err := c.request(ctx, http.MethodPost, "/repos/kagg886/issues", map[string]string{
		"repo": repository, "title": "SYLU - EOA 软件反馈", "body": body,
	}, &issue)
	if err != nil {
		return Issue{}, err
	}
	if issue.HTMLURL == "" || issue.Number == "" {
		return Issue{}, fmt.Errorf("Gitee returned an invalid issue response")
	}
	return issue, nil
}

func (c *Client) CreateComment(ctx context.Context, number, body string) (int64, error) {
	var comment struct {
		ID int64 `json:"id"`
	}
	err := c.request(ctx, http.MethodPost, "/repos/kagg886/"+repository+"/issues/"+url.PathEscape(number)+"/comments", map[string]string{"body": body}, &comment)
	if err != nil {
		return 0, err
	}
	if comment.ID <= 0 {
		return 0, fmt.Errorf("Gitee returned an invalid comment ID")
	}
	return comment.ID, nil
}

func (c *Client) UpdateComment(ctx context.Context, id int64, body string) error {
	return c.request(ctx, http.MethodPatch, "/repos/kagg886/"+repository+"/issues/comments/"+strconv.FormatInt(id, 10), map[string]string{"body": body}, nil)
}

func (c *Client) request(ctx context.Context, method, path string, input map[string]string, output any) error {
	body, err := json.Marshal(input)
	if err != nil {
		return err
	}
	request, err := http.NewRequestWithContext(ctx, method, c.baseURL+path, bytes.NewReader(body))
	if err != nil {
		return err
	}
	request.Header.Set("Accept", "application/json")
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Authorization", "Bearer "+c.token)
	response, err := c.http.Do(request)
	if err != nil {
		return fmt.Errorf("Gitee %s %s: %w", method, path, err)
	}
	defer response.Body.Close()
	if response.StatusCode < 200 || response.StatusCode >= 300 {
		var failure struct {
			Message string `json:"message"`
		}
		_ = json.NewDecoder(io.LimitReader(response.Body, 4096)).Decode(&failure)
		return fmt.Errorf("Gitee %s %s: HTTP %d %s", method, path, response.StatusCode, failure.Message)
	}
	if output == nil {
		return nil
	}
	if err := json.NewDecoder(io.LimitReader(response.Body, 1<<20)).Decode(output); err != nil {
		return fmt.Errorf("Gitee %s %s response: %w", method, path, err)
	}
	return nil
}
