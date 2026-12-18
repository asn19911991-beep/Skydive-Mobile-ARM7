# Skydive Mobile ARM7

An independent Android screen-aware voice assistant client targeting 32-bit ARM devices such as phones that expose the `armeabi-v7a` ABI.

This is **not an official OpenAI Skydive app** and does not access OpenAI's private Skydive implementation. OpenAI currently documents Skydive as a feature in the ChatGPT desktop app for macOS. This project builds a separate Android experience using supported APIs.

## Android client status

- Kotlin Android app; ARMv7-only ABI filter (`armeabi-v7a`)
- Minimum Android API 23
- Turkish voice input through Android speech recognition
- Turkish text-to-speech responses through Android TTS
- User-approved, one-shot screen capture using Android MediaProjection
- Sends a compressed screenshot and prompt to the configured backend
- Conversation context kept in app memory while the session is open
- HTTPS-only backend URL; optional app access token
- GitHub Actions debug APK build

The screen feature captures a single image after the user approves Android's system prompt. It is not a continuous live-video stream. This version analyzes the screen and gives guidance; it does not automatically tap, type, send messages, make purchases, or delete files.

## Backend

The `server/` folder contains a Node.js proxy for the OpenAI Responses API. The OpenAI API key stays on the server and is never included in the APK.

1. Deploy the `render.yaml` Blueprint or run the backend using the instructions in [server/README.md](server/README.md).
2. Set `OPENAI_API_KEY` in the hosting provider's secret/environment settings.
3. Set `APP_ACCESS_TOKEN` to a long random value.
4. Copy the deployed HTTPS service URL and access token into the Android app.
5. Confirm the service is available at `/health`.

A ChatGPT subscription and API billing are separate. API use may incur charges. A teen developer should have a parent or guardian handle API account setup and billing. Never paste an API key into chat, commit it to GitHub, or place it in the Android app.

## Build

The GitHub Actions workflow builds a debug APK on pushes to `main` and on manual dispatch. The APK is uploaded as the workflow artifact named `Skydive-Mobile-ARM7-debug`.

## Device compatibility

The build is configured for `armeabi-v7a`. Actual installation compatibility also depends on the phone's Android version and available system APIs. Check the device ABI with an Android device-info app or:

```sh
adb shell getprop ro.product.cpu.abi
```

## Privacy

A screenshot is captured only after the user explicitly starts screen analysis and approves Android's capture prompt. The client sends that image and the prompt to the configured backend. The backend uses `store: false` for Responses API requests and does not intentionally save screenshots or conversation history, but the API provider still processes requests under its API data controls and policies. Do not share passwords, payment details, private chats, or other sensitive information in screenshots.
