---
name: spectras-photoshop-imaging
description: Photoshop & Adobe Camera Raw-grade color science, triple GPU/CPU pipeline parity, non-destructive Studio UX, Camera2 hardware control, and release quality rules for SpectraS.
---

# SpectraS Photoshop & Camera Raw Engineering Skill

Use this skill whenever designing, auditing, or implementing color math, tone curves, sliders, shaders, Camera2 sensor controls, Video Studio workflows, or localization in **SpectraS** (`com.alisamilaytekin.spectras`).

## 1. Triple Color-Pipeline Parity (Zero Drift Rule)
Every color, tone, curve, and optical operator MUST produce matching visual results across all three execution engines:
1. **Android 13+ Live AGSL (`RuntimeShader`)**:
   - Viewfinder: `HSL_SKSL` + `updateTextureViewShader` in `MainActivity.kt`.
   - Photo Studio: `EDITOR_FULL_SKSL` + `updateEditorImageViewShader` in `PhotoEditor.kt`.
2. **Android 7–12 & Video Studio GLES2 (`GlesGradingShaderProgram`)**:
   - `PreTiramisuGlPreviewRenderer.kt` (`GlesUniformSnapshot` + `FRAGMENT_SHADER` + `VideoStudioExporter.kt`).
3. **Full-Resolution Still Export (CPU)**:
   - `applyTargetedHslToBitmap` in `MainActivity.kt`.

### Fixed Processing Order
1. Optical Sharpness (edge-guarded luminance unsharp mask) -> Midtone Clarity (`4 * L * (1 - L)` medium-radius bell)
2. Studio Base Adjustments (Kelvin/Tint gains, EV exposure, base Contrast, base Saturation)
3. Camera Raw `LookGradeParams` (WB shift, soft-shoulder EV, Shadows/Highlights/Whites/Blacks zones, S-curve Contrast, Dehaze dark-channel atmospheric recovery, Tone Curve [Master then R/G/B], Skin-guarded Vibrance + Saturation, 3-Way Color Grading)
4. Infrared `R↔B` Channel Swap
5. 12-Band Compact Color Histogram Mixer
6. 360° Targeted Color Pipette & Color Pop
7. True Channel-Mixed Monochrome (e.g., Acros weights)
8. 32×32×32 `.cube` 3D LUT trilinear atlas (`1024×32`)
9. Optical Film FX (Halation highlight bloom, Lens Vignette, Triangular Silver-Halide Grain, `'98` Quartz Date Stamp)
10. Non-baked live overlays (Split-Screen Wipe & Manual Focus Peaking)

## 2. Photoshop & Camera Raw Color-Science Invariants
- **Luminance Standard**: Always use Rec.709 coefficients `vec3(0.2126, 0.7152, 0.0722)` in shaders and CPU loops (keep `computeBitmapHistogramRgb` / `applyTargetedHslToBitmap` / GLSL / AGSL aligned).
- **Monotone Cubic Tone Curve**: Use **Fritsch–Carlson monotone cubic Hermite splines** (`evaluateMonotoneCurve256`) so control points never overshoot `[0, 1]` or ring between steep segments.
- **CRITICAL Premultiplied-Alpha Texture Rule**:
  - **NEVER** store curve data in the Alpha channel (`A`) of a Bitmap uploaded to AGSL `BitmapShader` or GLES2 `GLUtils.texImage2D`. Android premultiplies `RGB` by `A`, zeroing RGB whenever `master[0] == 0`.
  - **ALWAYS** use a **256×2 fully opaque (`A = 255`) `ARGB_8888` Bitmap**:
    - Row `y = 0` (`yPx = 0.5` AGSL / `v = 0.25` GLES2): `R = red[i], G = green[i], B = blue[i], A = 255`
    - Row `y = 1` (`yPx = 1.5` AGSL / `v = 0.75` GLES2): `R = master[i], G = master[i], B = master[i], A = 255`
  - Bind a never-recycled opaque `DUMMY_CURVE_BITMAP` / `DUMMY_CURVE_SHADER` whenever `toneCurve.isModified == false` so AGSL `RuntimeShader` never hits an unbound shader uniform.
- **Dehaze Formula**:
  - Positive `dh > 0`: Dark channel `dark = min(rgb.r, min(rgb.g, rgb.b))`, `t = max(1.0 - dh * 0.62 * dark, 0.28)`, recover `clamp((rgb - 0.92 * (1.0 - t)) / t, 0.0, 1.0)`, then apply subtle chroma restore `mix(vec3(luma), rgb, 1.0 + dh * 0.22)`.
  - Negative `dh < 0`: Blend toward airy veil `0.88` scaled by `(-dh) * 0.32 * (0.4 + 0.6 * luma)`.
- **Clarity Formula**:
  - Sample 4 diagonal medium-radius neighbors (`±4px` on GPU; `±3px` padded strip on CPU `lumaPad`), compute `detail = lumC - localAvg`, gate by midtone bell `4.0 * lumC * (1.0 - lumC)`, clamp delta to `[-0.22, +0.22]`.
- **Serialization Backward Compatibility**: Any new fields added to `LookGradeParams` or `SPECTRAS2:` JSON (`clarity`, `dehaze`, `toneCurve`) must omit cleanly when default and parse safely with legacy defaults when decoding older QR recipe codes.

## 3. Non-Destructive Studio & Video UX Invariants
- Keep the floating bottom deck sleek (`maxHeightIn(max = 310.dp)` / sub-tabs inside `EXPOSURE`: `Light | Curve | Detail | Grade`).
- Maintain `StudioUndoStack` (depth 40); commit snapshots on gesture/drag completion (`!isAnySliderDragging`), not every frame during drag.
- When the photo canvas is zoomed (`canvasZoom > 1f`) or panned (`canvasPan`), inverse-transform Spot WB and 360° Pipette touch offsets before mapping into bitmap pixels:
  `unzoomed = (tap - viewCenter - pan) / zoom + viewCenter`.
- Video Trim (`[trimStartMs..trimEndMs]`) must seek both video and AAC extractors, rebase timestamps to `0` from the first kept decoded video frame for A/V sync, and delete partial temp MP4s immediately if `cancelFlag` triggers.

## 4. Camera2 Hardware & Stabilization Rules
- Always query `CameraCharacteristics` before enabling `LENS_OPTICAL_STABILIZATION_MODE`, `CONTROL_VIDEO_STABILIZATION_MODE`, or `24p / 30p / 60p` `CONTROL_AE_TARGET_FPS_RANGE`, wrapping CaptureRequest keys safely so vendor HAL quirks never crash preview.
- Preserve viewfinder `BOX_SPOT` pinch-to-resize when `isExposureBoxPicking == true`; route normal viewfinder pinch gestures smoothly to optical/digital `zoomRatio` without rebuilding the CameraCaptureSession.

## 5. Quality, Localization & Verification Gates
- Keep pure algorithmic helpers (`evaluateMonotoneCurve256`, `toneCurveToJson`, `CubeLutEngine.parseCubeTableOnly`, `CubeLutEngine.sampleArbitrary3dTable`, `StudioUndoStack`, hue/shutter math) free of `android.graphics.Bitmap` / `android.util.Base64` so `gradle testDebugUnitTest` runs on pure JVM.
- Always update all **13 `strings.xml`** files (`values`, `tr`, `ar`, `de`, `es`, `fr`, `hi`, `in`, `ja`, `ko`, `pt`, `ru`, `zh-rCN`), escape every apostrophe (`\'`), and run an XML/key/format-specifier check before committing.
- Never commit `.secrets-local/`, `*.jks`, or keystore credentials.
