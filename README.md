# Skydive Mobile ARM7

An experimental Android client scaffold targeting 32-bit ARM devices such as phones that expose the `armeabi-v7a` ABI.

## Current status

- Android Kotlin project scaffold
- ARMv7-only ABI filter (`armeabi-v7a`)
- Minimum Android API 23
- Runtime microphone permission request
- Android MediaProjection consent prompt
- GitHub Actions debug APK build

## Important limitations

This repository is an independent client scaffold, not an official OpenAI product. It does not contain or reproduce proprietary Skydive services, and it does not yet connect to a Skydive/Codex backend. Screen capture is not transmitted anywhere in this starter version. Android only grants screen-capture access after the user approves the system prompt.

## Build

The GitHub Actions workflow builds a debug APK on pushes to `main` and on manual dispatch.

The APK is uploaded as the workflow artifact named `Skydive-Mobile-ARM7-debug`.

## Device compatibility

The build is configured for `armeabi-v7a`. Actual installation compatibility also depends on the phone's Android version and available system APIs. Check the device ABI with an Android device-info app or:

```sh
adb shell getprop ro.product.cpu.abi
```

## Next steps

1. Verify the exact Android version and ABI on the target phone.
2. Test the APK on-device.
3. Add a user-controlled, secure screen-streaming transport.
4. Add a supported AI service integration after confirming its API and account requirements.
5. Add explicit, user-visible controls before any accessibility-based device interaction.
