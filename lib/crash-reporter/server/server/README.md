# Reporter Server

接收崩溃报告和用户反馈，为 Gitee 工单添加 AI 分析评论。

## 启动

部署 server 可执行文件、RSA 私钥和运行配置；启用 AI 时还需由 [indexer](../indexer/README.md) 生成的 SQLite 文件。

复制 [config.example.toml](config.example.toml) 为 `config.toml`，填写配置后启动：

```shell
server --config-file ./config.toml
```

所有相对路径以当前工作目录为准。Release 构建见[工作区说明](../README.md)。

## 启动参数

服务默认监听 `8080` 端口：

```text
server --config-file ./config.toml [--port 8080]
server --cert-path <RSA私钥PEM文件> --gitee-token <Gitee令牌> [--port 8080] [--save-dir ./output]
        [--black-list-file ./blacklist.txt] [--max-transport-size 5MB] [--debug-mode]
```

| 参数                     | 必填 | 默认值        | 说明                                         |
|------------------------|----|------------|--------------------------------------------|
| `--config-file`         | 否  | 无          | TOML 配置文件路径；命令行参数会覆盖文件中的同名配置                 |
| `--port`               | 否  | `8080`     | HTTP 监听端口，范围 `1-65535`                     |
| `--save-dir`           | 否  | `./output` | 解密后 ZIP 的保存目录                              |
| `--cert-path`          | 是  | 无          | 未加密的 RSA PKCS#1 或 PKCS#8 私钥 PEM 文件         |
| `--gitee-token`        | 是  | 无          | Gitee 个人访问令牌；启用 AI 评论时需包含 `notes` 权限           |
| `--black-list-file`    | 否  | `./blacklist.txt` | 黑名单文件，每行格式为 `匿名ID 封禁原因`                 |
| `--max-transport-size` | 否  | `5MB`      | 加密报告文件的最大大小；支持字节数以及 `KB/KiB/MB/MiB/GB/GiB` |
| `--debug-mode`         | 否  | `false`    | 每个请求额外延迟 3 秒                               |

配置文件使用 TOML，键名使用 kebab-case：

```toml
port = 8080
save-dir = "./output"
cert-path = "./private-key.pem"
gitee-token = "<GITEE_TOKEN>"
black-list-file = "./blacklist.txt"
max-transport-size = "5MB"
debug-mode = false
```

例如，以下命令会使用配置文件中的所有值，但将监听端口覆盖为 `9090`：

```text
server --config-file ./config.toml --port 9090
```

## AI 配置

完整 TOML 示例见 [config.example.toml](config.example.toml)。默认不启用 AI。

| TOML 键 | 默认值 | 说明 |
|---|---|---|
| `ai.enabled` | `false` | 是否启用工单 AI 分析 |
| `ai.database-path` | `./knowledge.sqlite` | 只读文档数据库 |
| `ai.loading-message` | `AI 正在分析，请稍候……` | 创建评论时的占位文本 |
| `ai.fallback-message` | `AI 分析暂时失败，请等待维护者处理。` | 分析失败时的评论文本 |

`ai.chat` 需同时支持工具调用和 `response_format={"type":"json_object"}`。最终回复 JSON 解析失败时，在原有超时内重新检索并生成一次。

`ai.chat`、`ai.rerank`、`ai.retrieval` 分别配置对话、重排序和 Embedding 服务。每组均使用以下三个必填字段：

| 字段 | 说明 |
|---|---|
| `http-base` | 包含 `/v1` 的 HTTP 基地址，不附加具体接口路径 |
| `api-key` | 该服务的 API Key |
| `model-name` | 模型名称 |

对话模型须支持 OpenAI tool calling；重排序使用 `/rerank`，Embedding 使用 `/embeddings`。运行时的 Embedding 模型及维度须与建库一致，否则需重新建库。

命令行使用对应前缀，例如 `--ai-enabled`、`--ai-database-path`、`--ai-chat-model-name`；命令行值覆盖 TOML。Prompt 和工具说明内置源码。

Gitee Token 需具备工单权限及 `notes` 权限。缺少 `notes` 时，评论接口会拒绝请求。服务日志记录评论 ID、检索耗时及 API 错误，不记录 Key 和反馈全文。

后台任务不持久化，进程异常终止可能留下 loading。正常退出时，服务先等待 HTTP 请求结束，再取消分析、尝试更新 fallback 并关闭数据库。更新数据库应停止服务后替换文件，再重新启动。

## 通用约定

- 以下路径均相对于服务地址，例如 `http://127.0.0.1:8080`。
- 成功和失败响应均为 JSON：

  ```json
  {
    "success": true,
    "message": null,
    "data": "..."
  }
  ```

- 失败时 `success` 为 `false`，`message` 包含原因，`data` 为 `null`。
- 仅 `POST /test` 使用 `first`、`second` 请求字段：

  ```json
  {
    "first": "payload",
    "second": "<Base64 编码的 RSA 密文>"
  }
  ```

- `first` 必须为 `payload`；`second` 必须是使用服务端 RSA 公钥加密后再进行标准 Base64 编码的密文。

## `POST /test`

用于测试客户端 RSA 公钥与服务端私钥是否匹配。

请求头：`Content-Type: application/json`

请求参数：

| 字段       | 类型     | 限制                                                  |
|----------|--------|-----------------------------------------------------|
| `first`  | string | 固定为 `payload`                                       |
| `second` | string | RSA PKCS#1 v1.5 密文；解密后的原文必须正好是 128 字节，再进行 Base64 编码 |

成功响应中的 `data` 是那 128 字节原文的 Base64 字符串：

```json
{
  "success": true,
  "message": null,
  "data": "<Base64 编码的 128 字节原文>"
}
```

## `PUT /report`

提交 RSA 加密的 AES 密钥及明文账户匿名 ID，申请上传或反馈 token。同一设备仍有未完成上传任务时，会返回该任务已有的 token。

请求头：`Content-Type: application/json`

请求参数：

| 字段       | 类型     | 限制                                                                |
|----------|--------|-------------------------------------------------------------------|
| `cipher` | string | RSA PKCS#1 v1.5 密文；解密后的原文必须正好是 32 字节 AES-256 RAW 密钥，再进行 Base64 编码 |
| `deviceId` | string | 账户匿名 ID；命中黑名单时返回 HTTP 200、`success: false` 和封禁原因 |

成功响应中的 `data` 是上传 token：

```json
{
  "success": true,
  "message": null,
  "data": "<一次性上传 token>"
}
```

token 有效期为 1 分钟。申请后应立即调用 `POST /report` 或 `POST /feedback`；同一设备的并发申请会复用 token。

黑名单文件不存在时，服务启动会自动创建。每行一个条目，例如：

```text
xxxxxxxx 大量发布无意义内容
```

## `POST /report`

上传使用上一步 AES-256 密钥加密的崩溃报告。

请求头：`Content-Type: multipart/form-data; boundary=<自动生成>`

表单参数：

| 字段      | 类型      | 限制                                                          |
|---------|---------|-------------------------------------------------------------|
| `token` | form 字段 | 必须是 `PUT /report` 返回的有效 token；同一 token 的并发或重复上传会等待或复用首次上传结果 |
| `file`  | 文件字段    | 必须且只能有一个，文件分片 `Content-Type` 必须为 `application/octet-stream` |

`file` 还必须满足：

- 文件名为 `<UUID>.bin`；支持 32 位十六进制 UUID，或带连字符的标准 UUID。
- 加密文件大小不得超过 `--max-transport-size`，默认 `5MB`。
- 文件内容格式为：`16 字节随机 IV + AES-256-CBC 密文`。
- AES 使用 PKCS#5/PKCS#7 填充；解密后的明文必须是有效 ZIP 文件。

服务端解密成功后，会以同一 UUID 命名并保存为 `<UUID>.zip`，保存位置由 `--save-dir` 决定。同一 token 的重复上传不会使用重复请求中的文件。

成功响应：

```json
{
  "success": true,
  "message": null,
  "data": null
}
```

## `POST /feedback`

提交软件反馈并在 Gitee 仓库创建 issue。请求体为 JSON：

```json
{
  "content": "反馈内容",
  "token": "PUT /report 返回的一次性 token",
  "system": "运行平台",
  "version": "应用版本"
}
```

`content` 和 `token` 必须非空。token 只能使用一次，已用于上传报告的 token 不能再提交反馈。

成功响应：

```json
{
  "success": true,
  "message": null,
  "data": "https://gitee.com/kagg886/sylu-educational-office-accesser/issues/<编号>"
}
```

启用 AI 时，服务先创建工单和 loading 评论，再返回工单 URL；回复生成在后台执行，不阻塞 HTTP 响应。后台只编辑这条评论，成功时写入分析和 `.html` 文档引用，失败或超时时写入 `ai.fallback-message`。

- 工单创建失败：返回 HTTP 502，`success: false`。
- loading 评论创建失败：仍返回已创建的工单 URL，不启动 AI。
- 后台分析或评论编辑失败：不改变已经返回的 HTTP 结果；编辑失败会记录日志。

AI 接收反馈正文、应用版本和运行平台，不附加账户匿名 ID。`POST /report` 不触发 AI 分析。

## 常见 HTTP 状态码

| 状态码   | 含义                            |
|-------|-------------------------------|
| `200` | 请求成功；黑名单拒绝时仍为 200，以 `success` 为准                          |
| `400` | JSON、RSA 密文、token、文件参数或加密内容无效 |
| `413` | 上传超过 `--max-transport-size`   |
| `500` | 服务端生成 token 或保存 ZIP 失败        |
| `502` | Gitee 工单创建失败 |
