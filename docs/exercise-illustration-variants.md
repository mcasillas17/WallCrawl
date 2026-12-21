# Exercise illustration variants

The historical WallCrawl bundle has 906 female and 906 male SVGs, covering the same 302 exercises as
the [pinned source catalog](../tools/workout-guide/import-config.json). Each is a byte-for-byte copy of the selected
SVG selected by the ledgers in `art/pilots/female-exercises/catalog` or
`male-catalog`, including the retained animation-correction batches.

In onboarding and Profile, the gender dropdown is optional: Prefer not to say, Woman, Man, or
Nonbinary. This is the only setting that selects artwork: Woman uses the female
set; the other options use the male set. There is no separate illustration override
and no gender control on exercise-image views. Existing users keep unspecified
gender and see male artwork.

The closed field shows the current choice; opening it marks that choice with a
checkmark. Selecting an option closes the menu. Dismissing it leaves the selection
unchanged. In onboarding it sits on the first screen, below session length, so the
first workout already shows the chosen artwork.

These component captures show the shared dropdown in English dark mode and Spanish
light mode with enlarged text (1.6x), using a disposable test profile:

| English, dark | Spanish, light, enlarged text |
| --- | --- |
| ![English gender dropdown with Woman selected](../art/screenshots/gender-dropdown-en.png) | ![Spanish gender dropdown with Mujer selected and enlarged text](../art/screenshots/gender-dropdown-es.png) |

Gender is persisted locally in Room and user-requested backups. It does not
participate in exercise eligibility, loads, prescriptions, or workout selection.
Profile changes still advance the existing profile revision.

Train uses the first frame of the first prescribed exercise for the workout poster.
It uses the profile's illustration variant, then tries the original artwork if the
variant is unavailable. If both are unavailable, the title uses the available width.

The active workout uses `ExerciseIllustration` for inline and full-screen demonstrations.
Both profile sets cover all 331 exercises. Playback uses the same original illustrations
as the exercise picker. Moving sequences preload their frames, hold each pose for
670 ms and blend into the next one over 180 ms. Holds and the numbered sequence
chart use one frame. Reduced motion and thumbnails use the first selected pose.
Switching profiles restarts playback.

The following historical integration captures show the shared component after
changing the profile gender in the test harness. Both show the earlier squat artwork.

| Female artwork | Male artwork |
| --- | --- |
| ![Female squat frame](../art/pilots/female-exercises/integration/previews/pr-illustration-female-en.png) | ![Male squat frame](../art/pilots/female-exercises/integration/previews/pr-illustration-male-en.png) |

## Playback alignment

[Playback placements](../app/src/main/assets/exercise-playback.json) are keyed
by the resolved asset directory. Each array selects one-based source frame numbers
in playback order. Optional `scale` resizes about the artwork center, `x` and `y`
translate in fractions of the fitted square, and `opacity` tones down unusually
heavy strokes. Missing entries use the source sequence unmodified. Thumbnails
and posters use the same first placement as the demonstration. The PNG masters
and their packaged SVGs stay unchanged.

The review covered the 331 exercises in each profile set and 302 distinct original
sequences. The other 29 exercises reuse male artwork as their fallback. For new
art, compare adjacent poses and the return leg. Match stationary contacts such
as shoes, bench feet or a pull-up bar. Keep the same camera framing through
the repetition, including intentional travel. Avoid centering the moving silhouette
in each pose. Allow enough room for every pose in the sequence.

Run the offline check from the repository root with the pinned authoring dependencies.

```sh
npm ci --prefix tools/workout-guide/authoring --ignore-scripts
node tools/workout-guide/audit_exercise_playback.mjs > /tmp/wallcrawl-playback.csv
```

The check decodes every source SVG at 512 × 512, validates placement ranges
and rejects new clipping. It measures vertical spread for fixed floor contacts
and horizontal spread for a subset with a planted stance. Blank measurements
mean that the landmark check does not apply. For both profile sets, the audit
also isolates the supporting toe in Walking Lunge, the planted palm in Fire
Hydrant and Banded Fire Hydrant, the foot in Glute Bridge and the support
base in the original Seal Jack drawing. Each of those contacts must stay
within one pixel on both axes. A passing bounds check cannot
establish that the drawing depicts the exercise correctly.

### Artwork that needs another pass

- The female and original ab-wheel sequences switch between different equipment
  and positions. The original hack squat changes machines. These three sequences
  show the consistent middle pose until matching drawings are available.
- Two-pose loops skip a duplicate or an incompatible drawing, including the
  reversed male leg curl and the nearly transparent original Pallof press.
  The CSV lists the source frame numbers in playback order.
- Seal Jack shows parallel bars in all three sets. The female Walking Lunge
  barely changes stance. Alignment can keep the front foot planted, but it cannot
  correct the movement depicted in the source drawings.

## Packaging

Packaging requires the retained production workspace at
`art/pilots/female-exercises/`, including its selected SVGs and ledgers. The large
masters, source rasters, and generation histories are kept there locally; they are
not included in the integration commit or APK. A normal clone contains the complete
app-ready SVG bundle and its distribution provenance and can build without that
workspace. With the production workspace available, run from the repository root:

```sh
python3 tools/workout-guide/package_illustrations.py
python3 tools/workout-guide/package_illustrations.py --check
```

The packager validates the source pin, complete exercise/frame coverage, selected
SVG hashes, 512×512 viewboxes, and path-only SVG content before writing anything.
It copies only SVGs and distribution metadata to
`app/src/main/assets/exercise-illustrations/`. It does not generate images, retrace
assets, run the upstream importer, modify source artwork, or overwrite the pinned
`workout-guide` bundle. It stops on unexpected stale SVGs rather than deleting them.
After the September 9 correction pass, the two SVG sets total 54,413,948
uncompressed bytes. This is the asset total, not the compressed APK size.

The compact `index.json` is the runtime lookup. `provenance.json` records selected
hashes, source paths and attribution, pilot-ledger locations, changes, and review
status. Masters, PNGs, discarded drafts, prompts, and full generation histories
remain in the local pilot directory and are not packaged in the APK. Later corrections
are promoted by rerunning the packager after the selected pilot ledgers are updated.

## Review and licensing

At integration, all frames were produced and individually reviewed by AI. Nine
female pilot frames were user-approved. The September 9 correction pass resolves
the 50 previously held male sequences to AI-reviewed selections: 138 app SVGs
changed and 12 existing endpoints were retained. That pass produced AI animation
review records for all 302 male sequences. The later playback alignment audit
covered both sets separately and did not change the production review ledgers.
[Playback previews and per-sequence notes](../art/pilots/female-exercises/animation-corrections-20260909/review/README.md)
document the changes and remaining contour, alignment and phase-spacing variations.
Those notes refer to the historical frame sets. The compact drawings use simplified
projections of joints and equipment and have no qualified movement-expert sign-off.

[Everkinetic](https://github.com/everkinetic/data) is the original pose-artwork
reference. The source catalog also includes additional exercises and animation
frames by [Bryl Lim](https://bryllim.com). Both WallCrawl sets adapt that catalog
at its pinned revision; they are not all direct adaptations of Everkinetic originals.
CC BY-SA 4.0 applies to the artwork and adaptations. Attribution, original-source
URLs, changes, and license text remain bundled and are surfaced through Credits.
The application's MIT license does not relicense the artwork.

The [adaptation notice](../app/src/main/assets/exercise-illustrations/NOTICE.md)
and [original attribution](../app/src/main/assets/exercise-illustrations/ATTRIBUTION.md)
retain the complete source chain. Source pins, immutable source copies, generation
provenance, and historical review records keep their actual project names and paths;
presenting Everkinetic as the artwork reference does not rewrite that history.

## Persistence compatibility

Room migration 12 → 13 preserves existing data and defaults gender to UNSPECIFIED.
The initial integration preview also stored an `illustrationPreference` field. Its
column and archive representation are retained solely for compatibility with that
preview; there is no setter in the UI or repository, and artwork selection ignores
it. Archive format 3 round-trips those legacy values without changing their checksums.
Formats 1 and 2 remain readable with their original canonical checksums and receive
unspecified gender. Newer unknown archive versions are rejected.

## Neutral research catalog additions

The 29 WallCrawl exercises add 174 slots across the two variants, yielding 331 illustrated exercises and 1,986 variant SVGs. Holds use the first available pose except for Bear Plank, which uses the third pose to show both knees under the hips. The tendon-glide sequence displays its complete numbered chart in every slot. The PNG masters, prompts and execution references are in the [artwork index](art/condition-exercises.md).
