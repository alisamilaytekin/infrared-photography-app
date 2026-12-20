# SpectraS Design Constitution (`DESIGN.md`)

> Single source of truth for **SpectraS** visual identity, **Apple Layout Architecture** (modeled on `VoltAgent/awesome-design-md/design-md/apple/DESIGN.md`), and **iOS 26 Clear Liquid Glass** optical materials across Android Jetpack Compose.

---

## 1. Overview & Visual Atmosphere
**SpectraS** is a photography-first infrared camera & live color-grading instrument. Following Apple's museum-gallery hierarchy, **the live viewfinder or photograph is always the unmistakable hero** — UI chrome recedes into optically clear **iOS 26 Clear Liquid Glass** (`LiquidGlassDesign.kt`) resting over real scene light (via full-screen GPU-blurred **Ambient Bleed** in Camera, or pure `#000000` darkroom canvas in Photo Studio).

- **Material Unity Rule:** Top chrome, viewfinder controls, Quick Tools Control Center, segmented mode bar, shutter dock, Settings sheet, and Studio menus all speak **one unified Liquid Glass language** — never mix flat matte boxes beside refractive glass controls.
- **Apple Structural Discipline:** Replace scattered bordered cards with **Apple Inset Grouped** glass containers (`0.5.dp` inset hairlines), **Control Center tile grids**, **single unified segmented capsules**, and crisp **tight-tracked SemiBold headers paired with Regular body rows**.

---

## 2. Color Palette & Semantic Roles (`LiquidGlassTokens`)
*(Note: `LightroomTokens` in `SpectraDesignSystem.kt` aliases onto `LiquidGlassTokens`.)*

| Role | Token | Hex / RGBA | Usage |
|---|---|---|---|
| **Obsidian Void** | `ObsidianVoid` | `#000000` | Photo Studio canvas backdrop, OLED fallback base beneath Ambient Bleed |
| **Ambient Bleed Scrim** | `AmbientScrim` | `rgba(6,8,15,0.25..0.60)` | Vertical optical darkroom gradient over full-screen GPU-blurred live camera bleed |
| **Glass Backdrop** | `GlassBackdrop` | `#0B0E14` | Translucent modal/sheet/popover tint base |
| **Neutral Glass Gradient** | `GlassSurfaceTop` / `Mid` / `Bottom` | `#232732` → `#151820` → `#0E1016` | Default Liquid Glass capsules, inset groups, floating icon buttons |
| **Selected Glass Gradient** | `GlassSelectedTop` / `Mid` / `Bottom` | `#333B4E` → `#202533` → `#151924` | Active mode segment, selected Control Center tile, active tool |
| **Recessed Glass Well** | `GlassWellTop` / `Bottom` | `#0A0C11` → `#131720` | Segmented tracks, spline/curve/color-table wells, value badges, inputs |
| **Primary Ink** | `TextPrimary` | `#FFFFFF` | Active icons, display/sheet titles, primary row labels, live slider values |
| **Secondary Ink** | `TextSecondary` | `#C2C6D2` | Inactive labels, section headers, subtitles, secondary descriptions |
| **Muted / Disabled Ink** | `TextMuted` | `#7D8394` | Disabled actions & inactive states (`>= 38%` contrast floor) |
| **Apple Sky / Crystal Accent** | `AccentCrystal` / `AccentCrystalSoft` | `#7CC4FF` (Apple `#2997FF` dark-adapted) / `rgba(124,196,255,0.16)` | Single primary interactive accent across active switches, selected tiles, readout underlines, links |
| **Destructive Ruby** | `DestructiveRuby` / `DestructiveRubySoft` | `#E5484D` / `rgba(229,72,77,0.16)` | Video recording active state, Reset All, destructive confirmations |
| **Warm Indicator** | `IndicatorWarm` | `#F2C97D` | Modified parameter indicator dots, armed badges, trim handles, EV warnings |
| **Specular Hairline** | `HairlineSpecular` | `rgba(255,255,255,0.20)` | 45° upper specular bevel rim & primary glass perimeter |
| **Inset Divider Hairline** | `HairlineSubtle` | `rgba(255,255,255,0.10)` | `0.5.dp` inset row separators inside Apple Grouped Liquid Glass containers & popovers |

---

## 3. Typography Rules (Apple SF Cadence)
Apple's type ladder emphasizes clear weight separation — **Regular (`400`)** for body/list rows, **SemiBold (`600`)** for titles, headers, and active states, with negative tracking on display/sheet titles and tabular monospace for live readouts:

| Style | Size | Weight | Tracking | Usage |
|---|---|---|---|---|
| **Sheet / Dialog Title** | `18.sp` – `20.sp` | `SemiBold (600)` | `-0.35.sp` | Bottom Sheet & modal headings ("Settings", "Presets") |
| **Group Header** | `11.5.sp` | `SemiBold (600)` | `+0.4.sp` | Uppercase or crisp Apple Inset Group captions |
| **Body / List Row** | `14.sp` | `Regular (400)` | `-0.18.sp` | Settings rows, menu items, option labels |
| **Body Strong / Active** | `14.sp` | `SemiBold (600)` | `-0.2.sp` | Selected mode titles, primary CTA labels |
| **Control Tile / Pill** | `11.sp` – `12.sp` | `SemiBold (600)` | `-0.1.sp` | Studio capsule, Control Center tiles, segmented tabs |
| **Mode Strip Label** | `10.sp` | `SemiBold` / `Bold` | `+0.45.sp` | Uppercase mode capsules (`COLOR SWAP · CAMERA · PRO · VIDEO`) |
| **Telemetry / Readouts** | `10.sp` – `12.sp` | `SemiBold (600)` | `0.sp` | `FontFamily.Monospace` for ISO, shutter, Kelvin, EV, resolution, version |

---

## 4. Layout & Spacing Rhythm
- **Base Scale:** `4.dp` (`xxs`) · `8.dp` (`xs`) · `12.dp` (`sm`) · `16.dp` (`md`) · `20.dp` (`gutter`) · `24.dp` (`lg`).
- **Touch Target Law:** Minimum `44.dp` interactive target for primary triggers (`ShutterOuterButtonSize = 44.dp`, `ShutterPrimarySize = 64.dp`, Settings rows `>= 48.dp`).
- **Camera Viewport Architecture (`CameraScreen.kt`):**
  1. **Full-Screen Live Ambient Bleed (`CameraAmbientBleedLayer`)**: GPU-blurred (`56px` RenderEffect + chained live camera filter effect) live feed behind the entire screen so top & bottom glass chrome always refracts live scene light.
  2. **Top Chrome (`TopBarHeight = 38.dp`, `16.dp` horizontal gutter)**: Left `Studio` glass capsule · Center armed micro-badges capsule (hidden when idle) · Right `[⚡ · ⌃ · ⚙]` unified glass capsule.
  3. **Centered 4:3 Optical Frame (`Modifier.weight(1f)`)**: Crisp `20.dp` rounded viewfinder with hairline `0.75.dp` specular frame + floating Liquid Glass lens bar (`0.6x · 1x · 2x`), `★` presets, `⇄` tool drawer, and **Apple Control Center Quick Tools Grid** (`⌃`).
  4. **Bottom Shutter Dock**: Single unified Liquid Glass segmented mode capsule (`COLOR SWAP · CAMERA · PRO`) + dedicated `• VIDEO` glass button directly above the 5-position Liquid Glass shutter row (`Gallery · Undo · Shutter · Reset · Flip`).
- **Photo Studio Non-Overlapping Column (`PhotoEditor.kt`):**
  1. **Top Action Bar (`52.dp`)**: Circular Liquid Glass action buttons + **Apple Hybrid `⋮` Popover** (top Quick-Toggle Tile row + grouped hairline-separated action sections).
  2. **Photo Canvas (`Modifier.weight(1f)`, `#000000`)**: Zero overlapping drawers while editing.
  3. **Focused Bottom Drawer**: Single tool/sub-sheet at a time with smooth `animateContentSize`.

---

## 5. Elevation, Depth & Optical Refraction Engine
- **Android 13+ (API 33+):** `LiveGlassBackdropState` binds hardware GPU preview shaders (`RenderEffect` vibrancy + crystal micro-blur `1.8–3.5.dp` over sharp viewfinder / `7–14.dp` over Ambient Bleed + `RoundedRectRefractionShaderString` chromatic edge refraction + `DefaultHighlightShaderString` additive 45° specular rim).
- **Ambient Bleed Parity (`resolveBackdropRect`):** Glass controls inside the 4:3 viewfinder sample pixel-aligned viewfinder bounds; glass controls in the top bar and bottom dock seamlessly sample the full-screen `ContentScale.Crop` ambient bleed bounds.
- **Android 7–12 (API 24–32) & Detached Sheets:** Multi-stop specular dark glass gradients with inner top meniscus highlight and crisp hairline rim (`LocalLiveGlassBackdrop provides null` inside modals/popovers for zero redundant GPU passes).
- **Slider Scrub Transparency (`LocalSliderScrubController`):** Dragging any slider dissolves enclosing glass chrome to `0f` so color/tone shifts remain 100% unobstructed.

---

## 6. Shapes & Radii Grammar
Strict Apple radii ladder — never invent arbitrary intermediate radii:
- **Compact Utility / Control Tile:** `14.dp` (`RoundedCornerShape(14.dp)`)
- **Apple Inset Grouped Container:** `18.dp` (`RoundedCornerShape(18.dp)`)
- **Viewfinder Optical Frame / Dropdown Popover:** `20.dp` (`RoundedCornerShape(20.dp)`)
- **Bottom Sheet & Modal Surface:** `28.dp` (`topStart = 28.dp, topEnd = 28.dp` for sheets; `28.dp` all corners for centered dialogs)
- **Capsules, Segmented Bars & Circular Controls:** `50.dp` / `CircleShape` (`rounded.pill`)

---

## 7. Component Specifications (`LiquidGlassComponents.kt` & `SpectraDesignSystem.kt`)
- **Modifiers:** `Modifier.liquidGlassPanel`, `Modifier.liquidGlassButton` (with `1.055x` gel-swell spring + finger glow), `Modifier.liquidGlassWell`.
- **Apple Inset Group Primitives:** `LiquidGlassInsetGroup` (`18.dp` glass container with `0.5.dp` inset hairlines between rows) and `LiquidGlassGroupHeader` (`11.5.sp` SemiBold secondary caption).
- **Sheets & Modals:** `LiquidGlassBottomSheet` (bottom-anchored `28.dp` top radius, grabber pill, dimmed scrim, swipe/tap-outside dismiss) and `LiquidGlassDialog`.
- **Menus & Popovers:** `LiquidGlassDropdownMenu` (`20.dp` glass popover) with `LiquidGlassQuickTile` (top quick-toggle grid) + `LiquidGlassMenuDivider` (`0.5.dp` hairline) + `LiquidGlassDropdownItem`.
- **Navigation & Controls:** `LiquidGlassSegmentedControl`, `LiquidGlassPillButton`, `LiquidGlassIconButton`, `LiquidGlassToggleSwitch`, `LightroomSlider`, `LightroomUnderlineTabBar`.
- **Unified Vector Icons:** `1.75.dp`-stroke Canvas icons (`LrBackIcon`, `LrUndoIcon`, `LrRedoIcon`, `LrDownloadSaveIcon`, `LrMoreVertIcon`, `LrCloseXIcon`, `LiquidGlassCheckIcon`, `FlashIcon`, `GridIcon`, `TimerIcon`, `SettingsGearIcon`, etc.).

---

## 8. Do's and Don'ts (Zero-Slop Guardrails)
### Do
- Keep **100% Liquid Glass unity** across every button, pill, segmented bar, Control Center tile, and Bottom Sheet.
- Group related settings or menu items inside a single `LiquidGlassInsetGroup` separated by `0.5.dp` inset hairlines instead of stacking 8–10 individual bordered boxes.
- Use Apple's single dark-surface sky/crystal accent (`#7CC4FF`) for interactive selections and keep photography/live feed unobstructed.
- Provide `Role`, `selected`, and `contentDescription` semantics on every interactive element, plus `maxLines = 1` + `TextOverflow.Ellipsis` across all 13 locales.

### Don't
- **Never** strip Liquid Glass off half the screen (e.g., flat matte top/bottom bars next to glass viewfinder pills).
- **Never** render refractive Liquid Glass directly over dead `#000000` bars without Ambient Bleed behind them.
- **Never** use legacy Material3 `AlertDialog`, `DropdownMenu`, `Button`, `OutlinedButton`, `TextButton`, `OutlinedTextField`, `Switch`, `Slider`, or plain `Dialog` outside `LiquidGlassDesign.kt`.
- **Never** use raw Unicode glyphs or emojis (`✓`, `✕`, `×`, `↶`, `⋮`) for interactive controls.

---

## 9. Responsive Behavior
- **Portrait Phone (`< 600.dp`):** Top chrome bar → centered 4:3 viewfinder over live Ambient Bleed → unified bottom segmented mode capsule + 5-button shutter dock; Settings opens as full-width bottom sheet (`maxWidth = 480.dp`).
- **Landscape / Tablet (`>= 600.dp` & wide):** Left viewfinder over Ambient Bleed + right `116.dp` vertical Liquid Glass side rail with stacked mode capsule, video specs, and shutter column.
- **13-Locale Overflow Safety:** All tab labels, Control Center tiles, mode capsules, and menu items use `maxLines = 1`, `TextOverflow.Ellipsis`, and generous horizontal padding so long languages (DE, RU, TR, ES, FR) never clip or wrap awkwardly.

---

## 10. Agent Prompt Guide & Known Gaps
- **Token Cheat Sheet:** Always reference `LiquidGlassTokens.*`, `LiquidGlassSizes.*`, `SpectraMotion.*`, `LiquidGlassBottomSheet`, `LiquidGlassInsetGroup`, and `LiquidGlassDropdownMenu` rather than hardcoding hex colors or custom borders.
- **Known Gaps:**
  - `LanguageSelectorDialog`, `ResolutionSelectorDialog`, and `CameraPresetsDialog` still use centered `LiquidGlassDialog` modals and can optionally migrate to `LiquidGlassBottomSheet` + `LiquidGlassInsetGroup` in a future pass.
  - Play Store screenshots in `play-store/screenshots/{en,tr}/` predate the `v5.26+` Ambient Bleed + Apple Control Center + Inset Grouped Settings upgrade and should be refreshed before the next Play Store release.
