# Spendly Analytics — colour & structure

The analytics screen follows [`design.md`](design.md). It has **no palette of its own**: every
colour is resolved from the `MaterialTheme.colorScheme` role that design.md assigns to that job,
plus the semantic extensions the design system already ships (`income`, `expense`).

Because of that, the screen inherits the app theme automatically:

- Dynamic colour / the selected accent (Rose Pine presets included)
- Light and dark
- AMOLED black
- Material's own contrast guarantees for the paired roles

The role mapping lives in
[`AnalyticsPalette.kt`](../app/src/main/java/com/spendly/tracker/ui/screens/analytics/AnalyticsPalette.kt)
and is published to the screen by `AnalyticsConceptTheme`. That wrapper only provides the resolved
roles — it does not install a second `MaterialTheme`.

---

## 1. Colour roles

| Analytics role | design.md role | Used for |
|---|---|---|
| canvas | `background` | Screen background |
| surface | `surface` | Cards, panels, flow card |
| surfaceRaised | `surfaceContainerHigh` | Tab track, icon button |
| surfaceTile | `surfaceContainerHighest` | Category glyph tiles |
| textPrimary | `onBackground` | Figures, row titles, panel values |
| textSecondary | `onSurfaceVariant` | Captions, legends, row subtitles |
| textTertiary | `onSurfaceVariant` | 11sp uppercase eyebrows and footnotes |
| primary | `primary` | Links ("Details", "See all"), range label, insight icon |
| primarySoft / onPrimarySoft | `primaryContainer` / `onPrimaryContainer` | Selected period chip, insight callout |
| income | `ColorScheme.income` | Income figures, income category fill, positive delta |
| incomeSoft | `income` @ 8% over surface | Positive delta pill |
| alert | `error` | Negative delta, notice mark, "possible duplicate" |
| alertSoft | `error` @ 8% over surface | Delta pill and notice callout fill |
| settlement | `tertiary` | Credit-card bill payments |
| outflow | `ColorScheme.expense` | Actual expenses, expense category fill |
| hairline | `outlineVariant` | Dividers, card borders |
| chipBorder | `outline` | Unselected period chip border |
| chipLabel | `onSurfaceVariant` | Unselected period chip label |
| track / stackedTrack | `surfaceVariant` | Unfilled chart tracks |
| tabActiveBackground / tabActiveLabel | `secondaryContainer` / `onSecondaryContainer` | Active analytics tab |

Chart legend order is investments (`primary`) → card settlements (`tertiary`) → actual expenses
(`expense`) → income (`income`). The category list cycles the same four accents, so the bars stay
separable in a dynamic scheme.

Notes on the two decisions that are not literal role names:

- **8% containers.** design.md defines `success`/`income` as a single ink, with no container
  counterpart, so positive/negative pills tint that ink over `surface` the way Material builds
  its own containers. 8% is the strongest tint that keeps the ink's AA ratio in the light scheme
  (4.66:1 for income, 5.51:1 for error); the dark scheme has far more headroom (7.88 / 8.59).
- **Tertiary text uses `onSurfaceVariant`, not `textMuted`.** `textMuted` is the only dimmer
  documented tone, and it lands at ~3.3:1 on white — below the 4.5:1 the design system requires
  for small text. The eyebrow hierarchy comes from 11sp, 700 weight and 1.05sp tracking instead.

---

## 2. Contrast

Checked against the baseline schemes documented in design.md. Text pairs target ≥ 4.5:1, chart
marks and borders ≥ 3:1.

| Pair | Light | Dark | Requirement |
|---|---|---|---|
| `onBackground` on `background` | 16.7:1 | 13.3:1 | 4.5 ✓ |
| `onSurfaceVariant` on `surface` | 9.1:1 | 10.1:1 | 4.5 ✓ |
| `primary` on `surface` | 6.3:1 | 10.1:1 | 4.5 ✓ |
| `onPrimaryContainer` on `primaryContainer` | 13.3:1 | 7.2:1 | 4.5 ✓ |
| `onSecondaryContainer` on `secondaryContainer` | 13.2:1 | 7.2:1 | 4.5 ✓ |
| `onSurfaceVariant` on `primaryContainer` (callout copy) | 7.3:1 | 5.5:1 | 4.5 ✓ |
| `income` on 8% income tint | 4.7:1 | 7.9:1 | 4.5 ✓ |
| `error` on 8% error tint | 5.5:1 | 8.6:1 | 4.5 ✓ |
| `expense` on `surface` (bar) | 5.5:1 | 5.7:1 | 3.0 ✓ |
| `tertiary` on `surface` (bar) | 6.3:1 | 10.1:1 | 3.0 ✓ |
| `outline` on `surface` (chip border) | 4.4:1 | 5.4:1 | 3.0 ✓ |

With dynamic colour the exact hexes change, but these are all Material role pairs (or an ink
over its own tint), so the ratios hold by construction rather than by hand-picked values.

---

## 3. Structure

One dominant figure per view, a quiet two-up supporting panel, hairline-separated sections and a
single tinted callout — no KPI grids, no nested cards, no gradients or shadows.

| Tab | Hero | Below |
|---|---|---|
| Overview | Net spending + delta | Investments/Income pair, outflow composition, card-bill note, top categories, savings rate teaser |
| Spending | Gross spending | Average/count pair, category list with share bars, anomaly notice, merchants |
| Investments | Recorded total | Count/recurring pair, duplicate notice, summary panel, recent records |
| Income | Total recorded income | Transactions/average pair, payer breakdown, "not all recurring" notice |

The reporting-period header, preset chips and the view switch stay pinned; only the active view
scrolls, and switching tabs returns the list to the top.

---

## 4. Mobile behaviour

Verified on-device at **360dp and 411dp** widths, in light and dark:

- No horizontal scrolling; the period chip row is the only horizontally scrollable strip.
- Financial figures stay on one line; hero text steps down through 36 / 31 / 26 / 22sp by length.
- Interactive rows keep a 48dp minimum touch target (chips, tabs, legend rows, summary rows,
  section actions) while their visual pill/row height stays close to the reference.
- The screen honours the app's edge-to-edge insets and floating bottom navigation padding.
