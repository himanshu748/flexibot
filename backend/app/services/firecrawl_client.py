from typing import Any
import httpx

from app.config import settings
from app.models import SearchResponse, SearchResultItem


MAX_MARKDOWN_CHARS = 3000


class FirecrawlClient:
    def __init__(self, base_url: str | None = None, timeout: float = 30.0) -> None:
        self.base_url = (base_url or settings.firecrawl_base_url).rstrip("/")
        self.timeout = timeout

    async def search(
        self,
        query: str,
        *,
        limit: int = 5,
        deep_scrape: bool = False,
        sources: list[str] | None = None,
        api_key: str | None = None,
    ) -> SearchResponse:
        effective_key = (api_key or settings.firecrawl_api_key).strip()
        headers: dict[str, str] = {"Content-Type": "application/json"}
        if effective_key:
            headers["Authorization"] = f"Bearer {effective_key}"

        payload: dict[str, Any] = {
            "query": query,
            "limit": max(1, min(limit, 20)),
        }
        if sources:
            payload["sources"] = sources
        if deep_scrape:
            payload["scrapeOptions"] = {"formats": [{"type": "markdown"}]}

        async with httpx.AsyncClient(timeout=self.timeout) as client:
            response = await client.post(
                f"{self.base_url}/v2/search",
                headers=headers,
                json=payload,
            )
            response.raise_for_status()
            body = response.json()

        results = self._parse_results(body)
        return SearchResponse(query=query, results=results, used_api_key=bool(effective_key))

    def _parse_results(self, body: dict[str, Any]) -> list[SearchResultItem]:
        data = body.get("data", body)
        items: list[SearchResultItem] = []

        if isinstance(data, list):
            for entry in data:
                item = self._to_item(entry, source="web")
                if item:
                    items.append(item)
            return items

        if isinstance(data, dict):
            for source_key in ("web", "news", "images"):
                bucket = data.get(source_key)
                if isinstance(bucket, list):
                    for entry in bucket:
                        item = self._to_item(entry, source=source_key)
                        if item:
                            items.append(item)
        return items

    def _to_item(self, entry: Any, *, source: str) -> SearchResultItem | None:
        if not isinstance(entry, dict):
            return None
        url = str(entry.get("url") or entry.get("imageUrl") or "").strip()
        if not url:
            return None
        title = str(entry.get("title") or url).strip()
        snippet = str(
            entry.get("description")
            or entry.get("snippet")
            or (entry.get("highlights") or [""])[0]
            if isinstance(entry.get("highlights"), list)
            else entry.get("description") or entry.get("snippet") or ""
        ).strip()
        raw_md = entry.get("markdown")
        markdown = str(raw_md)[:MAX_MARKDOWN_CHARS] if isinstance(raw_md, str) and raw_md.strip() else None
        return SearchResultItem(
            title=title,
            url=url,
            snippet=snippet,
            markdown=markdown,
            source=source,
        )
