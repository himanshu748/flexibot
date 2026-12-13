import asyncio
from typing import Any

from app.config import settings
from app.models import ComposioAuthResponse, ComposioToolkitStatus


POPULAR_TOOLKITS = [
    ("gmail", "Gmail"),
    ("github", "GitHub"),
    ("slack", "Slack"),
    ("twitter", "X (Twitter)"),
    ("googlecalendar", "Google Calendar"),
    ("notion", "Notion"),
]


class ComposioConfigError(RuntimeError):
    pass


class ComposioService:
    """Async wrapper around Composio Tool Router Sessions (composio>=0.27.0)."""

    def _build_client(self, api_key: str | None = None) -> Any:
        key = (api_key or settings.composio_api_key).strip()
        if not key:
            raise ComposioConfigError(
                "Missing Composio API key. Set COMPOSIO_API_KEY on the backend or in app Settings."
            )
        try:
            from composio import Composio
        except ImportError as exc:
            raise ComposioConfigError("composio SDK is not installed. Run `pip install composio`.") from exc
        return Composio(api_key=key)

    async def create_session_and_tools(
        self,
        *,
        user_id: str | None = None,
        toolkits: list[str] | None = None,
        api_key: str | None = None,
    ) -> tuple[str, list[dict[str, Any]]]:
        return await asyncio.to_thread(self._create_session_and_tools_sync, user_id, toolkits, api_key)

    def _create_session_and_tools_sync(
        self,
        user_id: str | None,
        toolkits: list[str] | None,
        api_key: str | None,
    ) -> tuple[str, list[dict[str, Any]]]:
        client = self._build_client(api_key)
        uid = (user_id or settings.composio_default_user_id).strip() or "flexibot-default"
        session = client.sessions.create(user_id=uid, toolkits=toolkits or None)
        raw_tools = session.tools()
        tools_list = [dict(t) if isinstance(t, dict) else t.model_dump(mode="json") for t in raw_tools]
        session_id = str(getattr(session, "session_id", None) or getattr(session, "id", ""))
        return session_id, tools_list

    async def execute_tool(
        self,
        *,
        session_id: str,
        tool_slug: str,
        arguments: dict[str, Any],
        user_id: str | None = None,
        api_key: str | None = None,
    ) -> dict[str, Any]:
        return await asyncio.to_thread(
            self._execute_tool_sync,
            session_id,
            tool_slug,
            arguments,
            user_id,
            api_key,
        )

    def _execute_tool_sync(
        self,
        session_id: str,
        tool_slug: str,
        arguments: dict[str, Any],
        user_id: str | None,
        api_key: str | None,
    ) -> dict[str, Any]:
        client = self._build_client(api_key)
        if session_id:
            session = client.sessions.use(session_id)
        else:
            uid = (user_id or settings.composio_default_user_id).strip() or "flexibot-default"
            session = client.sessions.create(user_id=uid)
        result = session.execute(tool_slug, arguments=arguments)
        if hasattr(result, "model_dump"):
            return result.model_dump(mode="json")
        return {"result": str(result)}

    async def list_toolkits(
        self,
        *,
        user_id: str | None = None,
        api_key: str | None = None,
    ) -> list[ComposioToolkitStatus]:
        key = (api_key or settings.composio_api_key).strip()
        if not key:
            return [
                ComposioToolkitStatus(slug=slug, name=name, connected=False)
                for slug, name in POPULAR_TOOLKITS
            ]
        return await asyncio.to_thread(self._list_toolkits_sync, user_id, key)

    def _list_toolkits_sync(self, user_id: str | None, api_key: str) -> list[ComposioToolkitStatus]:
        client = self._build_client(api_key)
        uid = (user_id or settings.composio_default_user_id).strip() or "flexibot-default"
        session = client.sessions.create(user_id=uid)
        slugs = [slug for slug, _ in POPULAR_TOOLKITS]
        details = session.toolkits(toolkits=slugs)
        connected_map: dict[str, bool] = {}
        items = getattr(details, "items", None) or []
        for item in items:
            slug = str(getattr(item, "slug", "")).lower()
            conn = getattr(item, "connection", None)
            is_active = bool(getattr(conn, "is_active", False)) if conn is not None else False
            connected_map[slug] = is_active
        return [
            ComposioToolkitStatus(slug=slug, name=name, connected=connected_map.get(slug, False))
            for slug, name in POPULAR_TOOLKITS
        ]

    async def authorize(
        self,
        *,
        toolkit: str,
        user_id: str | None = None,
        callback_url: str | None = None,
        api_key: str | None = None,
    ) -> ComposioAuthResponse:
        return await asyncio.to_thread(self._authorize_sync, toolkit, user_id, callback_url, api_key)

    def _authorize_sync(
        self,
        toolkit: str,
        user_id: str | None,
        callback_url: str | None,
        api_key: str | None,
    ) -> ComposioAuthResponse:
        client = self._build_client(api_key)
        uid = (user_id or settings.composio_default_user_id).strip() or "flexibot-default"
        session = client.sessions.create(user_id=uid)
        req = session.authorize(toolkit.strip().lower(), callback_url=callback_url)
        return ComposioAuthResponse(
            toolkit=toolkit.strip().lower(),
            redirect_url=str(getattr(req, "redirect_url", "") or ""),
            connection_id=str(getattr(req, "id", "") or ""),
        )
