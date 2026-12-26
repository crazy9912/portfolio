# Jarvis Nord — Android 13 Voice Assistant

A privacy-conscious Jarvis-inspired **Android assistant** tailored to OnePlus Nord 2 5G (Android 13). Built with Kotlin and native Android APIs; no server, account or API key required.

## Features

- Tap-to-talk speech recognition and spoken TextToSpeech responses.
- Flashlight on/off (permission requested when used).
- Media volume up/down.
- Battery percentage, current date and time.
- Launch WhatsApp, YouTube, Chrome, Gmail, Spotify and Google Maps (if installed).
- Open Android Wi-Fi, Bluetooth and system settings.
- Open camera, dialer (does not place calls), message composer (does not send SMS), system alarm and timer setup.
- Search the web and store short local notes.
- Quick action buttons and text input for accessibility.

## Android limits

This is **not** an unrestricted phone controller. Android 13 intentionally prevents ordinary apps from silently toggling Wi-Fi and many other settings, reading data from other apps, or operating without user interaction. This app routes restricted features to system screens. It does not use Accessibility Services, device administrator, hidden/root access, background listening or remote control.

Speech recognition is provided by Android's installed speech service and **may require internet / send audio to that service**. Tap-to-talk only; no always-listening wake word. Notes are stored locally in app SharedPreferences. Permissions requested only on use: microphone and camera (flashlight access).

## Build APK

1. Open this folder using **Android Studio** (JDK 17, Android SDK API 35).
2. Sync Gradle and choose **Build → Build APK(s)**.
3. Android Studio generates `app/build/outputs/apk/debug/app-debug.apk`.
4. Transfer the APK to your OnePlus phone, choose **Install unknown apps** for your file manager if prompted, and install it.
5. Open **Jarvis Nord** and allow microphone/camera only when you use those actions.

Alternatively, push the project to GitHub and run the included **Build Android APK** workflow. Download its APK artifact in the GitHub Actions run once it completes. Debug APK is not production signed; use only for personal testing.

## Example commands

- "Jarvis, turn on flashlight"
- "Jarvis, turn off flashlight"
- "Open WhatsApp"
- "Open YouTube"
- "Battery status"
- "Volume up"
- "Open Wi-Fi settings"
- "Open Bluetooth settings"
- "Open camera"
- "Search SOC analyst interview questions"
- "Remember bring my charger"
- "Show notes"
- "Set alarm"
- "Dial 1234567890" (opens dialer without calling)

## Notes

Designed for Android 13, minimum Android 8, compile SDK 35. This source project has not been tested on your OnePlus hardware. Some app shortcuts and speech/TTS service integrations depend on installed applications and device permissions.