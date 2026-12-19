# Wingman AI 0.1.1 — APK build instructions

No compiled APK is supplied in this source archive. The authoring environment cannot download the SDK or Gradle. The Android build and physical-device testing remain unverified.

## Option A: Build without Android Studio (GitHub Actions)

1. Extract the ZIP on a computer. Create a new private GitHub repository and push the CONTENTS of the extracted folder, including the hidden `.github/workflows/android-apk.yml` file, to the `main` branch. Do not upload `.env`, keys, screenshots or personal chats.
2. Open the repository's **Actions** tab. Choose **Build Wingman Android APK**. A push to main triggers it; alternatively choose **Run workflow**.
3. After a successful run, open its summary, find **Artifacts**, and download `Wingman-AI-debug-APK`. Extract that downloaded ZIP to obtain `Wingman_AI_v0.1.1_debug.apk`. The workflow checks the signature and package ID before uploading. The build log is available if the build fails.
4. Transfer the APK to Android and install it. Android may ask permission to install unknown apps. This is a development/debug build only, not production-signed. A new debug key on another machine or Actions run may prevent in-place updates; uninstall the old test build first if needed (its local settings are lost).

## Option B: Windows

Install Android Studio, SDK platform 35, Build-Tools 34.0.0, Platform-Tools and accept licenses. Double-click `build-apk.cmd`. It downloads Gradle 8.9 if needed, assembles the debug APK, checks the signature and copies the file to the project root. If it fails, share the full error from the console, not credentials.

## After installation

Run `start-backend.cmd` on your PC, connect your phone with USB debugging and run `adb reverse tcp:8000 tcp:8000`. See README.md for the backend and AI settings. The APK by itself does not provide a hosted AI backend. Screen capture still requires Android permission and may be blocked by the target app. Use manual text entry in the Wingman menu if capture is unavailable.
