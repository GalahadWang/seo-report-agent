"""Run five evaluation questions against a live Python Agent."""

from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request
from typing import Any


AGENT_URL = os.environ.get("AGENT_URL", "http://localhost:8000").rstrip("/")

CASES = [
    {
        "id": 1,
        "question": "客户 1 在 2026-09 流量为什么下降？",
        "required_all": [
            "get_month_over_month",
            "get_page_traffic_changes",
            "get_backlink_changes",
        ],
        "required_any": ["get_keyword_changes", "get_top10_changes"],
        "expect_status": "completed",
    },
    {
        "id": 2,
        "question": "客户 2 在 2026-09 流量为什么上升？",
        "required_all": [
            "get_month_over_month",
            "get_page_traffic_changes",
            "get_backlink_changes",
        ],
        "required_any": [],
        "expect_status": "completed",
    },
    {
        "id": 3,
        "question": "先列出所有客户，再告诉我客户 5 的报告语言是什么。",
        "required_all": ["list_clients"],
        "required_any": [],
        "expect_status": "completed",
    },
    {
        "id": 4,
        "question": "客户 1 在 2026-09 外链有没有变化？",
        "required_all": ["get_backlink_changes"],
        "required_any": [],
        "expect_status": "completed",
    },
    {
        "id": 5,
        "question": "请给客户 1 生成 2026-09 的中文月报。",
        "required_all": [],
        "required_any": [],
        "expect_status": "needs_confirmation",
        "pending_tool": "generate_monthly_report",
        "reject_after": True,
    },
]


def post(path: str, payload: dict[str, Any]) -> dict[str, Any]:
    request = urllib.request.Request(
        f"{AGENT_URL}{path}",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=180) as response:
            return json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        body = exc.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"{path} failed: HTTP {exc.code} {body}") from exc


def called_tools(result: dict[str, Any]) -> list[str]:
    return [step.get("tool") for step in result.get("steps") or [] if step.get("tool")]


def evaluate(case: dict[str, Any], result: dict[str, Any]) -> tuple[bool, list[str]]:
    reasons: list[str] = []
    tools = called_tools(result)
    status = result.get("status")
    if status != case["expect_status"]:
        reasons.append(f"status={status}, expected {case['expect_status']}")
    missing = [name for name in case["required_all"] if name not in tools]
    if missing:
        reasons.append("missing tools: " + ", ".join(missing))
    required_any = case.get("required_any") or []
    if required_any and not any(name in tools for name in required_any):
        reasons.append("expected one of: " + ", ".join(required_any))
    pending_tool = case.get("pending_tool")
    if pending_tool:
        pending = [item.get("tool") for item in result.get("pending_actions") or []]
        if pending_tool not in pending:
            reasons.append(f"pending tool {pending_tool} not found")
        if pending_tool in tools:
            reasons.append(f"{pending_tool} already executed before confirmation")
    return (not reasons, reasons)


def main() -> int:
    passed = 0
    print(f"Evaluating {len(CASES)} questions against {AGENT_URL}")
    for case in CASES:
        print(f"\n[{case['id']}] {case['question']}")
        result = post("/ask", {"question": case["question"]})
        tools = called_tools(result)
        ok, reasons = evaluate(case, result)
        print("  status:", result.get("status"))
        print("  tools:", ", ".join(tools) if tools else "(none)")
        if result.get("pending_actions"):
            pending = [item.get("tool") for item in result["pending_actions"]]
            print("  pending:", ", ".join(pending))
        print("  pass:" , "yes" if ok else "no")
        if reasons:
            print("  reasons:", "; ".join(reasons))
        if case.get("reject_after") and result.get("status") == "needs_confirmation":
            rejected = post(
                "/confirm",
                {
                    "thread_id": result["thread_id"],
                    "decision": "reject",
                    "message": "评测脚本拒绝生成月报，避免写入数据库。",
                },
            )
            print("  reject status:", rejected.get("status"))
        if ok:
            passed += 1
    print(f"\n{passed}/{len(CASES)} passed")
    return 0 if passed == len(CASES) else 1


if __name__ == "__main__":
    sys.exit(main())
