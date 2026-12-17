# SpectraS Design Constitution (`DESIGN.md`)

> Single source of truth for **SpectraS** visual identity, optical glass architecture, and Zero-Slop design consistency across Android Jetpack Compose.

---

## 1. Visual Direction: Unified Apple iOS 26 Clear Liquid Glass
SpectraS is a tactile mobile infrared photography & live color-grading instrument. The **photograph or live camera viewfinder is always the hero** — every modal, menu, sheet, pill, toggle, slider, chip, and onboarding card speaks one unified **Apple iOS 26 Clear Liquid Glass** language (`LiquidGlassDesign.kt`), eliminating any contrast between legacy Material3 dialogs, flat matte boxes, or competing neon accents.

### Color Palette (`LiquidGlassTokens` in `LiquidGlassDesign.kt`)
*(Note: `LightroomTokens` in `SpectraDesignSystem.kt` is unified as an alias layer onto `LiquidGlassTokens`.)*

| Role | Token | Hex / RGBA | Usage |
|---|---|---|---|
| **Obsidian Void** | `ObsidianVoid` | `#000000` | Photo Studio canvas backdrop, OLED camera perimeter |
| **Glass Backdrop** | `GlassBackdrop` | `#0B0E14` | Translucent modal/panel/sheet tint base |
| **Neutral Glass Gradient** | `GlassSurfaceTop` / `Mid` / `Bottom` | `#232732` → `#151820` → `#0E1016` | Default liquid glass pills, floating buttons, icon capsules |
| **Selected Glass Gradient** | `GlassSelectedTop` / `Mid` / `Bottom` | `#333B4E` → `#202533` → `#151924` | Active modes, selected tabs, active tools & segmented items |
| **Recessed Glass Well** | `GlassWellTop` / `Bottom` | `#0A0C11` → `#131720` | Segmented control tracks, spline/curve/color-table wells, input fields, EV meters |
| **Primary Ink** | `TextPrimary` | `#FFFFFF` | Active icons, titles, active tab/chip labels, live slider values, hollow slider rings |
| **Secondary Ink** | `TextSecondary` | `#C2C6D2` | Inactive icons, inactive tab/pill labels, secondary descriptions |
| **Muted / Disabled Ink** | `TextMuted` | `#7D8394` | Disabled actions & inactive controls (clean legibility without invisibility) |
| **Crystal Accent** | `AccentCrystal` / `AccentCrystalSoft` | `#7CC4FF` / `rgba(124,196,255,0.16)` | Primary interactive highlight, active switch track, active slider readout underline, crystal selection glow |
| **Destructive Ruby** | `DestructiveRuby` / `DestructiveRubySoft` | `#E5484D` / `rgba(229,72,77,0.16)` | Reset/delete confirmations & warning pill accents |
| **Warm Indicator** | `IndicatorWarm` | `#F2C97D` | Modified parameter indicator dots, active trim handles, EV warning telemetry |
| **Specular Hairline** | `HairlineSpecular` | `rgba(255,255,255,0.20)` | 45° upper specular bevel rim & primary glass perimeter |
| **Subtle Hairline** | `HairlineSubtle` | `rgba(255,255,255,0.09)` | Recessed well edges & internal sheet dividers |

### Control Rhythm (`LiquidGlassSizes` in `LiquidGlassDesign.kt`)
- `TopBarHeight = 38.dp` — Top chrome capsules and studio action bar height
- `FloatingControlSize = 38.dp` — Viewfinder droplets & lens selector height
- `CompactPillHeight = 32.dp` — Telemetry, banner, and video/aspect pills
- `ShutterPrimarySize = 64.dp` — Leica-inspired circular crystal-rimmed shutter trigger
- `ShutterOuterButtonSize = 44.dp`, `ShutterInnerButtonSize = 38.dp`, `StandardIconSize = 16.dp`

### Optical Refraction Engine & Lazy `RuntimeShader` Discipline
- **Android 13+ (API 33+)**: `LiveGlassBackdropState` binds hardware GPU preview shaders (`RenderEffect` vibrancy + crystal micro-blur `2.0.dp` pills / `3.5.dp` panels + `RoundedRectRefractionShaderString` chromatic edge refraction + `DefaultHighlightShaderString` additive specular rim) via `LocalLiveGlassBackdrop`, guarded strictly under `Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU`.
- **Android 7–12 (API 24–32) & Detached Surfaces**: Crisp specular multi-stop gradient glass with soft inner meniscus highlight and hairline bevel (`RuntimeShader` is never allocated unnecessarily).
- **Modal & Menu Isolation**: `LiquidGlassDialog` and `LiquidGlassDropdownMenu` supply `LocalLiveGlassBackdrop provides null` so popup/modal overlays remain responsive without allocating redundant backdrop refraction passes.

---

## 2. Unified Liquid Glass Component Kit (`LiquidGlassDesign.kt` & `SpectraDesignSystem.kt`)
All interactive controls across Camera, Settings, Welcome, Photo Studio, Crop/Batch, Color Swap, Curve/Grade, LUTs, and Focus Loupe use the unified kit exclusively:
- **Modifiers**: `Modifier.liquidGlassPanel`, `Modifier.liquidGlassButton`, `Modifier.liquidGlassWell`
- **Buttons & Pills**: `LiquidGlassPillButton` (`LiquidButtonStyle`: `NEUTRAL`, `SELECTED`, `DESTRUCTIVE`, `SUBTLE`), `LiquidGlassIconButton`, `LiquidGlassBannerPill`
- **Navigation & Selection**: `LiquidGlassSegmentedControl`, `LightroomUnderlineTabBar`
- **Inputs & Feedback**: `LiquidGlassToggleSwitch`, `LiquidGlassTextField`, `LiquidGlassProgressBar`
- **Modals & Menus**: `LiquidGlassDialog`, `LiquidGlassDropdownMenu`, `LiquidGlassDropdownItem`
- **Sliders**: `LightroomSlider` (capsule thumb, recessed rail, active crystal readout underline) and `LiquidGlassInlineSlider`
- **Canvas Micro-Icons**: `LiquidGlassCheckIcon`, `LiquidGlassSplitHandleIcon`, and crisp `1.75.dp`-stroke vector icons in `SpectraDesignSystem.kt` and `CameraUiComponents.kt`

---

## 3. Layout & Interaction Architecture

### Photo Studio (`PhotoEditor.kt`)
Non-overlapping vertical **`Column`** layout so drawers never cover the edited photo:
1. **Top Bar (`LiquidGlassSizes.TopBarHeight` over `ObsidianVoid`)**: Circular `LiquidGlassIconButton`s (`Back`, `Undo`, `Redo`, `Share`, `Save`, `More`) opening a frosted `LiquidGlassDropdownMenu`.
2. **Photo Canvas (`Modifier.weight(1f)`, `ObsidianVoid`)**: Live GPU/CPU parity image/video canvas with pinch-to-zoom, long-press Before/After compare, split-wipe (`LiquidGlassSplitHandleIcon`), radial mask preview, and optional glass status/pipette `LiquidGlassBannerPill`s.
3. **Editing Sheet (`liquidGlassPanel` drawer, smooth `animateContentSize`)**: Single focused tool/sub-sheet at a time (`Presets`, `Crop`, `Adjustments`, `Point Color Swap` + `PRO` spline/mask/curve/split-toning/LUT tools) with zero stacked nav bars.

### Camera HUD (`CameraScreen.kt`)
1. **Top Glass Chrome**: Floating `38.dp` `LiquidGlassPillButton` (`Studio`) + floating crystal capsules (`Flash`, `Grid`, `Timer`, `Settings`) + `LiquidGlassBannerPill` indicators.
2. **Viewfinder (`Modifier.weight(1f)`)**: Real-time filtered preview (`COLOR_SWAP`, `AESTHETIC`, `PRO`), crystal pipette reticle, optional live histogram/focus loupe, and `LiquidGlassSegmentedControl` / lens pills.
3. **Collapsible Glass Control Drawer & Shutter Dock**: Smooth glass drawer between viewfinder and shutter dock, paired with Leica-inspired crystal-rimmed shutter trigger, gallery thumbnail, flip button, and mode strip.

### Slider Scrub Transparency (`LocalSliderScrubController`)
Dragging any `LightroomSlider`, `LiquidGlassInlineSlider`, or pro gradient slider activates `LocalSliderScrubController`: enclosing glass chrome, borders, tabs, and sibling controls fade cleanly to `0f` (`100%` transparent) so the photographer inspects color and tone shifts completely unobstructed while keeping only the active slider and tabular readout sharp.

---

## 4. Zero-Slop Consistency Rules (Strictly Enforced)
- **NO** legacy Material3 `AlertDialog`, `DropdownMenu`, `Button`, `OutlinedButton`, `TextButton`, `OutlinedTextField`, `Switch`, `Slider`, `LinearProgressIndicator`, or plain `Dialog` calls outside `LiquidGlassDesign.kt`.
- **NO** `IrPalette` or legacy competing teal/amber/coral/blue flat theme patches fighting Liquid Glass.
- **NO** unstyled raw Unicode UI glyphs (`✓`, `✕`, `×`, `⤴`, `◂│▸`, `●`, `○`) for interactive controls — use dedicated Canvas icons (`LiquidGlassCheckIcon`, `LrCloseXIcon`, `LiquidGlassSplitHandleIcon`, etc.).
- **Touch & Localization Hygiene**: Preserve `Role` / `contentDescription` semantics, clean touch targets, and single-line overflow safety across all 13 localized `strings.xml` languages.
