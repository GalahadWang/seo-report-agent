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

The script asks five questions and checks the tools that were actually called:

1. Why did traffic drop for client 1 in 2026-09?
2. Why did traffic rise for client 2 in 2026-09?
3. List clients, then report client 5's language.
4. Did backlinks change for client 1 in 2026-09?
5. Generate a Chinese monthly report for client 1 in 2026-09. This case must stop for confirmation. The script then rejects the write.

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

脚本会问 5 个问题，并核对实际调用了哪些工具：

1. 客户 1 在 2026-09 流量为什么下降
2. 客户 2 在 2026-09 流量为什么上升
3. 先列出客户，再查客户 5 的报告语言
4. 客户 1 在 2026-09 外链有没有变化
5. 给客户 1 生成 2026-09 中文月报。这一题必须停在确认；脚本随后会拒绝写库

必调工具都出现就算通过。多调用了只读工具，不判失败。
