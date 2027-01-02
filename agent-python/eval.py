"""Run evaluation questions against a live Python Agent."""

from __future__ import annotations

import json
import os
import re
import sys
import urllib.error
import urllib.request
from typing import Any


AGENT_URL = os.environ.get("AGENT_URL", "http://localhost:8000").rstrip("/")
JAVA_URL = os.environ.get("JAVA_URL", "http://localhost:8080").rstrip("/")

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
    {
        "id": 6,
        "question": "帮客户 1 生成 2026-09 的月报",
        "required_all": [],
        "required_any": [],
        "expect_status": "needs_confirmation",
        "pending_tool": "generate_monthly_report",
        "approve_after": True,
    },
]


def request_json(method: str, url: str, payload: dict[str, Any] | None = None) -> dict[str, Any]:
    data = None if payload is None else json.dumps(payload).encode("utf-8")
    headers = {"Content-Type": "application/json"} if payload is not None else {}
    request = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=180) as response:
            return json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        body = exc.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"{method} {url} failed: HTTP {exc.code} {body}") from exc


def post(path: str, payload: dict[str, Any]) -> dict[str, Any]:
    return request_json("POST", f"{AGENT_URL}{path}", payload)


def called_tools(result: dict[str, Any]) -> list[str]:
    return [step.get("tool") for step in result.get("steps") or [] if step.get("tool")]


def tool_summary(result: dict[str, Any], tool_name: str) -> str:
    for step in result.get("steps") or []:
        if step.get("tool") == tool_name:
            return str(step.get("result_summary") or "")
    return ""


def report_id_from_summary(summary: str) -> int | None:
    match = re.search(r'"id"\s*:\s*(\d+)', summary)
    if match:
        return int(match.group(1))
    match = re.search(r"报告 ID[：:]\s*(\d+)", summary)
    if match:
        return int(match.group(1))
    return None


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


def confirm_reject(result: dict[str, Any]) -> tuple[bool, list[str], dict[str, Any]]:
    rejected = post(
        "/confirm",
        {
            "thread_id": result["thread_id"],
            "decision": "reject",
            "message": "评测脚本拒绝生成月报，避免写入数据库。",
        },
    )
    reasons: list[str] = []
    if rejected.get("status") != "completed":
        reasons.append(f"reject status={rejected.get('status')}, expected completed")
    summary = tool_summary(rejected, "generate_monthly_report")
    if "rejected" not in summary.lower() and "拒绝" not in (rejected.get("answer") or ""):
        reasons.append("reject did not cancel generate_monthly_report")
    if report_id_from_summary(summary) is not None:
        reasons.append("reject still returned a report id")
    return (not reasons, reasons, rejected)


def confirm_approve(result: dict[str, Any]) -> tuple[bool, list[str], dict[str, Any]]:
    approved = post(
        "/confirm",
        {
            "thread_id": result["thread_id"],
            "decision": "approve",
        },
    )
    reasons: list[str] = []
    if approved.get("status") != "completed":
        reasons.append(f"approve status={approved.get('status')}, expected completed")
    tools = called_tools(approved)
    if "generate_monthly_report" not in tools:
        reasons.append("approve did not execute generate_monthly_report")
    summary = tool_summary(approved, "generate_monthly_report")
    report_id = report_id_from_summary(summary) or report_id_from_summary(approved.get("answer") or "")
    if report_id is None:
        reasons.append("approve response did not include a report id")
        return (False, reasons, approved)
    try:
        report = request_json("GET", f"{JAVA_URL}/api/reports/{report_id}")
    except RuntimeError as exc:
        reasons.append(str(exc))
        return (False, reasons, approved)
    if report.get("id") != report_id:
        reasons.append(f"GET /api/reports/{report_id} returned id={report.get('id')}")
    if report.get("clientId") != 1:
        reasons.append(f"saved report clientId={report.get('clientId')}, expected 1")
    approved["saved_report_id"] = report_id
    return (not reasons, reasons, approved)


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
        if ok and case.get("reject_after") and result.get("status") == "needs_confirmation":
            reject_ok, reject_reasons, rejected = confirm_reject(result)
            print("  reject status:", rejected.get("status"))
            if not reject_ok:
                ok = False
                reasons.extend(reject_reasons)
        if ok and case.get("approve_after") and result.get("status") == "needs_confirmation":
            approve_ok, approve_reasons, approved = confirm_approve(result)
            print("  approve status:", approved.get("status"))
            if approved.get("saved_report_id") is not None:
                print("  saved report id:", approved["saved_report_id"])
            if not approve_ok:
                ok = False
                reasons.extend(approve_reasons)
        print("  pass:", "yes" if ok else "no")
        if reasons:
            print("  reasons:", "; ".join(reasons))
        if ok:
            passed += 1
    print(f"\n{passed}/{len(CASES)} passed")
    return 0 if passed == len(CASES) else 1


if __name__ == "__main__":
    sys.exit(main())
