# Device acceptance checklist

Keep the test application in a sandbox project. Do not use a generated cut
sheet on a saw without verifying the actual dimensions, blade width, trim,
workholding and material suitability.

## Automated Android execution

On an Android 26+ physical test device or emulator with USB debugging/ADB:

```sh
adb devices
./gradlew :app:connectedDebugAndroidTest
```

Use a test device or emulator without unrelated personal data. Tests create
sample projects and a temporary database. The 0.1.2 managed Android 14 emulator
run passed seven instrumentation tests; see [verification.md](verification.md).
A preliminary 0.1.1 physical-phone smoke test opened the app and revealed
UI hierarchy and calculation-feedback issues; 0.1.2 improved these and received
additional physical-phone feedback. Full 0.1.3 device acceptance remains pending. For subsequent device runs, record
Android version, device model, screen size, font scale, actual test summary
and any failures.

## Manual smoke test (pending)

1. Open in airplane mode without an account. Select **Sample**, tap **Next: Parts**,
   then **Next: Stock**, and **Calculate**. Results should open automatically,
   with a visible status. Confirm the numbered steps support direct navigation,
   and Back returns to the previous step. Expect one 6,000 mm bar, 5,700 mm finished pieces,
   9 mm kerf, 291 mm scrap (300 mm reuse threshold), no unassigned pieces,
   and "Proven optimal".
2. Switch to inch display, then back. Values and the subsequent plan must
   remain exact. Enter and correct an invalid part length. Calculate/export
   should be unavailable with invalid fields. Change a length and confirm the
   old result disappears immediately.
3. Open the Parts section, then CSV / Paste; use `Qty,Tag,Length\n2,X,1250\n1,Y,2400`
   (with real line breaks). Map label=2, length=3, quantity=1, header on.
   Preview should show two rows, three pieces, no errors. Cancel and confirm
   none were committed. Repeat and import; move a row up/down and ensure
   labels, lengths and quantities stay together.
4. Create an empty project; save JSON, then restore from Projects. The restored
   copy must be independent. Repeat for a populated project. Enter invalid
   text, return to Projects, reopen, then close/relaunch the app and ensure
   the invalid draft is preserved after the save completes.
5. Calculate a complete plan; preview PDF pages in A4 and Letter, export PDF
   and CSV, and inspect both. Test long labels, multiple pages, a cancelled
   file picker and a document provider that refuses the write. Check that
   incomplete plans cannot export.
6. Repeat the main path at system font scale 200%, in light and dark mode,
   and with TalkBack. Check wrap, labels, focus, touch targets and the
   text equivalent of diagrams. Test 100 and 500 pieces on a mid-range device;
   record measured solve duration and whether the result is complete.
7. Set app language to Ukrainian (Android 13+ App languages); repeat sample,
   calculation, PDF preview and plural-count labels. Confirm the status and
   top/bottom system bars remain readable.
8. Save a named material profile from Setup. Restart the app, create a new
   project and apply the profile. Confirm exact material name, kerf, trims,
   remainder threshold and standard purchase lengths are restored. Verify no
   part rows, prices, quantities, existing inventory or supplier labels are
   copied into the new project. Reapply it; purchase lengths must not duplicate.
   Applying it to another populated group must preserve existing parts and
   stock and explain which cutting settings change. Test duplicate names and
   deletion. Project JSON backups do not include device-local profile presets.
9. Validate a representative real job against an independently calculated
   cutting plan. Record exact input, expected cuts, stock and loss accounting.

## Spreadsheet-to-plan acceptance fixture (pending)

Use a separate sample project with one 6,000 mm stock bar, 3 mm kerf,
5 mm trim at each end and a 300 mm reusable-remainder threshold. The
synthetic spreadsheet below uses Ukrainian-style semicolon separators
and decimal commas:

```csv
Кількість;Мітка;Довжина
2;"Стійка; ліва";1250,5
1;"Стійка ""права""";1250,5
1;Перекладина;2200,25
```

Select semicolon column separator and comma decimal separator in 0.1.2.
For a second control, paste this tab-separated version (only the length
decimals have changed):

```tsv
Кількість	Мітка	Довжина
2	"Стійка; ліва"	1250.5
1	"Стійка ""права"""	1250.5
1	Перекладина	2200.25
```

Select millimetres, the appropriate delimiter and decimal separator, header
on, label=2, length=3 and
quantity=1 (one-based). Confirm three preview rows and four pieces,
unique row identities and preserved quoted labels. After importing,
expect one bar: 5,951.75 mm finished + 12 mm kerf + 10 mm trim +
26.25 mm scrap = 6,000 mm, with no unassigned pieces. Reconcile the
exported plan against these quantities and dimensions. Retain the
original input if conversion is required. Check that mixed punctuation and grouping separators are rejected instead of
reinterpreted; the default remains comma-delimited, dot-decimal input.

This fixture supplements, but does not replace, acceptance of actual
fabrication jobs.

## Debug build updates

The 0.1.1 and later APKs use the separate debug app ID and launcher name Linear Cut
Planner Dev. It can install alongside the first 0.1.0 prototype; export and
restore JSON to move confirmed valid inputs between them. The debuggable APK
is signed with a temporary debug certificate, not a production key. Future
debug APKs from fresh development computers may not be in-place updates. Do
not remove an installation containing important data without a verified backup.
No production signing or Play Console publication has been performed.

## Verified CI runner (Android emulator)

The manual `Android device validation` workflow uses the AGP managed
Pixel 2/API 34 device and a single GitHub-hosted Linux runner, with a
25-minute cap. The first successful execution was
[run #4](https://github.com/sjinks/linear-cut-planner/actions/runs/51416495757):
five tests passed on API 34, with zero failures or skips. This does not
establish physical-device or field acceptance. The workflow is not
scheduled or triggered by ordinary source changes.
GitHub documents Android acceleration on hosted Linux runners:
https://docs.github.com/en/actions/reference/runners/github-hosted-runners
Managed device configuration:
https://developer.android.com/studio/test/managed-devices


## Global material-profile workflow (0.1.4)

- Open Material profiles before opening a project. Create a profile with
  material Birch, kerf 3.175 mm and purchase length 3048 mm. Return to Projects
  and create/open a project; Setup offers the saved template under Material
  groups. Tap Add from the template: one selected populated group is added,
  and all existing groups stay unchanged.
- Check the copied settings in an inch project (0.125 inch and 120 inch);
  save another group as a profile, then confirm it is visible in the global
  library. Edit or delete a profile globally: existing groups must not change.
- At 20 groups or 200 stock rows, adding a profile must not partially mutate
  the project. Cancel a chooser or profile editor and confirm no changes.
- Repeat with Ukrainian, 200% font size and TalkBack, and verify an in-place
  signed update preserves the profile library. A side-by-side preview is not
  an in-place update or data migration.
