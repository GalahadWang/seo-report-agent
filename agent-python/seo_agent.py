"""LangChain agent that loads SEO tools from the Java MCP server."""

from __future__ import annotations

from typing import Any

from langchain.agents import create_agent
from langchain.agents.middleware import HumanInTheLoopMiddleware, ToolCallLimitMiddleware
from langchain_mcp_adapters.client import MultiServerMCPClient
from langchain_openai import ChatOpenAI
from langgraph.checkpoint.memory import InMemorySaver
from langgraph.types import Command

from config import (
    TOOL_CALL_LIMIT,
    deepseek_api_key,
    deepseek_base_url,
    deepseek_model,
    mcp_server_url,
)
from prompts import SYSTEM_PROMPT
from tracing import extract_steps, interrupt_payloads, last_ai_text, pending_actions


class SeoAgentRuntime:
    def __init__(self) -> None:
        self.client: MultiServerMCPClient | None = None
        self.agent: Any = None
        self.tool_names: list[str] = []
        self.checkpointer = InMemorySaver()

    async def start(self) -> None:
        deepseek_api_key()
        self.client = MultiServerMCPClient(
            {
                "seo": {
                    "transport": "http",
                    "url": mcp_server_url(),
                    "timeout": 180,
                    "sse_read_timeout": 180,
                }
            }
        )
        tools = await self.client.get_tools()
        self.tool_names = [tool.name for tool in tools]
        if not self.tool_names:
            raise RuntimeError(f"No MCP tools loaded from {mcp_server_url()}")

        model = ChatOpenAI(
            model=deepseek_model(),
            api_key=deepseek_api_key(),
            base_url=deepseek_base_url(),
            temperature=0,
            timeout=60,
        )
        self.agent = create_agent(
            model=model,
            tools=tools,
            system_prompt=SYSTEM_PROMPT,
            middleware=[
                ToolCallLimitMiddleware(run_limit=TOOL_CALL_LIMIT, exit_behavior="error"),
                HumanInTheLoopMiddleware(
                    interrupt_on={
                        "generate_monthly_report": {
                            "allowed_decisions": ["approve", "reject"]
                        }
                    },
                    description_prefix="生成月报会写入数据库，需要人工确认",
                ),
            ],
            checkpointer=self.checkpointer,
        )

    def _config(self, thread_id: str) -> dict[str, Any]:
        return {"configurable": {"thread_id": thread_id}}

    async def _messages(self, thread_id: str) -> list[Any]:
        snapshot = await self.agent.aget_state(self._config(thread_id))
        values = getattr(snapshot, "values", None) or {}
        return list(values.get("messages") or [])

    async def _invoke(self, payload: Any, thread_id: str) -> Any:
        try:
            return await self.agent.ainvoke(
                payload,
                config=self._config(thread_id),
                version="v2",
            )
        except TypeError:
            return await self.agent.ainvoke(payload, config=self._config(thread_id))

    async def ask(self, question: str, thread_id: str) -> dict[str, Any]:
        result = await self._invoke(
            {"messages": [{"role": "user", "content": question}]},
            thread_id,
        )
        return await self._to_response(thread_id, result)

    async def confirm(self, thread_id: str, decision: str, message: str | None) -> dict[str, Any]:
        snapshot = await self.agent.aget_state(self._config(thread_id))
        interrupts = list(getattr(snapshot, "interrupts", None) or [])
        if not interrupts:
            tasks = getattr(snapshot, "tasks", None) or []
            for task in tasks:
                interrupts.extend(getattr(task, "interrupts", None) or [])
        if not interrupts:
            raise LookupError("当前会话没有待确认的操作")

        resume_decision: dict[str, Any] = {"type": decision}
        if decision == "reject":
            resume_decision["message"] = message or "用户拒绝生成月报，不要执行 generate_monthly_report。"

        result = await self._invoke(
            Command(resume={"decisions": [resume_decision]}),
            thread_id,
        )
        return await self._to_response(thread_id, result)

    async def _to_response(self, thread_id: str, result: Any) -> dict[str, Any]:
        messages = await self._messages(thread_id)
        steps = extract_steps(messages)
        interrupts = interrupt_payloads(result)
        if not interrupts:
            snapshot = await self.agent.aget_state(self._config(thread_id))
            interrupts = list(getattr(snapshot, "interrupts", None) or [])
        pending = pending_actions(interrupts)
        if pending:
            names = "、".join(action["tool"] or "unknown" for action in pending)
            return {
                "thread_id": thread_id,
                "status": "needs_confirmation",
                "answer": f"即将执行 {names}，该操作会写入数据库。请调用 POST /confirm，传入 approve 或 reject。",
                "pending_actions": pending,
                "steps": steps,
            }
        return {
            "thread_id": thread_id,
            "status": "completed",
            "answer": last_ai_text(messages),
            "pending_actions": [],
            "steps": steps,
        }


runtime = SeoAgentRuntime()
