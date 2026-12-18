# Skydive Linux Status Agent

This optional agent sends **read-only** CPU, memory, disk, hostname, OS and uptime metrics from your own Linux machine to the Skydive backend. It does not execute shell commands, read personal files, or collect passwords/API keys.

## 1. Configure Render

In the Render service environment settings, add:

- `LINUX_AGENT_TOKEN`: a long random secret (at least 32 random bytes).

Keep this value private. Do not put it in the Android APK, GitHub, screenshots, or chat messages.

The app's existing `APP_ACCESS_TOKEN` remains separate and is used by the Android app to read status.

## 2. Run the agent on your Linux machine

Download this repository to your own Linux account, then in a terminal set the same agent token locally:

```bash
export SKYDIVE_BACKEND_URL="https://skydive-mobile-arm7.onrender.com"
export SKYDIVE_LINUX_AGENT_TOKEN="PASTE_THE_SAME_SECRET_LOCALLY"
python3 linux-agent/skydive-agent.py
```

The agent sends one status update every 30 seconds. Keep the process running while you want live status. It only makes an outbound HTTPS connection; no inbound SSH port or public terminal is opened.

## 3. View status in Skydive

Open the app, enter the Render backend URL and (if configured) the app access code, then tap **LINUX MAKİNESİ DURUMU**.

A status older than 90 seconds is shown as stale/offline. Render Free may sleep while idle, so the first request after inactivity can take longer.

## Security notes

- Never reuse your AI provider keys as the Linux agent token.
- Do not commit secrets to this repository.
- The heartbeat endpoint accepts only a small, validated set of numeric/system fields.
- This is a metrics-only bridge, not a remote shell or file browser.
