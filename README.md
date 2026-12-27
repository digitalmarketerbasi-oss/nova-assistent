# Nova Personal Voice Assistant (Android)

100% offline-first personal voice assistant inspired by Siri:
- **Background & Lockscreen Mode:** Foreground microphone service + `LockscreenActivity` (`showWhenLocked` + `turnScreenOn`).
- **Speaker Lock (Multi-Voice):** Enroll your voice (`Owner`) and add/delete additional authorized voices.
- **English & Manglish Commands:** Time, date, battery, torch on/off, camera, YouTube, WhatsApp, Wi-Fi, Settings, Alarm, Timer.
- **Auto-Updates:** Built-in GitHub Releases JSON checker + APK installer (`AppUpdater.kt`).

## How to Build the APK (2 Easy Ways)

### Option A: Android Studio (PC)
1. Extract this ZIP and open the folder in **Android Studio**.
2. Wait for Gradle Sync to finish.
3. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Transfer `app/build/outputs/apk/debug/app-debug.apk` to your Android phone and install.

### Option B: Build APK Online with GitHub Actions (No PC Setup Needed)
1. Upload these files to a new GitHub repository.
2. Open the **Actions** tab → run **Build Android APK**.
3. Download the generated **Nova-PersonalAssistant-APK** zip and install the `.apk` on your phone.

## Notes
- For **studio-grade speaker verification & offline Malayalam STT**, swap `SpeakerVerifier.extractEmbedding()` with **Sherpa-ONNX** ECAPA-TDNN + Whisper models (Android AAR).
- Enable **Disable Battery Optimization** inside the Settings tab so Android keeps the assistant alive when locked.
