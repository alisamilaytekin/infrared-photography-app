# SpectraS — Agent Workspace Guide

## Project Overview
**SpectraS** (`com.alisamilaytekin.spectras`) is an Android Kotlin + Jetpack Compose Camera2 & Photo Editor Studio application (`minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`).

## Key Source Files
- `app/src/main/java/com/alisamilaytekin/spectras/MainActivity.kt` & `DisplayRefreshRateController.kt` — Activity lifecycle, 60Hz+ refresh rate negotiation, shared palette/language helpers, mode/tab/band enums, and top-level Compose entry (`CameraScreen`).
- `app/src/main/java/com/alisamilaytekin/spectras/CameraScreen.kt` & `CameraScreenState.kt` — Slim lifecycle orchestrator + `@Stable CameraSessionState`, `CameraUiStrings`, adaptive layout wiring, overlays/dialogs, and Studio routing.
- `app/src/main/java/com/alisamilaytekin/spectras/Camera2Pipeline.kt`, `CameraCaptureEngine.kt` & `CameraController.kt` — Camera2 session lifecycle, repeating requests, auto-calibration/contrast, still JPEG/RAW DNG & video recording engines, and EXIF/MediaStore saving.
- `app/src/main/java/com/alisamilaytekin/spectras/CameraViewfinderHud.kt`, `CameraProControlDeck.kt` & `CameraShutterDock.kt` — Top chrome, live TextureView viewfinder + overlays, Quick Tools drawer, 3-mode Pro/Aesthetic/Color Swap control decks, and adaptive shutter dock/side rail.
- `app/src/main/java/com/alisamilaytekin/spectras/CameraUiComponents.kt`, `CameraVectorIcons.kt` & `CameraHistogramUi.kt` — Shared HUD controls, gradient sliders, resolution picker, Canvas vector icons, and live spectral histogram/band picker overlays.
- `app/src/main/java/com/alisamilaytekin/spectras/LiquidGlassDesign.kt` & `LiquidGlassComponents.kt` — iOS 26 Clear Liquid Glass backdrop capture/modifiers, slider scrubbing chrome, and frosted pill/menu/dialog components.
- `app/src/main/java/com/alisamilaytekin/spectras/ViewfinderShaders.kt` — Live GPU AGSL `HSL_SKSL` shader & `updateTextureViewShader` binding.
- `app/src/main/java/com/alisamilaytekin/spectras/CpuGradingPipeline.kt` — Hardware color matrices/tonemaps, 12-band HSL mixer, `applyTargetedHslToBitmap`, spectral histogram/zebra & auto-calibration.
- `app/src/main/java/com/alisamilaytekin/spectras/Presets.kt` — `LookGradeParams`, 26 built-in presets, and `SPECTRAS1:` / `SPECTRAS2:` JSON codec.
- `app/src/main/java/com/alisamilaytekin/spectras/WelcomeScreen.kt` & `SettingsScreen.kt` — 3-mode onboarding overlay and Settings/Presets/Language dialogs.
- `app/src/main/java/com/alisamilaytekin/spectras/ColorSwapExperience.kt` — First-launch interactive Color Swap showcase (`ColorSwapShowcaseScreen`), 2D Continuous Color Table (`ContinuousColorTablePad`), and `ColorSwapCameraDeck`.
- `app/src/main/java/com/alisamilaytekin/spectras/PhotoEditor.kt`, `PhotoEditorShaders.kt`, `PhotoEditorProcessing.kt`, `PhotoEditorCanvas.kt` & `PhotoEditorDialogs.kt` — Modular Photo & Video Studio: AGSL shader pipeline, bitmap/export-card rendering, interactive zoom/pan/wipe canvas & top action bar, export/exit dialogs, and Studio lifecycle.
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
  3. Builds signed `SpectraS-vX.Y.apk` by default (with `versionName = X.Y` and monotonically increasing `versionCode`), and builds `SpectraS-vX.Y-playstore.aab` **only on demand** (when triggered with `workflow_dispatch` `build_aab=true` or `[build aab]` / `[aab]` in the commit message).
  4. Commits only `VERSION` back to repo root (`[skip ci]`) — **never** commits `.apk` or `.aab` binaries into the repository.
  5. Publishes a new GitHub Release `vX.Y` with the signed `.apk` (and `.aab` when requested), and always keeps **current + 3 old Releases/tags (4 total)** while pruning older ones.
- For non-code changes (docs, skills, Play Store images only), include `[skip ci]` in the commit message so CI doesn't run unnecessarily.

## Fast Workflow & Token-Saving Tools
- `docs/CODE_MAP.md` — Auto-generated index of every Kotlin module, line count, and top-level symbol line number (check this first instead of scanning large files!). Regenerate after file splits/refactors via `python3 scripts/gen_code_map.py`.
- `scripts/verify.sh` — Single verification runner (`./scripts/verify.sh --fast` for Debug Kotlin + 32 unit tests + 13-locale i18n check; `./scripts/verify.sh --full` adds Release Kotlin + `lintRelease` + test/lint counts).
- `scripts/i18n_sync.py` — Validates 13-locale `strings.xml` key parity (`python3 scripts/i18n_sync.py check`) and atomically inserts/updates keys across all 13 locales (`upsert --key <k> --values-json '...'`).

## Security & Collaboration Preferences
- **Never commit** `.secrets-local/`, `*.jks`, or keystore credentials (all ignored via `.gitignore`; Play Store upload keystore is configured in GitHub Actions Secrets).
- Communicate with the user in **Turkish** unless they ask otherwise.
