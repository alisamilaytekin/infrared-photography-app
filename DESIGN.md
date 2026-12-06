# SpectraS Design Constitution (`DESIGN.md`)

> Single source of truth for **SpectraS** visual identity, layout architecture, and Anti-AI-Slop (`Unslop`) standards across Android Jetpack Compose.

---

## 1. Visual Direction: Adobe Lightroom Android × Halide Darkroom
SpectraS is a serious, tactile mobile photography & live color-grading instrument. The **photograph or live camera viewfinder is always the hero** — the interface must step back into a calm, matte darkroom frame so users judge colors accurately without visual noise.

### Color Palette (`LightroomTokens` in `SpectraDesignSystem.kt`)
| Role | Hex | Usage |
|---|---|---|
| **Canvas Black** | `#000000` | Photo Studio canvas backdrop, top bar, camera shutter dock |
| **Sheet Surface** | `#161618` | Edge-to-edge bottom editing drawer & navigation bar |
| **Subtle Surface** | `#1E1E22` | Recessed curve/histogram canvas inside sheets |
| **Elevated Surface** | `#232327` | Subtle dark buttons (`Siyah Beyaz`, `Derecelendirme`, `Karışım`, `Bitti`) |
| **Hairline Divider** | `rgba(255,255,255,0.10)` | `0.5.dp` structural separators only (never glowing boxes!) |
| **Primary Ink** | `#FFFFFF` | Active icons, titles, slider labels, active values, hollow slider rings |
| **Secondary Ink** | `#9A9AA0` | Inactive icons, inactive tab labels, subtle metadata |
| **Muted / Disabled Ink** | `#636369` | Disabled Undo/Redo icons (`>= 38%` contrast, never invisible!) |
| **Primary Accent** | `#1473E6` | Lightroom Blue — active bottom edit tile, underline tab indicator, slider value underline, active toggle |
| **Pro / Modified Dot** | `#E5A93B` | Tiny `5.dp` indicator dot for modified tabs or active `PRO` state |
| **Destructive** | `#E5484D` | Remove / Clear actions only (never full red boxes) |

**Banned Anti-Patterns (Zero Slop Rules):**
- **NO** 5–6 competing neon accents (`Teal`, `Hot Pink`, `Cyan`, `Magenta`, `Emerald`, `Amber`) fighting on the same screen.
- **NO** floating translucent rounded glass boxes covering the bottom of the photo in Photo Studio.
- **NO** nested boxes inside boxes (max 1 surface elevation step inside a sheet).
- **NO** raw Unicode or emoji glyphs (`↶ ↷ ▾ 🔇 🔊 × → ⋮`) — use `SpectraDesignSystem.kt` vector icons exclusively (`1.75.dp` uniform stroke).
- **NO** bulky `[-]` / `[+]` stepper buttons flanking sliders — use full-width `LightroomSlider` with tap-to-reset labels.

---

## 2. Layout & Navigation Architecture

### Photo Studio (`PhotoEditor.kt`)
True vertical **`Column`** (menus **NEVER** cover a single pixel of the photo):
1. **Top Bar (`52.dp`, `#000000`)**:
   - Left: `LrBackIcon` (return to Camera)
   - Right: `LrUndoIcon`, `LrRedoIcon`, `ShareIcon`, `LrDownloadSaveIcon` (Save), `LrMoreVertIcon` (`⋮` menu: `Open Photo`, `Open Video`, `Frame & Reels`, `Batch Export`, `R↔B Channel Swap`, `Show/Hide Histogram`, `Reset All`, `System Gallery`).
2. **Photo Canvas (`Modifier.weight(1f)`, `#000000`)**:
   - Unobstructed upright photo/video, pinch-to-zoom, long-press canvas for instant Before/After compare, optional split-wipe & radial spatial mask overlay.
   - Histogram & telemetry hidden by default (toggleable in `⋮` menu).
3. **Editing Sheet (`#161618`, edge-to-edge, smooth `animateContentSize`)**:
   - **Primary Bottom Bar (viewing state)**: `Hazır Ayarlar` · `Kırp` · `Düzenle` · `Renk Değiştir` (top-level 1st-class tool!).
   - **`Düzenle` active (`#1473E6` rounded square)**: Single scrollable sub-tool icon row directly above the compact icon bar: `Otomatik` · `Işık` · `Renk` · `Efektler` · `Ayrıntı`.
   - **Focused Full Sub-Sheets (`[Bitti]` header — replaces bottom nav so there are ZERO stacked nav bars!)**:
     - **`Renk Karıştırma` (Color Mixer)**: Header (`Renk Karıştırma` + `Bitti`) → 12 `LightroomColorRingSwatch` dots → 3 simultaneous `LightroomSlider`s (`Ton`, `Doygunluk`, `Işıklılık`).
     - **`Renk Değiştir` (Point Color Swap)**: Header (Swatches/Slots + `PRO` toggle + Pipette + `Bitti`) → Standard (`Renk Tablosu` or 3 HSL `LightroomSlider`s + `Dar/Dengeli/Geniş`) OR Pro (`LightroomUnderlineTabBar`: `Renk · Maske · İnce · Bölge · Eğriler`, single focused workspace).

### Camera (`MainActivity.kt`)
1. **Top Bar (`#000000` / translucent dark)**: Monochrome white icons only (`Flash`, `Grid`, `Timer`, `Settings`; in Pro mode sleek `12MP · RAW · P0` plain monochrome indicators).
2. **Viewfinder (`Modifier.weight(1f)`)**: Clean live preview + subtle monochrome `0.6x · (1x) · 2x` lens selector.
3. **Matte Edge-to-Edge Control Drawer (`#161618`)**: Slides cleanly between viewfinder and shutter bar; zero floating neon borders.
4. **Bottom Shutter Dock (`#000000`)**:
   - Clean horizontal text **Mode Strip** right above shutter: `RENK DEĞİŞTİR · FİLTRELER · PRO · STÜDYO` (active mode crisp white + subtle blue/gold dot).
   - Sleek `Foto | Video` toggle + Leica-style white circular shutter button + gallery thumbnail left + camera flip right.

---

## 3. Component Craft Standards
- **Sliders (`LightroomSlider`)**: `42.dp` touch target height, `2.5.dp` track, `20.dp` hollow white ring thumb (`2.dp` white stroke over `#161618` center), `13.sp` label left, right-aligned tabular readout with `1.5.dp` `#1473E6` underline when active/editable.
- **Tabs (`LightroomUnderlineTabBar`)**: `36.dp` height, borderless transparent background, `12.sp` SemiBold text, `2.dp` `#1473E6` bottom indicator bar.
- **Color Rings (`LightroomColorRingSwatch`)**: `24.dp` hollow `2.dp` colored stroke when unselected; filled color circle with `6.dp` pure white center dot when selected.
- **Touch Hygiene**: Every clickable control has `>= 36–44.dp` hit area; every label uses `maxLines = 1` with enough width so zero text clipping occurs across all 13 localized languages.
