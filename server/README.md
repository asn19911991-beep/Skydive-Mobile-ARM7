# Skydive Mobile backend

Independent Node.js backend for the Skydive Android ARMv7 client. This is not an official OpenAI Skydive service.

## Requirements

- Node.js 20+
- One or more supported AI provider API keys
- A separate random `APP_ACCESS_TOKEN` to protect app endpoints
- Optional `LINUX_AGENT_TOKEN` for the user's Linux metrics/diagnostic agent

API keys and tokens must stay in the hosting provider's secret environment settings. Never put them in the APK, GitHub, screenshots, or chat messages.

## Supported AI providers

Configure any provider keys you actually intend to use:

| Environment variable | Provider |
| --- | --- |
| `GEMINI_API_KEY` | Google Gemini |
| `NVIDIA_API_KEY` | NVIDIA NIM |
| `GROQ_API_KEY` | Groq |
| `OPENROUTER_API_KEY` | OpenRouter |
| `OPENAI_API_KEY` | OpenAI API |
| `DEEPSEEK_API_KEY` | DeepSeek |
| `ANTHROPIC_API_KEY` | Anthropic Claude |

Optional model overrides: `GEMINI_MODEL`, `NVIDIA_MODEL`, `GROQ_MODEL`, `OPENROUTER_MODEL`, `OPENAI_CHAT_MODEL`, `DEEPSEEK_MODEL`, `CLAUDE_MODEL`. The backend defaults are in `index.mjs`; provider model availability can change. `DEFAULT_PROVIDER` can set the preferred provider for automatic mode.

A provider is listed as configured when its key is present. That does not guarantee the provider's model, quota, or account is currently available. API pricing and free quotas are controlled by each provider. A ChatGPT subscription is separate from API billing; a parent or guardian should handle account setup and billing.

## Run locally

1. Set the environment variables in a local `.env` file.
2. Run `npm install`.
3. Run `npm start`.
4. Check `http://localhost:3000/health`.

Do not commit `.env`.

## Deploy on Render

Use the repository's `render.yaml` Blueprint. Configure `APP_ACCESS_TOKEN`, the provider keys you want, and optionally `LINUX_AGENT_TOKEN` in Render's environment settings. Enter the deployed HTTPS URL and app access token in the Android app's Settings.

## API routes

- `GET /health`: service and configured-provider summary.
- `GET /v1/providers`: configured status and model names; never returns secret keys.
- `POST /v1/assistant/respond`: text/image assistant request with bounded conversation history.
- `GET /v1/system/status`: Render container-visible metrics.
- `POST /v1/linux/heartbeat`: authenticated Linux-agent metrics.
- `GET /v1/linux/status`: latest Linux-agent metrics.
- `POST /v1/linux/terminal/command`, `GET /v1/linux/terminal/result/:id`: authenticated, rate-limited fixed diagnostic requests.
- `GET /v1/linux/terminal/next`, `POST /v1/linux/terminal/result`: Linux-agent queue bridge.

The Linux diagnostic feature is deliberately restricted to fixed read-only operations. It is not an arbitrary remote shell, file manager, or administrator console.

## Privacy and limits

Screen analysis is initiated by the user and requires Android's screen-capture consent. The client sends a single compressed screenshot with the prompt; it does not stream continuous screen video. Do not send passwords, payment information, private chats, or other sensitive content. The selected AI provider processes requests under its own API data controls and policies.

Render's free service may sleep while idle. In-memory Linux status and pending diagnostic requests are lost when the service restarts or sleeps.
