# Aura License & Provenance Audit

## 1. Summary

**`aura-max` License:** Apache License, Version 2.0 (see root [LICENSE](../LICENSE) and [NOTICE](../NOTICE)).

Every line of code published to the public `arayanthakkar24/aura-max` repository is either:
1. Original code authored for Aura, or
2. Properly attributed derivative code under permissive open-source licenses (**Apache-2.0** or **MIT**).

## 2. Source Folder Audit

### A. `A:\Projects\OpenUltron\android` — **CLEARED (Apache-2.0 / MIT)**
- Root `LICENSE`: Apache-2.0.
- Root `NOTICE`: Preserves `OpenUltron` (Copyright 2026 Nitish) → `OpenJarvis` (Stanford Hazy Research, arXiv:2605.17172).
- `android/CREDITS.md`:
  - `PilotService.kt` adapts window reading and click-to-tap fallback from `OpenPhoneUse` (**MIT License**, Copyright (c) 2026 joungminsung).
  - `CommandPlugin.kt` adapts media/volume actions from Vikas Kashyap (`vikas-kashyap97`, OpenUltron PR #83, Apache-2.0).
- **Obligations met:** Root `LICENSE` preserved unchanged; full Apache-2.0, MIT, and contributor notices retained in `NOTICE` and `THIRD_PARTY_LICENSES.md`. Modified files include attribution headers noting changes.

### B. `A:\Projects\Aura` — **CLEARED (Apache-2.0)**
- User's own desktop project (`arayanthakkar24/Aura`, Apache-2.0).
- Security invariants (risk tiers 0–3, fail-closed approval checks, secret redaction) and visual color identity reused.

### C. `A:\Projects\Aura\deepx-jarvis-main` — **HOLD / EXCLUDED FROM VERBATIM COPY**
- Automated scan found **zero** `LICENSE`, `COPYING`, or `NOTICE` files at repo root or under `app/` (only bundled font licenses: `manrope-license.txt`, `spacegrotesk-license.txt`, `tomorrow-license.txt`).
- Under copyright law, absent an explicit license grant, **all rights are reserved**.
- **Action taken:** **Zero** source files, Kotlin classes, XML resources, fonts, or images from `deepx-jarvis-main` were copied into `A:\Projects\aura-max`.
- **If you own or obtain written permission for `deepx-jarvis-main`:** Add a valid `LICENSE` file before publishing any code from it to a public repository.

## 3. Excluded Assets from OpenUltron
- **Lee Perry-Smith head scan (`sentinel`):** CC-BY-3.0; excluded (not used in Aura's native Compose orb).
- **`WeSpeaker ResNet34` model:** CC-BY-4.0; excluded (not bundled or auto-downloaded).
- **`three.js`:** Not used in native Compose UI.

## 4. Runtime Dependencies Audit
All Gradle dependencies are Apache-2.0 (AndroidX, Jetpack Compose, Kotlin, Coroutines, WorkManager), EPL-1.0 (`junit`, test-only), or permissive JSON License (`org.json`, test-only). No GPL/AGPL copyleft dependencies, no proprietary SDKs, and no telemetry/analytics SDKs are included.
