# Spendly Project Context

## Project Overview
Spendly is a minimalist, AI-powered expense tracker for Android that automatically extracts transaction data from SMS messages using on-device processing.

## Important Documents
Please reference these documents when working on this project:
- **Architecture**: `/docs/architecture.md` - MVVM + Clean Architecture patterns, layer responsibilities
- **Design System**: `/docs/design.md` - Material 3 HCT theming, tonal surfaces, typography, segmented components
- **Navigation**: `/docs/navigation.md` - root vs main shell, back behavior, duplicate entry points
- **Screen shells**: `/docs/scaffold-patterns.md` - hero vs standard scaffold patterns
- **Upstream gap index**: `/docs/upstream-feature-gap-index.md` - features upstream landed after the fork, with Spendly status, evidence, and port notes
- **Upstream port TODO**: `/docs/upstream-port-todo.md` - safe-port order, parser-core detail, and schema-coupled work to defer
- **PRD**: `/prd.md` - Product requirements, features, timeline

## Key Technical Decisions
- **AI chat (optional)**: `Constants.Features.AI_CHAT_ENABLED` gates the inner-shell chat route (`Routes.CHAT`). When `false`, the chat composable is not registered and there is no in-app navigation to it (LLM / chat UI code may remain for future enablement).
- **AI connector (ChatGPT / Claude)**: `Constants.Features.AI_CONNECTOR_ENABLED` gates the connector routes (`ConnectorSettings`, `ConnectorAnalysis`); at runtime the user also toggles it on/off in Settings -> AI Connector. The connector lives in `com.spendly.tracker.connector` (domain / data / di packages) inside the `app` module and talks to Gemini (Google AI Studio), Groq, OpenRouter, ChatGPT (OpenAI) and Claude (Anthropic) through protocol adapters. The first three are OpenAI-compatible (`chat/completions`) and have free tiers, so a key can be created without a credit card; OpenAI and Anthropic need a paid account. The user supplies their own API key, which is encrypted with the Android Keystore and never shipped in the APK. Only aggregated spend totals leave the device - never descriptions, SMS bodies, account numbers or bank names.

## Design System & Mandatory UI Guardrails
Before creating or modifying ANY Compose UI file (`*Screen.kt`, `*Sheet.kt`, `*Card.kt`, `*Row.kt`, or theme files), **read `/docs/design.md` first** and strictly enforce these rules:

- **HCT Surface Ladder (No Pure Black, No Borders):**
    - Separate tiles from the screen canvas (`surface` Tone 6 `#111318` Dark / Tone 98 `#F8F9FC` Light) using `surfaceContainerLow` (Tone 10 `#191C22` Dark / Tone 96 `#F0F2F7` Light) and `surfaceContainerHigh` (Tone 17) for sheets/elevated cards.
    - **NEVER** add `BorderStroke` or `1.dp` outline borders to cards or list containers.
- **M3 Expressive Segmented Geometry:**
    - Group related rows inside a `SegmentedSection` (`2.dp` vertical gap showing `background` between items) using `24.dp` outer corners and `4.dp` inner corners.
    - **NEVER** wrap single list items in standalone `Card` composables.
- **Same-Hue Tonal Icon Badges (`SpendlyBadgeTokens`):**
    - Use opaque **Tone 30 container + Tone 90 icon** (Dark) and **Tone 90 container + Tone 10 icon** (Light) inside a `38.dp` squircle (`RoundedCornerShape(12.dp)`).
    - **NEVER** use transparent `.copy(alpha = ...)` neon backgrounds or multi-colored circular badges.
- **Brand Stability (`dynamicColor = false`):**
    - Keep `dynamicColor = false` by default so financial semantics (income/expense) and Tone 30/90 category badges remain consistent and never clash with device wallpapers.
- **80 / 15 / 5 Visual Budget:**
    - Maintain 80% neutral `surface*` roles, 15% muted tonal containers, and 5% high-chroma `primary` reserved strictly for 1 primary action/FAB per screen.
- **Cognitive Load & Copy Rules:**
    - Enforce **Max 3 data points per list row** (Leading `TonalIconBadge`, Title + 1-line Subtitle, Trailing Value/Switch/Chevron).
    - Row subtitles must fit on **1 single line** (max 45 characters). Move longer explanations into sub-screens or bottom sheets.
    - Forms with **>4 inputs** must hide secondary fields behind a collapsed `More options` sheet.
    - Enforce `fontFeatureSettings = "tnum"` on all monetary amounts.
- **Navigation & Edge-to-Edge:**
    - Use `SpendlyScaffold` with `NavigationBar` (phones) / `NavigationRail` (tablets). Every `LazyColumn` must apply `innerPadding` plus `24.dp` extra bottom clearance so items never clip behind the bottom bar.
- **Preserve Business Logic:**
    - When refactoring UI, preserve all existing ViewModel state flows, Room queries, SMS parsers, and navigation routes unless explicitly instructed otherwise.

## Current Phase
Working on Phase 1: Core Foundation (Project setup, Material 3 HCT theming, Room database, Navigation)

## Device Deployment & Visual QA (After UI/Code Changes)
After making UI or code changes, always build, install, relaunch, and visually inspect the screen on the connected device:
1. Build and install the release APK:
```bash
./gradlew :app:assembleStandardRelease --quiet && \
adb -s adb-R5CW61GQRTB-LwHw2L._adb-tls-connect._tcp install -r app/build/outputs/apk/standard/release/app-standard-arm64-v8a-release.apk
```
- The connected device ID is `adb-R5CW61GQRTB-LwHw2L._adb-tls-connect._tcp`
- The release app package is `com.spendly.tracker` (separate from the debug build)

2. Relaunch the app:
```bash
adb -s adb-R5CW61GQRTB-LwHw2L._adb-tls-connect._tcp shell am force-stop com.spendly.tracker && \
adb -s adb-R5CW61GQRTB-LwHw2L._adb-tls-connect._tcp shell am start -n com.spendly.tracker/com.spendly.tracker.MainActivity
```

3. Capture and inspect a screenshot to verify design compliance (no bordered cards, proper `24.dp`/`4.dp` segmented corners, no bottom-bar clipping, and 1-line subtitles):
```bash
adb -s adb-R5CW61GQRTB-LwHw2L._adb-tls-connect._tcp exec-out screencap -p > /tmp/screen.png
```

# Important
Never use PII in comments, code, sample data, or previews anywhere (use generic placeholders like `Merchant A`, `user@upi`, or `₹1,250`).

# Spendly UX Psychology, Visual Hierarchy & AI Trust Guide
*Synthesized from Google Material Design 3 (Usability & Layout), Google Design M3 Expressive Research (46 studies, 18,000+ participants), and the Google People + AI (PAIR) Guidebook.*

---

## 1. Visual Hierarchy & Hero Weighting (M3 Usability & Expressive Research)
Google eye-tracking research proves users locate primary UI elements **up to 4x faster** (and age-related scanning delays disappear) when a screen uses deliberate **scale contrast, color contrast, and spatial containment** rather than uniform layouts.

### Mandatory Rules for Codex
- **One Primary Goal per Screen:** Simplify every screen to **one primary task** (e.g., *Home* = check safe-to-spend; *Add Expense* = enter amount). Secondary and tertiary goals (settings, raw logs, edge-case filters) must remain discoverable without competing visually.
- **Hero Weighting (The 2.5x Scale Rule):** The most important metric or Call-To-Action (CTA) on a screen MUST be the largest, highest-contrast element.
  - *Home Screen:* One dominant Hero metric (`displayLarge` / `headlineLarge` with `tnum`). Never place two equal-weight KPI cards or two charts side-by-side at the top of a viewport.
  - *Primary Actions:* Place high-frequency creation triggers (Extended FAB / primary submit button) in the lower thumb zone (just above the navigation bar or keyboard) using `primary` / `secondary` color contrast—never hide primary actions inside small top-bar icons.
- **Hero Moments (Max 1–2 per Journey):** Combine multiple expressive tactics (bold typography + distinct shape/surface tone) **only** on 1–2 critical moments (e.g., Monthly Budget Summary, Spendly Plus card). Overusing expressive tactics across every card causes visual fatigue and destroys hierarchy.
- **Respect Familiar Financial Paradigms:** Google M3 Expressive research warns that breaking core interaction conventions (such as replacing a chronological transaction list with unstructured visual tiles, or removing text labels from icons) hurts usability. Keep financial lists scannable and labeled.

---

## 2. Containment, Layout & Cognitive Load Reduction (M3 Layout)
Mental exhaustion happens when every item demands equal visual attention or lacks structural grouping.

### Mandatory Rules for Codex
- **Explicit vs. Implicit Containment:**
  - Use **Explicit Containment** (`surfaceContainerLow` Tone 10 segmented containers with `24.dp` outer / `4.dp` inner corners) to group related settings or summary metrics into clear logical chunks.
  - Use **Implicit Containment** (open `surface` canvas, shared alignment rulers, and generous spacing) for long chronological transaction feeds so users aren't fatigued by dozens of stacked rectangular boxes.
- **Shape Contrast for Focus:** Break from surrounding shapes intentionally to signal interaction—for example, pairing rounded `24.dp` outer group containers with `12.dp` squircle icon badges and pill-shaped (`CircleShape`) filter chips.
- **Empty Space as an Active Tool:** Leverage open canvas whitespace (`surface` Tone 6 / Tone 98) around primary metrics and between sections to lower cognitive load and guide eye fixation.
- **3-Data-Point Row Ceiling:** Never pack >3 distinct data points into a list row. Standard structure:
  1. **Leading:** `TonalIconBadge` (instant visual category cue).
  2. **Center:** Primary Title (`SemiBold`) + 1-line Metadata (`onSurfaceVariant`, max 45 chars).
  3. **Trailing:** Tabular Currency Amount (`tnum`) or single control (`Switch` / `Chevron`).
- **Motion Restraint:** Use fluid spring transitions (`QuickTransition` 200ms / `StandardTransition` 300ms) only to clarify spatial continuity or confirm state changes—never add decorative looping animations that distract from financial numbers.

---

## 3. Progressive Disclosure & Form Ergonomics
- **Two-Tier Forms (Core Intent First):** When a screen has >4 inputs (e.g., *Add/Edit Transaction*), display only the primary decision fields upfront (**Amount**, **Merchant**, **Category**). Tuck secondary attributes (**Notes**, **Tags**, **Split**, **Account override**, **Raw SMS**) behind a single collapsed `More details` sheet.
- **Progressive Feature Introduction ("Inboarding"):** Never dump a 10-step feature tour or wall of toggles on first launch. Introduce AI features (like *Smart Rules*, *Auto-link Refunds*, or *AI Connector*) contextually at the exact moment they become relevant.

---

## 4. AI Explainability, Mental Models & Calibrated Trust (Google PAIR)
Spendly relies on on-device SMS parsing, automated categorization, and optional LLM spend analysis. Per Google PAIR research, users must **calibrate their trust**—neither blindly trusting probabilistic outputs nor abandoning the app when an edge case fails.

### Mandatory Rules for Codex
- **Explain for Understanding, Not Completeness:**
  - Show **why** an automated decision happened in 1 short, human-centric line (e.g., *"Categorized as Food via Smart Rule"* or *"Aggregated totals only — raw SMS never leaves device"*), rather than dumping technical logs or raw regex/SMS text upfront.
  - Keep raw SMS bodies or confidence details tucked behind an optional `"View source SMS"` tap (progressive disclosure).
- **Articulate Data Scope & Privacy Clearly:**
  - Users lose trust when surprised by how their data is used. Always surface clear scope indicators on data/AI screens (e.g., *"On-device SMS scan • Last 90 days"* or *"Only category totals sent to Gemini"*), plus an easy 1-tap way to revoke or reset data.
- **Benefit Over Technology:**
  - Frame AI and automation copy around user outcomes (*"Automatically matches refunds to original expenses"*), not underlying buzzwords (*"Powered by neural NLP"*).
- **Graceful Failure & Instant Human Override (Co-Learning):**
  - Never create dead-ends when SMS parsing or AI categorization is uncertain. Always fall back cleanly to manual entry/selection.
  - When a user corrects an auto-categorized merchant, offer a 1-tap **"Always categorize [Merchant] as [Category]?"** prompt so explicit feedback teaches the system and reinforces user control.
- **Avoid Anthropomorphic Over-Promising:**
  - Do not present the AI Connector or SMS parser as a human financial advisor (`"I think you should..."`). Use objective, algorithmic framing (*"Spending summary based on 42 transactions"*) so users maintain realistic expectations.

---

## 5. Pre-Ship UI Audit Checklist for Codex
Before finishing any screen refactor, verify:
1. [ ] **Single Hero:** Is there one unmistakable focal element (2.5x larger/bolder than surrounding text)?
2. [ ] **Containment Discipline:** Are settings/summaries grouped in borderless `surfaceContainerLow` (`24.dp`/`4.dp`) containers while long transaction feeds use clean open spacing?
3. [ ] **3-Point Scannability:** Does every list row have ≤3 data points and a 1-line subtitle?
4. [ ] **Progressive Disclosure:** Are >4 form inputs or raw SMS/technical details collapsed behind a sheet/tap?
5. [ ] **AI Trust & Override:** Does every automated/AI feature state its data scope clearly and allow a 1-tap manual override?

---

## Reference Sources
- [Material Design 3: Usability & Visual Hierarchy](https://material.io) — Core tactics for visual weight, size/color contrast, and single-goal screen focus.
- [Material Design 3: Layout Overview & Parts of a Layout](https://material.io) — Explicit vs. implicit containment, alignment rulers, and adaptive panes.
- [Google Design: Expressive Design UX Research](https://design.google) — 46-study eye-tracking research on 4x faster target spotting and respecting familiar UI conventions.
- [Material Design 3 Blog: Building with M3 Expressive](https://material.io) — Shape contrast, emphasized typography, and hero moments.
- [Google PAIR: Explainability + Trust](https://withgoogle.com) — Calibrating trust, articulating data sources, and explaining for understanding.
- [Google PAIR: Mental Models](https://withgoogle.com) — Staged onboarding ("inboarding"), co-learning via feedback, and graceful fallback.
- [Google Codelab: Building Trusted AI Products with PAIR](https://google.com) — Applied patterns for partial explanations and user feedback loops.
