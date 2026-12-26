# Jarvis Nord 3.0 — Hands-Free and AI Assistant

Android 13 / OnePlus Nord 2 5G assistant with opt-in hands-free “Hey Jarvis”, floating bubble, visible foreground microphone notification, spoken replies and optional Gemini AI answers.

## New in 3.0

- Open supported apps by saying “Hey Jarvis, open gallery”, “open PhonePe”, “open Instagram”, “open WhatsApp”, “open Telegram”, “open contacts”, “open files”, “open Google Pay”, etc.
- Ask questions like “Hey Jarvis, explain DNS” or “Hey Jarvis, who invented the telephone” if you configure your **own Gemini API key** in the main app. No Google AI account credentials or API keys are included in the app. AI requests go to Google's Gemini service and may cost money depending on your account and usage.
- Prepare a WhatsApp message draft using **your contacts**. Example: “Hey Jarvis, send WhatsApp to Mom saying I am on my way”. Jarvis opens a drafted chat where **you check the recipient and tap Send**. It does not secretly send messages. To use, allow Contacts permission when prompted inside Jarvis.
- Existing utility commands include battery, torch, volume, time, date, notes, search and Wi-Fi/Bluetooth settings.

## Start hands-free mode

1. Install the new APK. Open Jarvis Nord.
2. Tap **Enable Hey Jarvis — Hands-Free** once, grant Microphone, then grant **Display over other apps** in Android settings.
3. Return and enable the mode again. Allow optional Notifications access.
4. A bubble and a persistent notification show that listening is running. You can leave the app and try voice commands.
5. Stop with the notification action, in-app Stop button, or say “Hey Jarvis, go offline”.

**Limitations:** Android's session-based SpeechRecognizer is used rather than a true DSP wake-word engine. It may miss speech, time out, use network speech recognition, or be stopped by OnePlus battery management. Android may block opening other apps while Jarvis is in the background; tapping the bubble can bring Jarvis to the foreground. No guarantee of listening while screen is off.

## AI setup

Get a Gemini API key from Google's developer tools and paste it into Jarvis's **Optional AI Assistant** field. The key is saved in app-private local preferences; it is **not encrypted by this prototype**, so use a restricted, revocable key and avoid entering sensitive content. You can delete the key using the provided button.

## Safety and limits

- This is a personal prototype, **not a system assistant** and not fully tested on your OnePlus hardware.
- Android secure screen lock cannot be unlocked solely with a spoken command by this third-party app. PIN, password or biometrics remain necessary.
- PhonePe, Google Pay, Paytm and similar apps may be launched, but payments and sensitive transactions still require the finance app's own security checks and your direct approval. Jarvis never bypasses these controls.
- WhatsApp messages open as a draft and **require your explicit confirmation**. Contacts are not uploaded by Jarvis to Gemini. Do not use the phone in unsafe situations.
- The app has no Accessibility Service, no root/device-admin permissions and no unrestricted app takeover.
- Existing camera, calls, messages, clock and system shortcuts can depend on installed applications and Android restrictions.

## Build from source

From this folder, with Android SDK API 35, Gradle 8.9 and JDK 17:

    gradle :app:assembleDebug

Or use the [GitHub Actions APK workflow](https://github.com/crazy9912/portfolio/actions/workflows/build-jarvis-apk.yml).

The generated debug APK is for personal testing, not Play Store release.
