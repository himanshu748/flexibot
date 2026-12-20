# FlexiBot — Open-Source Mobile AI Assistant on GMI Cloud

Native Android (Kotlin + Jetpack Compose) AI assistant powered by **GMI Cloud Inference**, **GMI Agentbox** cloud sandboxes, **Firecrawl** live web search, and **Composio** app integrations.

![Flexi mascot](android/app/src/main/res/drawable-nodpi/flex_mark.webp)

## Tools in version 0.3.0

Direct GMI chat offers three read-only phone tools. Try “What is 18% of 2450?”, “Convert 12 miles to kilometres” or “What time is it in Tokyo?” The model chooses when to use a tool. A card in the conversation shows each result. Turn off **Device tools** in Settings if your chosen model cannot call functions.

Device calculations run locally, with results sent to GMI for the next inference step. Up to six calls can run across three rounds, followed by an answer without tools. Model requests can incur charges. The clock reads the phone’s time and zone database.

Backend mode supports up to eight model-requested calls across three rounds, followed by a final answer step. The server checks arguments and skips repeated requests within the same turn. DeepSearch also performs an initial search. Deploy the updated backend for these changes and the activity cards. Only enable Agentbox and connected apps when you want the model to take actions, as these tools can run without a separate confirmation.

## Chat on a phone

Build and install the debug APK below. Open **Settings → Direct GMI chat**, enter a GMI inference key, then save. Try **Fast** for a short reply or **Think** for a longer problem. Chat streams directly to GMI. This mode requires internet access and uses your GMI balance. The session key clears when the app process exits.

For DeepSearch, image generation, Agentbox or connected apps, turn off Direct GMI chat and configure your own backend. Switching connection types opens a new chat. Sending in a previous conversation includes its text history with your current provider.

- Tap the microphone to dictate with the phone’s speech recognizer. Review the draft before sending. The recognizer may process speech online.
- Open history to search titles and message text. Drafts stay separate as you switch chats.
- Select text, copy an individual code block, share a reply or edit the last prompt. Edits start a new turn.
- Scroll up while a reply streams to read earlier messages. Tap the down arrow to follow new text again.
- A VM marked **pausing** is still transitioning. Open the VM controls and refresh to check the reported state. If status is unknown or the stream disconnects, verify the VM in Agentbox.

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
| GMI Agentbox | Yes (`GMI_AGENTBOX_API_KEY` + `GMI_AGENTBOX_AGENT_SLUG`) | Only needed when Agentbox toggle is enabled; auto-pause is best effort |
| Firecrawl Search | Optional (`FIRECRAWL_API_KEY`) | Keyless free tier works out of the box |
| Composio | Yes (`COMPOSIO_API_KEY`) | Only needed when Composio app actions are enabled |

## Quick Start

### Optional FastAPI backend

```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env   # add your keys
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Run tests:

```bash
pytest -v
```

Use a private backend. The development server has no user authentication. Keep keys on the server when possible. Backend overrides are saved locally in app preferences. Use a trusted HTTPS endpoint for remote connections. A device Agentbox key takes priority over the server Agentbox key, then the device and server inference keys serve as fallbacks.

### Build the native Android app

Use JDK 17 or 21, Android SDK 35 and Build Tools 34.0.0.

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.
Default backend URL in Settings is `http://10.0.2.2:8000` (Android Emulator host loopback); on a physical phone connected over USB, use `adb reverse tcp:8000 tcp:8000` and set the backend address to `http://127.0.0.1:8000`.

## License

MIT — see [LICENSE](LICENSE).
