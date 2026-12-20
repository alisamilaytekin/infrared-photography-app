---
name: awesome-design-md
description: Reference, fetch, author, and enforce structured DESIGN.md design system specifications modeled on the VoltAgent/awesome-design-md collection (134+ real-world brands like Apple, Linear, Stripe, Figma, Framer, Vercel, DJI, Runway). Use when initializing or upgrading a project's DESIGN.md, emulating a brand's design language, or auditing UI code for strict visual-system compliance.
---

# Awesome DESIGN.md — Visual Source of Truth Skill

Use this skill whenever a task involves creating, upgrading, referencing, or enforcing a project `DESIGN.md`, or when the user asks to emulate or borrow design craft from real-world design systems in the **VoltAgent/awesome-design-md** catalog (`134+` curated `DESIGN.md` specs).

| File | Primary Reader | Defines |
|---|---|---|
| `AGENTS.md` | Coding agents | How to build, test, and ship the project |
| `DESIGN.md` | Design & UI coding agents | Exact visual language, tokens, components, states, and guardrails |

---

## 1. Core Workflow

### Step 1: Check Existing `DESIGN.md` First
- Always check whether a `DESIGN.md` already exists in the repository root before proposing or generating UI.
- **If `DESIGN.md` exists** (e.g., SpectraS's `DESIGN.md`): read it completely and treat it as the **single source of truth**. Never silently mix a competing aesthetic (such as flat matte boxes next to refractive Liquid Glass) unless explicitly revising `DESIGN.md` with the user first.
- **If `DESIGN.md` does not exist** (or the user wants a fresh visual direction / brand reference): offer 2–3 fitting directions from `VoltAgent/awesome-design-md` or craft a custom `DESIGN.md` using Section 3 below.

### Step 2: Fetch Any Brand Spec from `VoltAgent/awesome-design-md` On Demand
Browse or pull any of the `134+` live brand `DESIGN.md` specifications directly via `gh api` (preferred when GitHub CLI is connected) or raw GitHub URL:

```bash
# List all available brand slugs
gh api repos/VoltAgent/awesome-design-md/contents/design-md --jq '.[].name'

# Fetch a specific brand's DESIGN.md (examples: apple, linear.app, stripe, figma, framer, dji, runwayml, notion, vercel)
gh api repos/VoltAgent/awesome-design-md/contents/design-md/apple/DESIGN.md --jq '.content' | base64 -d
```

Fallback without `gh`:
```bash
curl -fsSL https://raw.githubusercontent.com/VoltAgent/awesome-design-md/main/design-md/<slug>/DESIGN.md
```

**High-Signal Brand References by Category:**
- **Hardware / Precision Optical / Native OS:** `apple`, `dji`, `nothing`, `tesla`, `bmw`
- **Dark-Mode Pro Tools & Creative Studios:** `linear.app`, `figma`, `framer`, `runwayml`, `raycast`, `midjourney`, `elevenlabs`, `cursor`
- **Clean Editorial / Minimalist / Swiss:** `vercel`, `v0`, `openai`, `anthropic`, `notion`, `stripe`

### Step 3: Author or Upgrade a `DESIGN.md` (10-Section Standard)
When writing or upgrading a project's `DESIGN.md`, structure it with concrete, machine-readable tables and zero vague adjectives ("modern", "clean", "sleek" alone are forbidden — specify exact hex, alpha, radius, stroke, and spacing):

1. **Overview & Visual Atmosphere** — Brand identity, hero hierarchy (what dominates the viewport), and core lighting/material metaphor.
2. **Color Palette & Semantic Roles** — Table of `Role | Token | Hex/RGBA | Exact Usage` (surfaces, inks, borders, primary accent, semantic warning/destructive states, disabled legibility floor).
3. **Typography Rules** — Font families, weight pairings, exact size/tracking/line-height scale, tabular numerals (`FontFamily.Monospace` / `tnum`) for live readouts.
4. **Layout & Spacing Rhythm** — Margins, section gaps, touch-target minimums (`>= 44.dp` mobile / `40px` web), non-overlapping viewport laws.
5. **Elevation, Depth & Surface Material** — Surface stepping, shadows, scrims, blur radii, refraction/specular rim rules, and explicit backdrop requirements (never place refractive glass over dead `#000000` voids without ambient light).
6. **Shapes & Radii** — Exact corner radius tokens for capsules, cards, sheets, dialogs, and inset controls.
7. **Component Specifications & States** — Exact geometry and `default / pressed / selected / disabled` specs for buttons, segmented bars, sheets, dialogs, sliders, toggles, menus, and icons.
8. **Do's and Don'ts (Guardrails)** — Explicit anti-patterns and forbidden legacy components/primitives.
9. **Responsive Behavior** — Portrait phone, landscape/tablet side-rail, and narrow/long-locale text overflow rules.
10. **Agent Prompt Guide & Known Gaps** — Copy-pasteable token cheat sheet for coding agents + honest list of screens/components not yet migrated.

### Step 4: Map Tokens Directly to Code
- Map every color, spacing, radius, and typography rule in `DESIGN.md` directly to real code tokens (e.g., Jetpack Compose `LiquidGlassTokens` / `MaterialTheme`, CSS variables, or Tailwind config).
- **One Surface Language Per Context:** Never ship half-migrated screens where half the controls use one material language and the other half use an unrelated fallback.
- **No Magic Numbers:** Avoid arbitrary ad-hoc hex colors, radii, or paddings outside the defined scale unless documented back into `DESIGN.md`.

### Step 5: Visual Compliance Audit (Before Shipping)
Before declaring any UI task complete, run a strict compliance pass against `DESIGN.md`:
1. **Material Coherence:** Do top bar, center canvas, bottom dock, drawers, and sheets speak the exact same visual language?
2. **Backdrop & Contrast Check:** Are translucent/glass controls backed by live light/color (not dead flat black)? Are disabled states legible (`>= 36%` contrast/alpha)?
3. **Control Density & Framing:** Are related controls grouped into unified segmented capsules rather than 10+ separate bordered boxes?
4. **Icon & Copy Hygiene:** Uniform stroke-weight vector icons (zero raw Unicode/emojis), single-line overflow protection across all locales.
5. **Keep `DESIGN.md` Alive:** Whenever an intentional design evolution ships (e.g., adding ambient bleed or a new Bottom Sheet primitive), update `DESIGN.md` in the same cycle so it never drifts from code.
