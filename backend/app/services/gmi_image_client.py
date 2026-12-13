import asyncio
from typing import Any
import httpx

from app.config import settings
from app.models import ImageGenResponse


class GmiImageClient:
    def __init__(self, console_url: str | None = None, timeout: float = 90.0) -> None:
        self.console_url = (console_url or settings.gmi_console_url).rstrip("/")
        self.timeout = timeout

    async def generate(
        self,
        prompt: str,
        *,
        model: str | None = None,
        size: str = "1024x1024",
        quality: str = "medium",
        api_key: str | None = None,
        max_poll_attempts: int = 20,
        poll_interval: float = 2.0,
    ) -> ImageGenResponse:
        key = (api_key or settings.gmi_api_key).strip()
        if not key:
            raise RuntimeError("Missing GMI API key. Set GMI_API_KEY on the server or in app Settings.")

        chosen_model = (model or settings.default_image_model).strip()
        headers = {
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
        }
        payload: dict[str, Any] = {
            "model": chosen_model,
            "payload": {
                "prompt": prompt,
                "size": size,
                "quality": quality,
                "output_format": "png",
                "n": 1,
            },
        }

        endpoint = f"{self.console_url}/api/v1/ie/requestqueue/apikey/requests"
        async with httpx.AsyncClient(timeout=self.timeout) as client:
            resp = await client.post(endpoint, headers=headers, json=payload)
            resp.raise_for_status()
            body = resp.json()

            request_id = str(body.get("request_id") or "")
            status = str(body.get("status") or "unknown")
            urls = self._extract_urls(body)

            attempts = 0
            while not urls and request_id and status.lower() in {"queued", "pending", "processing", "running"}:
                if attempts >= max_poll_attempts:
                    break
                attempts += 1
                await asyncio.sleep(poll_interval)
                poll_resp = await client.get(f"{endpoint}/{request_id}", headers=headers)
                poll_resp.raise_for_status()
                body = poll_resp.json()
                status = str(body.get("status") or status)
                urls = self._extract_urls(body)

        return ImageGenResponse(
            request_id=request_id,
            model=chosen_model,
            status=status,
            urls=urls,
            raw=body,
        )

    def _extract_urls(self, body: dict[str, Any]) -> list[str]:
        urls: list[str] = []
        outcome = body.get("outcome")
        if isinstance(outcome, dict):
            media_urls = outcome.get("media_urls")
            if isinstance(media_urls, list):
                for item in media_urls:
                    if isinstance(item, dict) and item.get("url"):
                        urls.append(str(item["url"]))
                    elif isinstance(item, str):
                        urls.append(item)
            if not urls and outcome.get("thumbnail_image_url"):
                urls.append(str(outcome["thumbnail_image_url"]))
        return urls
