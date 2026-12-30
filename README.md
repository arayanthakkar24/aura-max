# Aura (`aura-max`) — Android Personal AI Assistant

**Aura** preserves the **exact original OpenUltron/Aura HUD UI/UX and colors** (Neural Orb / Web Orb / Humanoid hologram, glass dock, bottom sheet, Android-style Settings, Setup, Vision, Link, Teach & Replay) on top of **Tauri 2 + React + TypeScript + Kotlin Android plugins**, with clean `Aura` branding (`com.aura.assistant`) and added native Android capabilities.

- **Repository / Folder:** `aura-max` (`https://github.com/arayanthakkar24/aura-max`)
- **App Name / Assistant Identity:** **Aura**
- **Android Application ID / Namespace:** `com.aura.assistant` (`v1.0.12`)
- **License:** Apache-2.0 (see [LICENSE](LICENSE), [NOTICE](NOTICE), [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md), and [AURA_ATTRIBUTION.md](AURA_ATTRIBUTION.md))

## Preserved UI/UX + Targeted Changes Only

- **Exact Original UI/UX & Colors:** `frontend/` and `android/` keep the original Neural Orb / Web Orb / Humanoid, glass dock, bottom sheet, `PhoneSettings`, `PhoneSetup`, `PhoneVision`, `PhoneLink`, and original dark/red theme unchanged.
- **Branding & Package Migration:** Visible `Ultron` strings updated to `Aura`; package migrated from `com.ultron.phone` → `com.aura.assistant`; Keystore alias migrated to `com.aura.assistant.vault`; Rust crate renamed to `aura-assistant` / `aura_assistant_lib`.
- **Fixes Applied:**
  - `BrainPlugin.kt`: Expanded cloud allowlist to include `api.openai.com`, `openrouter.ai`, `generativelanguage.googleapis.com` alongside NVIDIA, Anthropic, and Z.AI; AES-256-GCM Keystore vault under `com.aura.assistant.vault`.
  - `UpdatePlugin.kt`: Enabled verified HTTPS GitHub Releases rules targeting `arayanthakkar24/aura-max` with 64-hex SHA-256 check.
  - `analytics.ts`: Telemetry/PostHog remains completely disabled.
  - `PilotRules.kt` / `PilotService.kt` / `VoicePlugin.kt`: Rebranded prompt/overlay/biasing to `Aura` / `Hey Aura`.
- **New Native Android Capabilities (accessible via Settings → Android features, zero layout redesign):**
  - `AuraVoiceInteractionService` / `AuraVoiceInteractionSessionService` (`ROLE_ASSISTANT` default assistant)
  - `FloatingOrbService` (`SYSTEM_ALERT_WINDOW` draggable compact Aura orb)
  - `ShowNumbersView` (`Show Numbers` overlay integrated inside `PilotService.kt`)
  - `AuraNotificationListener` (captures, filters important, redacts OTPs/cards, summarizes)
  - `AuraQuickSettingsTileService` (Quick Settings tile)
  - `TaskEngine.kt` (`WorkManager` + SQLite queue + interrupted-task recovery on reboot)
  - `AuraExtrasPlugin.kt` (Tauri bridge wired cleanly to `frontend/src/lib/auraExtras.ts`)

## Building Locally

```powershell
cd A:\Projects\aura-max\frontend
npm run build:tauri

cd A:\Projects\aura-max\android
$env:ANDROID_HOME = "A:\Dev\Android"
$env:ANDROID_SDK_ROOT = "A:\Dev\Android"
$env:NDK_HOME = "A:\Dev\Android\ndk\29.0.14206865"
node "..\frontend\node_modules\@tauri-apps\cli\tauri.js" android build --target aarch64 --debug --apk
```

Output APK:
`android/src-tauri/gen/android/app/build/outputs/apk/universal/debug/app-universal-debug.apk`
