import json
from unittest.mock import AsyncMock, patch

import httpx
import pytest
from fastapi.testclient import TestClient

from app.main import app, orchestrator
from app.models import SearchResponse
from app.services.gmi_chat import build_tools
from app.services.tool_calls import ToolTurn


@pytest.mark.parametrize("raw", [
    "null", "[]", "{}", '{"query":"a","limit":"2"}', '{"query":"a","limit":21}',
    '{"query":"a","query":"b"}', '{"query":""}', '{"query":"q","deep_scrape":"false"}',
])
def test_reject_invalid_search(raw):
    with pytest.raises(ValueError):
        ToolTurn(build_tools(True, False), "1024x1024").validate("firecrawl_search", raw)


def test_normalize_before_duplicate_check():
    turn = ToolTurn(build_tools(True, False), "1024x1024")
    turn.validate("firecrawl_search", '{"query":"weather"}')
    with pytest.raises(ValueError, match="Duplicate"):
        turn.validate("firecrawl_search", '{"limit":5,"query":" weather "}')


def post():
    return TestClient(app).post("/v1/chat/stream", headers={"X-GMI-API-Key": "test"},
        json={"messages": [{"role": "user", "content": "test"}], "enable_web_search": True}).text


def test_duplicate_and_invalid_calls_do_not_repeat_provider_requests():
    async def stream(**kwargs):
        if kwargs["messages"][-1]["role"] == "tool":
            assert [m["tool_call_id"] for m in kwargs["messages"] if m["role"] == "tool"] == ["a", "b", "c"]
            yield "delta", "Finished"
            return
        for index, name, args in [(1, "b", '{"query":"same"}'), (0, "a", '{"query":"same"}'), (2, "c", "null")]:
            yield "tool_call_chunk", {"index": index, "id": name,
                "function": {"name": "firecrawl_search", "arguments": args}}

    search = AsyncMock(return_value=SearchResponse(query="same", used_api_key=False, results=[]))
    with patch.object(orchestrator, "_stream_completion", stream), patch.object(orchestrator.firecrawl, "search", search):
        body = post()
    search.assert_awaited_once()
    assert "Duplicate call skipped" in body and "Invalid tool arguments" in body
    assert body.count("event: tool_result") == 3 and "Finished" in body


def test_final_round_returns_an_answer_without_tools():
    rounds = []

    async def stream(**kwargs):
        rounds.append(kwargs["tools"])
        if kwargs["tools"] is None:
            yield "delta", "Final summary"
            return
        yield "tool_call_chunk", {"index": 0, "function": {
            "name": "firecrawl_search", "arguments": json.dumps({"query": str(len(rounds))})}}

    search = AsyncMock(return_value=SearchResponse(query="sample", used_api_key=False, results=[]))
    with patch.object(orchestrator, "_stream_completion", stream), patch.object(orchestrator.firecrawl, "search", search):
        body = post()
    assert len(rounds) == 4 and rounds[-1] is None
    assert search.await_count == 3 and "Final summary" in body and "event: done" in body


def test_disconnected_provider_never_executes_partial_tool():
    frame = {"choices": [{"delta": {"tool_calls": [{"index": 0, "function": {
        "name": "firecrawl_search", "arguments": '{"query":"example"}'}}]}}]}
    transport = httpx.MockTransport(lambda _: httpx.Response(200, text="data: " + json.dumps(frame) + "\n\n"))
    fake = httpx.AsyncClient(transport=transport)
    with patch("app.services.gmi_chat.httpx.AsyncClient", return_value=fake), \
            patch.object(orchestrator.firecrawl, "search", new=AsyncMock()) as search:
        body = post()
    assert "event: error" in body and "event: done" not in body
    search.assert_not_awaited()
