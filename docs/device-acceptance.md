# Device acceptance checklist (pending)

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
sample projects and a temporary database. CI builds and compiles the
instrumentation test APK but does not imply execution. Record Android version,
device model, screen size, font scale, actual test summary and any failures.

## Manual smoke test

1. Open in airplane mode without an account. Select **Sample**, scroll to
   Calculate and tap it. Expect one 6,000 mm bar, 5,700 mm finished pieces,
   9 mm kerf, 291 mm scrap (300 mm reuse threshold), no unassigned pieces,
   and "Proven optimal".
2. Switch to inch display, then back. Values and the subsequent plan must
   remain exact. Enter and correct an invalid part length. Calculate/export
   should be unavailable with invalid fields. Change a length and confirm the
   old result disappears immediately.
3. Open CSV / Paste; use `Qty,Tag,Length\n2,X,1250\n1,Y,2400`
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
7. Validate a representative real job against an independently calculated
   cutting plan. Record exact input, expected cuts, stock and loss accounting.

## Debug build updates

The 0.1.1 APK uses the separate debug app ID and launcher name Linear Cut
Planner Dev. It can install alongside the first 0.1.0 prototype; export and
restore JSON to move confirmed valid inputs between them. The debuggable APK
is signed with a temporary debug certificate, not a production key. Future
debug APKs from fresh development computers may not be in-place updates. Do
not remove an installation containing important data without a verified backup.
No production signing or Play Console publication has been performed.

## Prepared CI runner (not executed)

The manual `Android device validation` workflow uses the AGP managed
Pixel 2/API 34 device and a single GitHub-hosted Linux runner, with a
25-minute cap. It requires an authorized repository and available Actions
minutes. It is not scheduled or triggered by ordinary source changes.
GitHub documents Android acceleration on hosted Linux runners:
https://docs.github.com/en/actions/reference/runners/github-hosted-runners
Managed device configuration:
https://developer.android.com/studio/test/managed-devices
