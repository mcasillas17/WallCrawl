# Localization

The three tabs are **Train / Entrenar**, **Progress / Progreso** and **Library / Biblioteca**. The account icon on each opens **Profile and settings / Perfil y ajustes**. Set values and adjustment sizes use the active locale’s decimal separator. Workout and exercise identities stay the same across language changes.


WallCrawl ships two languages: English and neutral Latin American Spanish. Both are
complete and offline. This document is the reference for how the two are kept complete —
where each kind of text lives, what is deliberately never translated, and what to do when
adding a string, an exercise, or a language.

## The rule everything else follows

**Language is presentation. It never reaches a decision.**

Exercise selection, ordering, prescriptions, loads, rest targets, eligibility outcomes,
policy reasons, stored measurements, and the export archive are identical in every
language. A translated label is only ever read on its way to a screen or into the search
index; it is never a key, a filter value, or an input to the planner.

`PlannerLocaleInvarianceTest` enforces this by planning the same profile under `en-US`,
`es-MX`, `es-ES` and `tr-TR` and requiring byte-identical selections, prescriptions and
failure reasons. `LocalDataArchiveLocaleTest` does the same for the archive, down to the
checksum.

## Where text lives

There are three homes, chosen by what the text *is*:

| Kind of text | Home | Key |
| --- | --- | --- |
| Interface chrome, errors, accessibility labels, counted quantities | `res/values/strings.xml` and `res/values-es/strings.xml` | resource name |
| Exercise names, coaching summaries, muscle and equipment words | `assets/localization/exercise-localization.json` | catalog exercise id, canonical English vocabulary word |
| Names, notes, and text a user typed | Nowhere — stored as written | — |

Domain enums carry no display text. `core/ui/localization/DomainLabels.kt` maps each enum
entry to a `@StringRes` through an exhaustive `when`, so adding a case to the domain fails
the build there rather than shipping an untranslated screen.

### Why exercises are not in `strings.xml`

The bundled catalog is a byte-for-byte mirror of a pinned upstream commit, verified in CI
by `tools/workout-guide/check_pinned_catalog.py`. Translations must not touch it. They also
must not become keys. So they live in a separate overlay keyed by the catalog's own stable
identifiers, loaded and validated by `ExerciseLocalizationParser`, and read through
`ExerciseVocabulary` on the way to a screen. The catalog's `Exercise` objects keep their
canonical English `name`, `primaryMuscles`, and `listedEquipment` throughout — those are
what eligibility, muscle matching, equipment filtering, and dose accounting read.

## The overlay format

```json
{
  "schemaVersion": 1,
  "languages": ["es"],
  "vocabulary": {
    "muscles":   { "Chest": { "es": "Pecho" } },
    "equipment": { "Barbell": { "es": "Barra" } }
  },
  "exercises": {
    "barbell-back-squat": {
      "es": {
        "name": "Sentadilla con barra",
        "aliases": ["Back squat"],
        "coachingSummary": "Sentadilla con barra centrada en cuádriceps y glúteos."
      }
    }
  }
}
```

- `name` is required for every entry; `aliases` and `coachingSummary` are optional.
- Vocabulary keys are the canonical English words from `StandardMuscles` and
  `StandardEquipment`, after `MuscleVocabulary` canonicalization.
- A language that appears in the document but not in `languages` is rejected, so an
  overlay cannot carry translations no reader can reach.
- Duplicate keys, blank values, unknown fields, unsafe ids, and oversized documents are
  rejected at parse.

An overlay that fails to load is **not** fatal: every screen falls back to the catalog's
English. That is a degraded interface rather than a broken one — which is exactly why the
completeness checks below run in CI, since a silent fallback is otherwise invisible.

## Search

Search matches across **every shipped language at once**, regardless of the reader's
current language. "squat" and "sentadilla" resolve the same catalog ids, in either
interface language. Matching is accent-insensitive in both directions: "bíceps" and
"biceps" are the same query.

Filter chips are the exception that proves the rule — they *display* a translated label and
*pass* the canonical English key. `LocalizedExerciseSearchTest` pins both halves, including
that a translated value does not filter.

The four [band setup confirmations](band-anchor-equipment.md) follow the same
boundary. Their canonical identifiers stay in `StandardEquipment` and the profile;
Spanish labels live in the equipment vocabulary overlay, and their confirmation
explanations live in the paired string resources. Selecting the English or Spanish
control stores the same identifier. Missing-equipment warnings translate each
canonical item without converting an unresolved setup into an available one.
New setup identifiers match exactly, so a translated, case-changed or padded
archive string cannot silently activate an unselected confirmation control.

| Canonical English setup label | Spanish display label |
| --- | --- |
| Band Anchor - Upper Body | Anclaje de banda: tren superior |
| Band Anchor - Overhead | Anclaje de banda: sobre la cabeza |
| Band Anchor - Low | Anclaje de banda: bajo |
| Band Kickback Attachment and Support | Sujeción y apoyo para patada con banda |

## Numbers, dates, and input

Everything numeric goes through `core/ui/format/LocaleFormatting.kt`.

- **Display** is locale-aware: the reader's decimal mark and digit grouping.
- **Editable fields never render grouping**, because a grouping mark in a locale that
  groups with `.` cannot be read back without guessing.
- **Parsing accepts both `.` and `,`** as the decimal mark, but only one separator per
  value. `2,5` and `2.5` are both 2.5; `1.234,5` and `2.` are refused rather than guessed
  at. A decimal comma is never read as a different magnitude.
- **Set logging** uses inline controls. Tap or hold − or + to adjust a value in the
  session's unit. **Log set** records the displayed values for an open set.
- **Editable numbers use ASCII digits** and a `.` or `,` mark, whatever digits the device
  locale reads by default, because those are the only ones the parser accepts. That
  covers text in a field, the template editor's row summaries (which repeat that text)
  and its range hints (which say what to type). Read-only labels — set numbers, effort
  values, previous-set chips, the rest countdown, the frame counter, counts, volumes and
  measurements — keep the locale's own digits.
- **Units are independent of language.** Switching to Spanish never converts pounds to
  kilograms or changes a stored value. A template's unit changes only through its own **Loads in** control,
  which converts the numbers; a converted value is written back with the reader's decimal
  mark, so `22,5` lb becomes `10,21` kg in a comma locale.
- **Dates** use the platform's locale formats, not a pinned English pattern.
- **Machine-readable output is locale-independent.** The archive is JSON: a load is
  written with a decimal point whatever the reader's language writes decimals with.

## What is never translated

- **User-authored text** — profile name, template names and notes, and anything else typed
  into the app. It is stored and shown exactly as written, in either language.
- **Historical free text.** A workout session's name and explanation are written when the
  session starts, in the language on screen at that moment, and are never rewritten
  afterwards. The planner emits a *structured* title and rationale
  (`WorkoutTitleSpec`, `WorkoutRationaleSpec`), the screen renders them for the reader, and
  the rendered text is what gets stored. A session logged in English keeps its English name
  after switching to Spanish, and vice versa; nothing infers meaning from that text by
  string matching, and no missing structured metadata is fabricated for older rows.
- **Licences.** The bundled attribution and licence documents are reproduced in their
  original language and labelled as the authoritative text. Only the headings around them
  are translated.
- **Identifiers.** Enum names, exercise ids, canonical vocabulary, archive field names,
  and the WallCrawl name and creator names.

## Claim boundaries

History follows the same split: original session names, rationale and notes stay
as stored, while field labels, typed outcomes and supported structured reasons
use English/Spanish resources. Exercise IDs never need a translated catalog
record to remain readable. The viewed workout uses its recorded unit; earlier
comparison sets retain their own recorded units, never a relabelled number.
Historical dates use the reader's locale/time zone without changing stored epoch
timestamps.

Missing applicable measurements and feedback read as not recorded; fields that
do not apply to the stored exercise shape are omitted. Unknown policy/reason
versions show an unsupported-details notice, with their exact identities in the
technical disclosure. Known malformed provenance becomes a retryable error.
No prose parsing or current-policy rerun translates an old decision into a new one.
Progression copy is direction-neutral across axes: in particular, an assistance
advance must not be translated as an increase in assistance. The Spanish
assistance-provenance regression renders at 320 dp / 1.8× text.

`WorkoutHistoryScreenTest`, `WorkoutHistoryNavigationTest` and summary/Progress
entry tests exercise light/dark themes, complete measurement text, disclosure and
navigation semantics, and actual density scaling at 320 dp / 1.8× Spanish text.
The navigation suite also captures real Room-backed screens. Automated semantics
and contrast checks do not constitute manual TalkBack certification.

Today's progression reasons and deload request/accept/decline/dismiss/cancel
controls ship in both languages. Proposed targets come from the held reference,
not a translated description: accepting pauses any pending increase. Measurement
units remain bound to the published recommendation during regeneration; a new
profile unit cannot relabel old numbers. Passive refresh preserves the generation
index, so theme/gender/unit edits do not spend a new workout variation.

Translation must not strengthen a claim. WallCrawl describes what it plans — conservative
volume, capped sets — and never promises injury prevention, healing, or a physiological
outcome. `SafetyCopyTest` reads both shipped resource files **and the translation overlay's
names and coaching summaries**, and fails on that vocabulary in either language, and on any
stop reason that reads as a diagnosis rather than as the user's own decision to stop.

## Workout titles and large text

`WorkoutPoster` measures the longest localized words in the split title and
subtitle before assigning space to the illustration. The subtitle flows below
the title. When there is too little room beside the text, the artwork moves
below it. `WorkoutPosterTest` checks **Tren superior** and **Potencia e hipertrofia**
with the bundled push-up artwork at 100%, 150% and 200% font scale. The poster
has 280 dp available inside a 320 dp phone layout.

[See the Spanish screen at 135% text size](../art/screenshots/train-upper-body-es.png).

## Progress over time

The Over time card's labels, measure definitions, no-match messages, chart descriptions and
paging controls are paired `analytics_*` resources in `values/` and `values-es/`. Counts,
measurements and dates go through `LocaleFormatting`, the existing plurals and the platform
date format. Loads are converted to the preferred unit and shown with its untranslated
symbol (kg or lb); stored values and units are never edited. Exercise and muscle choices are ordered by the
shared `ExerciseVocabulary` collation (`exerciseIdsByLabel`, `musclesByLabel`), while
selections keep canonical IDs. Historical session names stay as recorded.
`ProgressAnalyticsCardTest` checks Spanish at 1.8× in 320 dp in light and dark themes,
including rows that carry units.

## Program controls and large-text evidence

Program management, Train summaries and workout source selection, captured goals/frequency,
status/objective/position, history membership, confirmations, partial-Finish guidance and
typed errors/retry use paired `values/` and `values-es/` resources. Selected/disabled controls
retain accessible semantics. Structured supported labels translate; recorded run IDs,
policy identities, historical free text and stored decisions stay unchanged. Program
weeks are explicitly completion-driven in both languages, and Finish advancement is
explained separately from actual set credit and shared calendar-week allowances.

Controls wrap in scrollable layouts at 320 dp and font scale 1.8 without suppressing
font scaling. Progress error recovery also scrolls when a populated program summary
precedes Manage/Retry. `ProgramAccessibilityTest`, `ProgramNavigationTest` and
`ProgressScreenTest` check line bounds, reachability and enabled actions in English/Spanish;
`StringResourceParityTest` and `SafetyCopyTest` cover resources and claim wording.

<p align="center">
  <img src="../art/screenshots/program-actions-es-large.png" width="32%" alt="Spanish program management actions wrapping at physical emulator 320 dp and font scale 1.8" />
  <img src="../art/screenshots/program-confirmation-es-large.png" width="32%" alt="Scrolled Spanish restart confirmation retaining recorded run and reachable confirm/keep actions at physical emulator 320 dp and font scale 1.8" />
</p>

These actual API 36 installed-app captures use a test profile after selecting **Español**
through **Profile → App preferences**. Device density made the 1080 px viewport 320 dp,
and the system font scale was 1.8. The confirmation is scrolled to expose the run; content
above that position is offscreen. No restart was applied by that capture.

<p align="center">
  <img src="../art/screenshots/program-partial-finish-es-large-top.png" width="32%" alt="Spanish native partial-Finish dialog before scrolling, showing incomplete-set text and beginning of the program explanation" />
  <img src="../art/screenshots/program-partial-finish-es-large.png" width="32%" alt="Same Spanish native dialog after scrolling, showing the complete final calendar-credit sentence and both reachable actions" />
</p>

The paired native-dialog captures use the final installed instrumentation app at the same
physical emulator 320 dp/1.8 settings. They show separate scroll positions because the
explanation does not fit at once; assertions reach the first and final lines and both
actions, and Keep preserves the active session. This evidence is distinct from tests that
scale only a Compose content wrapper. Device settings were restored afterward. None of
these checks certifies physical-device behavior or manual TalkBack use.

## Adding to it

**A new interface string**

1. Add it to `res/values/strings.xml`. Use a plural for anything counted, and a
   parameterised string for anything with a value in it — never assemble a sentence from
   translated fragments.
2. Add the Spanish to `res/values-es/strings.xml`.
3. `StringResourceParityTest` fails if a key, a plural quantity, or a format argument is
   missing or mismatched, and if a Spanish string was left identical to its English source
   without being listed as deliberately identical.

Check long translations at narrow widths as well as large font scales.
`TodayDeloadScreenTest` pins the weekly summary to 320 dp at 1.8× Spanish text,
checking full text, compact height, and vertically stacked labels. Its small-body
typography keeps line spacing proportional without shrinking or truncating the text.

**A new exercise, or a catalog update that adds one**

1. Re-run the importer as usual. Do not hand-edit `catalog.json`.
2. Add an entry to `assets/localization/exercise-localization.json` keyed by the new id.
3. `BundledExerciseLocalizationTest` fails if any catalog exercise has no Spanish name, if
   any shipped coaching summary is untranslated, if the overlay names an exercise the
   catalog does not contain, or if a catalog muscle or equipment word has no Spanish.

**A new language**

1. Add `res/values-<tag>/strings.xml`.
2. Add the tag to `languages` in the overlay and a block per exercise and vocabulary word.
3. Add it to `AppLanguage`, and to the locale lists in `PlannerLocaleInvarianceTest` and
   `LocalDataArchiveLocaleTest`.
4. `locale_config.xml` is generated by AGP from the `values-*` directories, so the system
   per-app language screen picks the new language up with no further change.

## Choosing the language

`AppLanguageController` is the only place the app language is read or written. Both
controls call it, so they share one preference by construction rather than by keeping two
copies in sync. They differ only in how much room they have: onboarding shows a chip in the
wizard header reading `EN` or `ES` — the language actually being read, so it is concrete
even under System default — and Profile shows a segmented `Auto | EN | ES` control beside
the theme switcher. Both offer all three options.

Storage belongs to AndroidX: Android 13 and later keep the choice in the system, so the
in-app selector and the system per-app language screen always agree; below that, the
`autoStoreLocales` service declared in the manifest persists it in SharedPreferences, which
the backup rules already exclude. The preference is device-local — it is not in the profile,
not in the archive, and restoring an archive never changes it.

Applying a language recreates the activity. Every screen keeps its in-progress input in a
ViewModel or a `SavedStateHandle`, so an onboarding answer, the current wizard step, and a
template being edited all survive it.

## Glossary

Consistency matters more than any individual word choice. These are the recurring ones:

| English | Spanish |
| --- | --- |
| workout (session) | entrenamiento |
| routine, template | rutina |
| set | serie |
| repetition, rep | repetición, rep |
| exercise | ejercicio |
| rest | descanso |
| assistance | asistencia |
| load | carga |
| effort | esfuerzo |
| goal | objetivo |
| equipment | equipo |
| restore | restaurar |
| export | exportar |

Spanish copy uses second-person singular *tú* throughout, with no voseo and no *vosotros*,
which is what keeps one neutral Latin American register readable across the region.
