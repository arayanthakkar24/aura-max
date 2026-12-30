# Aura Feature Inventory

| Feature | Status in `aura-max` | Source / Origin | Notes |
|---|---|---|---|
| **Multi-provider AI Engine** (OpenAI, Gemini, Claude, OpenRouter, NVIDIA, Ollama, custom) | Implemented | Original + OpenUltron streaming pattern | Auto-select, fallback, timeout, SSE streaming, cancel, Hindi/EN/Hinglish system prompt, strict `Aura` identity |
| **Android Keystore Vault** (AES-256-GCM) | Implemented | Adapted pattern from OpenUltron `BrainPlugin.kt` | Alias `com.aura.assistant.vault`, `allowBackup="false"`, zero secrets in logs/UI/Git |
| **Risk-Based Policy Gate (Tiers 0–3)** | Implemented | Adapted from `Aura` Desktop Prompt 6 | Blocks shell/eval/secrets; confirms risky tool/automation actions before execution |
| **Persistent Local Memory + FTS5** | Implemented | Original | Short-term, long-term, learning/corrections tables, dedupe, relevance scoring, summarize, export/delete, toggle, secret scrubbing |
| **Memory Dashboard UI** | Implemented | Original | Search, filter by type, edit, delete, clear, export JSON; honestly notes memory does not retrain base LLMs |
| **Real-Time Voice State Machine** | Implemented | Original + OpenUltron `VoiceRules.kt` | `IDLE → LISTENING → PROCESSING → SPEAKING → INTERRUPTED → RESUMING → COMPLETED`, barge-in, sentence chunking, EN/HI/Hinglish TTS |
| **Opt-in `"Hey Aura"` Wake-Word Service** | Implemented (opt-in) | Original | Foreground microphone service with transparent notification; honestly documents Android OEM background limits & no guaranteed always-on DSP |
| **Android Default Assistant (`ROLE_ASSISTANT`)** | Implemented | Original | `VoiceInteractionService`, `VoiceInteractionSessionService`, `VoiceInteractionSession`, `RoleManager` chooser |
| **Floating Blue Aura Orb Overlay** | Implemented | Original | `SYSTEM_ALERT_WINDOW`, draggable glass orb, expand/collapse panel (voice, chat, screen assist, tasks, dismiss/restore) — works without Accessibility |
| **Accessibility Automation & Teach/Replay** | Implemented | Adapted from OpenUltron `PilotService.kt` / `PilotRules.kt` / `Lessons.kt` (Apache-2.0 / MIT) | Banking/password blocklist, OTP/card redaction, Volume-Down×2 emergency stop, risky action confirmation bar |
| **Show Numbers Overlay** | Implemented | Original clean-room | Draws readable numbered badges over actionable Accessibility nodes; user speaks or taps a number; confirms risky clicks |
| **Instant Phone Commands & Intents** | Implemented | Adapted from OpenUltron `CommandPlugin.kt` (Apache-2.0, Vikas Kashyap #83) + original `IntentTools.kt` | App launch, alarms, timers (Samsung fallback), reminders, media keys, volume, flashlight, battery, dialer/SMS draft, WhatsApp navigation, MediaStore file/photo search |
| **Notification Intelligence** | Implemented | Original | `NotificationListenerService`: read, important filter, summarize, optional voice announce, reply draft (always asks confirmation before sending) |
| **Background Task Engine** | Implemented | Original | SQLite-persisted queue, `WorkManager` + `TaskForegroundService`, bounded retry, network recovery, interrupted-task recovery on restart, clean cancellation |
| **Quick Settings Tile** | Implemented | Original | `AuraQuickSettingsTileService` — Activate Aura, launch orb/voice/stop, reflects live state |
| **Electric-Blue Glassmorphism UI** | Implemented | Original | Layered Canvas orb, live waveforms, obsidian/midnight navy + electric cyan/blue glass panels, 4-tab navigation (Aura, Memory, Tasks, Settings) |
| **GitHub Release In-Place Updater** | Implemented | Rebuilt from OpenUltron `UpdatePlugin.kt` stub | Queries `arayanthakkar24/aura-max` releases, semver/`versionCode` check, SHA-256 checksum & APK signature check, `FileProvider` install intent |
| **On-device 2.5 GB Gemma LiteRT-LM download** | **Deferred / Not bundled** | OpenUltron `BrainPlugin.kt` | Excluded from default APK to keep APK lightweight and avoid 2.5 GB download dependency; Ollama LAN/local endpoint supported |
| **Proposed Removals (requiring approval)** | **None deleted from source repos** | — | Source folders `OpenUltron`, `Aura`, and `deepx-jarvis-main` are untouched. `OpenUltron`'s PC-linking QR code / `three.js` humanoid / `UPI support QR` were not carried into standalone `aura-max` |

## Preserved Undecided Items
- **Interrupted-task recovery** (explicitly mentioned in the project prompt) is **preserved and implemented** inside `TaskRepository.kt` and `TaskEngine.kt`: interrupted tasks transition to `INTERRUPTED` on restart and are surfaced to the user for resume or cancel rather than silently lost or auto-executed.
