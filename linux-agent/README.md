# Skydive Linux Agent

The optional Linux agent sends read-only CPU, memory, disk, hostname, OS and uptime metrics to the Skydive backend. It also supports a tightly limited diagnostic panel in the Android app.

## Render environment

Set these server environment variables:

- `LINUX_AGENT_TOKEN`: a long random secret used only by the Linux agent.
- `APP_ACCESS_TOKEN`: a separate secret entered in the Android app's Settings.

Never put either secret in GitHub, screenshots, public logs, or chat messages. Do not use an AI provider key as either token.

## Run on your Linux machine

From the repository directory:

```bash
export SKYDIVE_BACKEND_URL="https://skydive-mobile-arm7.onrender.com"
export SKYDIVE_LINUX_AGENT_TOKEN="YOUR_LINUX_AGENT_TOKEN"
python3 linux-agent/skydive-agent.py
```

Use the same value for the local agent token and Render's `LINUX_AGENT_TOKEN`. Keep the process running while you need live status. The agent makes outbound HTTPS requests; it does not open an inbound port.

## Android app

Enter the backend URL and the separate `APP_ACCESS_TOKEN` in Settings. Use **LINUX MAKİNESİ DURUMU** for metrics and **LINUX GÜVENLİ TERMİNAL** for the diagnostic panel.

The diagnostic panel accepts only these fixed, read-only commands: `pwd`, `whoami`, `date`, `uname`, `uptime`, `df`, and `free`. The agent maps these names to fixed Python/system-information operations; it does not pass user input to a shell, run arbitrary commands, or provide file editing/deletion or administrator access. Each command requires confirmation in the app.

The agent sends a heartbeat every 30 seconds. Status older than 90 seconds is treated as stale/offline. Render Free may sleep while idle, so the first request can take longer.

## Security

- Keep both tokens private and separate.
- Do not commit secrets to this repository.
- Only validated system metrics and fixed diagnostic output are sent.
- This is not a general-purpose remote shell or file browser.
