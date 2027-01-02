"""Turn LangGraph messages and interrupts into API-friendly traces."""

from __future__ import annotations

import json
from typing import Any


SUMMARY_LIMIT = 400


def message_text(content: Any) -> str:
    if content is None:
        return ""
    if isinstance(content, str):
        return content
    if isinstance(content, list):
        parts: list[str] = []
        for item in content:
            if isinstance(item, str):
                parts.append(item)
            elif isinstance(item, dict):
                text = item.get("text") or item.get("content")
                if text:
                    parts.append(str(text))
            else:
                text = getattr(item, "text", None)
                if text:
                    parts.append(str(text))
        return "\n".join(parts)
    return str(content)


def summarize(value: Any, limit: int = SUMMARY_LIMIT) -> str:
    if value is None:
        return ""
    if isinstance(value, str):
        text = value
    else:
        try:
            text = json.dumps(value, ensure_ascii=False, default=str)
        except TypeError:
            text = str(value)
    text = " ".join(text.split())
    if len(text) <= limit:
        return text
    return text[: limit - 1] + "…"


def _tool_calls(message: Any) -> list[dict[str, Any]]:
    calls = getattr(message, "tool_calls", None)
    if not calls and isinstance(message, dict):
        calls = message.get("tool_calls")
    if not calls:
        return []
    normalized = []
    for call in calls:
        if isinstance(call, dict):
            normalized.append(
                {
                    "id": call.get("id"),
                    "name": call.get("name"),
                    "args": call.get("args") or {},
                }
            )
        else:
            normalized.append(
                {
                    "id": getattr(call, "id", None),
                    "name": getattr(call, "name", None),
                    "args": getattr(call, "args", {}) or {},
                }
            )
    return normalized


def extract_steps(messages: list[Any]) -> list[dict[str, Any]]:
    pending: dict[str, dict[str, Any]] = {}
    steps: list[dict[str, Any]] = []
    for message in messages:
        for call in _tool_calls(message):
            call_id = call.get("id") or f"{call.get('name')}-{len(pending)}"
            pending[call_id] = {
                "tool": call.get("name"),
                "args": call.get("args") or {},
                "result_summary": "",
            }
        msg_type = getattr(message, "type", None) or (
            message.get("type") if isinstance(message, dict) else None
        )
        if msg_type != "tool":
            continue
        call_id = getattr(message, "tool_call_id", None)
        if call_id is None and isinstance(message, dict):
            call_id = message.get("tool_call_id")
        content = getattr(message, "content", None)
        if content is None and isinstance(message, dict):
            content = message.get("content")
        name = getattr(message, "name", None)
        if name is None and isinstance(message, dict):
            name = message.get("name")
        step = pending.pop(call_id, None) if call_id else None
        if step is None:
            step = {"tool": name, "args": {}, "result_summary": ""}
        step["result_summary"] = summarize(message_text(content) or content)
        steps.append(step)
    return steps


def last_ai_text(messages: list[Any]) -> str:
    for message in reversed(messages):
        msg_type = getattr(message, "type", None) or (
            message.get("type") if isinstance(message, dict) else None
        )
        if msg_type not in {"ai", "AIMessage"}:
            role = message.get("role") if isinstance(message, dict) else None
            if role != "assistant":
                continue
        if _tool_calls(message):
            continue
        content = getattr(message, "content", None)
        if content is None and isinstance(message, dict):
            content = message.get("content")
        text = message_text(content).strip()
        if text:
            return text
    return ""


def interrupt_payloads(result: Any) -> list[Any]:
    interrupts = getattr(result, "interrupts", None)
    if interrupts:
        return list(interrupts)
    if isinstance(result, dict):
        raw = result.get("__interrupt__") or result.get("interrupts") or []
        return list(raw)
    return []


def pending_actions(interrupts: list[Any]) -> list[dict[str, Any]]:
    actions: list[dict[str, Any]] = []
    for item in interrupts:
        value = getattr(item, "value", item)
        if isinstance(value, dict) and "action_requests" in value:
            for request in value.get("action_requests") or []:
                actions.append(
                    {
                        "tool": request.get("name"),
                        "args": request.get("args") or {},
                        "description": request.get("description") or "",
                    }
                )
        elif isinstance(value, dict) and value.get("name"):
            actions.append(
                {
                    "tool": value.get("name"),
                    "args": value.get("args") or {},
                    "description": value.get("description") or "",
                }
            )
    return actions
