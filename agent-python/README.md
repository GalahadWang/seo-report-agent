# SEO Analysis Agent

A Python agent that answers SEO questions by calling the Java MCP server. It does not recalculate metrics. LangChain builds the agent; LangGraph runs the tool loop, saves state, and pauses before a monthly report is written.

Official LangChain now also offers `langchain.mcp.MCPAdapter`, but that API is still beta. This agent uses the stable `langchain-mcp-adapters` package and Streamable HTTP.

## Architecture

```
curl / FastAPI
  POST /ask
  POST /confirm
        │
        ▼
Python Agent  (port 8000)
  LangChain create_agent
  DeepSeek deepseek-flash
  Human-in-the-loop before generate_monthly_report
  At most 10 tool calls per question
        │
        │  Streamable HTTP
        ▼
Java MCP server  (port 8080)
  POST /mcp
  list_clients / get_* / generate_monthly_report
        │
        ▼
MetricService / ReportGenerationService
```

Start the Java service first, then the Python agent. The agent loads tools from `http://localhost:8080/mcp` at startup.

## Requirements

- Python 3.11 or newer. The system `python3` on this machine is 3.9; use Anaconda's 3.11 if needed.
- `DEEPSEEK_API_KEY` in the environment. Unlike the Java service, this agent cannot fall back to mock mode.
- The Java MCP server already running on port 8080.

Environment variables:

| Variable | Default | Purpose |
|---|---|---|
| `DEEPSEEK_API_KEY` | required | DeepSeek API key |
| `DEEPSEEK_BASE_URL` | `https://api.deepseek.com` | OpenAI-compatible base URL |
| `DEEPSEEK_MODEL` | `deepseek-flash` | Model name |
| `MCP_SERVER_URL` | `http://localhost:8080/mcp` | Java MCP endpoint |
| `AGENT_PORT` | `8000` | FastAPI port |

## Start

Java service, from the repository root:

```bash
./mvnw spring-boot:run
```

Python agent, in another terminal:

```bash
cd agent-python
/Users/wjd/anaconda3/bin/python3.11 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn app:app --host 0.0.0.0 --port 8000
```

`cryptography` is pinned to `46.0.7` because newer releases have no Intel Mac wheel for this Python, and this machine has no Rust toolchain.

Ask a question:

```bash
curl -X POST http://localhost:8000/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"客户 1 在 2026-09 流量为什么下降？"}'
```

The response includes `thread_id`, `status`, `answer`, and `steps`. Each step has the tool name, arguments, and a short result summary.

If the agent wants to generate a monthly report, `/ask` returns `status: needs_confirmation` and does not write to the database. Continue with the same `thread_id`:

```bash
curl -X POST http://localhost:8000/confirm \
  -H 'Content-Type: application/json' \
  -d '{"thread_id":"<thread_id>","decision":"approve"}'
```

Use `"decision":"reject"` to skip report generation.

## Human confirmation walkthrough

The following run used a fresh in-memory database, so `GET /api/reports/1` was 404 before confirmation.

Ask to generate the report. `/ask` returns `pending_actions` and does not write:

```bash
curl -X POST http://localhost:8000/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"帮客户 1 生成 2026-09 的月报"}'
```

```json
{
  "thread_id": "b1f4babc-ba39-4ec8-8448-abe3f468c862",
  "status": "needs_confirmation",
  "answer": "即将执行 generate_monthly_report，该操作会写入数据库。请调用 POST /confirm，传入 approve 或 reject。",
  "pending_actions": [
    {
      "tool": "generate_monthly_report",
      "args": {
        "clientId": 1,
        "month": "2026-09",
        "language": "zh"
      },
      "description": "生成月报会写入数据库，需要人工确认\n\nTool: generate_monthly_report\nArgs: {'clientId': 1, 'month': '2026-09', 'language': 'zh'}"
    }
  ],
  "steps": [
    {
      "tool": "list_clients",
      "args": {},
      "result_summary": "[{\"id\":1,\"name\":\"北栈科技\",\"reportLanguage\":\"zh\"},{\"id\":2,\"name\":\"南湾家居\",\"reportLanguage\":\"zh\"},{\"id\":3,\"name\":\"东岸留学\",\"reportLanguage\":\"zh\"},{\"id\":4,\"name\":\"西岭户外\",\"reportLanguage\":\"zh\"},{\"id\":5,\"name\":\"Northwind Legal\",\"reportLanguage\":\"en\"}]"
    }
  ]
}
```

```bash
curl -i http://localhost:8080/api/reports/1
```

```http
HTTP/1.1 404
{"timestamp":"2027-01-02T06:58:08.352Z","status":404,"error":"Not Found","path":"/api/reports/1"}
```

Approve with the same `thread_id`. The agent returns report ID 1, and the Java API can read that row:

```bash
curl -X POST http://localhost:8000/confirm \
  -H 'Content-Type: application/json' \
  -d '{"thread_id":"b1f4babc-ba39-4ec8-8448-abe3f468c862","decision":"approve"}'
```

```json
{
  "thread_id": "b1f4babc-ba39-4ec8-8448-abe3f468c862",
  "status": "completed",
  "answer": "已为客户 1（北栈科技）生成 2026-09 月报，写入成功。\n\n**报告状态**（来自 `generate_monthly_report`）\n- 报告 ID：1；状态：SUCCESS；语言：zh；生成时间：2027-01-02 14:58:14；四个章节（总体概览、关键词表现、流量分析、下月建议）均已生成成功。\n\n**核心指标**（来自 `generate_monthly_report` 返回的 metrics）\n| 指标 | 2026-09 | 2026-08 | 环比 changeRate | 2025-09 | 同比 changeRate |\n|---|---|---|---|---|---|\n| 自然流量 | 7000 | 10000 | -0.3 | 9600 | -0.2708 |\n| 关键词数 | 760 | 800 | -0.05 | 750 | 0.0133 |\n| 前 10 词数 | 36 | 40 | -0.1 | 40 | -0.1 |\n| 外链数 | 400 | 400 | 0.0 | 398 | 0.005 |\n| 引用域 | 100 | 100 | 0.0 | 99 | 0.0101 |\n\n**结构变化**（来自 `generate_monthly_report` 的 top10Changes 和 keywordChanges）\n- 掉出前 10 名：企业博客写作 3→18、内容营销方案 7→22、博客排名因素 5→已无排名（原页面 /blog/guide-c）。\n- 上升：北栈官网 9→8；保持不变：北栈产品介绍 第 4。\n- 新增追踪词：无；丢失追踪词：博客排名因素。\n- 汇总层面的前 10 词数由 40 降至 36，即减少 4 个，但追踪词中只能看到 3 个掉出前 10 名、没有新增词，因此**还差 1 个词对不上**；当前工具不提供这 1 个词的名称，所以月报中未对它作解释。\n- 外链与引用域均环比持平（400 / 100），本期变化不体现在外链或引用域上。\n\n**注意事项**：以上均为环比，以及同比数字，工具未给出涨跌原因，月报也仅陈述已计算数字，未补充未提供的原因。若需进一步查页面级归因（get_page_traffic_changes）或缺失关键词，我可以继续查数。",
  "pending_actions": [],
  "steps": [
    {
      "tool": "list_clients",
      "args": {},
      "result_summary": "[{\"id\":1,\"name\":\"北栈科技\",\"reportLanguage\":\"zh\"},{\"id\":2,\"name\":\"南湾家居\",\"reportLanguage\":\"zh\"},{\"id\":3,\"name\":\"东岸留学\",\"reportLanguage\":\"zh\"},{\"id\":4,\"name\":\"西岭户外\",\"reportLanguage\":\"zh\"},{\"id\":5,\"name\":\"Northwind Legal\",\"reportLanguage\":\"en\"}]"
    },
    {
      "tool": "generate_monthly_report",
      "args": {
        "clientId": 1,
        "month": "2026-09",
        "language": "zh"
      },
      "result_summary": "{\"id\":1,\"clientId\":1,\"statMonth\":\"2026-09-01\",\"language\":\"zh\",\"status\":\"SUCCESS\",\"metrics\":{\"monthOverMonth\":{\"backlinks\":{\"baseline\":400,\"changeRate\":0.0,\"current\":400},\"baselineMonth\":\"2026-08-01\",\"clientId\":1,\"organicKeywords\":{\"baseline\":800,\"changeRate\":-0.05,\"current\":760},\"organicTraffic\":{\"baseline\":10000,\"changeRate\":-0.3,\"current\":7000},\"referringDomains\":{\"baseline\":100,\"changeRate\":0.…"
    }
  ]
}
```

```bash
curl http://localhost:8080/api/reports/1
```

The live response also includes `metrics` and four `sections`. The identifying fields were:

```json
{
  "id": 1,
  "clientId": 1,
  "statMonth": "2026-09-01",
  "language": "zh",
  "status": "SUCCESS",
  "createdAt": "2027-01-02T14:58:14.430831"
}
```

Ask again, then reject. The agent says the write was cancelled, report 1 is unchanged, and report 2 is still missing:

```bash
curl -X POST http://localhost:8000/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"帮客户 1 生成 2026-09 的月报"}'
```

```json
{
  "thread_id": "da8eee67-9eb2-4af5-9e1e-6d3a68835f1c",
  "status": "needs_confirmation",
  "answer": "即将执行 generate_monthly_report，该操作会写入数据库。请调用 POST /confirm，传入 approve 或 reject。",
  "pending_actions": [
    {
      "tool": "generate_monthly_report",
      "args": {
        "clientId": 1,
        "month": "2026-09",
        "language": "zh"
      },
      "description": "生成月报会写入数据库，需要人工确认\n\nTool: generate_monthly_report\nArgs: {'clientId': 1, 'month': '2026-09', 'language': 'zh'}"
    }
  ],
  "steps": [
    {
      "tool": "list_clients",
      "args": {},
      "result_summary": "[{\"id\":1,\"name\":\"北栈科技\",\"reportLanguage\":\"zh\"},{\"id\":2,\"name\":\"南湾家居\",\"reportLanguage\":\"zh\"},{\"id\":3,\"name\":\"东岸留学\",\"reportLanguage\":\"zh\"},{\"id\":4,\"name\":\"西岭户外\",\"reportLanguage\":\"zh\"},{\"id\":5,\"name\":\"Northwind Legal\",\"reportLanguage\":\"en\"}]"
    }
  ]
}
```

```bash
curl -X POST http://localhost:8000/confirm \
  -H 'Content-Type: application/json' \
  -d '{"thread_id":"da8eee67-9eb2-4af5-9e1e-6d3a68835f1c","decision":"reject"}'
```

```json
{
  "thread_id": "da8eee67-9eb2-4af5-9e1e-6d3a68835f1c",
  "status": "completed",
  "answer": "已确认客户 1 是「北栈科技」，报告语言为中文。\n\n我已调用 `generate_monthly_report` 请求生成 2026-09 月报，但该请求被人工拒绝了，因此**月报未生成，也未写入数据库**。\n\n需要我改为先拉取该月的环比、页面、关键词和外链数据，供你先核对内容，再决定是否需要生成报告吗？",
  "pending_actions": [],
  "steps": [
    {
      "tool": "list_clients",
      "args": {},
      "result_summary": "[{\"id\":1,\"name\":\"北栈科技\",\"reportLanguage\":\"zh\"},{\"id\":2,\"name\":\"南湾家居\",\"reportLanguage\":\"zh\"},{\"id\":3,\"name\":\"东岸留学\",\"reportLanguage\":\"zh\"},{\"id\":4,\"name\":\"西岭户外\",\"reportLanguage\":\"zh\"},{\"id\":5,\"name\":\"Northwind Legal\",\"reportLanguage\":\"en\"}]"
    },
    {
      "tool": "generate_monthly_report",
      "args": {
        "clientId": 1,
        "month": "2026-09",
        "language": "zh"
      },
      "result_summary": "User rejected the tool call for `generate_monthly_report` with reason: 用户拒绝生成月报，不要执行 generate_monthly_report。"
    }
  ]
}
```

```bash
curl -i http://localhost:8080/api/reports/2
```

```http
HTTP/1.1 404
{"timestamp":"2027-01-02T06:58:37.278Z","status":404,"error":"Not Found","path":"/api/reports/2"}
```

## Sample question and output

Question:

> 客户 1 在 2026-09 流量为什么下降？

A typical run calls `list_clients`, `get_month_over_month`, `get_page_traffic_changes`, `get_keyword_changes` or `get_top10_changes`, and `get_backlink_changes`. Extra read-only tools such as year-over-year or trend are allowed.

In the sample data, client 1 drops from 10000 to 7000 organic visits. `/blog/guide-a`, `/blog/guide-b`, and `/blog/guide-c` decline, the matching blog keywords leave the top 10, and backlinks do not change. The answer should quote those tool results and name the tools.

A shortened `/ask` response looks like this:

```json
{
  "thread_id": "6572bf72-22a8-47e9-949b-174bcc6fd266",
  "status": "completed",
  "answer": "客户 1 在 2026-09 的自然流量从 10000 降到 7000，环比 -30%。数字来自 get_month_over_month。下降集中在 /blog/guide-a、/blog/guide-b、/blog/guide-c，来自 get_page_traffic_changes。对应博客词掉出前 10，来自 get_top10_changes。get_backlink_changes 返回空列表，外链没有变化。",
  "pending_actions": [],
  "steps": [
    {"tool": "get_month_over_month", "args": {"clientId": 1, "month": "2026-09"}, "result_summary": "... organicTraffic current 7000, baseline 10000, changeRate -0.3000 ..."},
    {"tool": "get_page_traffic_changes", "args": {"clientId": 1, "month": "2026-09"}, "result_summary": "... /blog/guide-a 1500 -> 400 ..."},
    {"tool": "get_backlink_changes", "args": {"clientId": 1, "month": "2026-09"}, "result_summary": "{\"gained\":[],\"lost\":[]}"}
  ]
}
```

Prompt changes and the before/after answers are recorded in [`docs/prompt-iterations.md`](docs/prompt-iterations.md).

## Why monthly-report generation needs confirmation

`generate_monthly_report` is the only MCP tool that writes to the database. It also calls the report workflow, which is slower and more expensive than a read-only query. The agent therefore pauses before that tool runs. A person must approve or reject it through `/confirm`.

## Evaluation

With both services running:

```bash
cd agent-python
source .venv/bin/activate
python eval.py
```

The script asks six questions and checks the tools that were actually called:

1. Why did traffic drop for client 1 in 2026-09?
2. Why did traffic rise for client 2 in 2026-09?
3. List clients, then report client 5's language.
4. Did backlinks change for client 1 in 2026-09?
5. Generate a Chinese monthly report for client 1 in 2026-09. This case must stop for confirmation. The script then rejects the write.
6. Ask again to generate the same report, then approve. The script checks that a report ID comes back and that `GET /api/reports/{id}` can read the saved row.

A case passes if every required tool appears. Extra read-only tools do not fail the case.

---

# SEO 分析 Agent

这是一个 Python Agent，通过调用 Java MCP 服务器回答 SEO 问题。它自己不算指标。LangChain 负责组成 Agent，LangGraph 负责跑工具循环、保存状态，并在写入月报前暂停。

官方现在也提供 `langchain.mcp.MCPAdapter`，但那套接口仍是 beta。这里使用稳定的 `langchain-mcp-adapters`，协议是 Streamable HTTP。

## 架构

```
curl / FastAPI
  POST /ask
  POST /confirm
        │
        ▼
Python Agent（端口 8000）
  LangChain create_agent
  DeepSeek deepseek-flash
  生成月报前人工确认
  单次提问最多 10 次工具调用
        │
        │  Streamable HTTP
        ▼
Java MCP 服务器（端口 8080）
  POST /mcp
  list_clients / get_* / generate_monthly_report
        │
        ▼
MetricService / ReportGenerationService
```

先启动 Java，再启动 Python。Agent 启动时会从 `http://localhost:8080/mcp` 加载工具。

## 准备

- Python 3.11 或更新版本。这台机器上的系统 `python3` 是 3.9，需要时用 Anaconda 的 3.11。
- 环境变量里要有 `DEEPSEEK_API_KEY`。和 Java 服务不同，这个 Agent 不能走 mock。
- Java MCP 服务器已经在 8080 端口运行。

环境变量：

| 变量 | 默认值 | 作用 |
|---|---|---|
| `DEEPSEEK_API_KEY` | 必填 | DeepSeek API key |
| `DEEPSEEK_BASE_URL` | `https://api.deepseek.com` | OpenAI 兼容接口地址 |
| `DEEPSEEK_MODEL` | `deepseek-flash` | 模型名 |
| `MCP_SERVER_URL` | `http://localhost:8080/mcp` | Java MCP 地址 |
| `AGENT_PORT` | `8000` | FastAPI 端口 |

## 启动

在仓库根目录启动 Java：

```bash
./mvnw spring-boot:run
```

另开一个终端启动 Python Agent：

```bash
cd agent-python
/Users/wjd/anaconda3/bin/python3.11 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn app:app --host 0.0.0.0 --port 8000
```

`cryptography` 固定为 `46.0.7`，因为更新的版本在这台 Intel Mac 的当前 Python 上没有现成 wheel，而这台机器也没有 Rust 工具链。

提问：

```bash
curl -X POST http://localhost:8000/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"客户 1 在 2026-09 流量为什么下降？"}'
```

返回里有 `thread_id`、`status`、`answer` 和 `steps`。每一步包含工具名、参数和结果摘要。

如果 Agent 要生成月报，`/ask` 会返回 `status: needs_confirmation`，此时还没有写库。用同一个 `thread_id` 继续：

```bash
curl -X POST http://localhost:8000/confirm \
  -H 'Content-Type: application/json' \
  -d '{"thread_id":"<thread_id>","decision":"approve"}'
```

`"decision":"reject"` 表示不生成月报。

## 人工确认流程实测

下面这次是在空库上跑的，确认前 `GET /api/reports/1` 返回 404。

先要求生成月报。`/ask` 返回 `pending_actions`，此时还没有写库：

```bash
curl -X POST http://localhost:8000/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"帮客户 1 生成 2026-09 的月报"}'
```

```json
{
  "thread_id": "b1f4babc-ba39-4ec8-8448-abe3f468c862",
  "status": "needs_confirmation",
  "answer": "即将执行 generate_monthly_report，该操作会写入数据库。请调用 POST /confirm，传入 approve 或 reject。",
  "pending_actions": [
    {
      "tool": "generate_monthly_report",
      "args": {
        "clientId": 1,
        "month": "2026-09",
        "language": "zh"
      },
      "description": "生成月报会写入数据库，需要人工确认\n\nTool: generate_monthly_report\nArgs: {'clientId': 1, 'month': '2026-09', 'language': 'zh'}"
    }
  ],
  "steps": [
    {
      "tool": "list_clients",
      "args": {},
      "result_summary": "[{\"id\":1,\"name\":\"北栈科技\",\"reportLanguage\":\"zh\"},{\"id\":2,\"name\":\"南湾家居\",\"reportLanguage\":\"zh\"},{\"id\":3,\"name\":\"东岸留学\",\"reportLanguage\":\"zh\"},{\"id\":4,\"name\":\"西岭户外\",\"reportLanguage\":\"zh\"},{\"id\":5,\"name\":\"Northwind Legal\",\"reportLanguage\":\"en\"}]"
    }
  ]
}
```

```bash
curl -i http://localhost:8080/api/reports/1
```

```http
HTTP/1.1 404
{"timestamp":"2027-01-02T06:58:08.352Z","status":404,"error":"Not Found","path":"/api/reports/1"}
```

用同一个 `thread_id` 批准。Agent 返回报告 ID 1，Java 接口也能查到这一行：

```bash
curl -X POST http://localhost:8000/confirm \
  -H 'Content-Type: application/json' \
  -d '{"thread_id":"b1f4babc-ba39-4ec8-8448-abe3f468c862","decision":"approve"}'
```

```json
{
  "thread_id": "b1f4babc-ba39-4ec8-8448-abe3f468c862",
  "status": "completed",
  "answer": "已为客户 1（北栈科技）生成 2026-09 月报，写入成功。\n\n**报告状态**（来自 `generate_monthly_report`）\n- 报告 ID：1；状态：SUCCESS；语言：zh；生成时间：2027-01-02 14:58:14；四个章节（总体概览、关键词表现、流量分析、下月建议）均已生成成功。\n\n**核心指标**（来自 `generate_monthly_report` 返回的 metrics）\n| 指标 | 2026-09 | 2026-08 | 环比 changeRate | 2025-09 | 同比 changeRate |\n|---|---|---|---|---|---|\n| 自然流量 | 7000 | 10000 | -0.3 | 9600 | -0.2708 |\n| 关键词数 | 760 | 800 | -0.05 | 750 | 0.0133 |\n| 前 10 词数 | 36 | 40 | -0.1 | 40 | -0.1 |\n| 外链数 | 400 | 400 | 0.0 | 398 | 0.005 |\n| 引用域 | 100 | 100 | 0.0 | 99 | 0.0101 |\n\n**结构变化**（来自 `generate_monthly_report` 的 top10Changes 和 keywordChanges）\n- 掉出前 10 名：企业博客写作 3→18、内容营销方案 7→22、博客排名因素 5→已无排名（原页面 /blog/guide-c）。\n- 上升：北栈官网 9→8；保持不变：北栈产品介绍 第 4。\n- 新增追踪词：无；丢失追踪词：博客排名因素。\n- 汇总层面的前 10 词数由 40 降至 36，即减少 4 个，但追踪词中只能看到 3 个掉出前 10 名、没有新增词，因此**还差 1 个词对不上**；当前工具不提供这 1 个词的名称，所以月报中未对它作解释。\n- 外链与引用域均环比持平（400 / 100），本期变化不体现在外链或引用域上。\n\n**注意事项**：以上均为环比，以及同比数字，工具未给出涨跌原因，月报也仅陈述已计算数字，未补充未提供的原因。若需进一步查页面级归因（get_page_traffic_changes）或缺失关键词，我可以继续查数。",
  "pending_actions": [],
  "steps": [
    {
      "tool": "list_clients",
      "args": {},
      "result_summary": "[{\"id\":1,\"name\":\"北栈科技\",\"reportLanguage\":\"zh\"},{\"id\":2,\"name\":\"南湾家居\",\"reportLanguage\":\"zh\"},{\"id\":3,\"name\":\"东岸留学\",\"reportLanguage\":\"zh\"},{\"id\":4,\"name\":\"西岭户外\",\"reportLanguage\":\"zh\"},{\"id\":5,\"name\":\"Northwind Legal\",\"reportLanguage\":\"en\"}]"
    },
    {
      "tool": "generate_monthly_report",
      "args": {
        "clientId": 1,
        "month": "2026-09",
        "language": "zh"
      },
      "result_summary": "{\"id\":1,\"clientId\":1,\"statMonth\":\"2026-09-01\",\"language\":\"zh\",\"status\":\"SUCCESS\",\"metrics\":{\"monthOverMonth\":{\"backlinks\":{\"baseline\":400,\"changeRate\":0.0,\"current\":400},\"baselineMonth\":\"2026-08-01\",\"clientId\":1,\"organicKeywords\":{\"baseline\":800,\"changeRate\":-0.05,\"current\":760},\"organicTraffic\":{\"baseline\":10000,\"changeRate\":-0.3,\"current\":7000},\"referringDomains\":{\"baseline\":100,\"changeRate\":0.…"
    }
  ]
}
```

```bash
curl http://localhost:8080/api/reports/1
```

完整返回里还有 `metrics` 和四个 `sections`。用来确认写库成功的字段是：

```json
{
  "id": 1,
  "clientId": 1,
  "statMonth": "2026-09-01",
  "language": "zh",
  "status": "SUCCESS",
  "createdAt": "2027-01-02T14:58:14.430831"
}
```

再问一次，这次拒绝。Agent 说明已取消，报告 1 还在，报告 2 不存在：

```bash
curl -X POST http://localhost:8000/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"帮客户 1 生成 2026-09 的月报"}'
```

```json
{
  "thread_id": "da8eee67-9eb2-4af5-9e1e-6d3a68835f1c",
  "status": "needs_confirmation",
  "answer": "即将执行 generate_monthly_report，该操作会写入数据库。请调用 POST /confirm，传入 approve 或 reject。",
  "pending_actions": [
    {
      "tool": "generate_monthly_report",
      "args": {
        "clientId": 1,
        "month": "2026-09",
        "language": "zh"
      },
      "description": "生成月报会写入数据库，需要人工确认\n\nTool: generate_monthly_report\nArgs: {'clientId': 1, 'month': '2026-09', 'language': 'zh'}"
    }
  ],
  "steps": [
    {
      "tool": "list_clients",
      "args": {},
      "result_summary": "[{\"id\":1,\"name\":\"北栈科技\",\"reportLanguage\":\"zh\"},{\"id\":2,\"name\":\"南湾家居\",\"reportLanguage\":\"zh\"},{\"id\":3,\"name\":\"东岸留学\",\"reportLanguage\":\"zh\"},{\"id\":4,\"name\":\"西岭户外\",\"reportLanguage\":\"zh\"},{\"id\":5,\"name\":\"Northwind Legal\",\"reportLanguage\":\"en\"}]"
    }
  ]
}
```

```bash
curl -X POST http://localhost:8000/confirm \
  -H 'Content-Type: application/json' \
  -d '{"thread_id":"da8eee67-9eb2-4af5-9e1e-6d3a68835f1c","decision":"reject"}'
```

```json
{
  "thread_id": "da8eee67-9eb2-4af5-9e1e-6d3a68835f1c",
  "status": "completed",
  "answer": "已确认客户 1 是「北栈科技」，报告语言为中文。\n\n我已调用 `generate_monthly_report` 请求生成 2026-09 月报，但该请求被人工拒绝了，因此**月报未生成，也未写入数据库**。\n\n需要我改为先拉取该月的环比、页面、关键词和外链数据，供你先核对内容，再决定是否需要生成报告吗？",
  "pending_actions": [],
  "steps": [
    {
      "tool": "list_clients",
      "args": {},
      "result_summary": "[{\"id\":1,\"name\":\"北栈科技\",\"reportLanguage\":\"zh\"},{\"id\":2,\"name\":\"南湾家居\",\"reportLanguage\":\"zh\"},{\"id\":3,\"name\":\"东岸留学\",\"reportLanguage\":\"zh\"},{\"id\":4,\"name\":\"西岭户外\",\"reportLanguage\":\"zh\"},{\"id\":5,\"name\":\"Northwind Legal\",\"reportLanguage\":\"en\"}]"
    },
    {
      "tool": "generate_monthly_report",
      "args": {
        "clientId": 1,
        "month": "2026-09",
        "language": "zh"
      },
      "result_summary": "User rejected the tool call for `generate_monthly_report` with reason: 用户拒绝生成月报，不要执行 generate_monthly_report。"
    }
  ]
}
```

```bash
curl -i http://localhost:8080/api/reports/2
```

```http
HTTP/1.1 404
{"timestamp":"2027-01-02T06:58:37.278Z","status":404,"error":"Not Found","path":"/api/reports/2"}
```

## 示例问题和输出

问题：

> 客户 1 在 2026-09 流量为什么下降？

一次合理的运行会调用 `list_clients`、`get_month_over_month`、`get_page_traffic_changes`、`get_keyword_changes` 或 `get_top10_changes`，以及 `get_backlink_changes`。多调用同比、趋势这类只读工具也可以。

示例数据里，客户 1 的自然流量从 10000 降到 7000。`/blog/guide-a`、`/blog/guide-b`、`/blog/guide-c` 下跌，对应博客词掉出前 10，外链没有变化。回答应引用这些工具结果，并写明数字来自哪个工具。

一次缩短后的 `/ask` 返回类似这样：

```json
{
  "thread_id": "6572bf72-22a8-47e9-949b-174bcc6fd266",
  "status": "completed",
  "answer": "客户 1 在 2026-09 的自然流量从 10000 降到 7000，环比 -30%。数字来自 get_month_over_month。下降集中在 /blog/guide-a、/blog/guide-b、/blog/guide-c，来自 get_page_traffic_changes。对应博客词掉出前 10，来自 get_top10_changes。get_backlink_changes 返回空列表，外链没有变化。",
  "pending_actions": [],
  "steps": [
    {"tool": "get_month_over_month", "args": {"clientId": 1, "month": "2026-09"}, "result_summary": "... organicTraffic current 7000, baseline 10000, changeRate -0.3000 ..."},
    {"tool": "get_page_traffic_changes", "args": {"clientId": 1, "month": "2026-09"}, "result_summary": "... /blog/guide-a 1500 -> 400 ..."},
    {"tool": "get_backlink_changes", "args": {"clientId": 1, "month": "2026-09"}, "result_summary": "{\"gained\":[],\"lost\":[]}"}
  ]
}
```


提示词改动和前后对比见 [`docs/prompt-iterations.md`](docs/prompt-iterations.md)。

## 为什么生成月报要人工确认

`generate_monthly_report` 是唯一会写数据库的 MCP 工具。它还会走月报生成流程，比只读查询更慢、成本更高。所以 Agent 在真正执行前会暂停，必须通过 `/confirm` 批准或拒绝。

## 评测

两个服务都启动后：

```bash
cd agent-python
source .venv/bin/activate
python eval.py
```

脚本会问 6 个问题，并核对实际调用了哪些工具：

1. 客户 1 在 2026-09 流量为什么下降
2. 客户 2 在 2026-09 流量为什么上升
3. 先列出客户，再查客户 5 的报告语言
4. 客户 1 在 2026-09 外链有没有变化
5. 给客户 1 生成 2026-09 中文月报。这一题必须停在确认；脚本随后会拒绝写库
6. 再要求生成同一份月报，然后批准。脚本会核对返回了报告 ID，并且 `GET /api/reports/{id}` 能读到已保存的记录

必调工具都出现就算通过。多调用了只读工具，不判失败。
