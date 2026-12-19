# FlexiBot — Open-Source Mobile AI Assistant on GMI Cloud

Native Android (Kotlin + Jetpack Compose) AI assistant powered by **GMI Cloud Inference**, **GMI Agentbox** cloud sandboxes, **Firecrawl** live web search, and **Composio** app integrations.

## Features

- **GMI Cloud Models (`api.gmi-serving.com/v1`):** Streaming Fast, Think (live reasoning trace), DeepSearch, and Imagine modes across DeepSeek V4 Pro/Flash, DeepSeek R1, Claude Sonnet 4.6, Llama 3.3 70B, GLM-5, GPT Image 2, and Reve 2.1.
- **Firecrawl Live Web Search (`/v2/search`):** Quick web/news search and full-markdown DeepSearch with inline citation cards. Works on Firecrawl's keyless free tier or with `FIRECRAWL_API_KEY`.
- **GMI Agentbox Sandboxes (`gmi-agentbox-sdk`):** Isolated Python/shell execution with **auto-pause after sandbox use** (enabled by default, including when the next inference request fails) plus one-tap **Pause / Resume** and **Stop & Delete VM** controls in the top bar to manage idle compute. Auto-pause is best effort. After a disconnect or failed pause, check the VM status and pause or delete it manually.
- **Composio App Integrations (`composio`):** OAuth connect flow inside the Android app for Gmail, GitHub, Slack, X (Twitter), Google Calendar, and Notion, exposed to the model via Composio Tool Router sessions.
- **Zero-key phone option:** Put your API keys in `backend/.env` once, or optionally override them per device in the app's Settings screen.

## API Keys Required

| Service | Key Required? | Notes |
| --- | --- | --- |
| GMI Cloud Inference & Image Gen | Yes (`GMI_API_KEY`) | One key covers chat, reasoning, and image generation |
| GMI Agentbox | Yes (`GMI_AGENTBOX_API_KEY` + `GMI_AGENTBOX_AGENT_SLUG`) | Only needed when Agentbox toggle is enabled; auto-pauses after each turn |
| Firecrawl Search | Optional (`FIRECRAWL_API_KEY`) | Keyless free tier works out of the box |
| Composio | Yes (`COMPOSIO_API_KEY`) | Only needed when Composio app actions are enabled |

## Quick Start

### 1. Run the FastAPI Backend

```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env   # add your keys
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

Run tests:

```bash
pytest -v
```

### 2. Build the Native Android App

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.
Default backend URL in Settings is `http://10.0.2.2:8000` (Android Emulator host loopback); change it to your LAN IP or deployed backend URL on a physical device.

## License

MIT — see [LICENSE](LICENSE).
