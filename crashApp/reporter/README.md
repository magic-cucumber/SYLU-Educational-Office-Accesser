# Reporter

Go 1.26+ 工作区，集中管理反馈服务、文档建库工具及共享检索代码。

```text
crashApp/reporter/
├── go.work
├── knowledge/          # 共享文档解析、SQLite 向量库与检索
├── indexer/            # 本地建库命令，依赖 knowledge
└── server/             # HTTP 反馈服务与 AI Agent，依赖 knowledge
```

三个模块保留独立 `go.mod`；工作区通过 `go.work` 关联，子模块的本地 `replace` 支持单独构建。

## Release 构建

在本目录执行，生成当前平台的两个可执行程序：

```shell
go build -trimpath -buildvcs=false -ldflags="-s -w" -o ./build/ ./server ./indexer
```

交叉编译时设置 `CGO_ENABLED=0`、`GOOS` 和 `GOARCH`，输出目录可按目标平台区分。`knowledge` 作为共享库随两个程序一起编译。

## 使用

- [knowledge：共享数据结构与检索接口](knowledge/README.md)
- [indexer：本地文档建库](indexer/README.md)
- [server：运行配置与 HTTP 协议](server/README.md)

先使用 indexer 根据 `docs/doc/` 生成 SQLite，再将数据库与 server 部署到服务器。两个程序共享 knowledge；建库专属配置留在本地，对话、重排序和运行时 Embedding 服务由 server 配置。

运行时相对路径以当前工作目录为准，分别按各模块说明在 `indexer/` 或 `server/` 中启动。

本地配置、测试凭据、数据库、日志和构建产物均由 `.gitignore` 排除。
