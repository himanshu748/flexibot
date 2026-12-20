import json
from collections.abc import AsyncIterator
from typing import Any
from unittest.mock import AsyncMock, patch

import pytest
from fastapi.testclient import TestClient

from app.main import app, orchestrator
from app.config import settings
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


def test_chat_stream_with_tool_calling_firecrawl_and_agentbox(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setattr(settings, "gmi_agentbox_api_key", "server-box")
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
        patch.object(orchestrator.agentbox, "execute", new=AsyncMock(return_value=fake_sandbox)) as execute,
        patch.object(orchestrator.agentbox, "pause", new=AsyncMock(return_value={"status": "paused"})) as pause,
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
    assert execute.await_args.kwargs["api_key"] == "server-box"
    pause.assert_awaited_once_with("sbx_123", api_key="server-box")
    assert "event: sources" in resp.text
    assert "https://www.gmicloud.ai" in resp.text
    assert "event: sandbox" in resp.text
    assert "sbx_123" in resp.text
    assert "event: reasoning" in resp.text
    assert "event: delta" in resp.text
    assert "GMI Cloud is live and 42 was printed." in resp.text
    assert "event: done" in resp.text
    assert json.loads(resp.text.split("event: done\ndata: ")[1]) == {
        "model": settings.default_think_model,
        "sandbox_id": "sbx_123",
        "sandbox_status": "paused",
        "sandbox_paused": True,
    }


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



@pytest.mark.parametrize("auto_pause,pause_result,expected_status", [
    (True, {"status": "paused"}, "paused"),
    (True, {"status": "pausing"}, "pausing"),
    (True, RuntimeError("pause failed"), "unknown"),
    (True, {}, "unknown"),
    (True, {"status": " "}, "unknown"),
    (True, {"status": object()}, "unknown"),
    (False, {"status": "paused"}, "running"),
], ids=["paused", "pausing", "pause-failed", "missing-status", "blank-status",
        "invalid-status", "auto-pause-disabled"])
def test_inference_error_after_agentbox(auto_pause: bool, pause_result: Any, expected_status: str) -> None:
    async def completion(**kwargs: Any) -> AsyncIterator[tuple[str, Any]]:
        if kwargs["messages"][-1]["role"] == "tool":
            raise RuntimeError("upstream unavailable")
        yield "tool_call_chunk", {
            "index": 0,
            "id": "call_1",
            "function": {"name": "agentbox_run", "arguments": '{"command":"pwd"}'},
        }

    result = SandboxExecResponse(sandbox_id="sbx_new", status="completed", exit_code=0, stdout="/", stderr="")
    pause = (AsyncMock(side_effect=pause_result) if isinstance(pause_result, Exception)
             else AsyncMock(return_value=pause_result))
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

    assert resp.status_code == 200
    frames = [frame.splitlines() for frame in resp.text.strip().split("\n\n")]
    assert [frame[0] for frame in frames] == [
        "event: tool_start", "event: sandbox", "event: tool_result", "event: error",
    ]
    sandbox = json.loads(frames[1][1].removeprefix("data: "))
    assert sandbox["sandbox_id"] == "sbx_new"
    assert json.loads(frames[-1][1].removeprefix("data: ")) == {
        "message": "GMI Cloud inference error: upstream unavailable",
        "sandbox_id": "sbx_new",
        "sandbox_status": expected_status,
        "sandbox_paused": expected_status == "paused",
    }
    if auto_pause:
        pause.assert_awaited_once_with("sbx_new", api_key="box-key")
    else:
        pause.assert_not_awaited()


def test_inference_error_before_using_existing_sandbox_does_not_report_state() -> None:
    async def completion(**kwargs: Any) -> AsyncIterator[tuple[str, Any]]:
        raise RuntimeError("upstream unavailable")
        yield  # Make this an async generator, like the actual completion stream.

    with (
        patch.object(orchestrator, "_stream_completion", new=completion),
        patch.object(orchestrator.agentbox, "pause", new=AsyncMock()) as pause,
    ):
        resp = client.post(
            "/v1/chat/stream",
            headers={"X-GMI-API-Key": "chat-key"},
            json={
                "messages": [{"role": "user", "content": "Hello"}],
                "enable_sandbox": True,
                "sandbox_id": "sbx_existing",
            },
        )

    assert resp.status_code == 200
    assert resp.text == 'event: error\ndata: {"message": "GMI Cloud inference error: upstream unavailable"}\n\n'
    pause.assert_not_awaited()


@pytest.mark.parametrize("device_key,server_key,expected", [
    ("device", "server", "device"),
    ("", "server", "server"),
    ("", "", "inference"),
])
def test_vm_status_key_precedence(monkeypatch, device_key, server_key, expected):
    monkeypatch.setattr(settings, "gmi_agentbox_api_key", server_key)
    status = AsyncMock(return_value={"sandbox_id": "demo", "status": "paused"})
    with patch.object(orchestrator.agentbox, "status", status):
        response = client.get("/v1/sandbox/demo/status", headers={
            "X-GMI-API-Key": "inference", "X-Agentbox-API-Key": device_key,
        })
    assert response.json()["status"] == "paused"
    status.assert_awaited_once_with("demo", api_key=expected)


def test_async_pause_acceptance_is_not_confirmation():
    from types import SimpleNamespace
    with patch.object(orchestrator.agentbox, "_build_client") as build:
        build.return_value.sandboxes.pause.return_value = SimpleNamespace(state="pausing")
        response = client.post("/v1/sandbox/demo/pause")
    assert response.json() == {"sandbox_id": "demo", "status": "pausing"}


@pytest.mark.parametrize("name", ["agentbox_run", "firecrawl_search", "COMPOSIO_SEND"])
def test_disabled_tool_stays_off(name: str) -> None:
    async def completion(**kwargs: Any) -> AsyncIterator[tuple[str, Any]]:
        if kwargs["messages"][-1]["role"] == "tool":
            yield "delta", "Tool unavailable"
            return
        yield "tool_call_chunk", {"index": 0, "id": "call_1", "function": {"name": name, "arguments": "{}"}}

    with (
        patch.object(orchestrator, "_stream_completion", new=completion),
        patch.object(orchestrator.agentbox, "execute", new=AsyncMock()) as run,
        patch.object(orchestrator.firecrawl, "search", new=AsyncMock()) as search,
        patch.object(orchestrator.composio, "execute_tool", new=AsyncMock()) as action,
    ):
        response = client.post("/v1/chat/stream", headers={"X-GMI-API-Key": "test"},
            json={"messages": [{"role": "user", "content": "Hello"}], "enable_web_search": False,
                  "enable_sandbox": False, "enable_composio": False})
    assert "Tool unavailable" in response.text
    run.assert_not_awaited()
    search.assert_not_awaited()
    action.assert_not_awaited()


def test_vm_list_reads_agentbox_sdk_page():
    from types import SimpleNamespace
    with patch.object(orchestrator.agentbox, "_build_client") as build:
        build.return_value.sandboxes.list.return_value = SimpleNamespace(
            items=[SimpleNamespace(id="vm", status="pausing", display_name="demo")])
        response = client.get("/v1/sandbox/list")
    assert response.json() == [{"sandbox_id": "vm", "status": "pausing", "display_name": "demo"}]
