# SEO Monthly Report Service

A locally runnable SEO monthly-report service. The fixed monthly-report path is an LLM workflow: code first calculates month-over-month, year-over-year, ranking changes, and trends, then the model writes each section. Numbers are never left to the model.

If no API key is set, the service falls back to mock mode and returns fixed sample text so the generation flow can still run.

## Architecture and call chain

The fixed monthly-report path follows this LLM workflow:

```
POST /api/reports/generate
  -> ReportController
  -> ReportGenerationService
       -> MetricService          month-over-month, year-over-year, top-10 changes, keyword gains/losses, 12-month trend
       -> report table           insert PENDING and save metricsJson
       -> report-section pool    four sections in parallel
            -> PromptBuilder     fill the template by language and section
            -> ModelRouter       pick the primary model; fall back if it fails
            -> model-call pool   call the model; orTimeout lives on this layer
            -> SectionOutputParser / SectionDraftValidator
            -> report_section    record model name, retry count, latency, and status
       -> summarize report status SUCCESS / PARTIAL / FAILED
GET /api/reports/{id}
  -> load the report and its four sections
```

Other endpoints:

- `GET /metrics?clientId=1&month=2026-09-01`: returns only the numbers calculated by code. No model call.
- `GET /api/reports/{id}` returns `metrics` as an object and section `highlights` as a list of strings. The database still stores both as JSON strings.

Model routing:

- Chinese: DeepSeek `deepseek-flash`
- English: Claude first; if no Claude key is set, use the backup model
- `SEO_REPORT_MOCK=true`, or all three keys empty: use `MockReportModelClient`

## Thread-pool design

Section tasks and model calls use two pools. The sizes live under `seo.report` in `application.yaml`.

| Pool | Thread-name prefix | Core / max / queue | Purpose |
|---|---|---|---|
| `reportSectionExecutor` | `report-section-` | 4 / 8 / 16 | Runs section tasks only |
| `modelCallExecutor` | `model-call-` | 16 / 16 / 32 | Runs model calls only; `orTimeout` is applied here |

Both pools use `CallerRunsPolicy`: when the queue is full, the submitting thread runs the task itself. That creates backpressure instead of dropping work.

Why split them: a section thread submits a model call and then waits. If both kinds of work shared one pool, every thread could be waiting while the calls they need sit in the queue with no thread left to run them. That is thread starvation.

The model-call pool uses core = max = 16 because `orTimeout` does not cancel the underlying call. After a timeout the old call still occupies a thread, so retry and fallback must get a thread immediately instead of waiting in the queue.

## Timeout, retry, and fallback

The default timeout for one model call is 20 seconds, configured by `seo.report.section-timeout-ms`.

Each section follows this order:

1. Call the primary model, then parse and validate the JSON
2. On failure (timeout, call error, or invalid output), retry the same model once
3. If it still fails, and a backup model is available and is not the same as the primary, switch to the backup
4. If that also fails, mark the section `FAILED`. Other sections continue independently

`CompletableFuture.orTimeout` only fails the waiting Future. It does not interrupt the underlying HTTP request. DeepSeek, Claude, and the backup client therefore also set a 20-second HTTP timeout, and the HTTP client is what actually ends the request. `orTimeout` covers mock mode, or the case where the client timeout does not fire, so the caller stops waiting.

Report status:

- All four sections succeed: `SUCCESS`
- Some succeed and some fail: `PARTIAL`
- All fail: `FAILED`

Mock mode does not fall back. If the primary model is already the backup model, it does not switch again.

Each section records the model actually used, the retry count, latency, and status, so you can later check whether a retry or fallback happened.

## How to run

Java 21 is required. The project includes the Maven Wrapper.

```bash
./mvnw test
./mvnw spring-boot:run
```

If no key is set, start the app as-is. Routing will use mock.

Generate a Chinese monthly report:

```bash
curl -X POST http://localhost:8080/api/reports/generate \
  -H 'Content-Type: application/json' \
  -d '{"clientId":1,"month":"2026-09","language":"zh"}'
```

Then query it with the returned `id`:

```bash
curl http://localhost:8080/api/reports/1
```

In the sample data, client 1 (北栈科技 / Beizhan Tech) drops from 10000 to 7000 organic visits in 2026-09. The H2 console is at `http://localhost:8080/h2-console`. The JDBC URL is `jdbc:h2:mem:seo`.

Force mock:

```bash
SEO_REPORT_MOCK=true ./mvnw spring-boot:run
```

## How to configure keys

Keys are read only from environment variables. Do not put them in the repository.

| Environment variable | Purpose |
|---|---|
| `DEEPSEEK_API_KEY` | Primary model for Chinese reports |
| `CLAUDE_API_KEY` | Optional model for English reports |
| `BACKUP_API_KEY` | OpenAI-compatible backup model, defaulting to Qwen |
| `SEO_REPORT_MOCK` | When `true`, real models are not called |

Optional overrides:

- `CLAUDE_BASE_URL`, `CLAUDE_MODEL`
- `BACKUP_BASE_URL`, `BACKUP_MODEL`

`application.yaml` still keeps `spring.ai.openai.api-key`. The OpenAI starter needs it at startup. Business calls do not use that auto-created client. If `DEEPSEEK_API_KEY` is unset, this field uses a placeholder so the app can start locally.

## MCP tools

The service also exposes an MCP endpoint for clients such as Cursor and Dify. The protocol is Streamable HTTP (MCP 2025-03-26), and the endpoint is `/mcp`. `/metrics` and `/api/reports` stay unchanged.

All tools are read-only except `generate_monthly_report`, which writes to the database. Every tool description says that the numbers are calculated by the system and should be quoted as-is, not recalculated. If the client does not exist or the month is not `yyyy-MM`, the tool returns an error message and does not throw. Each call logs the tool name, parameters, and duration.

| Tool | What it does | Parameters |
|---|---|---|
| `list_clients` | List client ID, name, and report language | none |
| `get_month_over_month` | Month-over-month comparison | `clientId`, `month` (`yyyy-MM`) |
| `get_year_over_year` | Year-over-year comparison | `clientId`, `month` (`yyyy-MM`) |
| `get_top10_changes` | Top-10 keyword changes | `clientId`, `month` (`yyyy-MM`) |
| `get_keyword_changes` | Gained and lost keywords | `clientId`, `month` (`yyyy-MM`) |
| `get_traffic_trend` | Recent monthly trend, default 12 months | `clientId`, `month` (`yyyy-MM`), optional `months` |
| `get_page_traffic_changes` | Per-URL traffic change, sorted by drop | `clientId`, `month` (`yyyy-MM`) |
| `get_backlink_changes` | New and lost backlinks | `clientId`, `month` (`yyyy-MM`) |
| `generate_monthly_report` | Generate a full monthly report | `clientId`, `month` (`yyyy-MM`), optional `language` |

Months with no page-traffic or backlink-event data return empty lists.

### Two entry points

```
                    ┌─────────────────────────────────────┐
  CRM / curl  ───►  │ Fixed path: LLM workflow            │
                    │ POST /api/reports/generate          │
                    │ GET  /api/reports/{id}              │
                    │ GET  /metrics                       │
                    └─────────────────┬───────────────────┘
                                      │
                                      ▼
                               MetricService
                               ReportGenerationService
                                      ▲
                                      │
                    ┌─────────────────┴───────────────────┐
  Cursor / Dify ─►  │ MCP: POST /mcp                      │
                    │ list_clients / get_* / generate_*   │
                    └─────────────────────────────────────┘
```

The fixed path generates a full monthly report in one request. MCP lets a client choose tools for the question: check month-over-month first, then pages and backlinks, and generate a report only if needed.

### Connect from Cursor

Start the service first:

```bash
./mvnw spring-boot:run
```

The project already includes `.cursor/mcp.json`. To use a global config instead, write `~/.cursor/mcp.json`:

```json
{
  "mcpServers": {
    "seo-report": {
      "url": "http://localhost:8080/mcp"
    }
  }
}
```

MCP is not under Settings. Open **Customize** in the left sidebar, then click **MCPs**. If Customize is not in the sidebar, press `Cmd+Shift+P` and run **Open Customize**. Confirm that `seo-report` is connected and shows 9 tools.

Then start a new chat and ask:

> Why did traffic drop for client 1 in 2026-09?

MCP only returns numbers calculated by the system. The Agent in Cursor chooses the tools and writes the explanation from those values. A reasonable call order is `list_clients` → `get_month_over_month` → `get_page_traffic_changes` → `get_top10_changes` / `get_keyword_changes`, then year-over-year, trend, and backlinks if needed.

In the sample data, client 1 drops from 10000 to 7000 visits that month. `/blog/guide-a`, `/blog/guide-b`, and `/blog/guide-c` decline, and the matching blog keywords leave the top 10. Client 1 has no backlink gains or losses that month. The Agent may also create a Canvas analysis page. That page is a Cursor presentation feature, not an MCP tool result.

## Python Agent

The repository also includes a local Python agent in [`agent-python/`](agent-python/). It calls the same MCP tools, answers in the language of the question, and pauses for confirmation before `generate_monthly_report`. See [`agent-python/README.md`](agent-python/README.md) for startup and a sample `/ask` request.

---

# SEO 月报生成服务

本地可运行的 SEO 月报服务。固定流程的月报是一条 LLM 工作流：代码先算出环比、同比、排名变化和趋势，再让模型按章节写文字。数字不交给模型计算。

没有 API key 时自动走 mock，返回固定假数据，方便把生成流程跑通。

## 架构和调用链

固定流程的月报走下面这条 LLM 工作流：

```
POST /api/reports/generate
  -> ReportController
  -> ReportGenerationService
       -> MetricService          计算环比、同比、前 10 变化、关键词增减、12 个月趋势
       -> report 表              先写入 PENDING，并保存 metricsJson
       -> report-section 线程池  四个章节并发
            -> PromptBuilder     按语言和章节填模板
            -> ModelRouter       选主模型；失败后再取备用模型
            -> model-call 线程池 调用模型，并在这一层做 orTimeout
            -> SectionOutputParser / SectionDraftValidator
            -> report_section 表 记录模型名、重试次数、耗时、状态
       -> 汇总报告状态 SUCCESS / PARTIAL / FAILED
GET /api/reports/{id}
  -> 读出报告和四个章节
```

其他接口：

- `GET /metrics?clientId=1&month=2026-09-01`：只返回代码算出的指标，不调模型。
- `GET /api/reports/{id}` 返回的 `metrics` 是对象，章节里的 `highlights` 是字符串列表。库里仍按 JSON 字符串保存。

模型路由：

- 中文：DeepSeek `deepseek-flash`
- 英文：优先 Claude；没配 Claude key 时走备用模型
- `SEO_REPORT_MOCK=true`，或三个 key 都空：走 `MockReportModelClient`

## 线程池设计

章节任务和模型调用分成两个池，参数写在 `application.yaml` 的 `seo.report` 下。

| 池 | 线程名前缀 | 核心 / 最大 / 队列 | 用途 |
|---|---|---|---|
| `reportSectionExecutor` | `report-section-` | 4 / 8 / 16 | 只跑章节任务 |
| `modelCallExecutor` | `model-call-` | 16 / 16 / 32 | 只跑模型调用，`orTimeout` 也在这一层 |

拒绝策略都是 `CallerRunsPolicy`：队列满时让提交方自己跑，形成反压，而不是丢掉任务。

为什么要拆开：章节线程会提交模型调用并等待结果。如果共用一个池，并发一高时所有线程都在等，被等的调用排在队列里没有线程执行，就会线程饥饿。

模型调用池的核心线程和最大线程都设为 16，是因为 `orTimeout` 不会取消底层调用。超时后旧调用仍占着线程，重试和降级必须还能立刻拿到线程，不能先去排队。

## 超时、重试、降级

单次模型调用超时默认 20 秒，配置项是 `seo.report.section-timeout-ms`。

每个章节的顺序：

1. 主模型调用，解析并校验 JSON
2. 失败（超时、调用异常、输出不合格）后，同一模型再试 1 次
3. 还失败，且备用模型可用、又和主模型不是同一个时，切到备用模型
4. 再失败，这一章记 `FAILED`。其他章节继续，互不影响

`CompletableFuture.orTimeout` 只让等待中的 Future 失败，不会中断底层 HTTP。所以 DeepSeek、Claude、备用模型客户端自己也设了 20 秒 HTTP 超时，真正结束请求靠 HTTP 客户端。`orTimeout` 负责 mock，或客户端超时没有生效时，调用方不再继续等。

报告状态：

- 四章都成功：`SUCCESS`
- 有成有败：`PARTIAL`
- 全部失败：`FAILED`

mock 模式不降级。主模型已经是备用模型时，也不再切一次。

每个章节会记下实际使用的模型名、重试次数、耗时和状态，方便事后核对有没有发生重试或降级。

## 怎么运行

需要 Java 21。项目自带 Maven Wrapper。

```bash
./mvnw test
./mvnw spring-boot:run
```

没有 key 时直接启动即可，路由会走 mock。

生成一份中文月报：

```bash
curl -X POST http://localhost:8080/api/reports/generate \
  -H 'Content-Type: application/json' \
  -d '{"clientId":1,"month":"2026-09","language":"zh"}'
```

再用返回的 `id` 查询：

```bash
curl http://localhost:8080/api/reports/1
```

示例数据里，客户 1 北栈科技在 2026-09 的自然流量从 10000 降到 7000。H2 控制台在 `http://localhost:8080/h2-console`，JDBC URL 是 `jdbc:h2:mem:seo`。

强制 mock：

```bash
SEO_REPORT_MOCK=true ./mvnw spring-boot:run
```

## 怎么配置 key

key 只从环境变量读取，不要写进仓库。

| 环境变量 | 用途 |
|---|---|
| `DEEPSEEK_API_KEY` | 中文主模型 |
| `CLAUDE_API_KEY` | 英文可选模型 |
| `BACKUP_API_KEY` | OpenAI 兼容备用模型，默认通义千问 |
| `SEO_REPORT_MOCK` | `true` 时不调真实模型 |

可选覆盖：

- `CLAUDE_BASE_URL`、`CLAUDE_MODEL`
- `BACKUP_BASE_URL`、`BACKUP_MODEL`

`application.yaml` 里仍保留 `spring.ai.openai.api-key`。这是 OpenAI starter 启动所需，业务调用不用这个自动客户端。没配 `DEEPSEEK_API_KEY` 时这里用占位符，保证本地能起来。

## MCP 工具

服务同时提供 MCP 入口，给 Cursor、Dify 这类客户端查数。协议是 Streamable HTTP（MCP 2025-03-26），endpoint 为 `/mcp`。`/metrics` 和 `/api/reports` 保持不变。

除 `generate_monthly_report` 会写库外，其余工具只读。每个工具描述都写明：数字由系统计算，直接引用，不要自己计算。客户不存在或月份不是 `yyyy-MM` 时，工具返回错误信息，不抛异常。每次调用会打一条日志，记下工具名、参数和耗时。

| 工具 | 作用 | 参数 |
|---|---|---|
| `list_clients` | 列出客户 ID、名称、报告语言 | 无 |
| `get_month_over_month` | 环比 | `clientId`，`month`（`yyyy-MM`） |
| `get_year_over_year` | 同比 | `clientId`，`month`（`yyyy-MM`） |
| `get_top10_changes` | 前 10 关键词变化 | `clientId`，`month`（`yyyy-MM`） |
| `get_keyword_changes` | 新增和丢失的关键词 | `clientId`，`month`（`yyyy-MM`） |
| `get_traffic_trend` | 最近几个月趋势，默认 12 个月 | `clientId`，`month`（`yyyy-MM`），可选 `months` |
| `get_page_traffic_changes` | 各 URL 流量涨跌，按跌幅排序 | `clientId`，`month`（`yyyy-MM`） |
| `get_backlink_changes` | 新增和丢失的外链 | `clientId`，`month`（`yyyy-MM`） |
| `generate_monthly_report` | 生成整份月报 | `clientId`，`month`（`yyyy-MM`），可选 `language` |

没有页面流量或外链事件的月份返回空列表。

### 两个入口

```
                    ┌─────────────────────────────────────┐
  CRM / curl  ───►  │ 固定流程：LLM 工作流                 │
                    │ POST /api/reports/generate          │
                    │ GET  /api/reports/{id}              │
                    │ GET  /metrics                       │
                    └─────────────────┬───────────────────┘
                                      │
                                      ▼
                               MetricService
                               ReportGenerationService
                                      ▲
                                      │
                    ┌─────────────────┴───────────────────┐
  Cursor / Dify ─►  │ MCP：POST /mcp                      │
                    │ list_clients / get_* / generate_*   │
                    └─────────────────────────────────────┘
```

固定流程一次生成整份月报。MCP 让客户端按问题自己选工具：先看环比，再看页面和外链，需要时再生成月报。

### 在 Cursor 里连接

先启动服务：

```bash
./mvnw spring-boot:run
```

项目里已经有 `.cursor/mcp.json`。如果要改到全局，也可以写到 `~/.cursor/mcp.json`：

```json
{
  "mcpServers": {
    "seo-report": {
      "url": "http://localhost:8080/mcp"
    }
  }
}
```

MCP 不在 Settings 里。打开左侧边栏的 **Customize**，再点 **MCPs**。如果侧边栏没有 Customize，按 `Cmd+Shift+P`，执行 **Open Customize**。确认 `seo-report` 已连接，并且显示 9 个工具。

然后新开一轮对话，问：

> 客户 1 在 2026-09 流量为什么下降

MCP 只返回系统算好的数字。Cursor 里的 Agent 负责选工具、根据返回值写原因。合理的调用顺序是：`list_clients` → `get_month_over_month` → `get_page_traffic_changes` → `get_top10_changes` / `get_keyword_changes`，必要时再看同比、趋势和外链。

示例数据里，客户 1 当月流量从 10000 降到 7000。`/blog/guide-a`、`/blog/guide-b`、`/blog/guide-c` 下跌，对应博客词掉出前 10。客户 1 这个月没有外链增减。Agent 还可能另外生成一份 Canvas 分析页，那是 Cursor 的展示能力，不是 MCP 工具的返回值。

## Python Agent

仓库里还有一个本地 Python Agent，目录是 [`agent-python/`](agent-python/)。它调用同一套 MCP 工具，按提问语言回答，并在 `generate_monthly_report` 前暂停等待确认。启动方式和 `/ask` 示例见 [`agent-python/README.md`](agent-python/README.md)。

