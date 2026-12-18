# Skydive Mobile backend

This is an independent backend for the Android client. It is not an official OpenAI Skydive service and does not unlock the macOS Skydive product.

## Requirements

- Node.js 20+
- An OpenAI API project with API billing enabled
- An API key stored only as a server environment variable

A ChatGPT subscription and OpenAI API billing are separate. API usage may incur charges. For a teen developer, an adult parent or guardian should handle API account setup and billing.

## Run locally

1. Copy `.env.example` to `.env`.
2. Set `OPENAI_API_KEY` in `.env`.
3. Set a long random `APP_ACCESS_TOKEN`.
4. Run `npm install`.
5. Run `npm start`.
6. Check `http://localhost:3000/health`.

Do not commit `.env`, publish an API key, or put the OpenAI key in the APK.

## Deploy

The repository includes a `render.yaml` Blueprint. Create a new Blueprint from this repository and set the requested secrets in the hosting dashboard. After deployment, copy the HTTPS service URL into the Android app's AI server address field. Copy the app access token into the optional access-code field.

The backend exposes:
- `GET /health`
- `POST /v1/assistant/respond`

The response endpoint accepts a text message, a short conversation history, and an optional JPEG/PNG/WebP data URL. It uses the Responses API with `store: false`. Requests are rate-limited and can be protected with `APP_ACCESS_TOKEN`.

## Privacy and limits

A screenshot is captured only after the user explicitly starts Android's screen-capture permission flow. The client sends one compressed image with the question; this starter version does not stream continuous screen video. The backend does not intentionally save screenshots or conversations. The API provider processes the request according to its API data controls and policies.

This version analyzes the screen and gives guidance. It does not automatically click, type, send messages, make purchases, or delete files.
