# QQ 文档问答机器人

使用 [botgo v0.2.1](https://github.com/tencent-connect/botgo) 主动连接 QQ WebSocket 网关。需要现有机器人具备 WebSocket 权限及群聊 @、私聊事件权限。腾讯已停止维护该接入方式。本程序不启用 Webhook，无需开放入站端口，也无需启动 server。

## 启动

在 `lib/crash-reporter/server/qqbot` 下复制 [config.example.toml](config.example.toml) 为 `config.toml`，替换示例值并指定 indexer 生成的数据库。相对路径以进程工作目录为准。

```shell
go build -trimpath -buildvcs=false -ldflags="-s -w" -o ../build/ .
../build/qqbot -c ./config.toml
```

Windows 可执行文件名为 `qqbot.exe`。`-c` 等价于 `--config-file`。命令行参数可覆盖 TOML，如 `--session-max-turns=3`。使用 `--help` 查看所有参数。

| 配置 | 用途 |
| --- | --- |
| `qqbot.app-id`、`qqbot.app-secret` | QQ 开放平台的应用 ID 和密钥，均为字符串 |
| `qqbot.verbose` | 默认 `false`。设为 `true` 后向标准错误输出 QQ WebSocket 收发包（含心跳）、令牌请求及响应、OpenAPI 请求及响应、Judge / Chat / Embedding / Rerank 请求与响应、消息处理阶段和耗时。模型请求按 msg_id 关联，单个请求或响应最多记录 32 MiB。鉴权字段脱敏，日志含提示词、聊天正文、引用、文档片段、向量、OpenID 和附件地址，排查后建议关闭。 |
| `session.max-turns` | 每个会话保留的成功问答轮数，默认 5 |
| `session.expire-minutes` | 距离上次成功回复的有效分钟数，默认 30 |
| `session.chat-db` | 聊天记录 SQLite 文件，默认 `./chat.sqlite`，自动创建，须与文档库分开 |
| `session.history-limit` | 从数据库找回原文后，最多额外追溯的上文条数，默认 10，范围 0～100，0 仅取父消息 |
| `ai.database-path` | 只读 SQLite 文件，默认 `./knowledge.sqlite` |
| `ai.judge` | 单次检索后判断是否回复并补全追问，需支持 `response_format={"type":"json_object"}` |
| `ai.chat` | 多轮检索和回答，需同时支持工具调用和 `response_format={"type":"json_object"}`。最终回复 JSON 解析失败时重新检索并生成一次 |
| `ai.retrieval` | Embedding，使用与建库相同的模型 |
| `ai.rerank` | 检索结果重排序 |

四组模型均需配置 `http-base`、`api-key`、`model-name`。地址包含 API 版本前缀，程序分别追加 `/chat/completions`、`/embeddings` 或 `/rerank`。消息、历史问答和文档片段会按处理阶段发送给所配置的模型服务。

## QQ 使用方式

- 私聊直接提问，或在群里 @机器人 提问。例如「怎么导入课表？」
- 回复某人的消息并 @机器人，输入「核实一下」「这个说法对吗」等，核实原文中的说法。
- 回复某人的问题并 @机器人，输入「解答一下」等，帮对方提问。
- 私聊发送 `/help`，群里发送「@机器人 /help」查看用法。帮助为固定文本，不调用模型，不计入问答轮数。

## 引用和历史

- 优先使用 QQ 事件 `msg_elements` 中的引用原文。原文缺失时，按引用索引或消息 ID 从同一机器人、同一群或私聊的记录中找回父消息，并沿引用链追溯上文。不会使用群里最近一条无关消息替代原文。
- 仅处理文字。无法找回被引用的文本时提示用户粘贴原文。主动发送权限不提供群历史读取能力。只有网关实际推送普通群消息时，机器人才能记录未 @ 的消息，未 @ 的群消息不触发回答。
- 聊天库以明文保存收到的文本、引用、消息标识、发送者、时间和有消息 ID 的机器人回复。启动时和每分钟清理超过 7 天的记录。请限制文件访问权限。会话过期和进程重启不会清空聊天库。
- 内存问答按私聊用户或群与用户组合隔离。仅成功发送的 AI 问答进入历史。重启清空内存历史和去重记录。

## 消息处理

- 按会话范围和消息 ID 去重 10 分钟。Judge 进行一次检索，引用请求的检索词包含原文。根据请求、上下文和文档片段区分普通提问、核实、解答与忽略。无关内容静默处理。
- Chat 独立调用 `search_docs`、`read_doc_section`，最多 12 步。私聊和群聊的最终回答使用自定义 Markdown，正文后空一行，按引用顺序列出知识库章节链接，相同链接仅显示一次。会话历史和引用记录只保留回答正文。
- Judge 和 Chat 各自失败后最多重试 20 次，仍受整条问答的 120 秒时限约束。代码围栏包裹的 JSON 会触发重试。Judge 复用初次检索结果，Chat 每次重新检索。
- Judge 失败后回复“这个问题我没法回答，您可以换一个问题吗？”。Chat 返回无有效引用的回答时直接回复“这个问题我不知道该怎么回答，您可以换一种问法吗？”。两条提示均不加入 AI 问答历史。
- 私聊中，Judge 判定忽略、初次检索无结果或失败、Chat 请求失败或超时且无回复时，发送 `msg_type=6`、`input_notify.input_type=2` 请求取消输入气泡。该通知不写入聊天记录，也不重试为主动消息。
- 同一会话的问答串行执行，全局最多 4 个并行问答，含排队最多接纳 128 条，超出时丢弃并记录警告。每条问答从入队起限时 120 秒。
- 默认被动回复。仅当 QQ 明确返回 HTTP 400 且提示回复的 msg_id 已过期时，向原会话主动补发一次。网络超时、权限错误等情况不补发。
- SDK 负责刷新令牌、心跳及断线重连。若获取网关失败，请检查应用配置、出口 IP 白名单及 WebSocket 权限。
