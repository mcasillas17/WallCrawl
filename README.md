<p align="center">
  <img src="art/wallcrawl-wordmark-dark-bg.png" width="380" alt="WallCrawl wordmark" />
</p>

# WallCrawl

WallCrawl is an open-source, **private, offline workout app for Android**.
Plan workouts, log training, and understand your progress without an account or
network connection. Your profile and training history are stored locally, with
user-owned export, restore, and deletion under an explicit
[backup and privacy policy](docs/privacy.md).

The app combines first-run onboarding, equipment and movement preferences, a
complete bundled exercise catalog, rules-based workout generation and validation,
reusable custom templates, and type-aware set logging with no fabricated starting
loads. Single-variable progression, user-controlled deload, optional four-week programs,
progress tracking and read-only workout history help you understand what was planned and what you
performed. The interface is available in English and neutral Latin American Spanish.

Workout recommendations use explicit rules and recorded training history.
Model downloads and model-driven workout features are not part of the product
direction; the app's existing deterministic planner remains the foundation.

## Screenshots & App Experience

During setup, choose **LB** or **KG** on **Experience and units**. Each tile centers the abbreviation above the full unit name. Tap anywhere on the tile to select it. TalkBack announces the selected unit.

**Train** shows your weekly workout count and today's plan. The poster features the first training exercise, even when the session starts with a warm-up. The exercise count includes the warm-up and cooldown. The working-set count excludes those phases.

- Tap a movement or **View exercises** for the full preview. Use **Adjust today** to change this session or **Change** to switch between today's workout and an enrolled program.
- **Start workout** stays above navigation as you scroll. If you already have an active session, **Resume workout** picks it back up.
- WallCrawl keeps your workout and source when you reopen the app, including a variation picked with **Workout options → Generate another workout**. Changes to history or settings can produce a new recommendation.

**Progress** opens your lift history. **Library** holds exercises, saved workouts and the educational condition guide. Open settings with the profile icon or the **Profile** item on the tablet navigation rail.

<p align="center">
  <img src="art/screenshots/today-screen.png" width="24%" alt="Train in dark mode with a Push workout poster, a push-up illustration, and Start workout" />
  <img src="art/screenshots/active-workout.png" width="24%" alt="Push-up demonstration, two set selectors and the Log set button" />
  <img src="art/screenshots/exercises-screen.png" width="24%" alt="Library search, filters and exercise illustrations" />
  <img src="art/screenshots/profile-screen.png" width="24%" alt="Profile and settings" />
</p>

- **My Workouts & Templates**: Manage and launch saved custom routines with total sets, exercise counts, and quick-start actions.
- **Custom Workout Builder**: Interactive routine editor with full 331-exercise bottom sheet picker, move controls for ordering, type-aware editing of every prescription target, unit-safe loads, and unsaved drafts recovered after configuration change or background process death.
- **Exercise Library**: Searchable catalog of 331 exercises across all muscle groups and equipment types.
- **Active workout.** Swipe or use the arrows to move between exercises. Tap the exercise counter to jump to a movement. Tap the illustration to open the full demonstration, including while resting.
- **Workout summary.** **Finish** shows what you logged, how long you trained and any recorded volume or personal records. If you finish early, **Workout saved** shows the logged fraction of the session. **View workout** opens the record and **Done** returns to Progress.
- **Progress and history.** Use **Lifts**, **Activity**, **Trends** and **Muscles** to switch views. **History** opens your workout list.
- **Profile and settings**: Full local customization of app language (System default / English / Español) and theme preference (Auto System / Dark Mode / Light Mode) with compact switchers, multi-select fitness goals, preferred weight units (LBS/KG), session duration targets, available gym equipment, return-after-break calibration, muscle priorities, and seven movement preferences.
- **Your Data**: Export everything stored on the device to one versioned, checksummed file you choose the destination for; restore it onto a fresh start; or delete every local record behind an explicit destructive confirmation. Restore is also offered on the first onboarding step — a quiet button under Continue opens the whole flow in a sheet — so a reinstall does not have to build a throwaway profile first.
- **Language**: English and neutral Latin American Spanish across the whole app, following the device by default, switchable from a chip in the onboarding wizard's header before any details are entered and from Profile and settings → App preferences, and stored as a device setting rather than as part of the profile or the export archive.
- **Credits & Licenses**: In-app attribution for the bundled exercise artwork, under Profile and settings → About and credits.

### Optional four-week programs

Open **Train → Explore programs** to start an optional sequence of four
completion-driven weeks in two two-week blocks. Enrollment captures your primary
goal, selected goals and preferred frequency of 2–6 sessions per week, for 8–24 slots.
On Train, use **Change** to choose **Program session** or **Today’s workout** before starting.
Manual templates remain available. Only a program session counts toward the sequence.

A confirmed **Finish** advances one slot, including a partial or zero-set workout.
Finished sessions appear in workout counts, including zero-set workouts. Only actually
completed sets earn set, performance or reviewed-dose credit.
**Cancel** deletes the active session and its membership and leaves that slot next.
Program weeks can take longer than seven days: missed sessions wait, without catch-up
volume. Calendar-week allowances stay shared with ordinary and manual workouts.

Pause and resume keep your position. Restart or replacement needs confirmation and
creates a new run; completed history and accepted/consumed deload choices stay intact.
Replacement captures the current profile. Goal or frequency changes require restoring
those captured settings or replacing the program; equipment, constraints, capabilities
and units stay live for the next recommendation. An active workout keeps its frozen plan.
All program management waits until any active workout is finished or cancelled.
Completion ends the sequence without automatic reenrollment or boundary deloads.

If program planning fails, its position stays put: use Retry, edit the profile, or
explicitly choose ordinary/manual work. Resume and logging remain available during
program errors. Unsupported program versions allow supported recovery actions such as
Cancel or, with no active workout, explicit replacement; they do not silently advance.
History shows recorded membership independently of the latest run. Older and manual
sessions retain honestly absent membership.

<p align="center">
  <img src="art/screenshots/program-today-en.png" width="24%" alt="Train showing the first program session, its position in block one, and Start program session" />
  <img src="art/screenshots/program-completed-en.png" width="24%" alt="Completed eight-slot program with recorded-workout links and no invented next slot" />
  <img src="art/screenshots/program-partial-finish-en.png" width="24%" alt="Partial Finish confirmation distinguishing program advancement from actual completed-set credit" />
</p>
<p align="center">
  <em>These program screens were captured on API 36 using disposable test profiles. See
  <a href="docs/localization.md#program-controls-and-large-text-evidence">Spanish management, confirmation and large-text evidence</a>
  and the <a href="docs/architecture.md#optional-multi-week-programs">persistence and recovery contract</a>.</em>
</p>

### See how an exercise has changed

Open **Progress → Lifts** and tap the exercise name to search your completed workouts. The initial selection is the most recently trained exercise with an eligible working set.

Tap the date range control to change the period. **This month** covers the current calendar month through today. **This week** starts on Monday and **This year** starts on January 1. **All time** includes the exercise's full recorded history. To choose an inclusive range, select **Custom**, set **From** and **Through**, then tap **Apply**. Dates follow your device's time zone.

For weighted lifts, the two plots show the heaviest eligible set in each session and the reps you did on that set. When weights tie, the higher rep count wins. For bodyweight lifts, the plot shows the most reps in a working set. Tap either plot or use the arrows to select a session. Weight uses your current lb/kg preference. Historical dumbbell entries display their recorded load because older logs do not specify whether the number was per hand.

The count includes each finished workout once if you logged a qualifying working set for this exercise. Warm-ups, skipped sets and supportive exercises are excluded. One qualifying result gives you a baseline. With two or more results of the same chartable type, you can inspect the chart. When all results fall on one day at different times, its horizontal axis shows the time of day.

The readout compares the selected result with the previous one in the range. For weighted sets, you see the previous weight and reps together. Tap a recent result to open that workout, or **View all workouts** for the complete history. If this range is empty, try **All time**. If you are new, tap **Go to Train** to start your first workout.

<p align="center">
  <img src="art/screenshots/progress-screen.png" width="24%" alt="English dark theme, bench press weight and rep charts from six completed workouts" />
  <img src="art/screenshots/progress-screen-light.png" width="24%" alt="English light theme, All time selected with the latest bench press session highlighted" />
  <img src="art/screenshots/progress-screen-es.png" width="24%" alt="Spanish dark theme, exercise and date filters above the weight and rep charts" />
  <img src="art/screenshots/progress-screen-es-light.png" width="24%" alt="Spanish light theme, recorded bench press sets over the full history" />
</p>

These Android API 35 emulator captures show six example workouts saved to a disposable Room database.

### Weekly activity and reviewed dose

Open **Progress → Activity** for weekly totals or **Progress → Muscles** for involvement and reviewed dose.

Weekly activity and the Train workout counter use **Monday-to-Monday calendar weeks in the
device's time zone**, including daylight-saving changes. A streak needs at least one
completed workout per week; an unfinished, empty current week does not erase a streak
through last week.

Logged activity includes completed warm-ups and timed sets. Repetitions and external-load
volume are shown only where those measurements apply; volume is expressed as **lb × reps**
or **kg × reps**, never body mass or assistance weight. Muscle involvement uses each
exercise's listed primary muscles: those counts overlap and are **not a total of unique
sets**. Comparisons show the current, unfinished week against the full previous week;
without a baseline, involvement reads as new activity rather than an invented percentage.

**Reviewed primary dose** uses the existing `PRIMARY_ONLY_V1` ledger: one accepted direct
primary per completed non-warm-up work set, credited for both owner-authorized `AI_ACCEPTED`
and genuinely human-`APPROVED` metadata alike. Its details distinguish descriptive secondary
involvement from unattributed work. The current catalog has 182 `AI_ACCEPTED` records and
0 `APPROVED` — no genuine human review has occurred — so reviewed allocation now covers
most logged strength work, while the remaining 29 `DRAFT` and 91 unaccepted/out-of-scope
exercises still surface as unattributed. Neither an empty allocation nor this accounting
convention measures physiological stimulus or diagnoses readiness. See the
[exact metric and read contracts](docs/weekly-dose-ledger.md#progress-metric-contract).

### See progress over time

Open **Progress → Trends**. **Over time** charts the last 4, 12, 26 or 52 calendar weeks
(Monday to Sunday in your time zone) for all exercises, one exercise or one muscle. Its
filters change only that card. Measures are workouts, completed sets, reps, load volume
(load × reps, converted to your unit before adding) and reviewed dose. Each one counts only
work it applies to, so a plank never becomes "0 reps". This week's bar is hatched and
labelled "so far", and weeks are never compared with each other as if a partial week were
complete.

Every bar has a row that reads its value aloud; opening a week lists the workouts behind it,
and each opens its own history. For one exercise, **Exercise performance** shows each
workout's best comparable work set per measurement shape and, with at least two workouts,
the recorded difference between the earliest and latest. It shows no percentage, trend
line or strength estimate. Assisted reps and distance-with-time work are listed but not
compared. Progression decisions recorded by those workouts open the workout that recorded
them. Muscle filters use today's catalog classification, which the card states. Nothing is
written, uploaded or re-planned. See the [design](docs/superpowers/specs/2026-10-31-progress-analytics-design.md)
for every formula and limit.

<p align="center">
  <img src="art/screenshots/progress-analytics-en.png" width="24%" alt="English Over time card in light mode: range, scope and measure chips, a total including this week so far, and four weekly bars with the current week hatched" />
  <img src="art/screenshots/progress-analytics-week-en.png" width="24%" alt="The current week's row expanded to list the workout behind it, which opens that workout's history" />
  <img src="art/screenshots/progress-analytics-performance-es.png" width="24%" alt="Spanish dark mode: weekly rows for one exercise and exercise performance comparing 8 reps with 12 reps as a recorded +4 reps, not a percentage" />
</p>
<p align="center">
  <em>Captured on the API 36 emulator from disposable Room history seeded by
  <code>WorkoutHistoryNavigationTest</code>.</em>
</p>

### Reopen a recorded workout

Open **Progress → History**. On narrow screens with large text, tap the clock-and-arrow icon in the header. Choose a completed workout to see its saved targets, sets and feedback. Use **Older workouts** and **Newer workouts** to page through your history. Back returns to the list or summary you came from.
History has no logging, editing, deletion, re-planning or repeat-workout action.

Detail reads the persisted session: original title and notes, recorded units and
times, exercise prescriptions, each set's separate planned targets and actual
measurements, warm-up/work classification, completed/stopped/unresolved outcomes,
effort, manageable feedback and rest guidance. Missing values say **Not recorded**;
assistance is not lifted load. Exercise IDs remain usable even if the catalog no
longer contains them. Current profile, template, catalog programming and planner
output never supply historical facts.

Stored progression holds/advances, accepted deload and ranking/validation reasons
are decoded without running today's policies. Technical identities and accounting
are expandable. Manual and older sessions can legitimately have no recommendation
record; unsupported versions remain identifiable, and malformed known records
produce a retryable error. Recorded source sessions are distinct from ordinary
previous performance; an absent source does not become an invented before/after
prescription or growth percentage.

An earlier comparison must have completed **strictly before this workout started**;
timestamp ties and overlapping workouts do not establish that baseline. Summary
records use all eligible earlier evidence through bounded SQL aggregates. Later stronger workouts cannot rewrite
an old achievement. See the [design contract](docs/superpowers/specs/2026-09-21-workout-history-detail-design.md)
and [metric contract](docs/weekly-dose-ledger.md#individual-workout-history-and-records).

<p align="center">
  <img src="art/screenshots/history-detail-en.png" width="24%" alt="English read-only workout detail with original notes, recorded kilogram units and persisted summary metrics" />
  <img src="art/screenshots/history-older-en.png" width="24%" alt="Second history page showing older completed workouts" />
  <img src="art/screenshots/history-detail-es-dark.png" width="24%" alt="Spanish dark-theme history labels around the original English session title and notes" />
  <img src="art/screenshots/history-exercise-es-large-light.png" width="24%" alt="Spanish light-theme detail at 320 dp and 1.8 font scale, preserving a missing catalog ID and original exercise notes" />
</p>
<p align="center">
  <em>Actual API 36 emulator captures through the Room-backed application navigation,
  using disposable example records, not production user data. The missing catalog ID
  and absent older recommendation are deliberate examples; no metadata approval is implied.</em>
</p>

### English & Spanish

Every screen ships in **English** and **neutral Latin American Spanish**, including the
302-exercise catalog, generated workout titles and explanations, destructive
confirmations, and TalkBack labels. Both languages work fully offline; nothing is
translated at runtime.

The language follows the device by default, from the very first onboarding screen. A chip
in the wizard header — reading `EN` or `ES`, whichever is actually on screen — changes it
before any details are entered, and **Profile and settings → App preferences** changes it later.
Both write the same preference, and on Android 13+ that is the same per-app language the
system Settings screen shows. It is a
device setting: it is not part of the training profile, not in the export archive, and
restoring an archive never changes it.

<p align="center">
  <img src="art/screenshots/onboarding-welcome-language-es.png" width="24%" alt="Spanish onboarding step 1 of 8 with the language chip in the header reading ES, the codename field, and a quiet Restaurar perfil desde archivo button under Continuar" />
  <img src="art/screenshots/profile-language-es.png" width="24%" alt="Spanish Training Profile App preferences card holding the interface theme and language as two compact segmented controls, with ES selected" />
  <img src="art/screenshots/onboarding-restore-sheet-es.png" width="24%" alt="The Spanish restore sheet opened from the onboarding wizard, stating that the file holds the profile, routines, and every logged workout" />
  <img src="art/screenshots/train-upper-body-es.png" width="24%" alt="Tren superior on a 320 dp screen with 135% text, a separate subtitle and the push-up illustration" />
</p>
<p align="center">
  <img src="art/screenshots/exercises-screen-es.png" width="24%" alt="Spanish exercise library showing 302 exercises with Spanish names, muscle chips, and equipment chips" />
  <img src="art/screenshots/active-workout-es.png" width="24%" alt="Spanish set controls showing a 40,1 lb load with 0,1 lb increments during rest" />
  <img src="art/screenshots/profile-your-data-es.png" width="24%" alt="Spanish Your Data card with export, restore, and delete-all controls and their privacy and fresh-start guidance" />
  <img src="art/screenshots/profile-delete-confirmation-es.png" width="24%" alt="Spanish delete-all confirmation naming exactly what is removed, what is left alone, and that the language setting is not changed" />
</p>
<p align="center">
  <em>Language in the wizard header and in App preferences &middot; restoring during onboarding &middot; Today, the catalog, and logging &middot; the data controls and their destructive confirmation</em>
</p>

Language is presentation only. Identical inputs produce identical exercise selections,
prescriptions, loads, rest targets, and stored measurements in either language, and units
never change with it — Spanish does not turn pounds into kilograms. Numbers are shown with
the reader's decimal mark and read back the same way, so a load typed as `47,5` is stored
as 47.5. Anything a user typed — name, template names, notes — and the title and
explanation stored with a past session are kept exactly as written, in the language they
were written in. See [Localization](docs/localization.md) for the full reference and for
how to add a string, an exercise, or a language.

## Documentation

- [Architecture](docs/architecture.md) explains the catalog, planner, template,
  persistence, logging, and history boundaries in the current application.
- [Privacy and backup](docs/privacy.md) explains local storage, Android backup
  exclusions, user-owned export/restore/deletion, archive compatibility, recovery
  tradeoffs, and platform limitations.
- [Custom Workouts](docs/custom-workouts.md) documents the user flow, full-catalog
  selection rules, type-aware target editing, template units, unsaved-draft
  recovery and its limits, and frozen session snapshots.
- [Localization](docs/localization.md) explains where each kind of text lives, what
  is deliberately never translated, the exercise-translation overlay and its
  stable-ID boundary, number and input formatting, and how to add a string, an
  exercise, or a language without translation drift.
- [Planner evaluation](docs/planner-evaluation.md) documents the versioned 23-persona
  corpus, strict fixture validation, deterministic replay, the weekly ledger the
  reviewed-enabled personas' weeks are reconstructed through, the whole-program validation of
  every persona that produces a proposal, the asserted planner invariants, and which release
  checks run in which workflow.
- [Android target SDK 37](docs/android-target-sdk-37.md) records the Android 16 and 17
  behavior review, the one Back fix it needed, the emulator evidence, and what CI runs on
  API 26, 36 and 37.
- The phase-specific design and implementation records under
  [`docs/superpowers/`](docs/superpowers/) provide historical decision context.

## Privacy, backup, and recovery

WallCrawl disables implicit Android cloud backup with `allowBackup="false"` and
excludes all app-data domains in both legacy backup rules and modern cloud-backup
and device-transfer rules. The policy covers profiles and capabilities, preferences,
templates, workout history and feedback, and derived ledger state. The app adds no
account, analytics upload, or cloud-sync service.

Recovery is **user-driven**. Profile and settings → Your data offers three controls, and the first
onboarding step offers restore on its own:

| Control | What it does |
| --- | --- |
| Export my data | Writes one JSON archive — profile, capabilities, templates, program enrollment and frozen memberships, and every session including one in progress — to a document you pick, with a format version and a SHA-256 checksum |
| Restore from a file | Reads an archive into a **fresh start only**: no workouts, no templates, onboarding unfinished. It never merges and never overwrites |
| Delete all local data | Removes every local record behind a confirmation naming what is lost, then returns to first-run onboarding |

**An export is readable personal information** — training history and movement
answers in clear text — so choose the destination deliberately; Android's picker can
offer cloud-backed providers, and the app cannot tell which you chose. The checksum
detects damage, not tampering: it is neither encryption nor proof of authenticity.

Because restore needs a fresh start, the supported route is **export → delete all
local data or reinstall → restore**. Ordinary local persistence and compatible,
same-signature in-place upgrades keep working; none of this moves or clears the Room
database on its own. **Uninstalling or clearing app storage still removes local data,
and an export you never took cannot be recovered afterwards.** Deleting local data
does not reach files you already exported, copies a provider synchronised elsewhere,
or backups an earlier Android version may still hold. Do not rely on automatic device
transfer to preserve WallCrawl data.

Android documents manufacturer-dependent device-transfer behavior, so these
exclusions are not a guarantee about every OEM migration tool. This change neither
deletes previously uploaded backups nor guarantees remote erasure. See the
[full policy and platform boundary](docs/privacy.md) before uninstalling or changing
devices.

## Current vertical slice

```text
                fresh install → 8-step onboarding wizard
                                (name, goals, units/experience,
                                 movement preferences, schedule/break,
                                 gear, safety, summary)
                                           │
                         ┌─ automatic recommendation
Bundled catalog ─────────┤  profile + bounded history
                         │            ↓
                         │  hard filter → WorkoutPlanner → validator
                         │
                         └─ manual template
                            all 331 exercises → local template
                                          │
                                          ▼
                              transactional active session
                                          │
                                          ▼
                              set logging → completed history
                                   ├─ ProgressRepository → exercise history, logged activity and reviewed ledger
                                   ├─ read-only history → stored targets, outcomes and reasons
                                   └─ next generation context
```

A fresh install cannot skip onboarding: `UserProfile.onboardingCompleted`
starts `false`, equipment defaults to bodyweight-only rather than assuming a
full gym, and Today does not generate or render until onboarding is complete.
The 8-step wizard collects your name, multi-select fitness goals, units and
experience level, seven movement preferences, schedule and break duration,
available gear, and sensitive-joint restrictions before saving your training preferences. Every movement preference requires an explicit answer;
**Not sure** is a valid answer and persists as `UNKNOWN`. Automatic workouts filter each exercise against the selected joint sensitivities, movement preferences and reported conditions. If no exercises meet those settings, Train offers the profile editor and My workouts.

### Fixed-anchor band setups

Select available band setups explicitly in onboarding or Profile and settings → Equipment.
Upper-body (adjustable chest-to-face), overhead, low, and kickback
ankle-attachment/same-assembly hand support are separate confirmations; **Full
gym never adds them**. A band, wall, doorway or chair does not establish an
anchor. The seated band pulldown additionally requires Chair. The source row's
off-image anchor remains unresolved and is excluded from automatic workouts.

Unanchored band work remains available. All 331 exercises remain browseable and
manually selectable, with accurate missing-equipment or unresolved-setup warnings.
Existing profiles and archives acquire no new selections; new confirmations use
the existing canonical equipment list and export/restore format. Older clients
do not enforce these new requirements. See the
[equipment contract and source evidence](docs/band-anchor-equipment.md).

### Movement capability inputs

WallCrawl stores seven local movement preferences: impact tolerance, floor
transitions, unsupported squat, upper-body bodyweight push, vertical pull or
hang, balance without support, and continuous activity. Each is one of
`COMFORTABLE`, `LIMITED`, `AVOID`, or `UNKNOWN` (shown as **Not sure**). They can
be edited and atomically saved from Profile and settings → Movement and restrictions; cancel or Back discards
the draft.

Fresh onboarding requires an explicit choice for all seven. Existing users who
upgrade from schema 7 remain onboarded and receive conservative `UNKNOWN`
values, so the upgrade does not send them through onboarding again. The values
are stored in the existing local Room profile. This milestone adds no weight,
height, BMI, age, body composition, cloud sync, analytics, Health Connect,
Wear OS, network, or LLM data flow.

The reviewed-only deterministic path consumes these values for automatic
planning, and production composition enables that path against an owner-authorized
`AI_ACCEPTED` cohort (182 of 211 authored records; zero genuinely human-`APPROVED`).
The current production recommendation therefore does change when a movement
preference changes. Tests can still compose the disabled legacy path with an
explicitly synthetic in-memory flag object; production itself uses only the actual
bundled acceptance, never a synthetic promotion. Automatic planning
verifies equipment, exclusions, single and combined joint sensitivities, capability
`AVOID`, impact, reviewed-state, temporary advanced-complexity rules, and
capability-evidence soft-penalty suppression without changing browse or
manual-workout access. A restriction cannot be bypassed by an easier regression:
a supported regression must itself be cleared for every selected sensitivity.

The production rules-based planner implements `WorkoutPlanner` and only selects IDs from
`WorkoutGenerationContext.allowedExercises`. `ExercisePrescription` rejects
malformed set, rep, weight, rest, and duration values as it is constructed, and
`GeneratedWorkoutValidator` rejects unknown or disallowed exercise IDs, an empty
workout, a prescription type that disagrees with the catalog, and an
out-of-range session duration — all before any workout reaches persistence. The
title and explanation are structured specs rather than strings, so a planner
cannot emit free text for them at all.

### Reviewed state-based prescription policy

Production reviewed eligibility is now enabled, and `TrainingProgramState` supplies
`PRIMARY_ONLY_V1` weekly direct-primary exposure to a pure, versioned prescription policy.
The policy can only reduce a valid base prescription: it never raises target sets or
changes/invents a load. Remaining weekly allowance is an upper-cap calculation with no
mandatory floor or automatic increment. The configured WallCrawl v1 product defaults cap
direct-primary exposure at 6/8/12 sets depending on state and cap one exercise at 2 or 4
sets; these are product values, not universal or medically optimal prescriptions.
`PRIMARY_ONLY_V1` is also a product accounting convention, not a complete physiological
dose measurement. These defaults are configurable through policy construction; user-facing
allowance, RIR-band, and rest-default editors are not shipped.

The same reviewed path adds nullable effort guidance: conservative states or a relevant
accepted `LIMITED` capability use 2-4 RIR, established strength uses the configured 1-2 RIR
product target, and established general/hypertrophy uses 1-3 RIR. Automatic guidance
never targets 0 RIR/failure. Rest is classified as `SHORT`, `MODERATE`, or `LONG` and
mapped to configured 60/90/180-second defaults. A valid stored explicit per-exercise rest
preference wins and keeps its exact seconds; model/persistence support does not imply a
shipped preference-editing UI.

That policy caps each prescription against the supplied completed ledger. Whole-program
validation closes the gap that leaves: `ProgramValidator` checks a complete proposed
session against the exact context that produced it, aggregating the whole proposal by
accepted direct-primary muscle before comparing it once to the configured weekly
allowance, so exercises sharing a muscle can no longer each spend the same remainder. It
also checks identifiers and candidate membership, declared session constraints, explicit
exclusions, reviewed provenance on the enabled path, load provenance, and agreement with
the named `DURATION_ESTIMATOR_V1`, all under the
[evidence-to-rule contract](docs/research/2026-08-29-training-science-evidence-review.md#validation-scope-clarification-2026-09-05).
At most one deterministic repair pass may reduce sets; it never weakens a constraint,
widens the candidate set, or invents a load, and it is disabled when a workout is started.
Exceeding a configured allowance is a policy mismatch, not a medical judgement, and no
weekly minimum, automatic increase, fatigue budget, or blocking recency rule was added.

Within that legal set, the planner also applies a
[bounded frequency/recency scheduling preference](docs/architecture.md#frequency-and-recency-scheduling).
It can prioritize repeating familiar direct-primary practice using completed-work dates
and the preferred weekly schedule, below focus, capability, supported-regression and
experience priorities. It neither rewards exercise novelty nor declares a muscle recovered.

A workout started from a recommendation records how it was decided — the validator,
estimator, catalog, review, policy and ledger versions, the adaptation state, the
accounting week and zone, ordered reason codes, and the completed, proposed and allowed
set counts — in the same transaction that writes the session, and that record travels in
the export archive. It carries no raw name, note, load, repetition, effort value, or body
measurement fields. Its local context digest derives from consumed planning inputs for
freshness and is not an anonymization guarantee.

Guidance is persisted with templates and frozen session snapshots in Room schema 16.
The active timer still reads the persisted exact seconds; add-time, skip, and dismiss are
one-off timer actions rather than durable preference changes. Production now runs
reviewed eligibility because an owner-authorized audit accepted 182 of the bundled
cohort's 211 authored records as `AI_ACCEPTED` (0 `APPROVED`, 29 `DRAFT`, 56 with no
authored block, 35 outside automatic-strength scope); today's automatic recommendations
reflect that accepted cohort rather than the legacy filter. Manual template defaults are
unaffected: they are built by `DefaultExercisePrescriptionFactory` alone, which reads only
the catalog type and legacy `programming` fallback ranges and never consults reviewed
metadata, `TrainingProgramState`, or the accepted cohort.

Manual templates use the same exercise IDs and type-aware prescriptions but do
not pass through `WorkoutPlanner`. See [WallCrawl Architecture](docs/architecture.md)
for the complete automatic and manual data flows.

## Gym-floor logging and rest timer

Select a numbered set to review or edit it. **Log set** stays at the bottom while
you scroll through guidance and measurements. During rest or quick feedback on a
phone, tap the thumbnail beside the exercise name to reopen the full demo.
On wide screens the demo stays beside the editor. Open **Workout tools** with the
three dots beside the name for additional actions, including **Warm-up** when available.

<p align="center">
  <img src="art/screenshots/active-workout.png" width="30%" alt="Push-up demonstration and open set editor" />
  <img src="art/screenshots/active-workout-rest.png" width="30%" alt="First set saved, rest countdown, optional feedback and second set ready to log" />
  <img src="art/screenshots/workout-summary.png" width="30%" alt="Workout saved after logging one of eight sets, with the recorded push-up result" />
</p>

- **One-tap completion.** Log set records the values shown. Save changes confirms
  a correction to a logged set.
- **Weight, reps, and other measurements.** Tap either 48 dp button to adjust
  once or hold it to repeat. Lift your finger or slide away to stop. Reps change
  by one. Tap the displayed step size for finer load, assistance, time, or distance
  adjustments. A fresh tap on − at zero clears an optional measurement.
- **Copy previous.** The copy button appears beside a measurement when a
  comparable previous set recorded it.
- **Optional feedback.** After logging, you can say whether the set felt manageable and
  how many more reps you could have done. Reopen a logged set and use **Add feedback
  (optional)** to edit perceived effort (RPE) or reps in reserve (RIR) on a 0–10 scale.
  You can leave all three answers blank.
- **Typed skip or stop.** A set can be skipped or stopped with one of five typed
  reasons, including a plainly worded "Something hurt, so I stopped". That
  reason records only the user's decision — it is never a symptom report, an
  injury, or a diagnosis, and there is no free-text field.
- **Live hold timer.** Timed sets (`ExerciseType.DURATION`, including warm-up and
  cooldown phases) include an inline monotonic hold timer with an optional 3-2-1 prep
  countdown, countdown or count-up mode, pause/resume/reset, an optional unilateral
  side-switch cue at the midpoint (pre-selected for single-side holds), and automatic
  filling of completed seconds into the set field on finish.
- **Rest countdown & opt-in alerts.** Completing a set starts a countdown from that
  exercise's own persisted `restSeconds`, with add-30-seconds, skip, and dismiss. It is
  driven by a monotonic elapsed-realtime deadline, so backgrounding the app or changing
  the device clock cannot make it drift. It survives recomposition and rotation, and
  resets to idle after process death rather than restoring a deadline that no longer
  means anything. Opt-in device-local settings (in **Profile → App preferences** and in
  the active workout's timer dialog) add haptic cues, lightweight synthesized audio cues,
  keep-screen-awake while an active workout is open, and an optional foreground rest
  notification so rest survives switching apps or locking the screen. Denying optional
  notification permissions never blocks workouts, set logging, or in-app timers.
- **Safe finishing.** Finishing with unlogged sets asks first and says how many;
  discarding a workout asks first too. Only completed sets count toward volume,
  history, and progress — skipped, incomplete, and discarded work never looks
  finished.

Logging and evidence processing run locally; persisted data follows the
[backup and privacy policy](docs/privacy.md). Reviewed capability evidence reads a
strict subset of that history behind the now-enabled reviewed gate: two
distinct `SessionStatus.COMPLETED` sessions for the same exercise ID, with only
qualifying non-warm-up work and explicit `feltManageable == true`. Completion
and stop fields only disqualify invalid observations; they do not create
evidence on their own. Null/false manageable answers, completion alone, RPE,
and RIR do not qualify. RPE/RIR remain stored for logging and are unused by
capability evidence. Progression separately requires explicit manageable feedback
and qualifying RPE or RIR in two comparable completed attempts; missing feedback
never authorizes an increase.

## One-variable progression and one-workout deload

Automatic recommendations explain one proposed change: load +2.5 kg (converted
to the selected unit), one more rep at each end of a bodyweight rep range,
assistance -2.5 kg, or duration +5 seconds. These are versioned product choices,
not physiological thresholds. Exact exercise identity, matching prescriptions,
valid completed work and explicit feedback are required. Otherwise the plan
explains why progression is held. Unknown load and assistance stay unknown.
The old history-only increment remains isolated to manual/disabled defaults.

**Train → Workout options** includes **Request fewer sets**. WallCrawl can also offer fewer sets when a break is
explicitly reported. Before accepting, it previews the held working targets:
one fewer work set per exercise, never below one, for the next automatic workout
only. Any suggested progression increase is paused. Declining or dismissing
does not reduce the workout; acceptance can be cancelled before start.
An accepted choice must be cancelled before requesting another. Choices survive
app restart, profile edits and export/restore, and are consumed
atomically when an automatic workout starts. Manual templates and in-progress
workouts are never rewritten. There is no fatigue diagnosis or scheduled deload.

See the [Package 9 contract](docs/superpowers/specs/2026-09-19-progression-and-deload-design.md)
for comparison rules, policy versions, state precedence, persistence and limits.

<p>
  <img src="art/screenshots/progression-deload-offer-en.png" width="24%" alt="English deload offer showing held reference targets before acceptance" />
  <img src="art/screenshots/progression-deload-accepted-en.png" width="24%" alt="Accepted one-workout choice restored after terminating and relaunching the app" />
  <img src="art/screenshots/progression-deload-declined-es.png" width="24%" alt="Spanish Today after declining and restarting: ordinary ten-set workout retained" />
  <img src="art/screenshots/progression-deload-large-es.png" width="24%" alt="Spanish Today at 1.8 times system font scale, with readable stacked weekly summary and request control" />
</p>

These are actual light-theme Pixel 7 API 36 emulator captures using a test
profile and the bundled accepted catalog. Acceptance and decline were exercised
through the installed app and survived real process termination/relaunch; no
workout was started for these screenshots.

## Architecture

The Android app uses Kotlin, Jetpack Compose, Material 3, Navigation Compose,
Room, Coroutines, Flow/StateFlow, and Gradle Kotlin DSL.

```text
app/                    navigation and dependency container
core/model/             catalog, workout, profile/capability, and analytics domain models
core/database/          Room entities, DAOs, relations, and offline repositories
core/exercise/          catalog, hard filters, and visual-provider boundary
core/ai/                planner, context builder, history analysis, validation
core/progress/          pure progress calculations over completed sessions
core/ui/                theme and reusable Compose components
feature/onboarding/     first-run onboarding and conservative planning defaults
feature/today/          daily recommendation and regeneration
feature/templates/      local custom-workout library and editor
feature/workout/        active workout logging and completion
feature/progress/       history-derived progress UI
feature/program/        optional completion-driven program management
feature/exercises/      searchable/filterable catalog browser
feature/profile/        local goals, equipment, units, and movement preferences
```

Production uses a bundled exercise catalog behind WallCrawl-owned domain
and provider interfaces. Upstream paths are not stored in `Exercise` and are
not visible to feature screens. `ExerciseVisualProvider` owns that integration
boundary, while `InMemoryExerciseCatalog` remains an injectable test fixture.

## Offline exercise catalog

WallCrawl bundles 302 exercises and 906 original SVG frames from the
[pinned source catalog](tools/workout-guide/import-config.json).
[Everkinetic](https://github.com/everkinetic/data) is the original pose-artwork
reference; Bryl Lim contributed additional exercises and animation frames.
WallCrawl's [female and male adaptations](docs/exercise-illustration-variants.md)
add 1,812 SVGs selected automatically from profile gender. The original frames
remain available as a fallback. Full attribution and source history are retained
in the bundled notices and provenance.
The installed app does not use npm, fetch catalog data, or require the upstream
repository.

```text
bundled catalog.json → WorkoutGuideCatalogStore
                     ├→ BundledExerciseCatalog → search and filters
                     └→ WorkoutGuideVisualProvider → SVG frames
                                                ↓
                                     ExerciseIllustration → Compose
```

All catalog facts are browseable and searchable by name, alias, muscle, and
listed equipment. Every bundled exercise can be added to a **manual** template with a
structurally valid prescription appropriate to its catalog type — manual selection
reads no acceptance gate. **Automatic** planning is stricter: only the 182 `AI_ACCEPTED`
records can enter it today; the remaining 120 pending/outside-scope exercises are
excluded from automatic planning entirely (`MISSING_APPROVED_METADATA`), though they
stay browseable and manually selectable. Legacy
`programming` metadata enriches base prescriptions when available; otherwise
WallCrawl uses conservative fallback targets. Its 131 authored entries (117 rep-based and 14 timed strength entries) cover
every muscle group with beginner options throughout. The planner draws its compound slots
from the accepted set, softly demotes accepted work above the profile's experience level via
reviewed `complexity`, and prefers authored programming entries when filling the rest. That
experience-based ranking demotion never removes an otherwise-legal candidate: an accepted
exercise without legacy programming can still appear in a plan with fallback targets and no
coaching note, and a higher-complexity accepted exercise remains selectable when it is the
only fillable option. Reviewed `complexity` also supplies a separate, harder rule on the
automatic path:
`ComplexityTier.ADVANCED` work is temporarily excluded outright while a profile is
any adaptation state, unless a demonstrated progression family or an accepted
`SUPPORTED` regression is available — that is a hard eligibility exclusion, not a soft
ranking demotion, and it applies only to automatic planning.

Timed strength programming now carries difficulty, mechanics, fatigue, coaching,
movement pattern, progression type, equipment, and alternatives without fabricated reps.
`recommendedRepRange` is required for rep-based metadata and must be absent or null
for duration/distance-duration metadata; generated timed records always use explicit
null. The exact 14-entry cohort is derived from the bundled catalog and actual planner
classification, including three moving timed drills. See
[Timed-hold programming](docs/timed-hold-programming.md) for the IDs and contract.
Timed prescriptions still use duration targets; existing rep metadata and per-exercise
prescriptions are unchanged. New timed metadata can affect ranking, equipment filtering,
and coaching. Stretches and pure conditioning still cannot fill strength slots.

A separate optional `reviewedMetadata` block defines categorical input for the
deterministic eligibility gate, which production now enables. An owner-authorized audit
accepted 182 of the 211 authored records as `AI_ACCEPTED`; the remaining 29 stay `DRAFT`.
`AI_ACCEPTED` is an owner-authorized alpha categorical acceptance, recorded with its own
AI provenance (reviewer model, review time, content digest, source references, rationale
and limitations) — it is **not** human approval and **not** a clinical validation or
safety-for-everyone claim. **Zero records are `APPROVED`: no genuine human reviewer has
signed off on any of them.** Reviewed schema version 2 adds `clearedTrainingConstraints`,
which lists explicit joint clearances. Every bundled record currently leaves that field empty. A separate, versioned demand assessment can qualify an individual exercise when it has no conflicting demand for a selected joint. `APPROVED` requires an explicit human-review role,
timestamp, and provenance change; pull-request approval, code review, or a passing test
suite does not change review state. Missing, draft, or otherwise-unaccepted reviewed
metadata never hides an exercise from browsing or manual templates. See
[Reviewed exercise metadata](docs/reviewed-exercise-metadata.md), its
generated [review report](docs/reviewed-exercise-metadata-review.md), the
[eligibility boundary](docs/reviewed-capability-eligibility.md), and the
[human sign-off packet](docs/reviewed-exercise-metadata-human-signoff.md). The
[full-catalog evidence ledger](docs/research/2026-09-07-full-exercise-catalog-review.json)
accounts for all 302 entries, including unresolved proposals and categories excluded
from automatic strength work. The [equipment/profile coverage report](docs/reviewed-catalog-coverage.md)
keeps synthetic prospective results separate from actual approval and identifies
the unresolved band-only push and fixed-anchor gaps.

Equipment requirements are alternatives: a goblet squat resolves with either a
dumbbell or a kettlebell. Where they are stricter than the upstream listing it is
deliberate — a lift that begins with a loaded bar held over the torso requires a
rack, while a lift cleaned from the floor does not, which is why the bench press
demands one and the overhead press does not. Planner-generated workouts still
apply the user's equipment hard filter. A user building a custom workout may
explicitly select any catalog exercise, with an equipment mismatch shown as a
warning rather than silently hiding the exercise.

Upstream muscle names enter the domain through `MuscleVocabulary`, so the
planner, muscle priorities, and weekly volume all share one set of names.
It resolves upstream spellings (`Quads` → `Quadriceps`) and umbrella terms that
name several groups at once: `Posterior Chain` becomes a `Hamstrings` primary
with `Glutes` and `Lower Back` secondary. Primary muscles stay one per upstream
name because weekly set counts credit a set to every primary — expanding them
in place would report one set of lunges as three. `catalog.json` itself is left
byte-identical to what the importer produces, so `--check` still verifies it.

Cardio machines, distance work, and stretches stay browseable and usable in
custom workouts, but are not prescribed as automatic training slots. The test
is whether the movement fits the existing strength classification and carries accepted
reviewed metadata. A kettlebell swing is accepted loaded work for reps that happens to
involve conditioning. The current plank record remains `DRAFT`, so it is browseable and
manually selectable but not automatically planned; treadmills and jump rope remain outside
automatic strength scope.

Custom workout templates are stored locally in Room. Starting a template
creates a frozen active-session snapshot, so later template edits or deletion
do not rewrite workout history. Completed measurements retain their exercise
type and feed the same history and progress pipeline used by planned workouts.
The editor edits every target an exercise's type uses, records the unit a
template's loads are in, and recovers an unsaved draft after a configuration change
or a background process death; a force-stop, removal from Recents, reboot or
uninstall loses it.

Each exercise resolves to three bundled frames that animate in a lightweight
`1 → 2 → 3 → 2` loop using Coil 3 with SVG support. The compact normalized
`catalog.json` derives those paths from validated source slugs and a catalog
visual specification. The exact pinned upstream metadata and per-frame
attribution remain unmodified in `upstream-manifest.json` beside the SVGs.

The importer and pinned-source CI check use Python's standard library and Git.
[`tools/workout-guide/import-config.json`](tools/workout-guide/import-config.json)
owns `sourceRepository` and `sourceCommit`; the workflow reads this configuration
through the helper instead of maintaining another pin. Reproduce the CI check
from the repository root with Python 3, Git, and HTTPS access to public GitHub:

```bash
python3 tools/workout-guide/check_pinned_catalog.py
```

The helper validates configuration before starting Git, fetches the exact commit
into a fresh temporary checkout, verifies its commit and cleanliness, and runs
`import_catalog.py --source <checkout> --check`. It compares the complete committed
`app/src/main/assets/workout-guide/` bundle and
`docs/reviewed-exercise-metadata-review.md` with regenerated output. Success prints
an up-to-date confirmation and exits zero; failures exit nonzero. Checked files
are never rewritten, and temporary checkouts are removed on success or failure.
Upstream is input data only: no dependencies or project code are run, and Git
configuration and credentials are isolated from the calling environment.

Failure diagnostics identify the stage:

- Configuration errors: fix missing or malformed fields in `import-config.json`.
  Automated checkout requires a public `https://github.com/owner/repository` URL
  without credentials, query strings, or fragments, and a full lowercase commit SHA.
- Git/start/timeout errors: check Git availability, temporary-directory permissions,
  public HTTPS connectivity, and whether the configured repository and commit exist.
  Each subprocess has a 180-second timeout; upstream unavailability fails the check.
- Generated bundle or review-report differences: inspect authored
  inputs and committed output, then deliberately regenerate if the input change
  is intended. Do not change the source pin merely to silence drift.

To regenerate, or check an existing local checkout, point the importer at a clean
source checkout at the configured commit:

```bash
python3 tools/workout-guide/import_catalog.py \
  --source /path/to/source-checkout

python3 tools/workout-guide/import_catalog.py \
  --source /path/to/source-checkout \
  --check
```

The import validates the exact commit, source cleanliness, IDs, metadata,
licenses, paths, frame counts, legacy programming overrides, strict reviewed
metadata schema, and reviewed graphs before atomically replacing the generated
Android asset directory. It also regenerates the deterministic human-review
report; `--check` detects catalog or report drift without writing. It copies SVG
only; the PNG counterparts would duplicate the same illustrations without
helping Android's vector rendering path.

The source artwork and WallCrawl's adaptations are CC BY-SA 4.0. The source `LICENSE`,
`LICENSE-ASSETS`, `ATTRIBUTION.md`, full `upstream-manifest.json`, pinned commit,
and WallCrawl notice are preserved under
`app/src/main/assets/workout-guide/`. WallCrawl source code remains covered by
the repository's MIT license; third-party assets retain their own terms.

The license also requires the credit to reach the person using the app, not
only someone reading this repository. **Training Profile → Credits & Licenses**
links to Everkinetic as the original pose reference, credits the additional artwork
and animation frames, and provides the license and bundled notices. Those notices
retain the exact source revision, creator credits, and adaptation history.
Catalog provenance is carried through `CatalogAttribution` rather than discarded
at parse. Source pins, tooling paths, and original notices retain their actual
identifiers so imports and attribution remain reproducible.

## Build and test

Requirements:

- JDK 17 (the project compiles to Java 17 bytecode)
- Android SDK platform 37, which the app compiles against and targets; `minSdk` is 26
  (see the [target SDK 37 record](docs/android-target-sdk-37.md))
- `JAVA_HOME` and `ANDROID_HOME` configured

Gradle, the Android Gradle Plugin, and Kotlin come from the wrapper and the version
catalog, so no local install of those is needed. `connectedDebugAndroidTest` needs a
running emulator or device; it fails with "No compatible devices connected" rather than
skipping when none is attached.

```bash
./gradlew connectedDebugAndroidTest --no-daemon \
  -Pandroid.testInstrumentationRunnerArguments.class=wallcrawl.elopenmike.com.app.BackupPolicyResourceTest
./gradlew testDebugUnitTest lint assembleDebug --no-daemon
./gradlew connectedDebugAndroidTest --no-daemon
git diff --check
python3 -m unittest discover -s tools/workout-guide -p 'test_*.py' -v
python3 tools/workout-guide/check_pinned_catalog.py
python3 -m unittest discover -s tools/release -p 'test_*.py' -v
```

Run the targeted backup guard on a dedicated API 26-30 emulator and an API 31+
emulator; it has been exercised on API 26, 30, 36 and 37. Use `ANDROID_SERIAL=<serial>`
to select a device when more than one is connected. Run the full connected suite
on API 36 and API 37, matching CI. Android 17's SDK packages are versioned `37.0`; its
emulator images need emulator 37.2.11 or newer, and its AVDs need command-line tools 22 or
newer (older `avdmanager` writes `target=android-0`). Do not reset or erase a shared
device for these checks.
For fresh execution evidence, append `--rerun-tasks --no-build-cache` to Gradle
commands and inspect the reports under `app/build/test-results/` and
`app/build/outputs/androidTest-results/`: zero, skipped, or cached tests are not
proof that the guard passed.

`BackupPolicyResourceTest` checks installed flags and the target APK's merged
manifest, follows its XML resource references, and asserts full-domain exclusions
for legacy backup and modern cloud/device transfer. It does not just look for
source text or existing resources. Both XML resources are inspected on either API
branch; this is a packaged-configuration check, not an actual transfer or restore.
The guard has been shown to fail against the original backup-enabled manifest and
against narrowed database exclusions or a missing device-transfer section. See
[verification boundaries](docs/privacy.md#verification-boundary) for what this
does and does not establish.

Changes that add or reword user-visible text also need a Spanish translation: every
resource key, plural quantity, and format argument must match across `values/` and
`values-es/`, and every catalog exercise needs an entry in the translation overlay.
`StringResourceParityTest`, `BundledExerciseLocalizationTest`, and `SafetyCopyTest`
fail the build when they do not, so `testDebugUnitTest` is the check for this.
[Localization](docs/localization.md) describes the workflow.

The Python suites run in CI alongside the Gradle build and cover synthetic importer
and checkout fixtures plus the authored metadata that ships. Pull-request/main CI
also runs **Check catalog against pinned upstream source** before Java/Gradle setup,
using the [pinned-source check above](#offline-exercise-catalog) to detect drift
across the real committed bundle and generated review report.

## Release versioning

Tagged builds derive Android package metadata automatically. The release workflow uses
its monotonically increasing GitHub Actions run number as `versionCode` and the tag
without its leading `v` as `versionName`, then passes both to Gradle. It verifies the
generated APK metadata before publishing. Local builds default to `versionCode` 1 and
`versionName` `0.1.0-dev`; they are not release identifiers.

GitHub numbers runs per workflow. If `.github/workflows/release.yml` is replaced rather
than edited in place, preserve a `versionCode` greater than the latest distributed build
before publishing from the replacement workflow.

GitHub prereleases are currently debug-signed and intentionally require uninstalling
the previous CI build. Supporting in-place upgrades also requires a stable release
signing key; version metadata alone cannot make differently signed APKs compatible.
That uninstall removes local workout/profile data. Export first and restore after
installing the new build: a fresh install is exactly the empty destination a restore
needs. See the [privacy policy](docs/privacy.md#restore-prerequisites).

### Google Play bundle

Each tag also builds `bundleRelease` signed with the Play upload key and attaches the
`.aab` to the workflow run as the `wallcrawl-<tag>-play-bundle` artifact; upload that file
in the Play Console. Play App Signing holds the app-signing key, so a lost upload key can
be reset there. The workflow fails if these repository secrets are missing:

| Secret | Value |
| --- | --- |
| `WALLCRAWL_UPLOAD_KEYSTORE_BASE64` | `base64 -i <upload-key>.jks` |
| `WALLCRAWL_UPLOAD_STORE_PASSWORD` | keystore password |
| `WALLCRAWL_UPLOAD_KEY_ALIAS` | key alias |
| `WALLCRAWL_UPLOAD_KEY_PASSWORD` | key password |

Locally, put `wallcrawlUploadStoreFile`, `wallcrawlUploadStorePassword`,
`wallcrawlUploadKeyAlias` and `wallcrawlUploadKeyPassword` in `~/.gradle/gradle.properties`
and run `./gradlew bundleRelease -Pwallcrawl.versionCode=<n> -Pwallcrawl.versionName=<name>`.
Without them the release build is unsigned and Play rejects it. `art/playstore-icon-512.png`
is the full-bleed store icon; Play applies its own corner mask.

The unit suite covers catalog filtering, context construction, capability
normalization and persistence, onboarding/Profile drafts, planner invariance,
bounded history
analysis, planner constraints and type-aware prescriptions, split selection and
its failure reasons, whether a session's advertised focus is one its exercises
actually train, the muscle vocabulary and the shipped catalog's conformance
to it, generated-workout and whole-program validation, template validation, atomic
persistence boundaries, progress and personal-record calculations, attribution loading,
Today state, duration calculation, and visual-provider mapping. The 23-persona planner
corpus runs inside it, reconstructing the reviewed-enabled personas' training weeks with the
shipped weekly ledger and validating the complete proposal behind every successful persona.
Android instrumentation also validates every supported database migration chain through
schema 16 without destructive fallback, guidance persistence, the atomic start of a session
with its validation record, the weekly-ledger DAO/repository,
capability-control semantics, template/session snapshot behavior, and the local-data archive:
its round trip from app-written state across supported format versions 1–6, every rejection
path for untrusted documents, transactional restore and deletion, and the destructive
confirmation at a large font scale. It parses the
packaged 302-exercise catalog and opens every one of its 906 SVG paths. Pull-request CI runs
this connected suite on an API 37 emulator plus its `wallcrawl.elopenmike.com.app` package on an
API 26 (`minSdk`) emulator, pushes to `main` run the API 36 regression baseline, and manual
`workflow_dispatch` as well as tagged-release publication run all three; a tag cannot publish its
prerelease unless every instrumentation run succeeds.

`WorkoutHistoryRepositoryTest` exercises coherent Room reads, all measurement shapes,
historical boundaries and more than 500 later/unrelated sessions. History ViewModel,
presentation and Compose tests cover retry/missing/status states, stored reasons and
narrow large-text layouts. `WorkoutHistoryNavigationTest` drives the real graph and
Room-backed repositories, including saved-state recreation, deletion/restore, encoded
IDs, older pages and the existing completion Done flow, and the Over time drill-down.
Its explicit `captureHistoryScreenshots=true` argument captures the history images above
and `progress-analytics-en`, `-week-en` and `-performance-es` into the app's
`history-screenshots` external files directory. To refresh the four **Lifts** screenshots,
run `progressChartDisplaysRecordedWorkingSets` with that flag and each combination of
`progressChartLocale=en|es` and `progressChartTheme=dark|light`. Gradle's connected task uninstalls the app
afterwards, so capture with `installDebug installDebugAndroidTest` and `adb shell am instrument`.
Its `seedHistoryDemo=true` argument additionally restores disposable logs into a **fresh,
dedicated test installation only** for installed-app lifecycle checks.
`ProgressAnalyticsCalculatorTest`, `ProgressAnalyticsViewModelTest`,
`ProgressAnalyticsRepositoryTest` and `ProgressAnalyticsCardTest` cover the Over time
formulas, saved state and stale reads, real Room bounds and no-write reads, and accessible
UI states.

`MultiWeekProgramPolicyTest`, `MultiWeekProgramPlanningTest` and
`MultiWeekProgramProductionReplayTest` cover lifecycle, freshness, actual bundled-catalog
replays and calendar-dose separation. `ProgramPersistenceTest`, `Migration14To15Test`,
`LocalDataArchiveProgramTest` and `LocalDataProgramBackupRepositoryTest` cover atomic writes,
frozen membership, archive compatibility and deletion/restore. `ProgramViewModelTest`,
`TodayProductionLifecycleTest`, `ProgramNavigationTest`, `ProgramAccessibilityTest` and
`ProgressScreenTest` cover errors/retry, saved state, real navigation and narrow large text.
Installed-app checks exercised background process death and the Profile language picker;
Spanish native-dialog evidence used physical emulator settings of 320 dp and font scale 1.8.
These checks do not certify physical-device behavior or manual TalkBack use.

## Product and engineering principles

- Core workout planning and tracking should work offline without an account.
- A fresh install must complete explicit onboarding before it can reach
  automatic planning; nothing about equipment, experience, or gym access is
  assumed on its behalf.
- Deterministic rules choose workouts from the eligible exercise set created
  from equipment, exclusions, and hard limitations.
- Generated recommendations are structured and validated before display and again
  before starting a session.
- A weighted exercise starts from recent working sets for that exercise, an
  explicitly confirmed load, or its last recorded working weight from an older
  workout. On first use, the lifter chooses a weight inline using today’s reps and
  effort. Save available dumbbell weights under Profile → Equipment to see rack
  choices for eligible lifts. When a comparable lift is available, its logged
  weight and reps appear for reference. Logging fills in the next unprescribed work set.
- Recommendation and performed values are both retained for future progression.
- Each session retains its weight unit; mixed-unit history is converted only for
  planner and analytics calculations, never silently relabeled.
- Profile experience softly ranks otherwise-comparable automatic candidates; it
  is not a permanent legality gate. The disabled legacy path reads
  `programming.difficulty`. The reviewed-enabled production path reads only accepted
  `reviewedMetadata.complexity` — `APPROVED` or owner-authorized `AI_ACCEPTED` — never
  draft or otherwise-unaccepted metadata.
- Analytics are derived from completed local sessions, not sample metrics.
- Movement-capability values drive the reviewed automatic path's hard eligibility, soft
  preferences, evidence-backed soft-capability penalty suppression, and relevant
  limited-capability effort guidance, which production now runs against the audited
  `AI_ACCEPTED` cohort. Owner-authorized AI acceptance is not genuine human review; that
  remains a separate, still-outstanding gate. They affect today's production filtering,
  ranking, dose, effort, and rest guidance for every accepted exercise. Directed substitution
  authorizations are retained and validated for future substitution functionality; they do
  not yet drive an in-session substitution flow.
- Database migrations must preserve user history; destructive migration fallback
  is intentionally disabled.

## Roadmap

Current status, dependency order, and upcoming work live in the
[WallCrawl roadmap](ROADMAP.md). Detailed design and implementation records remain under
[`docs/superpowers/`](docs/superpowers/) for historical context; superseded model
proposals are not active implementation plans.

### Profile gender and exercise artwork

Choose optional gender from the dropdown in onboarding or Profile. Onboarding keeps
name and gender together in one card; the menu marks the current choice and
closes after selection. Exercise artwork follows that
single profile setting: female artwork for Woman, male artwork for the other
options. Exercise screens have no separate gender or illustration selector.
Both artwork sets cover 331 exercises, including 29 WallCrawl additions.
Both profiles use the original offline artwork. Playback aligns the frames before
blending between poses. Holds, static stretches and the numbered sequence chart stay still.

<p align="center">
  <img src="art/screenshots/onboarding-gender-dropdown.png" width="32%" alt="Onboarding with codename and the optional gender dropdown grouped in one card" />
  <img src="art/screenshots/onboarding-gender-menu.png" width="32%" alt="Gender dropdown expanded with all four choices and a checkmark beside Prefer not to say" />
</p>

See [artwork packaging, provenance, and known limitations](docs/exercise-illustration-variants.md).

### Condition-aware planning

Open **Library → Condition reference** to browse 50 conditions, 196 citation records and their 187 distinct sources. Eight pages also offer related reading from the merged search. The reference supports English and Spanish search. Each source links to the illustrated movements that match its study description.

The exercise catalog includes 29 neutral WallCrawl additions with both illustration variants. Eight reported conditions, including piriformis syndrome, can guide exercise selection in **Profile and settings → Movement and restrictions**. All 50 reference conditions await qualified clinical review for therapeutic prescriptions. [Artwork and PNG masters](docs/art/condition-exercises.md) · [Workout generation and verification](docs/condition-aware-workouts.md)
