# Jarvis Nord 2.0 — Hands-free Android Assistant

A personal, **opt-in foreground voice assistant** built for Android 13 on a OnePlus Nord 2 5G. The Android app recognizes spoken **“Hey Jarvis”** commands using the phone's available Android speech recognition service.

## Getting started

1. Install the debug APK produced by the [GitHub Actions workflow](../../actions/workflows/build-jarvis-apk.yml).
2. Open Jarvis Nord once and tap **Enable Hey Jarvis · Hands-free**.
3. Allow **Microphone** access.
4. Allow **Display over other apps** when the Android permission page appears, then return to Jarvis and enable the mode again.
5. Allow optional **Notifications** access. Camera access is requested separately when you use the flashlight.
6. Exit the app. A visible small floating **J** overlay and ongoing **Jarvis Nord · Microphone active** notification indicate the service is running.
7. Say **“Hey Jarvis”**, wait for **“Yes?”**, then say an available command. You can also say **“Hey Jarvis, battery status”** in one phrase.
8. Say **“Hey Jarvis, go offline”**, tap **Stop** in the notification, or press **Stop hands-free listening** inside the app to switch off.

This is **not** an always-on, system-level assistant. It has limitations.

## Supported speech commands

- “Hey Jarvis, open WhatsApp”, YouTube, Gmail, Chrome, Google Maps, Spotify
- “Hey Jarvis, flashlight on” / “flashlight off” (optional CAMERA permission)
- “Hey Jarvis, battery status”, “volume up”, “volume down”
- “Hey Jarvis, open Wi-Fi settings”, “open Bluetooth settings”, “open settings”
- “Hey Jarvis, what time is it”, “what day is it”
- “Hey Jarvis, search cybersecurity interview questions”
- “Hey Jarvis, remember bring charger”
- “Hey Jarvis, go offline”

The existing in-app tap-to-talk fallback, typed commands and other shortcuts remain available.

## Important Android behavior and limitations

- **Foreground, not hidden:** The microphone service starts only after you explicitly enable it while the app is visible. It displays a permanent notification and an overlay while active.
- **Android's speech recognizer is not a true continuous wake-word engine.** This implementation repeatedly starts short recognition sessions; recognition may be intermittent, consume more battery, or stop when the screen is locked or OnePlus battery management restricts the app. No 24/7 or screen-off guarantee.
- The installed speech recognition provider may process audio online. There is no built-in offline hotword engine and no guarantee that the device's provider works in a long-running service.
- A **floating overlay cannot bypass Android's background activity launch restrictions**. Voice commands that open another app may be blocked when Jarvis is not visible; tapping the bubble to bring Jarvis to the foreground is a fallback. Some quick functions such as battery and volume work in the service.
- It cannot read WhatsApp messages, silently send texts, bypass the lockscreen, capture passwords or override other apps' secure surfaces. It does **not** use Accessibility Services or device administrator.
- Android may require opening the app again after a reboot. The service deliberately does not start secretly at boot.
- If voice mode doesn't hear you, check Android microphone permission, system speech recognition provider, microphone privacy switch and OnePlus battery restrictions. You can always use tap-to-talk as fallback.
- Debug APKs are for personal testing only; the app has not been tested on your physical Nord 2.

## Build from source

Requires Android Studio or the [GitHub Actions build workflow](../../actions/workflows/build-jarvis-apk.yml), JDK 17 and Android API 35 SDK:

    gradle :app:assembleDebug

The output is `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy

Speech processing is delegated to the installed Android recognition provider. Notes are saved locally in the application's SharedPreferences. No accounts, hidden background capture, surveillance functionality, or third-party analytics have been added.
