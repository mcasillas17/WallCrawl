# Privacy and backup

## Policy

WallCrawl operates offline without an account. Profile and movement-capability
answers, preferences, user-controlled deload choices, optional program enrollment and
frozen session memberships, templates, active/completed workouts, logged set feedback,
and the reconstructable weekly-ledger cache are stored locally in Room. The
catalog and exercise artwork are bundled with the app. The current application
has no cloud-sync service, analytics upload, `INTERNET` permission, or Wear
integration. Optional Health Connect workout export, the offline home screen
widget, and local-only workout reminders are strictly opt-in and never required
for core training.
Workout recommendations are computed by local rules, without model downloads or
runtime model calls. The bundled catalog's `AI_ACCEPTED` metadata
(see [reviewed exercise metadata](reviewed-exercise-metadata.md)) was produced by an
offline, one-time authoring and acceptance process before this build was assembled;
running the app never calls an AI model, uploads profile or workout data for review,
or re-runs that acceptance at runtime.

The condition reference bundles its bibliography and study notes for offline reading.
Search terms and the selected condition are local screen state. Tapping **Open
publication** passes the selected paper’s HTTPS address to the device’s browser.

**Implicit Android backup stays disabled.** The application sets
`android:allowBackup="false"` and explicitly excludes all documented app-data
domains from legacy full backup and modern cloud backup and device-to-device
(D2D) transfer. There is no custom backup agent. Recovery is user-driven
instead: WallCrawl writes an archive only when you ask it to, to a file you
choose, and it adds no upload, sync, or background transfer of any kind.

## Export, restore, and deletion

Three controls put the local data in your hands. They live on the **Training
Profile** screen; restore is also offered on the first onboarding step so a fresh
install can use it without first building a profile it would discard.

### What an export contains

One JSON file, written where you choose:

- the profile: codename, goals, experience, units, schedule, equipment,
  constraints, muscle priorities, confirmed starting loads, movement-capability
  answers, theme, and optional self-described gender (plus legacy illustration-preference
  data from the initial integration preview, if present);
- every saved template with its exercises and prescriptions;
- every workout session — completed, cancelled, and one in progress — with its
  planned targets, performed values, unit, effort feedback, timestamps, stop
  reasons, and status.

It also contains, for each session started from an automatic recommendation, the
validation record described below, plus the latest deload choice and handled
return-offer key. It includes the latest optional program enrollment and each recorded
program membership (run, configuration, position, objective and policy versions).
Offers and comparison evidence are reconstructed; no mutable
training-history counter is exported.

It does **not** contain the bundled catalog or artwork, which ship with the app,
or the weekly-ledger cache, which is derived (see
[deriving the ledger](weekly-dose-ledger.md)).

**An export is readable personal information.** Training history, physical
capability answers, and body-adjacent preferences are in clear text. Anyone who
opens the file can read them. Choose the destination deliberately: Android's
document picker can offer cloud-backed providers as well as local storage, and
WallCrawl cannot tell which one you picked. The app itself never uploads
anything.

The archive records a SHA-256 checksum. It detects corruption and accidental
modification. It is **not encryption and not proof of authenticity**: the file is
not protected from being read, and anyone who edits it can recompute the
checksum. Every archive is validated as untrusted input when it is read back.

### What a validated recommendation records

A session started from an automatic recommendation also stores how that recommendation was
decided: the validator, duration-estimator, catalog, review-policy, training-policy,
ledger, and program-state versions, the adaptation state, the ISO week and time zone it was
accounted against, the profile revision, a digest of the generation inputs, ordered reason
codes, and per muscle the completed, proposed, and configured allowance set counts.
Package 9 adds bounded progression policy/reason/axis, source-session identifiers,
target-continuity digests and accepted deload identity/source/revision. These
explain a decision without duplicating its measurements.

It holds **no** name, note, load, repetition count, effort value, body measurement, or free
text, and it does not repeat the plan itself — the session's own exercises already hold
that. The digest is built only from values a training decision can read (profile identity
and revision, completed-workout count, candidates, catalog/policies, week/zone,
bounded outcomes and feedback, target continuity, working-load sources and deload
decisions). The hash is a freshness check, not anonymization or a security control.

Sessions started from a manual template, and every session recorded before this existed,
simply have no record. Nothing fabricates one.

### Reading completed workouts

Progress cards, full-history pages and read-only detail expose records already on
this device. Detail reads the session, sets, recommendation and comparisons
coherently in one Room transaction; it never edits or re-plans a workout, logs
another set, consumes a deload choice, bootstraps a profile or rebuilds a ledger
cache. Package 12 adds optional frozen program membership, with no analytics collection,
account or network path. Package 14's **Over time** card computes its charts on the device
from the same local history. It writes nothing, not even the ledger cache. Its saved state
holds only the four filter choices, which week is expanded and how many rows are shown,
never history or chart values. It sends no telemetry and makes no
network or model call. Package 15 adds the weight unit a template's loads are in.
Current storage uses Room 21 and archive version 11.

The repository's [Room schema JSON](room-schemas.md) is separate build evidence: table
definitions and compiler metadata, with no user records. It is not a user-data archive,
is not included in the application APK, and is never offered by export or restore.

Historical title/rationale, notes and measurements are shown as stored. Current
profile, template or catalog programming cannot fill missing historical facts.
Unknown decision versions remain opaque, malformed known records surface an error,
and a manual/older session's missing recommendation is an expected unavailable
state. Deletion removes the complete related projection and returns protected
screens to onboarding; a fresh-start restore cannot revive an obsolete detail
back stack. The existing export and deletion boundaries below still apply.

A program membership is read from the historical session, not today's enrollment.
Restart or replacement preserves completed old-run facts. Older/manual sessions have
no invented membership. The membership digest checks consistency in both directions;
it cannot recreate historical profile or catalog inputs that were never stored.

### Archive compatibility

The archive format has its own version, separate from the Room schema version. This
build **writes version 11** and **reads versions 1 through 11**. The schema version, app
version, creation time, and the bundled catalog commit are recorded as provenance only;
they never decide whether a file can be restored.

Version 9 includes the optional dumbbell rack in profile exports. Its weights and original unit stay on device and are removed with the rest of the profile by Delete all data. Older archives restore with the rack unset.

Version 2 added the validation record described above. A version 1 file — the only kind
earlier builds ever wrote — restores exactly as it always did and simply carries none.
Each version is read strictly: a file claiming version 1 while using a version 2 field is
refused rather than quietly upgraded.

Version 3 stores optional gender and preserves the first integration preview's legacy
illustration-preference field. Both stay on-device, are included in user-requested
exports, and are removed by Delete all data. Only gender selects artwork; the legacy
field has no effect. No training decision reads either field. Versions 1 and 2 keep
their original checksums and restore with unspecified gender. Version 3 validates
both fields to preserve compatibility with exports from the initial preview.

Version 4 adds the owned deload preferences. Earlier archives retain their
original checksums and restore without an invented acceptance or decline.
Known progression provenance must reference archived source sessions and an
exercise in its recommendation's session. Unknown future reason versions remain
opaque; malformed known groups are refused.

Version 5 adds program enrollment, frozen associations and their recommendation
digests. Formats 1–4 keep their exact checksums and restore without inventing a
program or backfilling history. Both sides validate coherent run progress, active
reservation and membership/digest agreement. Missing or extra associations are errors.
Unsupported program policies stay opaque in local history; this build refuses their
export/restore rather than writing a partial archive. Export validates before opening
the selected destination, so this refusal cannot truncate a file there. With no active
workout, explicit program replacement is available for structurally valid unsupported
state; active logging and Cancel remain available while unsupported Finish is refused.

Version 6 records the weight unit a template's loads are in, when the template has
one. It is the same kind of training data the template already held, stays on-device,
is exported only when the user asks, and is removed by Delete all data. Earlier
archives keep their checksums and restore their templates with no unit. Unsaved
template-editor drafts are never written to the database, a file, or an archive.

Two builds used version 7. One saved reported condition IDs, the role of a session
exercise and an optional hold on each repetition. The other saved selected answers,
frozen session context, prescription purpose, recommendation bindings, unresolved
restrictions and pending reassessments. Version 8 preserves either history. A reported
ID carries no answers or clearance. Historical mobility stays supportive and earns
no strength credit. Both the recorded repetitions and the prescribed hold are retained.
Each version 7 document must use one consistent format and match its original checksum.

A file written by a newer WallCrawl is still refused with a message saying so, rather than
partially understood — a future format may attach meaning to fields this build would drop.

Equipment confirmations use canonical strings in the existing profile list, not
new archive fields. Old profiles and supported version 1/2 archives without the
[fixed-anchor selections](band-anchor-equipment.md) remain unconfirmed; restoring
never infers anchors from a band, wall, doorway, chair or former Full gym inventory.
New selections round-trip unchanged. Unknown equipment strings are preserved,
not remapped to broader categories. This does not make older clients understand
new strings or enforce the new anchor eligibility rules; an older client's
profile validation may also reject them. Archive format compatibility is not
forward behavioral compatibility.

Because a validation record cannot be rebuilt from history the way the weekly-ledger cache
can, it is exported and restored with the session it belongs to instead of being dropped.
Since records now supply progression continuity, an unreadable stored record
fails planning/export rather than being silently omitted. An export failure is
reported before opening its destination.

### Restore prerequisites

**Restore needs a fresh start**: no workouts, no templates, and onboarding not
completed, and no deload-choice, program-enrollment or program-association row. There is no merge and no replace, so restoring can never overwrite
data you still have. The profile row an app creates for itself before onboarding
finishes does not count as your data and is replaced.

The supported recovery route is therefore explicit, and in this order:

1. **Export** to a file you keep.
2. **Delete all local data**, or reinstall.
3. **Restore** from the file.

A workout in progress is part of the archive and comes back as it was; it is
never silently dropped. An archive claiming more than one active workout is
refused.

Everything is checked before anything is written: the format version, the
checksum, every type, enum, numeric bound and length, duplicate or blank
identifiers, references between sessions, exercises and sets, resource limits,
and the same domain rules the app enforces when it saves its own data. The
restore itself runs in one transaction that rechecks eligibility from inside, so
a refused, failed, or cancelled restore leaves the device exactly as it was —
never half a history. Archived measurements and identifiers are restored as
recorded: a session keeps the unit it was logged in, and an exercise the catalog
no longer contains keeps its identifier rather than being remapped.

### What deletion does and does not reach

Deleting all local data asks for explicit confirmation, naming what is lost —
including a workout in progress — and then removes the profile and preferences,
movement answers, templates, every session with its exercises and sets, every
validation record, deload preferences, program enrollment and associations, and the
derived weekly-ledger cache. The app returns to
first-run onboarding.

It does **not** touch:

- files you already exported, wherever you saved them;
- copies you or a provider made elsewhere, including anything a cloud-backed
  destination synchronised;
- records previously written to Health Connect, unless you explicitly choose to
  delete WallCrawl-exported Health Connect records first (or remove them via
  Profile → Health Connect export);
- backups a previous version of Android or an OEM tool may still hold
  (see [platform limitations](#platform-limitations-and-old-backups));
- the bundled exercise catalog and artwork, which are application assets;
- the app language, which is an Android per-app language setting rather than app
  data, so fresh onboarding after deletion opens in the language already chosen.

Deleting local data is not a claim of remote erasure.

## Optional Health Connect export, home widget, and local reminders

### Opt-in Health Connect export

Health Connect export is **off by default** and never required for core workouts.

- **Minimum permission:** WallCrawl declares only
  `android.permission.health.WRITE_EXERCISE` (`ExerciseSessionRecord` write
  access). It declares no Health Connect read permissions, never reads external
  health data, and never imports Health Connect sessions into WallCrawl history.
  Room remains authoritative.
- **Data written (and omitted):** When opted in, each completed workout is
  mapped to an `ExerciseSessionRecord` (`EXERCISE_TYPE_STRENGTH_TRAINING`) using
  a deterministic `clientRecordId` (`wallcrawl-session-<sessionId>`) for
  idempotent writes and retries. Only the workout title, session start/end
  timestamps with time-zone offsets, and non-overlapping `ExerciseSegment`
  entries derived from persisted completed-set timestamps are exported. Older
  sessions whose sets have null completion timestamps export with empty segments
  rather than fabricated times. Free-text workout notes, planner rationale,
  movement-capability answers, and condition selections/context are **never**
  written to Health Connect. Calories, heart rate, GPS routes, and loads/RPE are
  not synthesized or exported.
- **Failure isolation:** Provider absence, missing/revoked permission, or write
  errors never block, delay, or roll back a completed local workout; failed
  attempts record a retryable local row in Room's `health_connect_exports` table.
- **Disabling vs. deleting:** Turning export off stops future writes without
  deleting records already in Health Connect or clearing local export IDs. A
  separate explicit control in **Profile → Health Connect export** deletes
  WallCrawl-exported records from Health Connect **before** clearing local
  export IDs. **Delete all local data** also detects tracked external records
  and offers explicit external deletion first; if revoked permission or provider
  unavailability prevents cleanup, deletion stops before removing local export
  IDs and reports the failure honestly.
- **Device-local scope:** The Health Connect toggle (`health_connect_prefs`)
  and `health_connect_exports` tracking rows stay device-local, are excluded
  from Android cloud backup/device transfer, and are deliberately omitted from
  portable JSON archives (so restoring an archive on another device never
  silently enables export).
- **Play declaration note:** Distribution on Google Play with
  `WRITE_EXERCISE` requires completing Play Console's Health Apps declaration
  and linking the privacy policy served by
  `HealthConnectPrivacyRationaleActivity` (registered for both
  `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` and Android 14+
  `android.intent.action.VIEW_PERMISSION_USAGE`).

### Offline home screen widget

WallCrawl provides an optional Jetpack Glance home screen widget that reads
weekly progress (`completedThisWeek / daysPerWeek`), current week streak, and
active workout status directly from the local Room database with zero network
calls. Tapping its action launches WallCrawl directly to resume an active
workout or start today's validated workout on the Today screen.

### Optional local-only workout reminders

Workout reminders are **off by default** and scheduled strictly on-device with
AndroidX WorkManager (no network constraints, no cloud push, no exact-alarm
permission). `POST_NOTIFICATIONS` is requested on Android 13+ only when the user
opts in; denying notifications leaves reminders off and never affects core
workouts. Reminders are automatically skipped on days where a workout was
already completed or while a workout is active. Reminder settings
(`workout_reminders_prefs`) are device-local, excluded from Android backups, not
exported into JSON archives, and cleared along with pending WorkManager jobs by
Delete all local data.

## Storage and configuration

`WallCrawlDatabase.getInstance()` uses the application context and the
credential-protected `databases/wallcrawl.db` location. The database includes the
profile/capabilities, templates, workout history, set outcomes, and derived ledger
cache. Its SQLite journal/WAL/SHM sidecars are in the same database domain.
The policy excludes the entire directory, not a guessed filename or selected
tables.

The app language is not stored here. Android 13 and later keep the per-app language in
the system, where it is the same value the system Settings screen shows and is outside the
app's data entirely; below that, AndroidX's `autoStoreLocales` service persists it in the
app's SharedPreferences, which the `sharedpref` and `device_sharedpref` exclusions below
already cover. Either way it is device-local: it is not in the profile, not in Room, and
not in the export archive, so an archive exported under one language restores unchanged
under the other. See [Localization](localization.md).

The Today screen's chosen source (Today's workout or Program session) and the variation
it is showing are also kept in SharedPreferences (a file named `today`), so reopening the
app shows the same proposal. They hold no profile, history or condition data, are not in
the export archive, are covered by the same backup exclusions, and are cleared by Delete
all local data and by a restore.

| Android branch | Manifest attribute | Resource and exclusions |
| --- | --- | --- |
| API 26-30 | `android:fullBackupContent` | `res/xml/backup_rules.xml`: `<full-backup-content>` excludes all nine domains |
| API 31+ (current target is 37) | `android:dataExtractionRules` | `res/xml/data_extraction_rules.xml`: separate `<cloud-backup>` and `<device-transfer>` sections each exclude all nine domains |
| All supported versions | `android:allowBackup="false"` | Opts out of Android backup/restore participation, subject to the OEM D2D caveat below |

Every exclusion uses `path="."`: all files and recursive subdirectories within
that domain. The domains are `root`, `file`, `database`, `sharedpref`, `external`,
`device_root`, `device_file`, `device_database`, and `device_sharedpref`. The
additional domains cover app-private files/preferences, app-specific external
files, and device-protected storage even though current application-owned
persistence is in Room. Android already excludes cache, code-cache, and no-backup
directories. This policy is not a claim about arbitrary shared/public files.

For an app targeting API 31+, Android 12+ uses the modern rules instead of the
legacy configuration. Keeping both covers older supported devices. Neither an
empty rules file nor an absent transfer section means "exclude everything":
the explicit domain exclusions are intentional defense in depth alongside the
manifest opt-out.

```text
WallCrawl screens / local planner and progress
                  |
                  v
       Local Room database + SQLite sidecars
       (profile, templates, history, ledger cache)
                  |
                  X  app configuration excludes implicit app-data copies
                  |
       Android cloud backup / device-to-device transfer

The X describes the configured boundary, not universal OEM enforcement.
Previously retained backups are outside this change's control.
```

The only path data takes out of, or back into, the app is one you start:

```text
        Training Profile                     first run / after deletion
    ┌────────────────────────┐              ┌────────────────────────┐
    │ Export my data         │              │ Restore from a file    │
    │ Restore from a file    │              └───────────┬────────────┘
    │ Delete all local data  │                          │
    └───┬──────────┬─────────┘                          │
        │          │                                    │
   export│    delete│                             restore│
        v          v                                    v
  ┌───────────┐  ┌──────────────────┐        ┌────────────────────┐
  │ one JSON  │  │ profile, templates│       │ validate every     │
  │ archive,  │  │ sessions, sets,   │       │ field, then one    │
  │ checksum  │  │ ledger cache      │       │ transaction, or    │
  │ + version │  │ all removed       │       │ nothing at all     │
  └─────┬─────┘  └────────┬──────────┘       └─────────┬──────────┘
        │                 │                            │
        v                 v                            v
  document you      fresh onboarding          empty destination only
  chose (may be     (bundled catalog          (no merge, no overwrite)
  cloud-backed)      and artwork stay)

Nothing here runs in the background, and nothing uploads on its own.
```

## Persistence, upgrades, and recovery

The backup policy changes no local database path, schema, migration, or ordinary
read/write behavior. Saved data still survives app restarts. A compatible
in-place upgrade with the same application ID and signing identity retains that
data through the existing non-destructive Room migrations.

Uninstalling WallCrawl or clearing its app storage removes local app data.
**Export first if you want to keep it.** Do not count on Android cloud restore
or device migration: neither is enabled, and an uninstall without an export
loses the history for good. Current debug prereleases can require an uninstall
because signing keys differ; see
[release versioning](../README.md#release-versioning) — exporting before that
uninstall, and restoring afterwards, is the supported way through it.

Recovery after device loss or replacement depends entirely on whether you
exported a file first and kept it somewhere you can still reach. WallCrawl has
no copy of your data and cannot produce one after the fact: an export you never
took cannot be recovered, and neither can one saved only on the device that is
gone. There is still no automatic backup, and enabling one remains a separate
decision.

## Platform limitations and old backups

Android's documentation warns that, for apps targeting Android 12 or higher,
some manufacturers permit device-to-device migration even when `allowBackup`
is false. The modern device-transfer exclusions express WallCrawl's policy to
transports that honor those rules; they are **not a universal guarantee about
every OEM migration tool**, privileged/debug access, rooted devices, or future
platform behavior. The application itself provides no transfer service.

Android 16 QPR2 (API 36.1) also supports opt-in cross-platform transfer.
WallCrawl does not declare `<cross-platform-transfer>`: it has no counterpart
app or the required counterpart-app mapping. Adding any transfer mode requires
a deliberate policy decision and corresponding guard updates.

**This change does not delete backups uploaded by earlier versions, erase a
copy already transferred elsewhere, or guarantee remote erasure.** Android,
the backup provider, and device settings govern previously retained datasets;
WallCrawl has no remote-backup deletion control. Removing local app data is not
proof that an earlier remote copy was removed.

## Verification boundary

User-owned export, restore, and deletion are covered by Android instrumentation
against a real Room database: the archive contract and every rejection path, an
export/delete/restore round trip whose starting state was written by the app's
own repositories, restore refusal on a non-empty destination, atomic rollback,
ledger-cache clearing, the one-active-session invariant, deletion completeness,
a profile write racing a deletion, and the controls' destructive confirmation and
large-font behaviour. Those tests exercise the code paths; they are not evidence
about any particular document provider's behaviour.

`BackupPolicyResourceTest` reads the installed application's flags and target
APK's merged binary manifest, confirms the package identity, follows the actual
resource references, and checks exclusion semantics. It requires all nine
whole-domain exclusions, no includes or conditional attributes, and both modern
sections. It also rejects a custom backup agent or a new transfer section
without a deliberate test/policy update.

The guard has been exercised on API 26, 30, 36 and 37. On each it parses both packaged
XML resources; it does **not** invoke both versions of Android's backup rule
engine. Regression exercises have demonstrated failure with the original
backup-enabled manifest, a filename-only legacy database exclusion, and a
missing modern device-transfer section, followed by success when restored.
Contributor commands are in [Build and test](../README.md#build-and-test).

Supplemental local Backup Manager requests on API 30 and 36 returned the
per-package result `Backup is not allowed` using Android's `LocalTransport`.
That establishes local backup-eligibility rejection, not successful backup,
cloud upload/restore behavior, or XML enforcement by an OEM D2D tool.
Actual cloud restore and physical/OEM transfer have not been exercised here.
Use dedicated test devices with synthetic data for any transport testing; do
not erase/reset a shared device or run destructive restore scripts on real data.

## Android references

- [Auto Backup: opt-out, domains, legacy/modern rules, and cross-platform transfer](https://developer.android.com/identity/data/autobackup)
- [Application manifest: allowBackup and manufacturer caveats](https://developer.android.com/guide/topics/manifest/application-element#allowbackup)
- [Android 12 backup/restore behavior changes](https://developer.android.com/about/versions/12/behavior-changes-12#backup-restore)
- [Testing backup and transfer](https://developer.android.com/identity/data/testingbackup)

Condition selections (which may reveal diagnoses), session context and pending reassessments are stored locally. A user-selected export includes these details in readable form; deleting local data removes them from the device but does not delete previously exported files.

Frozen session context includes selected answers, exact support/execution/policy
identities and instructions. Pending reassessment events remain after condition
removal, workout cancellation or source-set deletion; only explicit exact-event
reassessment clears them. These records and prescription purpose round-trip in
the versioned local archive and are removed by Delete all local data. Restore
still requires an empty destination and applies atomically; it does not silently
merge, discard unknown facts or grant clearance. No new network service, telemetry
or background upload was introduced. See [condition-aware behavior](condition-aware-workouts.md).
