from fastapi import FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import StreamingResponse

from app.config import settings
from app.models import (
    CURATED_MODELS,
    ChatRequest,
    ComposioAuthRequest,
    ComposioAuthResponse,
    ComposioToolkitStatus,
    ImageGenRequest,
    ImageGenResponse,
    ModelInfo,
    RuntimeKeys,
    SandboxExecRequest,
    SandboxExecResponse,
    SearchRequest,
    SearchResponse,
)
from app.services.agentbox_client import AgentboxConfigError, AgentboxService, resolve_agentbox_key
from app.services.composio_client import ComposioConfigError, ComposioService
from app.services.firecrawl_client import FirecrawlClient
from app.services.gmi_chat import GmiChatOrchestrator
from app.services.gmi_image_client import GmiImageClient

app = FastAPI(title="FlexiBot Backend (GMI Cloud + Agentbox + Firecrawl + Composio)", version="0.1.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)

firecrawl_client = FirecrawlClient()
agentbox_service = AgentboxService()
gmi_image_client = GmiImageClient()
composio_service = ComposioService()
orchestrator = GmiChatOrchestrator(
    firecrawl=firecrawl_client,
    agentbox=agentbox_service,
    image_client=gmi_image_client,
    composio=composio_service,
)


def extract_keys(
    x_gmi_api_key: str | None = Header(default=None),
    x_agentbox_api_key: str | None = Header(default=None),
    x_agentbox_agent_slug: str | None = Header(default=None),
    x_firecrawl_api_key: str | None = Header(default=None),
    x_composio_api_key: str | None = Header(default=None),
) -> RuntimeKeys:
    return RuntimeKeys(
        gmi_api_key=x_gmi_api_key,
        agentbox_api_key=x_agentbox_api_key,
        agentbox_agent_slug=x_agentbox_agent_slug,
        firecrawl_api_key=x_firecrawl_api_key,
        composio_api_key=x_composio_api_key,
    )


@app.get("/health")
async def health() -> dict[str, object]:
    return {
        "status": "ok",
        "gmi_configured": bool(settings.gmi_api_key),
        "agentbox_configured": bool(settings.gmi_agentbox_api_key or settings.gmi_api_key)
        and bool(settings.gmi_agentbox_agent_slug),
        "firecrawl_configured": bool(settings.firecrawl_api_key),
        "firecrawl_keyless_available": True,
        "composio_configured": bool(settings.composio_api_key),
        "default_fast_model": settings.default_fast_model,
        "default_think_model": settings.default_think_model,
    }


@app.get("/v1/models", response_model=list[ModelInfo])
async def list_models() -> list[ModelInfo]:
    return CURATED_MODELS


@app.post("/v1/chat/stream")
async def chat_stream(
    req: ChatRequest,
    x_gmi_api_key: str | None = Header(default=None),
    x_agentbox_api_key: str | None = Header(default=None),
    x_agentbox_agent_slug: str | None = Header(default=None),
    x_firecrawl_api_key: str | None = Header(default=None),
    x_composio_api_key: str | None = Header(default=None),
) -> StreamingResponse:
    keys = extract_keys(
        x_gmi_api_key=x_gmi_api_key,
        x_agentbox_api_key=x_agentbox_api_key,
        x_agentbox_agent_slug=x_agentbox_agent_slug,
        x_firecrawl_api_key=x_firecrawl_api_key,
        x_composio_api_key=x_composio_api_key,
    )
    return StreamingResponse(
        orchestrator.stream_chat(req, keys),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )


@app.post("/v1/search", response_model=SearchResponse)
async def search_web(
    req: SearchRequest,
    x_firecrawl_api_key: str | None = Header(default=None),
) -> SearchResponse:
    try:
        return await firecrawl_client.search(
            req.query,
            limit=req.limit,
            deep_scrape=req.deep_scrape,
            sources=req.sources,
            api_key=x_firecrawl_api_key,
        )
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Firecrawl search failed: {exc}") from exc


@app.post("/v1/images/generate", response_model=ImageGenResponse)
async def generate_image(
    req: ImageGenRequest,
    x_gmi_api_key: str | None = Header(default=None),
) -> ImageGenResponse:
    try:
        return await gmi_image_client.generate(
            req.prompt,
            model=req.model,
            size=req.size,
            quality=req.quality,
            api_key=x_gmi_api_key,
        )
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"GMI image generation failed: {exc}") from exc


@app.post("/v1/sandbox/exec", response_model=SandboxExecResponse)
async def sandbox_exec(
    req: SandboxExecRequest,
    x_agentbox_api_key: str | None = Header(default=None),
    x_agentbox_agent_slug: str | None = Header(default=None),
    x_gmi_api_key: str | None = Header(default=None),
) -> SandboxExecResponse:
    try:
        return await agentbox_service.execute(
            req.command,
            sandbox_id=req.sandbox_id,
            agent_slug=req.agent_slug or x_agentbox_agent_slug,
            timeout_seconds=req.timeout_seconds,
            api_key=resolve_agentbox_key(x_agentbox_api_key, x_gmi_api_key),
        )
    except AgentboxConfigError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Agentbox execution failed: {exc}") from exc


@app.get("/v1/sandbox/{sandbox_id}/status")
async def sandbox_status(
    sandbox_id: str,
    x_agentbox_api_key: str | None = Header(default=None),
    x_gmi_api_key: str | None = Header(default=None),
) -> dict[str, str]:
    try:
        return await agentbox_service.status(
            sandbox_id, api_key=resolve_agentbox_key(x_agentbox_api_key, x_gmi_api_key)
        )
    except AgentboxConfigError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail="Agentbox status unavailable") from exc


@app.post("/v1/sandbox/{sandbox_id}/pause")
async def sandbox_pause(
    sandbox_id: str,
    x_agentbox_api_key: str | None = Header(default=None),
    x_gmi_api_key: str | None = Header(default=None),
) -> dict[str, object]:
    try:
        return await agentbox_service.pause(sandbox_id, api_key=resolve_agentbox_key(x_agentbox_api_key, x_gmi_api_key))
    except AgentboxConfigError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Agentbox pause failed: {exc}") from exc


@app.post("/v1/sandbox/{sandbox_id}/resume")
async def sandbox_resume(
    sandbox_id: str,
    x_agentbox_api_key: str | None = Header(default=None),
    x_gmi_api_key: str | None = Header(default=None),
) -> dict[str, object]:
    try:
        return await agentbox_service.resume(sandbox_id, api_key=resolve_agentbox_key(x_agentbox_api_key, x_gmi_api_key))
    except AgentboxConfigError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Agentbox resume failed: {exc}") from exc


@app.get("/v1/sandbox/list")
async def sandbox_list(
    x_agentbox_api_key: str | None = Header(default=None),
    x_gmi_api_key: str | None = Header(default=None),
) -> list[dict[str, object]]:
    try:
        return await agentbox_service.list_sandboxes(api_key=resolve_agentbox_key(x_agentbox_api_key, x_gmi_api_key))
    except AgentboxConfigError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Agentbox list failed: {exc}") from exc


@app.delete("/v1/sandbox/{sandbox_id}")
async def sandbox_delete(
    sandbox_id: str,
    x_agentbox_api_key: str | None = Header(default=None),
    x_gmi_api_key: str | None = Header(default=None),
) -> dict[str, object]:
    try:
        return await agentbox_service.delete(sandbox_id, api_key=resolve_agentbox_key(x_agentbox_api_key, x_gmi_api_key))
    except AgentboxConfigError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Agentbox delete failed: {exc}") from exc


@app.get("/v1/composio/toolkits", response_model=list[ComposioToolkitStatus])
async def composio_toolkits(
    user_id: str | None = None,
    x_composio_api_key: str | None = Header(default=None),
) -> list[ComposioToolkitStatus]:
    try:
        return await composio_service.list_toolkits(user_id=user_id, api_key=x_composio_api_key)
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Composio toolkits failed: {exc}") from exc


@app.post("/v1/composio/authorize", response_model=ComposioAuthResponse)
async def composio_authorize(
    req: ComposioAuthRequest,
    x_composio_api_key: str | None = Header(default=None),
) -> ComposioAuthResponse:
    try:
        return await composio_service.authorize(
            toolkit=req.toolkit,
            user_id=req.user_id,
            callback_url=req.callback_url,
            api_key=x_composio_api_key,
        )
    except ComposioConfigError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Composio authorize failed: {exc}") from exc
