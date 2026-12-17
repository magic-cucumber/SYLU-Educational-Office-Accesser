package knowledge

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"
	"time"
)

type ModelConfig struct {
	HTTPClient *http.Client `kong:"-" json:"-"`
	HTTPBase   string       `name:"http-base" help:"API base URL including /v1"`
	APIKey     string       `name:"api-key" help:"API key"`
	ModelName  string       `name:"model-name" help:"model name"`
}

func (c ModelConfig) Check() error {
	u, err := url.Parse(c.HTTPBase)
	if err != nil || u.Host == "" || (u.Scheme != "https" && u.Scheme != "http") {
		return fmt.Errorf("http-base must be an HTTP(S) URL")
	}
	if c.APIKey == "" || c.ModelName == "" {
		return fmt.Errorf("api-key and model-name are required")
	}
	return nil
}

type ModelClient struct {
	config ModelConfig
	http   *http.Client
}

func NewModelClient(config ModelConfig) *ModelClient {
	client := config.HTTPClient
	if client == nil {
		client = &http.Client{Timeout: 60 * time.Second}
	}
	return &ModelClient{config: config, http: client}
}

func (c *ModelClient) Embed(ctx context.Context, input []string) ([][]float32, error) {
	var result struct {
		Data []struct {
			Index     int       `json:"index"`
			Embedding []float32 `json:"embedding"`
		} `json:"data"`
	}
	err := c.post(ctx, "/embeddings", map[string]any{
		"model": c.config.ModelName, "input": input, "encoding_format": "float",
	}, &result)
	if err != nil {
		return nil, err
	}
	if len(result.Data) != len(input) {
		return nil, fmt.Errorf("embeddings: got %d vectors for %d inputs", len(result.Data), len(input))
	}
	vectors := make([][]float32, len(input))
	for _, item := range result.Data {
		if item.Index < 0 || item.Index >= len(input) || len(item.Embedding) == 0 || vectors[item.Index] != nil {
			return nil, fmt.Errorf("embeddings: invalid vector index or empty vector")
		}
		vectors[item.Index] = item.Embedding
	}
	return vectors, nil
}

type Rank struct {
	Index int     `json:"index"`
	Score float64 `json:"relevance_score"`
}

func (c *ModelClient) Rerank(ctx context.Context, query string, documents []string, topN int) ([]Rank, error) {
	var result struct {
		Results []Rank `json:"results"`
	}
	err := c.post(ctx, "/rerank", map[string]any{
		"model": c.config.ModelName, "query": query, "documents": documents,
		"top_n": topN, "return_documents": false,
	}, &result)
	if err != nil {
		return nil, err
	}
	if len(result.Results) == 0 {
		return nil, fmt.Errorf("rerank: empty response")
	}
	seen := make(map[int]bool)
	for _, rank := range result.Results {
		if rank.Index < 0 || rank.Index >= len(documents) || seen[rank.Index] {
			return nil, fmt.Errorf("rerank: invalid document index")
		}
		seen[rank.Index] = true
	}
	return result.Results, nil
}

func (c *ModelClient) post(ctx context.Context, endpoint string, input, output any) error {
	body, err := json.Marshal(input)
	if err != nil {
		return err
	}
	request, err := http.NewRequestWithContext(ctx, http.MethodPost, strings.TrimRight(c.config.HTTPBase, "/")+endpoint, bytes.NewReader(body))
	if err != nil {
		return err
	}
	request.Header.Set("Authorization", "Bearer "+c.config.APIKey)
	request.Header.Set("Content-Type", "application/json")
	response, err := c.http.Do(request)
	if err != nil {
		return fmt.Errorf("%s request failed: %w", endpoint, err)
	}
	defer response.Body.Close()
	if response.StatusCode < 200 || response.StatusCode >= 300 {
		return fmt.Errorf("%s: HTTP %d (trace %s)", endpoint, response.StatusCode, response.Header.Get("x-siliconcloud-trace-id"))
	}
	if err := json.NewDecoder(io.LimitReader(response.Body, 32<<20)).Decode(output); err != nil {
		return fmt.Errorf("%s response: %w", endpoint, err)
	}
	return nil
}
