# Verification and remaining work

## 0.1.3 guided workflow, reusable profiles and accessibility checkpoint (2026-12-23)

- Named profiles persist in local DataStore with exact dimensions, material and
  standard purchase lengths. Applying requires confirmation and adds missing
  purchase lengths only; it preserves actual inventory, limits, prices and part
  rows. Library entries do not contain those project-specific values. Profiles
  are device-local and excluded from individual project JSON backups.
- The compact numbered step control shows the current section; Next leads
  through Setup and Parts, Calculate opens Results from Stock, and Recalculate
  is available after a successful solve. Direct step selection and Back remain
  available. English and Ukrainian resources cover the new features.
- The local Gradle build, both APKs, and lint succeeded. **24 JVM tests passed**
  (including three profile tests); latest lint reported 0 errors and 10 warnings
  (dependency versions, API-specific manifest attribute, plural/resource and
  optional KTX suggestions). Instrumented tests compiled. Initial API 34 run
  [#6](https://github.com/sjinks/linear-cut-planner/actions/runs/51445098422)
  executed all 11 tests; nine passed and two failed (29dp touch target and
  Sample button text overflow at 200% font scale). The repair replaces compact
  choice chips with actual 48dp selectable surfaces and stacks important
  actions at enlarged font scales. Run [#7](https://github.com/sjinks/linear-cut-planner/actions/runs/51447164178)
  passed eight of eleven tests. The fixed tab itself measured 48dp, but scrolled
  children overlapped the sticky controls; blank clipped field labels also
  triggered ATF. The follow-up clips scroll content, orders persistent controls
  above it and explicitly labels editable fields. Compose 1.9.3 reconstructs
  simple text layout using available width, which can yield a false overflow
  result even when actual glyphs fit; the font test checks measured geometry and
  re-layout where needed. The profile persistence test now asserts actual field
  contents and observes the persisted applied stock separately. No ATF check is
  suppressed. Run [#8](https://github.com/sjinks/linear-cut-planner/actions/runs/51449152884)
  passed 10 of 11 tests, including both ATF tests and the 200% system font-scale
  flow. The profile UI comparator erroneously rejected matching visible text
  because AnnotatedString values include style/selection metadata. The test
  now compares the exact non-null plain editable text, preserving subsequent
  persisted-state assertions. The final [run #9](https://github.com/sjinks/linear-cut-planner/actions/runs/51450638492)
  from commit `e2d4a738a366570dafec5a5b05e374c46e8819d2` passed **all 11
  instrumentation tests** on the API 34 Pixel 2 emulator: 0 failures,
  0 errors and 0 skipped. Managed-device Gradle build succeeded in 5m 8s.
  This verifies the profile recreation regression as well as accessibility
  and 200% font-scale tests; no application code or APK changed.
- Dedicated Android Accessibility Test Framework tests exercise the main flow,
  diagrams/PDF preview and profile dialogs without blanket suppressions. A
  separate instrumentation test sets system font scale to 200%, checks actual
  field/action reachability and visual text-layout overflow, and restores the
  setting afterwards. Profile reuse has a cross-project activity-recreation
  regression test. Run #9 verifies their automated runtime coverage on the
  emulator, not manual TalkBack or physical-device accessibility.
- Explicit palette text pairs checked statically have at least 6.61:1 contrast
  for the checked primary, background and surface-variant pairs. Actual
  TalkBack, dark/landscape, physical device and workshop-job acceptance remain
  outstanding. No claim of WCAG conformance.
- Debug APK uses package `com.example.linearcut.dev`, versionCode 4, versionName
  0.1.3, verified v2 debug signature and no Internet or broad storage permission.
  APK SHA-256: 1829fee3590b63d97b939b963b1c3c694959eb700fa2abe6ac82a307f74bea44.
  The signing certificate differs from 0.1.2. Back up useful project data
  before replacing the old Dev installation. No production signing or billing.

## 0.1.2 design and localization checkpoint (2026-12-23)

- After the preliminary physical-phone test of 0.1.1, redesigned the empty
  home state and editor into Setup, Parts, Stock and Results. Calculation
  remains accessible across sections and automatically opens Results. Progress,
  cancellation, validation and completion have visible states. The result
  card shows bars used and scrap, with PDF/CSV actions above the detailed cuts.
- Implemented a teal Material 3 light/dark palette, system-bar contrast,
  explicit selection/heading semantics and localized English/Ukrainian
  resources (156 strings and six plural groups per language), including
  PDF report text and default project labels. Android 13+ app languages are
  declared. Some exact domain diagnostics remain English.
- CSV/TSV/semicolon import and decimal-dot/comma choices are explicit; the
  new JVM fixture confirms exactly four pieces, one 6,000 mm bar and
  26.25 mm scrap, with mixed punctuation rejected.
- Local Gradle build succeeded: `gradle --no-daemon --max-workers=3 --continue
  :solver:test :app:testDebugUnitTest :app:assembleDebug
  :app:assembleDebugAndroidTest :app:lintDebug`. **21 JVM tests passed.**
  Lint: 0 errors, 12 warnings (API-33-only localeConfig, dependency update
  suggestions, plural candidate, unused strings and KTX suggestion).
  **7 Android instrumentation tests passed** on the GitHub-hosted Pixel 2
  API 34 emulator ([run #5](https://github.com/sjinks/linear-cut-planner/actions/runs/51434712397),
  commit `96615b7f5cefeb192fdf4ed08de92a7d5ffb640c`): 0 failures, 0 errors,
  0 skipped. The managed-device Gradle build succeeded in 4m 30s.
- APK verified with debug certificate (v2 signature), package
  `com.example.linearcut.dev`, versionCode 3, versionName 0.1.2,
  no Internet or broad storage permissions. SHA-256:
  `e52426d6b6a86a9b4dd866362e0651339848a486452650fbc23a8c01c2620a85`.
  Debug certificate differs from 0.1.1; export/verify a JSON backup before
  uninstalling the previous Dev build if it contains useful project data.
- Remaining: verify actual physical layout,
  large font scale, TalkBack, provider behavior, offline use, performance
  and representative fabrication jobs. See [device acceptance](device-acceptance.md)
  and [UI design](ui-design.md). No Play publication, production signing,
  ads or billing.

## 0.1.1 development checkpoint (2026-12-23)

### Verified on the cloud JVM / Android build toolchain

- Gradle 8.13, Temurin JDK 21, Kotlin 2.2.21, AGP 8.13.2, Android SDK 36.
- Build command:
  `./gradlew --no-daemon --max-workers=3 --offline :solver:test :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`
  (offline after build dependencies had been fetched).
- **20 local JVM test methods passed:** 10 optimizer/validator tests, 5 import
  and structural validation tests, 2 calculation-epoch/export freshness
  tests and 3 backup/CSV tests. The optimizer suite includes 200 randomized
  independent-oracle comparisons, corrupted plans, greedy counterexample,
  exact dimensions, bounded and mixed stock, costs and currency precision.
  Cloud JVM timings are not physical Android performance measurements.
- Final Gradle build succeeded. Android Lint: 0 errors, 6 warnings (five
  dependency-update suggestions and one optional KTX refactor).
- APK and instrumentation APK compiled; Android execution was initially blocked
  by the non-accelerated cloud host. Subsequent GitHub-hosted Android execution
  succeeded (see below).
- APK signature verified using APK Signature Scheme v2 (debug certificate).
  Package `com.example.linearcut.dev`, versionCode 2, versionName 0.1.1,
  min SDK 26, target SDK 36. SHA-256:
  `108a5fcd1f28d3d03f04517f41aa91d160c20dd8ebb013a0646f2647cbec82d6`.
- APK manifest checked: only the app's own signature-level dynamic receiver
  permission; no INTERNET or broad storage permissions; allowBackup=false,
  plus both legacy and Android 12+ exclusion resources. No billing, advertising,
  network service, production signing or publication.

### Implemented since 0.1.0

- Explicit CSV/TSV column mapping, optional labels and headers, strict bounds
  and field-specific errors while retaining good rows in an uncommitted preview.
  The import is rejected if aggregate capacity exceeds 500 pieces.
- Lazy project/part/stock/result and import preview lists, stable row keys,
  reorder controls, wrapping action rows and labelled checkboxes.
- Empty but structurally valid snapshots restore independently; solver
  still rejects an empty job. Project-wide unique persistent row identities.
- Bounded invalid drafts, coalesced disk writes and background serialization,
  background local reads, atomic field correction, currency/price draft guard.
- Request generation prevents cancelled or superseded solves publishing late;
  plan exports require the currently published complete, independently verified
  snapshot. These guards have unit-level regression tests.
- More resource-backed labels, readable result statuses and plural resources;
  explicit stock breakdown and yield. Localized UI is designed around resource
  strings; domain diagnostic messages and workshop PDF prose are English.
- Separate debug application ID and launcher label so this prototype can
  coexist with the first debug APK without uninstalling it.
- A manual, bounded GitHub Actions workflow for AGP-managed API 34 emulator
  tests is included and verified on a standard public-repository runner.

### Verified on Android emulator (2026-12-23)

- [GitHub Actions run #4](https://github.com/sjinks/linear-cut-planner/actions/runs/51416495757),
  commit `5599f21d4c01d15585efb10e5249aa53dd1579e2`.
- Pixel 2 managed API 34 emulator, KVM-enabled standard Ubuntu GitHub-hosted
  runner; `:app:pixel2api34DebugAndroidTest` completed successfully in 4m 10s.
- **5 instrumentation tests passed, 0 failures, 0 errors, 0 skipped.**
  `com.example.linearcut.IntegrationTest` covers the sample UI flow, backup
  validation and Room round-trip, file-backed database reopen, long-label
  multipage PDF generation/rendering on both paper sizes, and CSV/PDF
  reconciliation. This validates execution on Android, not a physical device.
- The first run failed before testing because `sdkmanager` was absent from
  PATH. Both manual workflows use the SDK-qualified executable now. The
  successful run uses a standard public runner and logs only (no artifact
  or cache uploads).

### Remaining P0 device and real-job validation

The cloud host has no KVM. The API 34 software emulator attempt on 2026-12-23
timed out before boot. No further unchanged software boot attempts were made.
Accelerated emulator testing is now verified above. Physical device testing
remains necessary. See [device-acceptance.md](device-acceptance.md) for the steps.

Still unverified beyond the automated emulator tests: detailed import/move controls,
end-to-end process-death restore, full stale-solve race, provider failure/cancel,
offline first launch, TalkBack and 200% font-scale behavior, real visual PDF
pagination/labels, and physical performance targets. The app must be used
on representative real fabrication jobs with independently checked dimensions
and material accounting before release. These are release gates, not claimed
successes.

P1 billing, production signing and store publication remain deferred.
