# Wingman AI — Android MVP (v0.1)

A personal dating copilot for user-initiated Hinge profile and chat analysis. It does not log in to Hinge, automate likes, send messages, scrape profiles, or bypass screen capture protections.

## What's implemented in source

- Android native Java UI, floating bubble, consent-based MediaProjection screen capture and on-device ML Kit OCR (Latin and Devanagari).
- Separate profile opener and chat reply modes. Editable OCR review before any transmission; screenshot vision is optional and unchecked by default.
- Five tones; English, Hinglish, Hindi and Marathi. Best suggestion, two alternatives, coaching tip, and copy-to-clipboard.
- FastAPI server, local demo templates when no LLM key is configured, and configurable OpenAI-compatible multimodal provider when a key is configured.
- No database, accounts, persistent conversation history, background AI scanning, or auto-send in this release. Scan each visible screen yourself. The screen-sharing session remains active while the foreground service is running, but frames are discarded unless you request analysis.

## 1. Start the backend on Windows

Install Python 3.11+ if needed. Open PowerShell in the extracted `wingman-ai` folder:

```powershell
cd backend
py -3 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
Copy-Item .env.example .env
.\.venv\Scripts\python.exe -m uvicorn main:app --host 127.0.0.1 --port 8000
```

Or double-click `start-backend.cmd` in the project root. The API stays on your computer, listening on loopback only. Check http://127.0.0.1:8000/health and http://127.0.0.1:8000/docs in your PC browser. With no API key, the app returns clearly labeled demo templates; this is not genuine AI and does not interpret photos. Demo mode does not fully honor tone or context.

For actual AI: edit `backend/.env`, set `LLM_API_KEY` to your API key, and select a compatible vision-capable `LLM_MODEL` and `LLM_BASE_URL`. Restart the server. The default is an OpenAI Chat Completions endpoint with `gpt-4.1-mini`; select another supported model if unavailable. API billing is separate from ChatGPT. Never put the provider API key into the Android app. You may set a random `APP_TOKEN` in `.env` and enter the same value in the app. Do not share your `.env` file.

## 2. Build the Android APK

Install Android Studio, JDK 17 (Android Studio's embedded JDK can work if compatible), Android SDK Platform 35 and Android SDK Platform-Tools using SDK Manager. This project uses AGP 8.7.3, Gradle 8.9 and Java 17. Android 8.0+ is targeted for installation, but actual screen-capture behavior needs device testing.

1. In Android Studio choose **Open**, then select the extracted `wingman-ai/android` folder (not `app`).
2. Sync Gradle. If Android Studio asks for a Gradle distribution, select 8.9. A Gradle wrapper binary is not included. If needed, install Gradle 8.9 from https://gradle.org/releases/, add its `bin` directory to PATH, and run `gradle wrapper --gradle-version 8.9` in the `android` folder. Then reopen/sync the project.
3. On your Android phone enable Developer options and USB debugging. Connect it to the computer with a data cable and accept the debugging prompt. Use Android Studio's Run button to install the debug APK or use Build > Generate App Bundles or APKs > Generate APKs (menu text varies by version). The command line alternative after generating the wrapper is `gradlew.bat :app:assembleDebug`.
4. The built debug APK is normally at `android/app/build/outputs/apk/debug/app-debug.apk`. For personal testing only; no production signing or store publication is configured.

## 3. Connect the phone to the local backend

In a PC terminal with Android SDK Platform-Tools on PATH (or use its full path):

```powershell
adb devices
adb reverse tcp:8000 tcp:8000
```

Keep the USB connection and backend running. Open Wingman AI, use `http://127.0.0.1:8000` as backend URL, set the app token if configured, and save settings. For the Android emulator use `http://10.0.2.2:8000`. For a remote backend use HTTPS, authentication and production security; HTTP is intentionally permitted only for local development addresses.

## 4. Use the floating assistant

1. Tap **Allow floating bubble**, grant permission and return to Wingman.
2. Tap **Start screen assistant** and approve Android's screen-sharing dialog. On Android 14+ select Hinge only if the system offers app-only sharing; otherwise avoid showing other apps or sensitive information during the session.
3. Open the Hinge profile or conversation you want help with.
4. Tap the purple Wingman bubble. Choose **Profile · suggest openers** or **Chat · suggest replies**.
5. Review the OCR text, remove private details, and correct speaker labels if needed. Select a tone and language. If appropriate, optionally enable sending the screenshot for vision analysis. This sends the full captured screenshot, not the edited OCR text alone; leave it off when private details are visible.
6. Tap Generate suggestions. Read the best message and alternatives, then copy your chosen text and paste into Hinge yourself.
7. Stop screen sharing using the Wingman menu, app settings screen, or persistent notification.

If OCR misses text, type it in the review panel. If a frame does not arrive, try scrolling and scanning again. If Android or Hinge prevents screenshot capture, respect that restriction; manually enter the relevant text in the review panel when available. Do not try to bypass secure-screen protections. App-only capture, keyboard behavior, device rotation and overlay compatibility need real-device tests.

## 5. API tests

From the backend folder with the virtual environment installed:

```powershell
.\.venv\Scripts\python.exe -m pytest -q
```

`POST /suggest` example:

```json
{"mode":"profile","tone":"Playful","language":"English","text":"My simple pleasures: coffee and mountains"}
```

## 6. Privacy and limitations

- The app uses Android's normal permission dialog and ongoing foreground service. No Accessibility Service or Hinge credential collection. Screen frames for requested analysis are kept in memory, not written to disk; captured images are not sent unless selected in the review UI. The backend does not intentionally persist request content, but your selected LLM provider may retain/process it under its own policies. Only share content you are entitled to share. Disable image sending when not needed.
- The app does not verify which app is visible, so use it only for intended dating screens. Do not analyze private/sensitive data or minors. In v0.1 there is no automated PII redaction; review the content yourself.
- Backend tests validate local/demo mode and mocked AI responses, not a live LLM account. The Android SDK, emulator and physical device were not available in the generation environment, so Android compilation, APK creation, and end-to-end verification are outstanding. Source code is a starter MVP, not a tested installable app.
- Gradle wrapper binaries and provider keys are deliberately not shipped. Java was chosen over Kotlin/Compose to minimize build dependencies and keep the first prototype small. No conversation memory yet; visible text only. No production security audit, store policy review, or deployment has been completed. Verify the dating platform's terms before distributing the app.

## References
- Android MediaProjection: https://developer.android.com/media/grow/media-projection
- ML Kit text recognition: https://developers.google.com/ml-kit/vision/text-recognition/v2/android
- AGP 8.7 compatibility: https://developer.android.com/build/releases/agp-8-7-0-release-notes
- OpenAI API: https://platform.openai.com/docs/

## Windows build shortcut
After installing Android Studio and SDK Platform 35 / Build-Tools, double-click `build-apk.cmd` in the project root. It finds your SDK and JDK, downloads and verifies Gradle 8.9 if needed, builds the debug variant, and copies the resulting APK to `Wingman_AI_v0.1.1_debug.apk` in this folder. Internet access is required for Gradle and Android dependencies. This helper was not executed on Windows in the creation environment. Android SDK licenses must be accepted through Android Studio/SDK Manager before building.

## Version 0.1.1 build update
See `BUILD_APK.md` for the GitHub Actions alternative and exact Build-Tools version. The capture path now discards frames before the overlay-hide delay and offers manual input if no frame arrives. Android compilation and device testing are still outstanding.
