# Aura — AI Personal Assistant for Android

Aura is a Siri-inspired personal AI assistant built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Firebase AI Logic**, **Cloud Firestore**, and **Google Sign-In**.

## Features

- **Voice Orb & Chat (EN / हिंदी / Hinglish):** Animated glowing voice orb with live speech-to-text, spoken replies (interrupt/stop anytime), streaming multi-turn chat, and Dark/Light/System themes.
- **Multimodal AI Intelligence:** Powered by Firebase AI Logic (`gemini-4-hydrogen` with `gemini-3.5-flash-lite` failover) for Q&A, image understanding (Photo Picker), PDF/text document summaries, translations, email drafting, and AI Daily Briefs.
- **Personal Life & Encrypted Vault:** Tasks, reminders (local notifications), birthdays, calendar events (export to device Calendar), expense/income tracker, and an **AES-256-GCM encrypted Private Notes Vault** unlocked with a user passcode.
- **Device Controls & Offline Commands:** Flashlight toggle, media/ringer volume sliders, brightness control (with Write Settings permission), Wi-Fi/Bluetooth system panel shortcuts, alarms/timers, app launcher, plus instant offline support for time, date, math, torch, volume, alarms, and timers.
- **Communication & Emergency SOS:** Confirmation-gated Dialer, SMS draft, and WhatsApp draft shortcuts with saved quick and emergency contacts.
- **Smart Home, Routines & Utilities:** Cloud-synced smart device hub, custom multi-step voice routines (Morning/Night), live weather (Open-Meteo), live currency conversion (Frankfurter/ECB), offline calculator, and Google Maps navigation.
- **Memory & Privacy Controls:** View/add/delete user-approved AI memories, tune voice speed/pitch and AI personality, live permissions dashboard, and optional Notification Reader (`NotificationListenerService`).

## Honest Platform Notes

- Android 10+ restricts silent background toggling of Wi-Fi and Bluetooth, so Aura opens the native system panel instead.
- Smart home appliances sync through your Firestore cloud hub; controlling physical hardware requires linking Matter, Google Home, or vendor OAuth APIs.
- Notification reading is off by default and works only if you explicitly enable Aura in Android Notification Access settings.

## Setup & Build

1. Open this repository in **Android Studio** (Arctic Fox+ / Ladybug / latest stable with JDK 17).
2. Ensure `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` match your Firebase project with **Authentication (Google Sign-In)**, **Cloud Firestore**, **App Check**, and **Firebase AI Logic** enabled.
3. Deploy Firestore rules if using your own project:
   ```bash
   firebase deploy --only firestore:rules
   ```
4. Build debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```

## Run Firestore Rules Tests

```bash
firebase emulators:start --only firestore --project demo-no-project
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## Security

- Never commit `.env`, `local.properties`, keystores (`*.jks`, `debug.keystore`), or private signing credentials.
- All Firestore collections are isolated per authenticated user (`/users/{userId}/...`) and validated by `firestore.rules`.
- Sensitive user actions (calls, SMS, WhatsApp drafts, saving memories) always prompt for user confirmation first.
