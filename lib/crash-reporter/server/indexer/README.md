# 文档索引工具

读取 Markdown，通过远程 Embedding 服务生成单个 SQLite 文档库。

## 运行

在本目录复制 [config.example.toml](config.example.toml) 为 `config.toml`，填写文档站根地址和 Embedding Key：

```shell
indexer --config-file ./config.toml
```

也可在源码目录执行 `go run . --config-file ./config.toml`。Release 构建见[工作区说明](../README.md)。所有相对路径以当前工作目录为准。

## 配置

| 参数／TOML 键 | 默认值 | 说明 |
|---|---|---|
| `--config-file` | 无 | TOML 配置文件；命令行参数覆盖文件中的同名配置 |
| `--source-dir` / `source-dir` | `../../../../docs/doc` | Markdown 文档目录 |
| `--output` / `output` | `./knowledge.sqlite` | SQLite 输出文件 |
| `--docs-base-url` / `docs-base-url` | 无，必填 | 文档站公开根地址，用于生成引用链接 |
| `--log-file` / `log-file` | 无 | 追加 JSON 日志的文件；未配置时输出到 stderr |

`[retrieval]` 配置用于建库的 Embedding 服务：

| 字段 | 说明 |
|---|---|
| `http-base` | 包含 `/v1` 的 HTTP 基地址，工具调用其 `/embeddings` 接口 |
| `api-key` | API Key |
| `model-name` | Embedding 模型名称，如 `BAAI/bge-m3` |

三项均为必填，命令行对应 `--retrieval-http-base`、`--retrieval-api-key`、`--retrieval-model-name`。

## 产物与更新

产物仅为 `knowledge.sqlite`，包含正文、章节关系、向量、关键词索引和完整引用链接，无需上传 Markdown 或其他索引文件。普通页面使用 `.html#章节锚点`，`index.md` 映射为目录首页。

重复运行时，复用同一模型、同一索引格式下未变化切片的向量。工具先写临时数据库，成功后替换输出文件；失败不会替换旧数据库。写入结束后关闭连接，不依赖 WAL 文件。

将数据库上传至服务器，按 [server 配置说明](../server/README.md#ai-配置)设置 `ai.database-path`。建库和运行时的 Embedding 模型必须一致；更换模型或向量维度后应重新建库。

Windows 上覆盖正在被服务打开的同名数据库会失败。建库时应使用独立本地目录，或先停止占用文件的服务。

## 日志与输入限制

日志记录文件解析、章节和切片数量、向量复用数量、批次耗时及错误。API 错误包含 HTTP 状态和硅基流动 trace ID，不输出 Key。

切片目标约 1200 字符，单个列表或代码块保留完整结构。超出模型输入上限时，工具报告对应文档及 API 错误；图片仅保留文字说明，不做 OCR。解析、切片和存储接口见 [knowledge](../knowledge/README.md)。
