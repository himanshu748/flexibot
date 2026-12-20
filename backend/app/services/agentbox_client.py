import asyncio
from typing import Any

from app.config import settings
from app.models import SandboxExecResponse


def resolve_agentbox_key(agentbox_key: str | None, inference_key: str | None) -> str:
    """Prefer dedicated Agentbox keys, then fall back to inference credentials."""
    for key in (agentbox_key, settings.gmi_agentbox_api_key, inference_key, settings.gmi_api_key):
        if key and key.strip():
            return key.strip()
    return ""


class AgentboxConfigError(RuntimeError):
    pass


class AgentboxService:
    """Thin async wrapper around the official GMI Agentbox Python SDK."""

    def _build_client(self, api_key: str | None = None) -> Any:
        key = (api_key or settings.gmi_agentbox_api_key or settings.gmi_api_key).strip()
        if not key:
            raise AgentboxConfigError(
                "Missing GMI Agentbox API key. Set GMI_AGENTBOX_API_KEY on the server or in app Settings."
            )
        try:
            from agentbox_sdk import AgentBoxClient
        except ImportError as exc:
            raise AgentboxConfigError(
                "gmi-agentbox-sdk is not installed. Run `pip install gmi-agentbox-sdk`."
            ) from exc
        return AgentBoxClient(api_key=key, base_url=settings.gmi_agentbox_base_url)

    async def execute(
        self,
        command: str,
        *,
        sandbox_id: str | None = None,
        agent_slug: str | None = None,
        timeout_seconds: int = 300,
        api_key: str | None = None,
    ) -> SandboxExecResponse:
        return await asyncio.to_thread(
            self._execute_sync,
            command,
            sandbox_id,
            agent_slug,
            timeout_seconds,
            api_key,
        )

    def _execute_sync(
        self,
        command: str,
        sandbox_id: str | None,
        agent_slug: str | None,
        timeout_seconds: int,
        api_key: str | None,
    ) -> SandboxExecResponse:
        client = self._build_client(api_key)
        sandbox = None

        if sandbox_id:
            sandbox = client.sandboxes.get(sandbox_id)
            if getattr(sandbox, "status", "") == "paused":
                client.sandboxes.resume(sandbox_id)
                sandbox = client.sandboxes.get(sandbox_id)
            if getattr(sandbox, "status", "") != "running":
                sandbox.wait_until_running(timeout=timeout_seconds, poll_interval=2.0)
        else:
            slug = (agent_slug or settings.gmi_agentbox_agent_slug).strip()
            if not slug:
                raise AgentboxConfigError(
                    "Missing GMI Agentbox agent slug. Set GMI_AGENTBOX_AGENT_SLUG on the server or in app Settings."
                )
            launch_kwargs: dict[str, Any] = {
                "instance_type": settings.gmi_agentbox_instance_type,
                "timeout_seconds": max(60, timeout_seconds),
            }
            if settings.gmi_agentbox_idc_name:
                launch_kwargs["idc_name"] = settings.gmi_agentbox_idc_name
            sandbox = client.sandboxes.launch(slug, **launch_kwargs)
            sandbox.wait_until_running(timeout=timeout_seconds, poll_interval=2.0)

        result = sandbox.execute(command)
        data = getattr(result, "data", None) or {}
        resolved_id = str(getattr(sandbox, "id", None) or getattr(sandbox, "sandbox_id", None) or sandbox_id or "")
        return SandboxExecResponse(
            sandbox_id=resolved_id,
            status=str(getattr(result, "status", "completed")),
            exit_code=getattr(result, "exit_code", None),
            stdout=str(data.get("stdout") or ""),
            stderr=str(data.get("stderr") or ""),
        )

    async def status(self, sandbox_id: str, *, api_key: str | None = None) -> dict[str, str]:
        client = self._build_client(api_key)
        sandbox = await asyncio.to_thread(client.sandboxes.get, sandbox_id)
        return {"sandbox_id": sandbox_id, "status": sandbox.status or "unknown"}

    async def pause(self, sandbox_id: str, *, api_key: str | None = None) -> dict[str, Any]:
        return await asyncio.to_thread(self._pause_sync, sandbox_id, api_key)

    def _pause_sync(self, sandbox_id: str, api_key: str | None) -> dict[str, Any]:
        client = self._build_client(api_key)
        res = client.sandboxes.pause(sandbox_id)
        return {"sandbox_id": sandbox_id, "status": str(getattr(res, "state", None) or getattr(res, "status", None) or "pausing")}

    async def resume(self, sandbox_id: str, *, api_key: str | None = None) -> dict[str, Any]:
        return await asyncio.to_thread(self._resume_sync, sandbox_id, api_key)

    def _resume_sync(self, sandbox_id: str, api_key: str | None) -> dict[str, Any]:
        client = self._build_client(api_key)
        res = client.sandboxes.resume(sandbox_id)
        return {"sandbox_id": sandbox_id, "status": str(getattr(res, "state", None) or getattr(res, "status", None) or "resuming")}

    async def delete(self, sandbox_id: str, *, api_key: str | None = None) -> dict[str, Any]:
        return await asyncio.to_thread(self._delete_sync, sandbox_id, api_key)

    def _delete_sync(self, sandbox_id: str, api_key: str | None) -> dict[str, Any]:
        client = self._build_client(api_key)
        client.sandboxes.delete(sandbox_id)
        return {"sandbox_id": sandbox_id, "status": "deleted"}

    async def list_sandboxes(self, *, api_key: str | None = None) -> list[dict[str, Any]]:
        return await asyncio.to_thread(self._list_sync, api_key)

    def _list_sync(self, api_key: str | None) -> list[dict[str, Any]]:
        client = self._build_client(api_key)
        page = client.sandboxes.list()
        items = getattr(page, "items", page)
        out: list[dict[str, Any]] = []
        for sbx in items or []:
            out.append(
                {
                    "sandbox_id": str(getattr(sbx, "id", None) or getattr(sbx, "sandbox_id", "")),
                    "status": str(getattr(sbx, "status", "unknown")),
                    "display_name": str(getattr(sbx, "display_name", "") or ""),
                }
            )
        return out
