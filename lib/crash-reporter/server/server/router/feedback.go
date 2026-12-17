package router

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"strings"
	"time"

	"github.com/gin-gonic/gin"
)

type feedbackRequest struct {
	Content string `json:"content"`
	Token   string `json:"token"`
	System  string `json:"system"`
	Version string `json:"version"`
}

func createFeedback(c *gin.Context) {
	config := commandLineConfigFrom(c)
	extra := commandLineConfigExtraFrom(c)
	var request feedbackRequest
	if err := c.ShouldBindJSON(&request); err != nil {
		fail(c, http.StatusBadRequest, errors.New("invalid JSON payload"))
		return
	}
	if strings.TrimSpace(request.Content) == "" {
		fail(c, http.StatusBadRequest, errors.New("content is required"))
		return
	}
	if strings.TrimSpace(request.Token) == "" {
		fail(c, http.StatusBadRequest, errors.New("token is required"))
		return
	}
	_, deviceID, ok := extra.Reports.ConsumeFeedbackToken(request.Token)
	if !ok {
		fail(c, http.StatusBadRequest, errors.New("token is invalid, expired, or already used"))
		return
	}
	body := fmt.Sprintf("# 账户匿名ID `%s`\n# 系统版本\n%s\n# 运行平台\n%s\n# 反馈内容\n%s",
		deviceID, request.Version, request.System, request.Content)
	issue, err := extra.Gitee.CreateIssue(c.Request.Context(), body)
	if err != nil {
		slog.Error("feedback issue creation failed", "error", err)
		fail(c, http.StatusBadGateway, errors.New("failed to create Gitee issue"))
		return
	}
	if extra.Engine != nil {
		// 工单已创建，即使客户端断开连接也应完成 loading 评论。
		ctx, cancel := context.WithTimeout(context.WithoutCancel(c.Request.Context()), 15*time.Second)
		commentID, err := extra.Gitee.CreateComment(ctx, issue.Number, config.AI.LoadingMessage)
		cancel()
		if err != nil {
			slog.Error("AI loading comment creation failed", "issue", issue.Number, "error", err)
		} else {
			message := fmt.Sprintf("应用版本：%s\n运行平台：%s\n反馈内容：\n%s", request.Version, request.System, request.Content)
			extra.Engine.Generate(commentID, message)
		}
	}
	succeed(c, issue.HTMLURL)
}
