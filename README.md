# Aura (`aura-max`) — Android Personal AI Assistant

**Aura** is a privacy-first, voice-first personal AI assistant built natively for Android in **Kotlin + Jetpack Compose**, featuring an electric-blue glassmorphism interface, multi-provider intelligence, local FTS-indexed memory, default-assistant (`ROLE_ASSISTANT`) integration, floating orb overlay, Accessibility **Show Numbers** & Screen Assist, notification intelligence, WorkManager background tasks, Quick Settings tile, and verified GitHub Release updates.

- **Repository / Folder:** `aura-max`
- **App Name & Assistant Identity:** **Aura**
- **Android Application ID:** `com.aura.assistant`
- **License:** Apache-2.0 (see [LICENSE](LICENSE), [NOTICE](NOTICE), [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md), and [AURA_ATTRIBUTION.md](AURA_ATTRIBUTION.md))

## Key Features

- **Multi-Provider AI Engine:** OpenAI, Google Gemini, Anthropic Claude, OpenRouter, NVIDIA NIM, Ollama (local/LAN), and custom OpenAI-compatible endpoints with SSE streaming, fallback, cancellation, Hindi/English/Hinglish understanding, and consistent **Aura** identity.
- **Security First:** API keys encrypted with **AES-256-GCM** in Android Keystore (`allowBackup="false"`, excluded from cloud backup & device transfer). Secret/OTP/card redaction before memory writes or outbound API calls. Tier 0–3 risk policy gate for AI-proposed tool calls.
- **Persistent Memory & Dashboard:** Local SQLite + FTS4 database (`short_term`, `preference`, `fact`, `correction`) with deduplication, relevance scoring, search, edit, delete, clear, JSON export, and enable/disable toggle. *(Honest note: local memory injects context into prompts; it does not retrain the base LLM.)*
- **Real-Time Voice & Opt-In Wake Word:** `IDLE → LISTENING → PROCESSING → SPEAKING → INTERRUPTED → RESUMING → COMPLETED` state machine, single reused `SpeechRecognizer`, EN/HI/Hinglish `TextToSpeech` with male/female & offline selection, barge-in interruption, and optional `"Hey Aura"` foreground service. *(Android does not allow third-party apps to run low-power DSP hotword detection when killed; OEM battery optimizers may pause background listening.)*
- **Android Default Assistant (`ROLE_ASSISTANT`):** Integrated `VoiceInteractionService` and `RoleManager` chooser.
- **Floating Blue Orb & Screen Intelligence:** Draggable electric-blue `SYSTEM_ALERT_WINDOW` orb (no Accessibility required) plus Accessibility **Show Numbers** overlay, banking/password/OTP blocking, risky-action confirmation bar, and Volume-Down×2 emergency stop.
- **Automation & Notification Intelligence:** App launch, alarms, timers, reminders, media keys, volume, flashlight, battery, dialer/SMS/WhatsApp drafts, MediaStore search, and `NotificationListenerService` summarization with secret scrubbing.
- **Background Task Engine:** SQLite-persisted queue backed by `WorkManager`, bounded retry, network recovery, cancellation, and interrupted-task recovery on restart.
- **Quick Settings Tile & In-Place Updater:** `TileService` for instant activation, and `UpdateManager` checking GitHub Releases (`arayanthakkar24/aura-max`) with SHA-256 checksum & APK signing-certificate verification.

## Building Locally

Requirements: JDK 21 (or 17) and Android SDK (`compileSdk = 36`, `build-tools 36.0.0`).

```powershell
$env:ANDROID_HOME = "A:\Dev\Android"
$env:ANDROID_SDK_ROOT = "A:\Dev\Android"
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

## Signing Release APKs (GitHub Actions Secrets)

Never commit `.jks` or `.keystore` files to Git. To publish signed releases via `.github/workflows/android-release.yml` (preserving in-place updates for `com.aura.assistant`), add these encrypted repository secrets in GitHub:

- `AURA_KEYSTORE_BASE64` — base64-encoded release keystore
- `AURA_KEYSTORE_PASSWORD`
- `AURA_KEY_ALIAS`
- `AURA_KEY_PASSWORD`

Tag a release with `git tag v1.0.1 && git push --tags`.

## Documentation

- [docs/AURA_PROJECT_AUDIT.md](docs/AURA_PROJECT_AUDIT.md)
- [docs/AURA_FEATURE_INVENTORY.md](docs/AURA_FEATURE_INVENTORY.md)
- [docs/AURA_BUG_REPORT.md](docs/AURA_BUG_REPORT.md)
- [docs/AURA_LICENSE_AUDIT.md](docs/AURA_LICENSE_AUDIT.md)
- [docs/AURA_IMPLEMENTATION_ROADMAP.md](docs/AURA_IMPLEMENTATION_ROADMAP.md)
