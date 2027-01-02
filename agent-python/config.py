"""Runtime settings. Keys come only from environment variables."""

from __future__ import annotations

import os


def mcp_server_url() -> str:
    return os.environ.get("MCP_SERVER_URL", "http://localhost:8080/mcp").rstrip("/")


def deepseek_api_key() -> str:
    key = os.environ.get("DEEPSEEK_API_KEY", "").strip()
    if not key:
        raise RuntimeError(
            "DEEPSEEK_API_KEY is required. The Python Agent cannot fall back to mock mode."
        )
    return key


def deepseek_base_url() -> str:
    return os.environ.get("DEEPSEEK_BASE_URL", "https://api.deepseek.com").rstrip("/")


def deepseek_model() -> str:
    return os.environ.get("DEEPSEEK_MODEL", "deepseek-flash")


TOOL_CALL_LIMIT = 10
AGENT_HOST = os.environ.get("AGENT_HOST", "0.0.0.0")
AGENT_PORT = int(os.environ.get("AGENT_PORT", "8000"))
