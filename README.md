# Skydive Mobile ARM7

An independent Android assistant client for 32-bit ARM devices (`armeabi-v7a`). This is not an official OpenAI Skydive app and does not access OpenAI's private implementation.

## Android app

- Kotlin Android app; ARMv7-only ABI filter (`armeabi-v7a`).
- Minimum Android API 23 (Android 6.0); designed to support older ARM phones such as Android 9 devices.
- Turkish speech input and text-to-speech using Android system services.
- Chat interface with provider selection, conversation history, retry, attachments and user-approved one-shot screen analysis.
- Tools page for backend status, Render system status, Linux machine metrics and a restricted Linux diagnostic panel.
- Settings store the HTTPS backend endpoint and app access token locally on the device.
- GitHub Actions builds a debug APK and publishes it as an artifact.

Screen analysis is started by the user and requires Android's screen-capture consent. It is not continuous video and does not automatically tap, type, send messages, purchase items, or delete files.

## AI backend and providers

The `server/` folder contains a Node.js API proxy. It supports NVIDIA NIM, Gemini, Groq, OpenRouter, OpenAI, DeepSeek and Anthropic Claude when their respective API keys are configured as server environment variables. A provider appears as usable only when its key is configured and the selected model is available.

Deploy the backend using `render.yaml` or the instructions in `server/README.md`. Configure provider keys in the hosting service's secret environment settings, never in the Android APK or Git repository. Set a separate `APP_ACCESS_TOKEN` and enter that value in the app's Settings.

API access and billing depend on each provider. A ChatGPT subscription does not include API usage. A parent or guardian should handle any account setup or billing. Never share API keys or access tokens in chat.

## Linux machine connection

The optional `linux-agent/` program sends read-only CPU, RAM, disk and uptime metrics to the backend. It also supports a limited diagnostic panel with only `pwd`, `whoami`, `date`, `uname`, `uptime`, `df` and `free`. These are fixed read-only operations; arbitrary shell commands, file modification and administrator access are not supported.

See [linux-agent/README.md](linux-agent/README.md) for setup. The agent must be running on the Linux machine for live status and diagnostics.

## Build and download

The workflow `.github/workflows/android.yml` builds the debug APK. Open the repository's **Actions**, select the latest successful **Android ARMv7 APK** run, and download the `Skydive-Mobile-ARM7-debug` artifact. The APK is inside the downloaded ZIP.

## Privacy and security

- The app uses HTTPS for the backend.
- API provider keys stay on the server.
- Screen capture is user initiated and consent based.
- Linux agent tokens and app access tokens must remain private.
- Do not include passwords, payment information, private chats or other sensitive material in screenshots.
