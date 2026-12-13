from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    gmi_api_key: str = ""
    gmi_base_url: str = "https://api.gmi-serving.com/v1"
    gmi_console_url: str = "https://console.gmicloud.ai"

    gmi_agentbox_api_key: str = ""
    gmi_agentbox_base_url: str = "https://api.gmi-serving.com/v1/agents"
    gmi_agentbox_agent_slug: str = ""
    gmi_agentbox_instance_type: str = "gmi.sandbox.small"
    gmi_agentbox_idc_name: str = ""

    firecrawl_api_key: str = ""
    firecrawl_base_url: str = "https://api.firecrawl.dev"

    composio_api_key: str = ""
    composio_default_user_id: str = "flexibot-default"

    default_fast_model: str = "deepseek-ai/DeepSeek-V4-Flash"
    default_think_model: str = "deepseek-ai/DeepSeek-V4-Pro"
    default_image_model: str = "gpt-image-2-generate"

    host: str = "0.0.0.0"
    port: int = 8000


settings = Settings()
