# Linear Cut Planner

Offline-first native Android prototype for straight, one-dimensional cutting.
Working name and application ID are provisional; no billing, ads, telemetry,
server, external storage permission, or release signing.

The original specification is in [docs/linear-cut-planner-mvp-spec.md](docs/linear-cut-planner-mvp-spec.md).
The solver and validator are pure Kotlin/JVM. The app uses Compose Material 3,
Room project snapshots and system document pickers for export and import.
Project data is excluded from automatic backup and device transfer by policy;
manual JSON backup is available. The editor separates setup, parts, stock and
results, with a persistent calculation action. English and Ukrainian UI and
PDF reports are supported; see [UI design](docs/ui-design.md).

## Build

Install JDK 21 and Android SDK platform 36 / build tools 35.0.0, then set
`ANDROID_HOME` and `JAVA_HOME`. Run:

```sh
./gradlew :solver:test :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
```

The debug APK is under `app/build/outputs/apk/debug/`.
Pin Gradle 8.13, AGP 8.13.2 and Kotlin 2.2.21; these are compatible with API 36
([Android Gradle Plugin compatibility](https://developer.android.com/build/releases/about-agp)).
The Android SDK and dependency downloads are build-time only.

## Material profiles

Open **Material profiles** from the project list to create, edit or delete
device-wide reusable templates. The library editor accepts exact millimetres
and optional standard purchase lengths (one per line); projects can still use
inches. In Setup, create an empty material group or add a group directly from
a saved profile. Applying a profile to the selected group is a separate
confirmed action. Later template edits or deletion do not change groups already
created. Parts, physical inventory, quantities and prices are never templated.

The existing profile library schema is unchanged. Project JSON backups do not
include named profiles. To test beside a differently signed development build,
use `-PpreviewInstall=true` with `:app:assembleDebug`; this installs under a
separate preview application ID and does not migrate existing app data.

## Solver

Lengths in integer nanometres; prices in integer minor units.
Each piece reserves one kerf, except the single-piece exact untrimmed
pass-through. Trim includes its blade loss. Each material group is independent.
Four deterministic greedy passes combine first/best fit and shortest/goal-
preferred stock. For up to ten pieces, complete assignments are enumerated up to
100,000 nodes and the project-wide five-second deadline. Only exhaustive search
or sound infeasibility certificates yield proof statuses. A separate validator
recomputes identities, quantity caps, physical feasibility and totals.
The independent small oracle pre-expands concrete stock slots and enumerates
assignments without production search code.

## Import and export
- Select the project unit before import. Choose comma, semicolon or tab as the column
  separator and dot or comma as the decimal separator, indicate whether the
  first row contains headers, then map label (optional), length and quantity by
  one-based column number. Preview shows row-specific field errors; no rows are
  committed until every row is valid and the combined project stays within 500 pieces.
- Exported CSV files use decimal dots and exact integer nanometres in numeric
  columns. User text is quoted; potentially formula-like text is prefixed with
  an apostrophe (including leading whitespace before formula characters).
  This is a spreadsheet safety escape, not a change to stored labels. Keep the
  JSON backup as the authoritative lossless project snapshot; do not strip
  apostrophes automatically from arbitrary imported text.
- JSON schema v1 stores project inputs, exact dimensions and optional prices;
  restored projects receive a new project ID. Empty valid drafts can be
  restored. Invalid in-progress fields are locally persisted, but must be
  corrected before creating a portable backup.
- Limits: 20 groups, 500 required pieces, 200 stock rows, lengths up to 20 m,
  quantities 1–500, 1 MiB input CSV/TSV, 5 MiB backup. Current CSV parser also
  caps columns at 100 and local invalid draft text at 512 KiB.

## MVP status

See [docs/verification.md](docs/verification.md) for actual tests and remaining
acceptance criteria. This is a development checkpoint, not a production release.
Confirm actual blade width, trim, workholding and cut suitability independently.


### Code quality

Kotlin sources (including tests and Gradle Kotlin scripts) follow Android Kotlin style, enforced by Spotless/ktlint. Format code with `./gradlew spotlessApply`; verify it with `./gradlew spotlessCheck`.

`./gradlew detekt` runs source-only Detekt on production Kotlin. Its checked-in baseline records existing findings rather than disabling rules. Do not regenerate the baseline to hide new findings; remove an entry after fixing its underlying issue. Android lint and unit tests remain part of the verification build.
