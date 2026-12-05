---
name: spendly-ui
description: Enforce Spendly's Material 3 HCT design system (Tone 6/10/17 surfaces, 24dp/4dp segmented lists, opaque Tone 30/90 icon badges) when creating or refactoring Jetpack Compose screens.
---
When invoked:
1. Inspect `DESIGN.md` and `ui/theme/Color.kt` + `ui/components/SegmentedSection.kt`.
2. Audit the target screen for violations: bordered cards, alpha-tinted icon badges, multi-line subtitles, missing `tnum` on amounts, or missing bottom `NavigationBar` padding.
3. Refactor the screen using `SegmentedSection`, `TonalIconBadge`, and `SpendlyBadgeTokens`.
4. Verify Light and Dark `@Preview` blocks exist at the bottom of the file.
