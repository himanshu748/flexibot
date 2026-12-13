from typing import Any, Literal
from pydantic import BaseModel, Field


class ModelInfo(BaseModel):
    id: str
    label: str
    provider: str
    category: Literal["fast", "think", "balanced", "image"]
    supports_reasoning: bool = False
    supports_tools: bool = True


CURATED_MODELS: list[ModelInfo] = [
    ModelInfo(
        id="deepseek-ai/DeepSeek-V4-Flash",
        label="DeepSeek V4 Flash",
        provider="DeepSeek",
        category="fast",
        supports_reasoning=False,
        supports_tools=True,
    ),
    ModelInfo(
        id="deepseek-ai/DeepSeek-V4-Pro",
        label="DeepSeek V4 Pro",
        provider="DeepSeek",
        category="think",
        supports_reasoning=True,
        supports_tools=True,
    ),
    ModelInfo(
        id="deepseek-ai/DeepSeek-R1-0528",
        label="DeepSeek R1",
        provider="DeepSeek",
        category="think",
        supports_reasoning=True,
        supports_tools=True,
    ),
    ModelInfo(
        id="anthropic/claude-sonnet-4.6",
        label="Claude Sonnet 4.6",
        provider="Anthropic",
        category="balanced",
        supports_reasoning=True,
        supports_tools=True,
    ),
    ModelInfo(
        id="meta-llama/Llama-3.3-70B-Instruct",
        label="Llama 3.3 70B",
        provider="Meta",
        category="fast",
        supports_reasoning=False,
        supports_tools=True,
    ),
    ModelInfo(
        id="zai-org/GLM-5-FP8",
        label="GLM-5",
        provider="Z.ai",
        category="balanced",
        supports_reasoning=True,
        supports_tools=True,
    ),
    ModelInfo(
        id="gpt-image-2-generate",
        label="GPT Image 2",
        provider="OpenAI",
        category="image",
        supports_reasoning=False,
        supports_tools=False,
    ),
    ModelInfo(
        id="reve-2-1",
        label="Reve 2.1",
        provider="Reve",
        category="image",
        supports_reasoning=False,
        supports_tools=False,
    ),
]


class ChatMessage(BaseModel):
    role: Literal["system", "user", "assistant", "tool"]
    content: str
    name: str | None = None
    tool_call_id: str | None = None


class ChatRequest(BaseModel):
    messages: list[ChatMessage] = Field(..., min_length=1)
    model: str | None = None
    mode: Literal["fast", "think", "deepsearch", "imagine"] = "fast"
    enable_web_search: bool = True
    enable_sandbox: bool = False
    auto_pause_sandbox: bool = True
    enable_composio: bool = False
    composio_user_id: str | None = None
    composio_toolkits: list[str] = Field(default_factory=list)
    conversation_id: str | None = None
    sandbox_id: str | None = None
    image_size: str = "1024x1024"


class RuntimeKeys(BaseModel):
    gmi_api_key: str | None = None
    agentbox_api_key: str | None = None
    agentbox_agent_slug: str | None = None
    firecrawl_api_key: str | None = None
    composio_api_key: str | None = None


class ComposioToolkitStatus(BaseModel):
    slug: str
    name: str
    connected: bool = False


class ComposioAuthRequest(BaseModel):
    toolkit: str = Field(..., min_length=1, max_length=64)
    user_id: str | None = None
    callback_url: str | None = None


class ComposioAuthResponse(BaseModel):
    toolkit: str
    redirect_url: str
    connection_id: str = ""


class SearchRequest(BaseModel):
    query: str = Field(..., min_length=1, max_length=500)
    limit: int = Field(default=5, ge=1, le=20)
    deep_scrape: bool = False
    sources: list[str] = Field(default_factory=lambda: ["web"])


class SearchResultItem(BaseModel):
    title: str
    url: str
    snippet: str = ""
    markdown: str | None = None
    source: str = "web"


class SearchResponse(BaseModel):
    query: str
    results: list[SearchResultItem]
    used_api_key: bool


class SandboxExecRequest(BaseModel):
    command: str = Field(..., min_length=1)
    sandbox_id: str | None = None
    agent_slug: str | None = None
    timeout_seconds: int = Field(default=300, ge=60, le=3600)


class SandboxExecResponse(BaseModel):
    sandbox_id: str
    status: str
    exit_code: int | None = None
    stdout: str = ""
    stderr: str = ""


class ImageGenRequest(BaseModel):
    prompt: str = Field(..., min_length=1, max_length=4000)
    model: str | None = None
    size: str = "1024x1024"
    quality: str = "medium"


class ImageGenResponse(BaseModel):
    request_id: str
    model: str
    status: str
    urls: list[str] = Field(default_factory=list)
    raw: dict[str, Any] = Field(default_factory=dict)
