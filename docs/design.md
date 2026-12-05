# Spendly Design System (Material 3 HCT Edition)

## Core Philosophy & Anti-Slop Guardrails
Spendly follows Google’s Material 3 HCT (Hue, Chroma, Tone) architecture—inspired by Google Wallet and Pixel Settings.
- **No Borders on Tiles:** Separate tiles from the canvas using Tonal Surface Roles (`surfaceContainerLow`), NEVER `1.dp` outline strokes or drop shadows.
- **No Neon / Alpha Glows:** Never use transparent `Color.copy(alpha = 0.15f)` backgrounds behind icons. Every icon badge uses an opaque **Tone 30** container + **Tone 90** foreground of the exact same Hue (Dark) or **Tone 90 + Tone 10** (Light).
- **80 / 15 / 5 Visual Budget:** 80% neutral `surface*` roles, 15% muted tonal containers (`*Container`), and 5% high-chroma `primary` reserved strictly for 1 primary action/FAB per screen.
- **Cognitive Load Cap:** Max 3 data points per list row. Forms with >4 inputs MUST hide secondary fields behind a collapsed `More options` sheet.

---

## Color System (HCT Calibrated)

### 1. Neutral Surface Ladder (Chroma 4–6, Never Pure Black)

| Token Role | Dark Hex (Tone) | Light Hex (Tone) | Usage |
| :--- | :--- | :--- | :--- |
| `background` / `surface` | `#111318` (T6) | `#F8F9FC` (T98) | Screen canvas |
| `surfaceContainerLow` | `#191C22` (T10) | `#F0F2F7` (T96) | Standard grouped tiles & cards |
| `surfaceContainer` | `#1D2026` (T12) | `#EAECEF` (T94) | Docked `NavigationBar`, top bars |
| `surfaceContainerHigh` | `#282A30` (T17) | `#E2E5EC` (T92) | Bottom sheets, dialogs, active tiles |

### 2. Core Brand & Semantic Tokens (`Color.kt`)
```kotlin
// Neutral Surfaces
val DarkSurface = Color(0xFF111318)              // Tone 6
val DarkSurfaceContainerLow = Color(0xFF191C22) // Tone 10
val DarkSurfaceContainer = Color(0xFF1D2026)    // Tone 12
val DarkSurfaceContainerHigh = Color(0xFF282A30)// Tone 17

val LightSurface = Color(0xFFF8F9FC)             // Tone 98
val LightSurfaceContainerLow = Color(0xFFF0F2F7)// Tone 96
val LightSurfaceContainer = Color(0xFFEAECEF)   // Tone 94
val LightSurfaceContainerHigh = Color(0xFFE2E5EC)// Tone 92

// Primary Brand (Hue 220 - Calm Cobalt, Chroma <= 36)
val DarkPrimary = Color(0xFFA8C7FA)              // Tone 80
val DarkOnPrimary = Color(0xFF062E6F)            // Tone 20
val DarkPrimaryContainer = Color(0xFF0842A0)     // Tone 30
val DarkOnPrimaryContainer = Color(0xFFD3E3FD)   // Tone 90

val LightPrimary = Color(0xFF0B57D0)             // Tone 40
val LightOnPrimary = Color(0xFFFFFFFF)           // Tone 100
val LightPrimaryContainer = Color(0xFFD3E3FD)    // Tone 90
val LightOnPrimaryContainer = Color(0xFF041E49)  // Tone 10

// Category & Feature Tonal Badge Pairs (Opaque Tone 30/90 Dark <-> Tone 90/10 Light)
object SpendlyBadgeTokens {
    // Finance / Income / Currency (Hue 145 - Sage)
    val financeDark = Color(0xFF17432E) to Color(0xFF9BE5BC)
    val financeLight = Color(0xFFD4F5E2) to Color(0xFF093822)

    // Automation / AI / Smart Rules (Hue 265 - Indigo)
    val automationDark = Color(0xFF2C2B57) to Color(0xFFC7C5FF)
    val automationLight = Color(0xFFE4E2FF) to Color(0xFF171642)

    // Security / System / Accounts (Hue 215 - Slate Blue)
    val systemDark = Color(0xFF193C56) to Color(0xFFA6D8FF)
    val systemLight = Color(0xFFD6EEFF) to Color(0xFF06263D)

    // Backup / Data / Export (Hue 190 - Teal)
    val dataDark = Color(0xFF154147) to Color(0xFF99E3EC)
    val dataLight = Color(0xFFD0F3F8) to Color(0xFF052A30)

    // Spendly Plus / Alerts / Expense Warning (Hue 75 - Warm Ochre)
    val plusDark = Color(0xFF4E3D16) to Color(0xFFF7DF9C)
    val plusLight = Color(0xFFFAEDC6) to Color(0xFF332505)
}
```
*Rule:* Set `dynamicColor: Boolean = false` by default so financial semantics and Tone 30/90 icon badges never clash with wallpaper colors.

---

## Typography (Tabular Currency Enforced)
- **Tabular Figures (`fontFeatureSettings = "tnum"`):** MANDATORY on all currency values (`displayLarge`, `headlineLarge`, `titleMedium` amounts) so digits align vertically in transaction lists.
- **Max 3 Type Sizes per Viewport:** Hero figure (`headlineLarge` 32.sp), Row title (`bodyLarge` 15.5.sp SemiBold), Metadata (`bodySmall` 13.sp `onSurfaceVariant`).
- **Copy Conciseness:** Row subtitles must fit on **1 single line** (max 45 characters). Move detailed explanations inside sub-screens or bottom sheets.

---

## Shape & Segmented Container Rules (M3 Expressive)
- **Segmented Group Geometry:** Never wrap individual rows in standalone cards. Group related rows inside a `Column` with **`2.dp` vertical gap** (`Arrangement.spacedBy(2.dp)`) filled by the `background` (`Tone 6`) showing through:
    - **Single item:** `RoundedCornerShape(24.dp)`
    - **Top item:** `RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 4.dp, bottomEnd = 4.dp)`
    - **Middle item:** `RoundedCornerShape(4.dp)`
    - **Bottom item:** `RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)`
- **Tonal Squircle Icon Badge:** `38.dp` box with `RoundedCornerShape(12.dp)` and a `20.dp` `Icons.Rounded.*` filled icon.
- **Navigation Clearance:** Every scrollable screen (`LazyColumn`) MUST include `Scaffold` `innerPadding` + `24.dp` bottom padding so content never clips behind the docked `NavigationBar`.

---

## Mandatory Shared Composables
Codex MUST reuse these components instead of writing custom row layouts:
1. `SegmentedSection(header: String, items: List<@Composable () -> Unit>)`
2. `TonalIconBadge(icon: ImageVector, badgeColors: Pair<Color, Color>)`
3. `SettingsRow(...)` & `TransactionRow(...)` (Max 3 data points: Leading `TonalIconBadge`, Title + 1-line Subtitle, Trailing Value/Switch/Chevron).
