# SpectraS — Agent Workspace Guide

## Project Overview
**SpectraS** (`com.alisamilaytekin.spectras`) is an Android Kotlin + Jetpack Compose Camera2 & Photo Editor Studio application (`minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`).

## Key Source Files
- `app/src/main/java/com/alisamilaytekin/spectras/MainActivity.kt` — Camera2 pipeline, live GPU AGSL (Android 13+) & GLES2 (Android 7–12) shaders, 3 shooting modes (`COLOR_SWAP`, `AESTHETIC`, `PRO` — unified Pro & IR Lab), 12-band HSL mixer, 26 presets, RAW (DNG) + JPEG capture, Settings & 3-mode welcome picker.
- `app/src/main/java/com/alisamilaytekin/spectras/ColorSwapExperience.kt` — First-launch interactive Color Swap showcase (`ColorSwapShowcaseScreen`), 2D Continuous Color Table (`ContinuousColorTablePad`), and `ColorSwapCameraDeck` for the `COLOR_SWAP` mode.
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
  1. Builds `SpectraS-v5.0.apk` and `SpectraS-playstore.aab` (signed via GitHub Secrets upload keystore).
  2. Runs Android Lint.
  3. Commits updated `SpectraS-v5.0.apk` back to repo root (`[skip ci]`).
  4. Updates GitHub Release `v5.0` with both `.apk` and `.aab`.
- For non-code changes (docs, skills, Play Store images only), include `[skip ci]` in the commit message so CI doesn't run unnecessarily.

## Security & Collaboration Preferences
- **Never commit** `.secrets-local/`, `*.jks`, or keystore credentials (all ignored via `.gitignore`; Play Store upload keystore is configured in GitHub Actions Secrets).
- Communicate with the user in **Turkish** unless they ask otherwise.
