# Third-Party Licenses & Dependencies

All dependencies used by **Aura** (`com.aura.assistant`, repository `aura-max`) are open-source and free to use under their respective licenses.

## Upstream Source Code Attribution

| Component | Source | License | Usage in Aura |
|---|---|---|---|
| **OpenJarvis** | `open-jarvis/OpenJarvis` (Stanford Hazy Research) | Apache-2.0 | Upstream ancestor of OpenUltron; copyright notice preserved in `NOTICE` and `LICENSE` |
| **OpenUltron (Android)** | `codeWithNitish01/OpenUltron` | Apache-2.0 | Adapted concepts & Kotlin logic for `PilotRules`, `Lessons`, `VoiceRules`, `CommandRunner`, `PilotService`, `UpdateManager`, and Keystore AES-GCM vault pattern |
| **OpenPhoneUse** | `joungminsung/OpenPhoneUse` | MIT | Accessibility window reading & click-to-tap fallback in `PilotService.kt` (full MIT notice preserved in `NOTICE`) |
| **Instant Commands** | Vikas Kashyap (`vikas-kashyap97`, OpenUltron PR #83) | Apache-2.0 | Adapted into `CommandRunner.kt` (media keys, volume, alarms, timers, torch, battery, dial intent) |
| **Aura Desktop** | `arayanthakkar24/Aura` | Apache-2.0 | Security invariants (risk tiers 0–3, fail-closed approval gate, redaction rules, zero-secret-in-UI model) and obsidian/electric-blue identity direction |

## Explicitly Excluded Third-Party Assets / Sources

| Item | Reason Excluded |
|---|---|
| `deepx-jarvis-main` | **No `LICENSE` or `NOTICE` file present.** Under copyright law, all rights remain reserved. Zero source files or bundled proprietary assets from it were copied into this public repository. |
| Lee Perry-Smith head scan (`sentinel`) | CC-BY-3.0 humanoid 3D asset from OpenUltron; not needed for Aura's native electric-blue orb UI. |
| `WeSpeaker ResNet34` | CC-BY-4.0 speaker ID model; not bundled or downloaded automatically. |
| `three.js` | Not needed in native Jetpack Compose UI. |

## Android & Kotlin Library Dependencies

| Dependency | Group / Artifact | License |
|---|---|---|
| AndroidX Core KTX | `androidx.core:core-ktx` | Apache-2.0 |
| AndroidX Activity Compose | `androidx.activity:activity-compose` | Apache-2.0 |
| AndroidX Lifecycle Runtime / ViewModel | `androidx.lifecycle:*` | Apache-2.0 |
| Jetpack Compose BOM / UI / Material 3 | `androidx.compose.*` | Apache-2.0 |
| AndroidX WorkManager | `androidx.work:work-runtime-ktx` | Apache-2.0 |
| Kotlin Standard Library & Coroutines | `org.jetbrains.kotlin*`, `org.jetbrains.kotlinx:*` | Apache-2.0 |
| Android Gradle Plugin | `com.android.tools.build:gradle` | Apache-2.0 |
| JUnit 4 (unit tests only) | `junit:junit` | EPL-1.0 |
| org.json (unit tests only) | `org.json:json` | JSON License (permissive) |

No paid SDKs, analytics libraries, advertising SDKs, or telemetry trackers are included.
