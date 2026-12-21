---
version: alpha
name: WallCrawl
description: Dark-first athletic strength training design system built on Material Design 3 for Android, pairing obsidian and chalk tonal surfaces with Spider Scarlet action cues, Royal Web Blue data accents, and Competition Gold lightweight markers.
---

# Design System: WallCrawl

## Overview

WallCrawl is designed like a chalk-dusted competition lifting log laid beside a calibrated barbell rack under fluorescent gym light. Its audience is lifters logging working sets between rests, checking progressive overload on one exercise at a time, and choosing routines offline on Android without accounts, feeds, or gamified noise.

The visual system is **Operate-first** and dark-first, with a first-class Athletic Daylight light theme. Hierarchy comes from stepped neutral surfaces, heavy display numerals set in tabular figures, and one unmistakable primary accent — **Spider Scarlet** — reserved for the action the lifter needs right now. Everything else steps back so weight, reps, rest timers, and form silhouettes remain readable at arm's length with sweaty hands and at up to 200% system font scale.

## Colors

WallCrawl pairs neutral obsidian-to-graphite dark surfaces and warm chalk-to-limestone light surfaces with three distinct chromatic families — **Spider Scarlet** (primary actions and brand energy), **Royal Web Blue** (secondary data, equipment selection, and mid-weight barbell plates), and **Competition Gold** (tertiary cues and light/fractional barbell plates) — plus dedicated WCAG AA semantic tokens for errors, success, and warnings.

- **Brand CTA & Wordmark Pill:** **Spider Scarlet** (`{colors.primary}`) paired with **Pure Chalk White** (`{colors.on-primary}`) hits **4.77:1** and anchors primary buttons (`Start workout`, `Log set`, `Continue`) and the `CRAWL` wordmark badge across both themes.
- **Dark Theme (Symbiote Obsidian):** Canvas sits on **Obsidian Black** (`{colors.dark.background}`) with a five-step neutral elevation ladder from **Obsidian Lowest** (`{colors.dark.surface-container-lowest}`) through **Graphite Surface** (`{colors.dark.surface}`), **Graphite Low** (`{colors.dark.surface-container-low}`), **Graphite Elevated** (`{colors.dark.surface-container}`), **Graphite High** (`{colors.dark.surface-container-high}`), and **Graphite Highest** (`{colors.dark.surface-container-highest}`). Interactive accents brighten to **Vibrant Scarlet** (`{colors.dark.primary}`, 6.97:1 on obsidian), **Electric Web Cyan** (`{colors.dark.secondary}`, 8.82:1), and **Athletic Gold** (`{colors.dark.tertiary}`, 10.53:1).
- **Light Theme (Athletic Daylight):** Canvas uses warm **Chalk White** (`{colors.light.background}`) over pure-white cards (`{colors.light.surface}`) and a five-step warm stone ladder (`{colors.light.surface-container-low}` through `{colors.light.surface-container-highest}`). Text accents deepen to **Deep Scarlet** (`{colors.light.primary}`, 5.22:1 on warm cards), **Deep Web Blue** (`{colors.light.secondary}`, 5.83:1), and **Competition Bronze** (`{colors.light.tertiary}`, 5.21:1) so no pink or amber text ever washes out on daylight cards.
- **Functional & Accessible Neutrals:** Dedicated `error`, `success`, `warning`, `accent-text`, and `muted-text` tokens are exposed through `LocalWallCrawlColors` (`WallCrawlTheme.extendedColors`). Every foreground/surface pair across all seven tonal levels passes **WCAG AA (>= 4.5:1 for normal text, >= 3.0:1 for borders and non-text UI)**.

```yaml
colors:
  primary: "#DE2045"
  on-primary: "#FFFFFF"
  dark:
    background: "#101113"
    surface: "#17181B"
    surface-container-lowest: "#0C0D0F"
    surface-container-low: "#1A1B1F"
    surface-container: "#202125"
    surface-container-high: "#28292F"
    surface-container-highest: "#32343B"
    on-surface: "#F5F4F2"
    on-surface-variant: "#B7B6BB"
    muted-text: "#9EA1AB"
    outline: "#74767F"
    outline-variant: "#313238"
    primary: "#FF6C87"
    on-primary: "#101113"
    primary-container: "#602334"
    on-primary-container: "#FFFFFF"
    secondary: "#38BDF8"
    on-secondary: "#101113"
    secondary-container: "#13324A"
    on-secondary-container: "#D9F1FF"
    tertiary: "#F5B731"
    on-tertiary: "#101113"
    tertiary-container: "#42320E"
    on-tertiary-container: "#FDE6A8"
    error: "#FF897D"
    on-error: "#101113"
    error-container: "#631B1B"
    on-error-container: "#FFDAD6"
    success: "#34D399"
    on-success: "#0B291E"
    success-container: "#11382A"
    on-success-container: "#A7F3D0"
    warning: "#FBBF24"
    on-warning: "#2B1E02"
    warning-container: "#422E06"
    on-warning-container: "#FDE68A"
    inverse-surface: "#F5F4F2"
    inverse-on-surface: "#1B1B1F"
    inverse-primary: "#C21738"
  light:
    background: "#F8F7F5"
    surface: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F5F4F2"
    surface-container: "#EFEEEC"
    surface-container-high: "#E8E7E4"
    surface-container-highest: "#E2E1DE"
    on-surface: "#1B1B1F"
    on-surface-variant: "#54545C"
    muted-text: "#5E5F68"
    outline: "#737278"
    outline-variant: "#DEDCDF"
    primary: "#C21738"
    on-primary: "#FFFFFF"
    primary-container: "#FCE4E9"
    on-primary-container: "#602334"
    secondary: "#126494"
    on-secondary: "#FFFFFF"
    secondary-container: "#DCEEFB"
    on-secondary-container: "#0A3652"
    tertiary: "#895600"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#FEF0C7"
    on-tertiary-container: "#3E2600"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#5C0F0F"
    success: "#07704F"
    on-success: "#FFFFFF"
    success-container: "#D8F5E9"
    on-success-container: "#054732"
    warning: "#8D5300"
    on-warning: "#FFFFFF"
    warning-container: "#FEF3C7"
    on-warning-container: "#4A2B00"
    inverse-surface: "#202125"
    inverse-on-surface: "#F5F4F2"
    inverse-primary: "#FF6C87"
```

## Typography

WallCrawl pairs two complementary athletic voices with zero hardcoded colors baked into `TextStyle` definitions, allowing Material 3 `LocalContentColor` to resolve contrast automatically across light and dark containers.

- **Display Voice (`Roboto Condensed Black`):** Bundled at `res/font/roboto_condensed_black.ttf` and wired as `WallCrawlDisplayFont`. Used exclusively for the `WALL CRAWL` wordmark, the launch intro, and the Train workout poster headline (`{typography.display-lg}`, `{typography.display-md}`, `{typography.display-sm}`) so condensed lettering is authentic rather than horizontally squashed sans-serif.
- **Interface & Reading Voice (`Roboto` / platform Sans-Serif):** Handles all screen headings, cards, controls, form inputs, and coaching prose across Material 3's `headline`, `title`, `body`, and `label` scales (`sp` units everywhere except the fixed-dp splash/intro logo mark so text respects Android font scaling).
- **Tabular Numerals (`tnum`):** Every timer countdown, load input, rep count, barbell plate chip, frame counter, and stat badge applies `.tabularNumbers()` (`fontFeatureSettings = "tnum"`) via `{typography.numeric-title}` and `{typography.numeric-label}` so live counters never jitter horizontally.

```yaml
typography:
  display-lg:
    fontFamily: Roboto Condensed
    fontSize: 48px
    fontWeight: 900
    lineHeight: 50px
    letterSpacing: -1px
  display-md:
    fontFamily: Roboto Condensed
    fontSize: 36px
    fontWeight: 900
    lineHeight: 40px
    letterSpacing: -0.5px
  display-sm:
    fontFamily: Roboto Condensed
    fontSize: 28px
    fontWeight: 900
    lineHeight: 32px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: Roboto
    fontSize: 32px
    fontWeight: 900
    lineHeight: 38px
    letterSpacing: -0.5px
  headline-md:
    fontFamily: Roboto
    fontSize: 24px
    fontWeight: 700
    lineHeight: 30px
    letterSpacing: -0.2px
  headline-sm:
    fontFamily: Roboto
    fontSize: 20px
    fontWeight: 700
    lineHeight: 26px
  title-lg:
    fontFamily: Roboto
    fontSize: 18px
    fontWeight: 700
    lineHeight: 24px
  title-md:
    fontFamily: Roboto
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
  title-sm:
    fontFamily: Roboto
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
  body-lg:
    fontFamily: Roboto
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
  body-md:
    fontFamily: Roboto
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
  body-sm:
    fontFamily: Roboto
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
  label-lg:
    fontFamily: Roboto
    fontSize: 14px
    fontWeight: 700
    lineHeight: 20px
    letterSpacing: 0.5px
  label-md:
    fontFamily: Roboto
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.4px
  label-sm:
    fontFamily: Roboto
    fontSize: 11px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0.5px
  numeric-title:
    fontFamily: Roboto
    fontSize: 18px
    fontWeight: 900
    lineHeight: 24px
    fontFeature: '"tnum"'
  numeric-label:
    fontFamily: Roboto
    fontSize: 11px
    fontWeight: 700
    lineHeight: 14px
    letterSpacing: 0.4px
    fontFeature: '"tnum"'
```

## Layout

WallCrawl uses an edge-to-edge adaptive Android layout governed by a **4px / 8px spatial rhythm** with explicit system window insets (`statusBarsPadding`, `navigationBarsPadding`, `imePadding`, and `consumeWindowInsets`).

- **Screen Margins:** Root screens and wizards pad horizontally at `{spacing.screen-horizontal}` (`20px`) or `{spacing.card-padding}` (`16px`) for dense scrollable lists.
- **Touch Targets:** Every interactive control — buttons, selection rows, quick presets, chips, and icon actions — enforces a **48dp minimum touch target** (`52dp` for primary CTAs, `56dp` for hero onboarding/welcome CTAs) with at least `{spacing.sm}` (`8px`) separation between adjacent tappable items.
- **Adaptive Breakpoints (`WallCrawlWidthClass`):** Pure-Compose Material 3 width classes adapt root chrome, content column width, and workout panes without external layout dependencies:
  - **Compact (`< 600dp`):** Portrait phones render the three-destination bottom `NavigationBar` (`Train`, `Progress`, `Library`, height `>= 80dp`), top-bar profile settings action, full-width single-column content, and stacked single-pane `ActiveWorkoutScreen`.
  - **Medium (`600–839dp`):** Landscape phones, unfolded foldables, and small tablets replace the bottom bar with a start-edge Material 3 `NavigationRail` (`Train`, `Progress`, `Library`, plus a bottom-pinned `Profile` shortcut) separated by an `outlineVariant` divider, and switch `ActiveWorkoutScreen` into a **two-pane gym-bench layout** (~45% left exercise header and animated pose demonstration, ~55% right independently scrollable set logger and rest timer).
  - **Expanded (`>= 840dp`):** Large tablets and desktop windows retain the `NavigationRail` and full-width two-pane `ActiveWorkoutScreen` while centering single-column screens inside `AdaptiveContentContainer` (`widthIn(max = 840dp)`) so cards, forms, and charts remain comfortable to scan without awkward edge-to-edge stretching.
- **Responsive Modal Bottom Sheets:** List-bearing `ModalBottomSheet` surfaces (`ExercisePickerSheet`, `SwapExerciseSheet`, `AddExerciseSheet`, `AllExercisesOverviewSheet`) size their `LazyColumn` dynamically with `Modifier.weight(1f, fill = false)` rather than hardcoded pixel height ceilings so sheets never clip in landscape or behind an open keyboard and expand cleanly on tablets.
- **Large-Font Resilience:** Layouts must remain legible and unclipped at `320dp` width and **200% font scale**. Multi-option selectors prefer full-width stacked rows or wrapping `FlowRow` groups over rigid narrow multi-column tiles that create awkward orphan cards.

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 12px
  card-padding: 16px
  screen-horizontal: 20px
  section-gap: 24px
  touch-min: 48px
  cta-height: 52px
  hero-cta-height: 56px
```

## Elevation & Depth

WallCrawl conveys hierarchy through **Material 3 Tonal Elevation** rather than drop shadows or frosted glass.

- **Five-Step Neutral Surface Ladder:** Canvas backgrounds sit at the lowest contrast step (`background`), standard content sits on `surface` / `surfaceContainerLow`, grouped cards sit on `surfaceContainer`, nested or active panels step up to `surfaceContainerHigh`, and recessed tracks or high-emphasis chrome occupy `surfaceContainerHighest`.
- **Single-Signal Edges:** Choose either tonal surface stepping or a crisp `1dp` border (`outlineVariant` for passive framing, `outline` for interactive inputs/controls, semantic accent `1.5dp` for active selection). Never stack heavy drop shadows under bordered cards.
- **Exercise Silhouettes:** All bundled exercise illustrations are pure monochrome `#fff` vector silhouettes. In Dark Theme they render as crisp white figures over a dark graphite container (`surfaceContainer` → `surface`). In Light Theme, `ExerciseIllustration` tints silhouettes to `onSurface` (`#1B1B1F`) over a warm light container (`surfaceContainerLow` → `surfaceContainer`). Callers mounting stills on permanently dark surfaces (such as `WorkoutPoster`) pass `onDarkSurface = true`.

## Shapes

WallCrawl's shape language is **Machined Athletic** — firm, confident corners sized by component hierarchy rather than soft novelty pills.

- **Micro Badges & Wordmark Pill:** `{rounded.xs}` (`5px`) to `{rounded.sm}` (`8px`) for `CRAWL` wordmark badges, frame counters, and compact stat badges.
- **Controls, Inputs & Selection Rows:** `{rounded.md}` (`10px`) to `{rounded.control}` (`12px`) for secondary buttons, text fields, choice tiles, and chip rows.
- **Primary CTAs & Outlined Actions:** `{rounded.button}` (`14px`) across every `WallCrawlPrimaryButton` and `WallCrawlOutlinedButton`, including Welcome's `Get started`.
- **Cards & Illustration Frames:** `{rounded.card}` (`16px`) for `WallCrawlCard` containers and `ExerciseIllustration` frames.
- **Circular Nodes:** `{rounded.full}` (`9999px`) reserved for icon emblems, welcome flow nodes, and circular indicators.

```yaml
rounded:
  xs: 5px
  sm: 8px
  md: 10px
  control: 12px
  button: 14px
  card: 16px
  full: 9999px
```

## Motion & Micro-interaction

Motion is crisp, directional, and strictly subordinate to gym-floor utility. Every animation honors Android's **Remove animations** setting (`ANIMATOR_DURATION_SCALE == 0` via `isReducedMotion` / `MotionDurationScale`).

- **Interactive Feedback (`120ms`, `0ms` delay, `ease-out`):** Rapid transitions for selection states, chip toggles, and button presses.
- **Pose Loop Crossfade (`180ms`, `0ms` delay, `ease-in-out`):** Multi-frame exercise illustrations cycle `1 → 2 → 3 → 2` with a smooth crossfade between `850ms` pose holds; under reduced motion they freeze cleanly on frame 1.
- **Wizard & Surface Transitions (`250ms` enter `cubic-bezier(0.2, 0, 0, 1)`, `150ms` exit `cubic-bezier(0.3, 0, 1, 1)`):** Personalization steps slide horizontally with fade in full motion, and collapse to a gentle fade without lateral travel when reduced motion is enabled.
- **Welcome Choreography:** The first-run intro runs deterministically (`WelcomeMotion`), allows tap-anywhere or `Skip` / Back to jump straight to Screen 2 within `150ms`, and skips directly to Screen 2 under TalkBack touch exploration.

## Voice & Content Strategy

- **Tone of voice:** Direct, grounded, and honest. Sound like an experienced strength coach noting what was planned and what was logged — never hype, guilt, or marketing fluff.
- **Safety & Scope Boundary:** WallCrawl describes deterministic product rules and user settings, never diagnoses, cures, or medical outcomes. Copy must never claim clinical validation, human medical review, or injury prevention (enforced in CI by `SafetyCopyTest`).
- **Capitalization:** Sentence case for headings, buttons, labels, and descriptions. Uppercase is reserved exclusively for compact brand marks (`WALL CRAWL`), the Train workout poster split title, and explicit locale-aware section metadata (`uppercase(locale)`).
- **Bilingual Parity:** Every user-facing string ships in English and neutral Latin American Spanish with identical format specifiers and plural quantities (enforced by `StringResourceParityTest`). Never hardcode user-visible strings in Kotlin.
- **Action Labels:** Use concrete verb phrases naming the result (`Start workout`, `Log set`, `Save routine`, `Use 135 lb`), never ambiguous `OK` or `Submit`.
- **Feedback Surfaces:** Use the root `LocalSnackbarHostState` Material 3 `SnackbarHost` for transient confirmations and Undo actions; reserve modal dialogs strictly for destructive or interrupting confirmations (discarding a workout, deleting all local data, replacing an active program).

## Components

Core reusable primitives live in `core/ui/components/` and bind directly to Material 3 color roles, `WallCrawlTheme.extendedColors`, and `WallCrawlTypography`.

- **Buttons (`WallCrawlButton.kt`):** `WallCrawlPrimaryButton` (`52dp` min height, `14px` radius, Spider Scarlet `brandCta` fill with white text in both themes), `WallCrawlSecondaryButton` (`48dp` min height, `12px` radius, `surfaceContainer` fill with state-aware enabled/disabled text), and `WallCrawlOutlinedButton` (`52dp` min height, `14px` radius, `surface` fill).
- **Brand Wordmark (`WallCrawlWordmark.kt`):** Unified `Roboto Condensed Black` lockup pairing theme-adaptive `WALL` text with white `CRAWL` inside a Spider Scarlet badge (`4.77:1`), reading to TalkBack as `"WallCrawl"`.
- **Cards & Badges (`WallCrawlCard.kt`, `StatBadge.kt`):** `16px` radius tonal cards (`surfaceContainer` / `surfaceVariant`), `8px` stat badges, and `12px` tabular `MetricHighlight` tiles.
- **Exercise Illustrations (`ExerciseIllustration.kt`):** Theme-adaptive `16px` illustration cards with high-contrast tabular frame counters (`onSurfaceVariant` on `surface`) and dark/light silhouette rendering.
- **Barbell Plate Calculator (`PlateCalculatorSheet.kt`):** Gesture-enabled `ModalBottomSheet` whose `BarbellSleeveDiagram` distinguishes three weight tiers across three distinct hues — heavy (`primary` Scarlet), mid (`secondary` Web Blue), and light/fractional (`tertiary` Competition Gold) — all with verified WCAG AA labels.
- **Step Header (`StepHeader.kt`):** Centered tabular step counter with `48dp` back action and themed segmented progress bars (`primary` active, translucent `primary` completed, `outlineVariant` remaining).
- **Root Snackbar (`LocalSnackbarHostState.kt` & `WallCrawlApp.kt`):** Single app-level `SnackbarHost` styled with `inverseSurface`, `inverseOnSurface`, and `inversePrimary` so confirmations and Undo actions clear both Dark and Light canvases cleanly.

```yaml
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.title-md}"
    rounded: "{rounded.button}"
    height: "{spacing.cta-height}"
    padding: "{spacing.card-padding}"
  button-hero-cta:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.title-md}"
    rounded: "{rounded.button}"
    height: "{spacing.hero-cta-height}"
    padding: "{spacing.screen-horizontal}"
  button-secondary-dark:
    backgroundColor: "{colors.dark.surface-container}"
    textColor: "{colors.dark.on-surface}"
    typography: "{typography.title-sm}"
    rounded: "{rounded.control}"
    height: "{spacing.touch-min}"
    padding: "{spacing.md}"
  button-secondary-light:
    backgroundColor: "{colors.light.surface-container}"
    textColor: "{colors.light.on-surface}"
    typography: "{typography.title-sm}"
    rounded: "{rounded.control}"
    height: "{spacing.touch-min}"
    padding: "{spacing.md}"
  wordmark-pill:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.display-sm}"
    rounded: "{rounded.xs}"
    padding: "{spacing.xs}"
  poster-headline-dark:
    backgroundColor: "{colors.dark.surface-container-lowest}"
    textColor: "{colors.dark.on-surface}"
    typography: "{typography.display-lg}"
    padding: "{spacing.card-padding}"
  poster-subhead-dark:
    backgroundColor: "{colors.dark.surface}"
    textColor: "{colors.dark.on-surface-variant}"
    typography: "{typography.display-md}"
    padding: "{spacing.section-gap}"
  card-dark:
    backgroundColor: "{colors.dark.surface-container-low}"
    textColor: "{colors.dark.on-surface}"
    typography: "{typography.body-lg}"
    rounded: "{rounded.card}"
    padding: "{spacing.card-padding}"
  card-dark-high:
    backgroundColor: "{colors.dark.surface-container-high}"
    textColor: "{colors.dark.on-surface-variant}"
    typography: "{typography.body-md}"
    rounded: "{rounded.card}"
    padding: "{spacing.card-padding}"
  card-dark-highest:
    backgroundColor: "{colors.dark.surface-container-highest}"
    textColor: "{colors.dark.muted-text}"
    typography: "{typography.body-sm}"
    rounded: "{rounded.md}"
    padding: "{spacing.sm}"
  card-light:
    backgroundColor: "{colors.light.surface-container-low}"
    textColor: "{colors.light.on-surface}"
    typography: "{typography.body-lg}"
    rounded: "{rounded.card}"
    padding: "{spacing.card-padding}"
  card-light-high:
    backgroundColor: "{colors.light.surface-container-high}"
    textColor: "{colors.light.on-surface-variant}"
    typography: "{typography.body-md}"
    rounded: "{rounded.card}"
    padding: "{spacing.card-padding}"
  card-light-highest:
    backgroundColor: "{colors.light.surface-container-highest}"
    textColor: "{colors.light.muted-text}"
    typography: "{typography.body-sm}"
    rounded: "{rounded.md}"
    padding: "{spacing.sm}"
  screen-title-dark:
    backgroundColor: "{colors.dark.background}"
    textColor: "{colors.dark.on-surface}"
    typography: "{typography.headline-lg}"
    padding: "{spacing.screen-horizontal}"
  screen-subtitle-dark:
    backgroundColor: "{colors.dark.background}"
    textColor: "{colors.dark.primary}"
    typography: "{typography.headline-md}"
  section-heading-light:
    backgroundColor: "{colors.light.background}"
    textColor: "{colors.light.on-surface}"
    typography: "{typography.headline-sm}"
  metric-highlight-dark:
    backgroundColor: "{colors.dark.surface}"
    textColor: "{colors.dark.on-surface}"
    typography: "{typography.numeric-title}"
    rounded: "{rounded.control}"
    padding: "{spacing.md}"
  metric-highlight-light:
    backgroundColor: "{colors.light.surface}"
    textColor: "{colors.light.on-surface}"
    typography: "{typography.numeric-title}"
    rounded: "{rounded.control}"
    padding: "{spacing.md}"
  frame-counter-dark:
    backgroundColor: "{colors.dark.surface}"
    textColor: "{colors.dark.on-surface-variant}"
    typography: "{typography.numeric-label}"
    rounded: "{rounded.sm}"
    padding: "{spacing.xs}"
  frame-counter-light:
    backgroundColor: "{colors.light.surface-container-lowest}"
    textColor: "{colors.light.on-surface-variant}"
    typography: "{typography.numeric-label}"
    rounded: "{rounded.sm}"
    padding: "{spacing.xs}"
  goal-row-selected-dark:
    backgroundColor: "{colors.dark.primary-container}"
    textColor: "{colors.dark.on-primary-container}"
    typography: "{typography.title-lg}"
    rounded: "{rounded.control}"
    height: "{spacing.hero-cta-height}"
  goal-row-selected-light:
    backgroundColor: "{colors.light.primary-container}"
    textColor: "{colors.light.on-primary-container}"
    typography: "{typography.title-lg}"
    rounded: "{rounded.control}"
    height: "{spacing.hero-cta-height}"
  chip-selected-dark:
    backgroundColor: "{colors.dark.primary}"
    textColor: "{colors.dark.on-primary}"
    typography: "{typography.label-lg}"
    rounded: "{rounded.md}"
    height: "{spacing.touch-min}"
  chip-selected-light:
    backgroundColor: "{colors.light.primary}"
    textColor: "{colors.light.on-primary}"
    typography: "{typography.label-lg}"
    rounded: "{rounded.md}"
    height: "{spacing.touch-min}"
  plate-mid-dark:
    backgroundColor: "{colors.dark.secondary}"
    textColor: "{colors.dark.on-secondary}"
    typography: "{typography.label-md}"
    rounded: "{rounded.sm}"
  plate-mid-light:
    backgroundColor: "{colors.light.secondary}"
    textColor: "{colors.light.on-secondary}"
    typography: "{typography.label-md}"
    rounded: "{rounded.sm}"
  plate-mid-container-dark:
    backgroundColor: "{colors.dark.secondary-container}"
    textColor: "{colors.dark.on-secondary-container}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  plate-mid-container-light:
    backgroundColor: "{colors.light.secondary-container}"
    textColor: "{colors.light.on-secondary-container}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  plate-light-dark:
    backgroundColor: "{colors.dark.tertiary}"
    textColor: "{colors.dark.on-tertiary}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  plate-light-light:
    backgroundColor: "{colors.light.tertiary}"
    textColor: "{colors.light.on-tertiary}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  plate-light-container-dark:
    backgroundColor: "{colors.dark.tertiary-container}"
    textColor: "{colors.dark.on-tertiary-container}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  plate-light-container-light:
    backgroundColor: "{colors.light.tertiary-container}"
    textColor: "{colors.light.on-tertiary-container}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  banner-error-dark:
    backgroundColor: "{colors.dark.error-container}"
    textColor: "{colors.dark.on-error-container}"
    typography: "{typography.body-md}"
    rounded: "{rounded.control}"
  banner-error-light:
    backgroundColor: "{colors.light.error-container}"
    textColor: "{colors.light.on-error-container}"
    typography: "{typography.body-md}"
    rounded: "{rounded.control}"
  error-badge-dark:
    backgroundColor: "{colors.dark.error}"
    textColor: "{colors.dark.on-error}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  error-badge-light:
    backgroundColor: "{colors.light.error}"
    textColor: "{colors.light.on-error}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  banner-success-dark:
    backgroundColor: "{colors.dark.success-container}"
    textColor: "{colors.dark.on-success-container}"
    typography: "{typography.body-md}"
    rounded: "{rounded.control}"
  banner-success-light:
    backgroundColor: "{colors.light.success-container}"
    textColor: "{colors.light.on-success-container}"
    typography: "{typography.body-md}"
    rounded: "{rounded.control}"
  success-badge-dark:
    backgroundColor: "{colors.dark.success}"
    textColor: "{colors.dark.on-success}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  success-badge-light:
    backgroundColor: "{colors.light.success}"
    textColor: "{colors.light.on-success}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  banner-warning-dark:
    backgroundColor: "{colors.dark.warning-container}"
    textColor: "{colors.dark.on-warning-container}"
    typography: "{typography.body-md}"
    rounded: "{rounded.control}"
  banner-warning-light:
    backgroundColor: "{colors.light.warning-container}"
    textColor: "{colors.light.on-warning-container}"
    typography: "{typography.body-md}"
    rounded: "{rounded.control}"
  warning-badge-dark:
    backgroundColor: "{colors.dark.warning}"
    textColor: "{colors.dark.on-warning}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  warning-badge-light:
    backgroundColor: "{colors.light.warning}"
    textColor: "{colors.light.on-warning}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.sm}"
  snackbar-dark:
    backgroundColor: "{colors.dark.inverse-surface}"
    textColor: "{colors.dark.inverse-on-surface}"
    typography: "{typography.body-md}"
    rounded: "{rounded.control}"
  snackbar-dark-action:
    backgroundColor: "{colors.dark.inverse-surface}"
    textColor: "{colors.dark.inverse-primary}"
    typography: "{typography.label-lg}"
  snackbar-light:
    backgroundColor: "{colors.light.inverse-surface}"
    textColor: "{colors.light.inverse-on-surface}"
    typography: "{typography.body-md}"
    rounded: "{rounded.control}"
  snackbar-light-action:
    backgroundColor: "{colors.light.inverse-surface}"
    textColor: "{colors.light.inverse-primary}"
    typography: "{typography.label-lg}"
  flow-node-dark:
    backgroundColor: "{colors.dark.surface-container}"
    textColor: "{colors.dark.on-surface}"
    rounded: "{rounded.full}"
    size: "{spacing.hero-cta-height}"
  flow-node-light:
    backgroundColor: "{colors.light.surface-container-low}"
    textColor: "{colors.light.on-surface}"
    rounded: "{rounded.full}"
    size: "{spacing.hero-cta-height}"
  divider-dark:
    backgroundColor: "{colors.dark.outline-variant}"
    height: "{spacing.xs}"
  outline-dark:
    backgroundColor: "{colors.dark.outline}"
    height: "{spacing.xs}"
  divider-light:
    backgroundColor: "{colors.light.outline-variant}"
    height: "{spacing.xs}"
  outline-light:
    backgroundColor: "{colors.light.outline}"
    height: "{spacing.xs}"
```

## Do's and Don'ts

- **Do** read colors from `MaterialTheme.colorScheme` and `WallCrawlTheme.extendedColors` (`LocalWallCrawlColors`) so both Dark and Light themes keep verified WCAG AA contrast.
- **Do** apply `.tabularNumbers()` to timers, weights, reps, set counters, plate chips, and frame indicators.
- **Do** use `WallCrawlPrimaryButton` for the single primary call to action on each screen or sheet, and enforce at least `48dp` touch targets on all interactive controls.
- **Do** provide `semantics { heading() }` on screen and section headings and verify every layout at `320dp` width and 200% font scale.
- **Do** respect `isReducedMotion` / `MotionDurationScale` by replacing directional slides and loops with instant cuts or subtle crossfades.
- **Do** post transient confirmations and Undo actions through `LocalSnackbarHostState` instead of spawning competing scaffolds or raw toasts.
- **Do** adapt root navigation (`NavigationBar` vs `NavigationRail`), active workout panes, and single-column max width using `WallCrawlWidthClass` (`< 600dp` Compact, `600–839dp` Medium, `>= 840dp` Expanded) and size bottom-sheet lists dynamically with `Modifier.weight(1f, fill = false)`.
- **Don't** import raw palette constants (`CrimsonRedPrimary`, `CrimsonRedLight`, `TextMuted`, `SuccessGreen`, `Color(0x...)`) directly in feature screens when a semantic role exists; raw scarlet (`#DE2045`) fails AA on dark surfaces as text and pink (`#FF6C87`) fails AA on light cards.
- **Don't** hardcode colors inside `WallCrawlTypography` styles — let `LocalContentColor` propagate cleanly.
- **Don't** fake condensed display typography with `TextGeometricTransform(scaleX = ...)` when `WallCrawlDisplayFont` (`Roboto Condensed Black`) is bundled.
- **Don't** collapse `tertiary` onto `primary` or flatten `surfaceContainer*` steps; barbell plate tiers and tonal cards depend on distinct roles.
- **Don't** ship hand-rolled clickable `Box` controls shorter than `48dp` or missing `Role.Button` / `Role.Checkbox` / `Role.RadioButton` semantics.
- **Don't** leave `ExerciseStill` untinted on a Light Mode card or tinted dark on a permanently dark surface (`onDarkSurface = true` for dark posters/cards, `false` for light-adaptive cards).
- **Don't** hardcode fixed pixel `heightIn(max = ...)` ceilings on modal bottom sheet lists or stretch single-column screens edge-to-edge past `840dp` on tablets.
- **Don't** introduce medical, diagnostic, or injury-prevention copy in either English or Spanish.
