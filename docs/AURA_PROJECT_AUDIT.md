# Aura Project Audit (Stage 1)

**Date:** 2026-12-31  
**Project Folder:** `A:\Projects\aura-max`  
**App Name / Assistant Identity:** **Aura**  
**Package ID:** `com.aura.assistant`

## 1. Existing Projects Audited (Read-Only)

Three local directories were inspected before creating `aura-max`:

| Directory | Stack | App ID / Name | License | Role in `aura-max` |
|---|---|---|---|---|
| `A:\Projects\OpenUltron\android` | Tauri 2 + WebView + Kotlin plugins (`PilotService`, `VoicePlugin`, `BrainPlugin`, `CommandPlugin`, `Lessons`, `UpdatePlugin`) | `com.ultron.phone` / `"Aura"` (partial rebrand, residual `Ultron` strings) | Apache-2.0 (+ MIT `OpenPhoneUse`, Vikas Kashyap PR #83) | Primary licensed source for adapted Kotlin automation, voice rules, lessons, instant commands, Keystore vault pattern, and updater |
| `A:\Projects\Aura` | Windows Tauri 2 + React + FastAPI + SQLCipher 4 + Ollama `qwen3:1.7b` + Prompt 6 Approval Engine + Prompt 8 offline voice | Desktop app / `"Aura"` (`apps/android/` placeholder only) | Apache-2.0 | Security architecture invariants (risk tiers 0–3, redaction, fail-closed approvals) and obsidian/electric-blue visual identity |
| `A:\Projects\Aura\deepx-jarvis-main` | Native Kotlin + Jetpack Compose (`151` Kotlin files, `compileSdk = 36`, `minSdk = 26`) | `ai.skydive.agent` / `"Deepx"` | **NO LICENSE FILE FOUND** | Architectural awareness only. Zero source code or assets copied into public `aura-max` |

## 2. Architectural Decision: Native Kotlin + Jetpack Compose

Rather than wrapping a WebView inside Tauri 2 (`OpenUltron\android`), `aura-max` uses a **standalone native Android Kotlin + Jetpack Compose** architecture (`minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`, JVM 17 target):

- Direct, low-overhead access to `VoiceInteractionService` (`ROLE_ASSISTANT`), `AccessibilityService`, `NotificationListenerService`, `TileService`, `WindowManager` overlay, `ForegroundService`, and `WorkManager`.
- Zero broken `../../frontend/dist` relative links to external repos.
- Lower RAM/battery footprint than WebView + Rust bridge on Android devices.
- Eliminates all Tauri Rust-plugin boilerplate and `com.ultron.phone` plugin identifiers.

## 3. Modules Audited in `OpenUltron\android`

- **`PilotService.kt` (1,011 lines):** Strong Accessibility engine with risky-action bar, banking/OTP blocking, Volume-Down double-press stop, and teach-and-replay hooks. Issues found: hardcoded `Ultron` strings, debug log tag `UltronPilot`, red `#FF3A3A` UI bar, and no Show Numbers badge overlay.
- **`PilotRules.kt` (221 lines):** Pure Kotlin rules (testable on JVM), English+Hindi risky/open regexes, card/OTP redaction, banking/password blocklist. Prompt still identified as `"You are Ultron in Pilot mode"`.
- **`Lessons.kt` (125 lines):** Clean teach-and-replay store saved in `noBackupFilesDir`. Uses plain file write-then-rename.
- **`VoicePlugin.kt` & `VoiceRules.kt`:** Reuses a single `SpeechRecognizer` (avoiding `ERROR_SERVER_DISCONNECTED`), supports EN/HI voice gender/offline preference. Biased recognition strings still contained `"Ultron"`.
- **`CommandPlugin.kt` (232 lines):** Clean intent runner (alarms, timers with Samsung fallback, media keys, volume, flashlight, battery, dial intent, app launch). Note: `lookup()` performs direct DuckDuckGo/Google News RSS HTTP fetches without redirects — preserved out-of-scope unless explicitly invoked.
- **`BrainPlugin.kt` (462 lines):** Android Keystore AES-256-GCM vault (`com.ultron.phone.vault` alias) + OpenAI-compatible streaming + optional 2.5 GB LiteRT-LM Gemma download. Issues: `CLOUDS` allowlist omitted Gemini, OpenRouter, OpenAI, and Ollama; `vault_alias` contained `ultron`.
- **`UpdatePlugin.kt` (135 lines):** Disabled stub (`UpdateRules.allowed` returned `false`) with `Ultron.apk` filename. Rebuilt as clean `UpdateManager` with SHA-256 + APK signature validation targeting `arayanthakkar24/aura-max`.

## 4. Branding & Application ID Migration

All `Ultron` / `Nimtron` / `com.ultron.phone` references were audited and removed in `aura-max`:
- `applicationId` / `namespace`: `com.ultron.phone` → `com.aura.assistant`.
- Keystore alias: `com.ultron.phone.vault` → `com.aura.assistant.vault`.
- System prompts, wake-word references (`"Hey Aura"`), Accessibility labels, notification titles, logs, and UI strings all use **Aura**.
- **Migration impact:** Installing `com.aura.assistant` creates a separate app alongside any older `com.ultron.phone` install; in-place updates from `com.ultron.phone` are not possible.

## 5. Toolchain & Build Environment

- **OS:** Windows 11 x64 (`10.0.26300`)
- **JDK:** Oracle JDK `21.0.1`
- **Android SDK:** `A:\Dev\Android` (`platforms\android-36`, `build-tools\36.0.0`, `platform-tools`, `licenses`)
- **Connected ADB Devices:** None detected (`adb devices` empty) — physical-device scenarios must be marked `NOT TESTED` until run on a real device.
- **Disk:** `A:\` ~163 GB free, `C:\` ~33.7 GB free.
