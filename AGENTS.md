# SpectraS — Agent Workspace Guide

## Project Overview
**SpectraS** (`com.alisamilaytekin.spectras`) is an Android Kotlin + Jetpack Compose Camera2 & Photo Editor Studio application (`minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`).

## Key Source Files
- `app/src/main/java/com/alisamilaytekin/spectras/MainActivity.kt` — Activity lifecycle, shared palette/language helpers, mode/tab/band enums, and top-level Compose entry (`CameraScreen`).
- `app/src/main/java/com/alisamilaytekin/spectras/CameraScreen.kt` — Camera viewfinder UI, 3 shooting modes (`COLOR_SWAP`, `AESTHETIC`, `PRO`), capture/video trigger, and Studio routing.
- `app/src/main/java/com/alisamilaytekin/spectras/CameraController.kt` — Camera2 session/holder, resolution & preview transform math, EXIF/MediaStore JPEG & RAW (DNG) saving.
- `app/src/main/java/com/alisamilaytekin/spectras/ViewfinderShaders.kt` — Live GPU AGSL `HSL_SKSL` shader & `updateTextureViewShader` binding.
- `app/src/main/java/com/alisamilaytekin/spectras/CpuGradingPipeline.kt` — Hardware color matrices/tonemaps, 12-band HSL mixer, `applyTargetedHslToBitmap`, spectral histogram/zebra & auto-calibration.
- `app/src/main/java/com/alisamilaytekin/spectras/Presets.kt` — `LookGradeParams`, 26 built-in presets, and `SPECTRAS1:` / `SPECTRAS2:` JSON codec.
- `app/src/main/java/com/alisamilaytekin/spectras/WelcomeScreen.kt` & `SettingsScreen.kt` & `CameraUiComponents.kt` — 3-mode onboarding overlay, Settings/Presets/Language dialogs, HUD & Canvas icons.
- `app/src/main/java/com/alisamilaytekin/spectras/ColorSwapExperience.kt` — First-launch interactive Color Swap showcase (`ColorSwapShowcaseScreen`), 2D Continuous Color Table (`ContinuousColorTablePad`), and `ColorSwapCameraDeck`.
- `app/src/main/java/com/alisamilaytekin/spectras/PhotoEditor.kt` — Built-in Photo Studio with GPU/CPU parity, 12-band mixer, 360° pipette + Continuous Color Table, sample demo photo, and full-res export.
- `app/src/main/java/com/alisamilaytekin/spectras/PreTiramisuGlPreviewRenderer.kt` — FP16 OpenGL ES 2.0 real-time preview renderer for Android 7–12 devices.

## Localization (13 Languages — Always Keep in Sync!)
Whenever adding or modifying user-facing strings, update ALL 13 `strings.xml` files under `app/src/main/res/`:
`values` (EN), `values-tr`, `values-ar`, `values-de`, `values-es`, `values-fr`, `values-hi`, `values-in`, `values-ja`, `values-ko`, `values-pt`, `values-ru`, `values-zh-rCN`.

## Play Store Assets
- `play-store/PLAY_STORE_GUIDE.md` — ASO copy (EN & TR) and publishing instructions.
- `play-store/feature-graphic-1024x500.png` — Store Feature Graphic (`1024 × 500 px`).
- `play-store/icon-512x512.png` — Store App Icon (`512 × 512 px`).
- `play-store/screenshots/en/01..06.png` & `play-store/screenshots/tr/01..06.png` — Localized `1080 × 1920 px` Play Store screenshots.

## Build, CI/CD & Releases
- Pushing code changes to `main` automatically triggers `.github/workflows/build.yml` (Ubuntu + JDK 17 + Gradle 8.11.1), which:
  1. Automatically increments the version (`VERSION` file + git tags: `v5.1` → `v5.2` → `v5.3` ...) — **never overwrite** an existing version!
  2. Fails fast if `PLAY_KEYSTORE_BASE64` / keystore password secrets are missing, runs `testDebugUnitTest`, and runs strict `lintRelease` (`abortOnError = true`, no `|| true` / `--continue`) **before** packaging or publishing.
  3. Builds signed `SpectraS-vX.Y.apk` and `SpectraS-vX.Y-playstore.aab` (with `versionName = X.Y` and monotonically increasing `versionCode`).
  4. Commits only `VERSION` back to repo root (`[skip ci]`) — **never** commits `.apk` or `.aab` binaries into the repository.
  5. Publishes a new GitHub Release `vX.Y` with both `.apk` and `.aab`, and always keeps **current + 3 old Releases/tags (4 total)** while pruning older ones.
- For non-code changes (docs, skills, Play Store images only), include `[skip ci]` in the commit message so CI doesn't run unnecessarily.

## Security & Collaboration Preferences
- **Never commit** `.secrets-local/`, `*.jks`, or keystore credentials (all ignored via `.gitignore`; Play Store upload keystore is configured in GitHub Actions Secrets).
- Communicate with the user in **Turkish** unless they ask otherwise.
