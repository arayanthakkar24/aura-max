# Aura Attribution & Identity Statement

- **Project Folder / Repository:** `aura-max` (`https://github.com/arayanthakkar24/aura-max`)
- **Application Name & Assistant Identity:** **Aura**
- **Android Application ID / Namespace:** `com.aura.assistant`

## Independent Identity

Aura uses its own independent name, visual identity (obsidian & electric-blue glassmorphism orb), package ID (`com.aura.assistant`), system prompts, wake-word references (`"Hey Aura"`), documentation, and Android native Jetpack Compose architecture. All legacy `Ultron` and `Nimtron` branding has been removed from the application experience, code, prompts, and UI.

## What We Do & Do Not Claim

We **do not** claim ownership of upstream third-party code or ideas. Upstream Apache-2.0 and MIT licenses are fully respected and preserved:
- **OpenJarvis** (Apache-2.0, Stanford Hazy Research)
- **OpenUltron** (Apache-2.0, `codeWithNitish01`)
- **OpenPhoneUse** (MIT, `joungminsung`)
- **Vikas Kashyap** (`vikas-kashyap97`, OpenUltron PR #83)

We also explicitly note that `deepx-jarvis-main` (inspected locally on disk) had **no license file**, so **zero verbatim source code or proprietary assets** from it were included in this public repository.

## Application ID Migration Notice

The upstream OpenUltron Android shell used `applicationId = "com.ultron.phone"`. Aura migrates cleanly to `applicationId = "com.aura.assistant"`.

**Impact:**
- Android treats `com.aura.assistant` as a **separate application** from any previously installed `com.ultron.phone` app.
- Existing app data, preferences, and APK updates from `com.ultron.phone` will **not** carry over in place.
- Future updates to `com.aura.assistant` will update in place as long as `applicationId` remains `com.aura.assistant` and releases are signed with the same keystore.
