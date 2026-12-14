# Reporter

Go 1.26+ 工作区。每个模块使用独立的 `go.mod`，通过 `go.work` 和本地 `replace` 支持工作区及独立构建。

| 模块 | 用途 |
| --- | --- |
| [knowledge](knowledge/README.md) | 共享文档解析、SQLite 向量库与检索 |
| agent | 共享 Eino ReAct 对话、搜索、章节阅读与引用校验 |
| [indexer](indexer/README.md) | 本地建库命令 |
| [server](server/README.md) | HTTP 反馈服务和 Gitee 工单分析 |
| [qqbot](qqbot/README.md) | 独立的 QQ WebSocket 机器人 |

## Release 构建

在本目录执行，生成当前平台的三个可执行程序。

```shell
go build -trimpath -buildvcs=false -ldflags="-s -w" -o ./build/ ./server ./indexer ./qqbot
```

交叉编译时设置 `CGO_ENABLED=0`、`GOOS` 和 `GOARCH`，输出目录可按目标平台区分。

## 使用

先使用 indexer 根据 `docs/doc/` 生成 SQLite。server 开启 AI 时和 qqbot 均可只读使用该数据库，两者独立部署、独立配置模型。数据库更新后重启对应进程。

各程序的相对路径以当前工作目录为准。真实配置、测试凭据、数据库、日志和构建产物不要提交。

## 测试

```shell
go test ./agent/... ./knowledge/... ./indexer/... ./server/... ./qqbot/...
```
