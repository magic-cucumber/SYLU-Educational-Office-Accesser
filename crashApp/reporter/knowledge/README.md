# Knowledge

indexer、agent、server 和 qqbot 共用的 Go 库，提供文档解析、SQLite 建库、模型 API 调用和检索。通过工作区或调用方的 `replace knowledge => ../knowledge` 引入，无独立可执行程序或配置文件。

## 接口

| 接口 | 用途 |
|---|---|
| `LoadDocuments(root, baseURL)` | 解析 Markdown，返回章节和切片 |
| `NewModelClient(ModelConfig)` | 创建模型 HTTP 客户端 |
| `ModelClient.Embed(ctx, input)` | 调用 `/embeddings`，返回向量 |
| `ModelClient.Rerank(ctx, query, documents, topN)` | 调用 `/rerank`，返回文档索引和相关性分数 |
| `Build(ctx, path, sections, chunks, embedding)` | 复用未变化切片的向量，生成完整数据库 |
| `Open(path, model)` | 只读打开数据库，校验存储格式和 Embedding 模型 |
| `NewSearcher(database, embedding, reranker)` | 创建检索实例 |
| `Searcher.Search(ctx, query)` | 混合检索，返回章节 ID、标题、源文件和证据片段 |
| `Searcher.Section(ctx, id)` / `Database.Section(ctx, id)` | 读取完整章节及引用、相邻和关联章节信息 |
| `Database.Close()` | 释放数据库连接，由调用方负责执行 |

`ModelConfig` 包含 `HTTPBase`、`APIKey`、`ModelName`；调用方可通过 `Check()` 校验。配置读取和日志输出目的地由调用方决定。

## 数据组织

- `Section`：章节正文、标题层级、源文件路径、完整引用 URL，以及前后章节和文内链接指向的章节 ID。
- `Chunk`：章节中的检索切片，用标题上下文和正文生成向量。
- SQLite：保存模型、维度和格式版本，以及章节、切片、向量、FTS 关键词索引。

Markdown 按标题层级组织章节，按语法块切片，目标约 1200 字符；单个列表或代码块可超过该长度。图片保留文字说明，不执行 OCR。引用 URL 按 VitePress 的章节锚点规则生成，普通文档使用 `.html` 后缀，首页使用目录路径。

建库通过临时文件生成完整 SQLite，关闭连接后替换目标文件。成功产物为单个文件；只有模型与存储格式一致时才复用已有向量。

## 检索流程

```text
查询 Embedding
  → sqlite-vec 向量召回 + FTS 关键词召回
  → RRF 合并
  → 远程 Rerank
  → 按章节去重，返回证据片段
```

关键词索引使用中文字符、二元组和其他语言单词。当前两路各召回 24 条，合并后保留 24 条候选，最终最多返回 6 个章节；片段最多 1600 字符。需要更多上下文时由调用方继续读取章节。

查询向量的维度须与数据库一致。数据库依赖 `modernc.org/sqlite` 和其无 CGO 的 sqlite-vec 扩展，可随调用方编译进同一个 Go 进程。

建库命令见 [indexer](../indexer/README.md)，HTTP 服务配置及工单协议见 [server](../server/README.md)。
