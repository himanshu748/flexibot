from collections.abc import AsyncIterator
from typing import Any
from unittest.mock import AsyncMock, patch

import pytest
from fastapi.testclient import TestClient

from app.main import app, orchestrator
from app.models import ImageGenResponse, SandboxExecResponse, SearchResponse, SearchResultItem

client = TestClient(app)


def test_health_endpoint() -> None:
    resp = client.get("/health")
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "ok"
    assert body["firecrawl_keyless_available"] is True


def test_models_endpoint() -> None:
    resp = client.get("/v1/models")
    assert resp.status_code == 200
    models = resp.json()
    ids = {m["id"] for m in models}
    assert "deepseek-ai/DeepSeek-V4-Flash" in ids
    assert "deepseek-ai/DeepSeek-V4-Pro" in ids
    assert "gpt-image-2-generate" in ids


def test_chat_stream_requires_gmi_key() -> None:
    resp = client.post(
        "/v1/chat/stream",
        json={"messages": [{"role": "user", "content": "hi"}], "mode": "fast"},
    )
    assert resp.status_code == 200
    assert "event: error" in resp.text
    assert "Missing GMI Cloud API key" in resp.text


def test_chat_stream_with_tool_calling_firecrawl_and_agentbox() -> None:
    round_counter = {"n": 0}

    async def fake_stream_completion(
        *,
        gmi_key: str,
        model: str,
        messages: list[dict[str, Any]],
        tools: list[dict[str, Any]] | None,
    ) -> AsyncIterator[tuple[str, Any]]:
        round_counter["n"] += 1
        if round_counter["n"] == 1:
            yield (
                "tool_call_chunk",
                {
                    "index": 0,
                    "id": "call_fc_1",
                    "function": {"name": "firecrawl_search", "arguments": '{"query":"GMI Cloud"}'},
                },
            )
            yield (
                "tool_call_chunk",
                {
                    "index": 1,
                    "id": "call_ab_1",
                    "function": {"name": "agentbox_run", "arguments": '{"command":"python3 -c \'print(42)\'"}'},
                },
            )
        else:
            yield ("reasoning", "Checking search and sandbox output...")
            yield ("delta", "GMI Cloud is live and 42 was printed.")

    fake_search = SearchResponse(
        query="GMI Cloud",
        used_api_key=False,
        results=[SearchResultItem(title="GMI Cloud", url="https://www.gmicloud.ai", snippet="GPU Cloud")],
    )
    fake_sandbox = SandboxExecResponse(
        sandbox_id="sbx_123",
        status="completed",
        exit_code=0,
        stdout="42\n",
        stderr="",
    )

    with (
        patch.object(orchestrator, "_stream_completion", side_effect=fake_stream_completion),
        patch.object(orchestrator.firecrawl, "search", new=AsyncMock(return_value=fake_search)),
        patch.object(orchestrator.agentbox, "execute", new=AsyncMock(return_value=fake_sandbox)),
        patch.object(orchestrator.agentbox, "pause", new=AsyncMock()) as pause,
    ):
        resp = client.post(
            "/v1/chat/stream",
            headers={"X-GMI-API-Key": "test-key"},
            json={
                "messages": [{"role": "user", "content": "Search GMI Cloud and print 42"}],
                "mode": "think",
                "enable_web_search": True,
                "enable_sandbox": True,
            },
        )

    assert resp.status_code == 200
    pause.assert_awaited_once_with("sbx_123", api_key="test-key")
    assert "event: sources" in resp.text
    assert "https://www.gmicloud.ai" in resp.text
    assert "event: sandbox" in resp.text
    assert "sbx_123" in resp.text
    assert "event: reasoning" in resp.text
    assert "event: delta" in resp.text
    assert "GMI Cloud is live and 42 was printed." in resp.text
    assert "event: done" in resp.text


def test_imagine_mode_streams_image() -> None:
    fake_img = ImageGenResponse(
        request_id="req_1",
        model="gpt-image-2-generate",
        status="success",
        urls=["https://example.com/fox.png"],
    )
    with patch.object(orchestrator.image_client, "generate", new=AsyncMock(return_value=fake_img)):
        resp = client.post(
            "/v1/chat/stream",
            headers={"X-GMI-API-Key": "test-key"},
            json={
                "messages": [{"role": "user", "content": "A cyberpunk fox"}],
                "mode": "imagine",
            },
        )

    assert resp.status_code == 200
    assert "event: image" in resp.text
    assert "https://example.com/fox.png" in resp.text
    assert "event: done" in resp.text


def test_composio_toolkits_and_chat_tool_execution() -> None:
    toolkits_resp = client.get("/v1/composio/toolkits")
    assert toolkits_resp.status_code == 200
    slugs = {t["slug"] for t in toolkits_resp.json()}
    assert {"gmail", "github", "slack", "twitter"}.issubset(slugs)

    round_counter = {"n": 0}

    async def fake_stream(
        *,
        gmi_key: str,
        model: str,
        messages: list[dict[str, Any]],
        tools: list[dict[str, Any]] | None,
    ) -> AsyncIterator[tuple[str, Any]]:
        round_counter["n"] += 1
        if round_counter["n"] == 1:
            yield (
                "tool_call_chunk",
                {
                    "index": 0,
                    "id": "call_comp_1",
                    "function": {"name": "GMAIL_FETCH_EMAILS", "arguments": '{"max_results":1}'},
                },
            )
        else:
            yield ("delta", "You have 1 unread email.")

    fake_tools = [
        {
            "type": "function",
            "function": {"name": "GMAIL_FETCH_EMAILS", "description": "Fetch emails", "parameters": {"type": "object"}},
        }
    ]
    with (
        patch.object(orchestrator, "_stream_completion", side_effect=fake_stream),
        patch.object(
            orchestrator.composio,
            "create_session_and_tools",
            new=AsyncMock(return_value=("sess_1", fake_tools)),
        ),
        patch.object(
            orchestrator.composio,
            "execute_tool",
            new=AsyncMock(return_value={"result_type": "completed", "data": {"messages": [{"subject": "Hello"}]}}),
        ),
    ):
        resp = client.post(
            "/v1/chat/stream",
            headers={"X-GMI-API-Key": "test-key", "X-Composio-API-Key": "comp-key"},
            json={
                "messages": [{"role": "user", "content": "Check my Gmail"}],
                "mode": "fast",
                "enable_composio": True,
            },
        )

    assert resp.status_code == 200
    assert "event: composio" in resp.text
    assert "GMAIL_FETCH_EMAILS" in resp.text
    assert "You have 1 unread email." in resp.text



@pytest.mark.parametrize("auto_pause,pause_fails", [(True, False), (True, True), (False, False)])
def test_inference_error_after_agentbox(auto_pause: bool, pause_fails: bool) -> None:
    async def completion(**kwargs: Any) -> AsyncIterator[tuple[str, Any]]:
        if kwargs["messages"][-1]["role"] == "tool":
            raise RuntimeError("upstream unavailable")
        yield "tool_call_chunk", {
            "index": 0,
            "id": "call_1",
            "function": {"name": "agentbox_run", "arguments": '{"command":"pwd"}'},
        }

    result = SandboxExecResponse(sandbox_id="sbx_new", status="completed", exit_code=0, stdout="/", stderr="")
    pause = AsyncMock(side_effect=RuntimeError("pause failed") if pause_fails else None)
    with (
        patch.object(orchestrator, "_stream_completion", new=completion),
        patch.object(orchestrator.agentbox, "execute", new=AsyncMock(return_value=result)),
        patch.object(orchestrator.agentbox, "pause", new=pause),
    ):
        resp = client.post(
            "/v1/chat/stream",
            headers={"X-GMI-API-Key": "chat-key", "X-Agentbox-API-Key": "box-key"},
            json={
                "messages": [{"role": "user", "content": "Show the working directory"}],
                "enable_sandbox": True,
                "auto_pause_sandbox": auto_pause,
            },
        )

    assert "event: sandbox" in resp.text
    assert "event: error" in resp.text and "upstream unavailable" in resp.text
    assert "event: done" not in resp.text
    if auto_pause:
        pause.assert_awaited_once_with("sbx_new", api_key="box-key")
    else:
        pause.assert_not_awaited()
