"""FastAPI entry point for the SEO analysis agent."""

from __future__ import annotations

import uuid
from contextlib import asynccontextmanager
from typing import Any, Literal

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from config import TOOL_CALL_LIMIT
from seo_agent import runtime


class AskRequest(BaseModel):
    question: str = Field(min_length=1)
    thread_id: str | None = None


class ConfirmRequest(BaseModel):
    thread_id: str = Field(min_length=1)
    decision: Literal["approve", "reject"]
    message: str | None = None


@asynccontextmanager
async def lifespan(_app: FastAPI):
    await runtime.start()
    yield


app = FastAPI(title="SEO Analysis Agent", lifespan=lifespan)


def _limit_error(exc: Exception) -> bool:
    name = type(exc).__name__
    text = str(exc)
    return "ToolCallLimitExceeded" in name or "tool call limit" in text.lower()


@app.post("/ask")
async def ask(request: AskRequest) -> dict[str, Any]:
    thread_id = request.thread_id or str(uuid.uuid4())
    try:
        return await runtime.ask(request.question, thread_id)
    except Exception as exc:
        if _limit_error(exc):
            messages = await runtime._messages(thread_id)
            from tracing import extract_steps

            return {
                "thread_id": thread_id,
                "status": "stopped",
                "answer": f"已达到单次最多 {TOOL_CALL_LIMIT} 次工具调用上限，已停止继续查数。",
                "pending_actions": [],
                "steps": extract_steps(messages),
            }
        raise HTTPException(status_code=500, detail=str(exc)) from exc


@app.post("/confirm")
async def confirm(request: ConfirmRequest) -> dict[str, Any]:
    try:
        return await runtime.confirm(request.thread_id, request.decision, request.message)
    except LookupError as exc:
        raise HTTPException(status_code=409, detail=str(exc)) from exc
    except Exception as exc:
        if _limit_error(exc):
            from tracing import extract_steps

            messages = await runtime._messages(request.thread_id)
            return {
                "thread_id": request.thread_id,
                "status": "stopped",
                "answer": f"已达到单次最多 {TOOL_CALL_LIMIT} 次工具调用上限，已停止继续查数。",
                "pending_actions": [],
                "steps": extract_steps(messages),
            }
        raise HTTPException(status_code=500, detail=str(exc)) from exc
