# Linear Cut Planner — MVP specification

Status: proposed implementation baseline, 2026-12-21
Audience: Codex implementation agent
Product name: working name, not trademark-cleared
Language: English UI; architecture must permit localization
Scope: native Android, offline-first, straight 1D cutting only

## 1. Product intent

Help a small fabrication shop or independent tradesperson turn a list of required
straight lengths into a feasible, auditable cutting plan and a purchase list.
The app must work without an account, developer-operated server, advertising,
analytics, or an LLM. Core computation and editing must work in airplane mode
on first launch.

The product competes on dependable calculations, fast structured input, clear
purchase choices and portable workshop reports, not on the number of features.
Do not reproduce competitor screens or copy their assets.

Primary user: small metal fabrication shop using steel/aluminum profiles, tubes
or bars. Timber/PVC users can use the same generic length-based model.

Success hypotheses (not market forecasts): users can enter/import an actual job,
get a usable plan, and compare material purchases faster than manual arithmetic.
Validate against real jobs before commercial release.

## 2. Scope and priorities

P0 (implement):
- Single-device local project CRUD, duplicate project, automatic draft saving.
- Multiple material/profile groups per project, independently optimized.
- Required parts (label, exact finished length, quantity); allow duplicate
  lengths with different labels or repeated rows.
- Existing stock and purchasable stock, mixed lengths and finite or unlimited
  purchase quantities; manually add existing offcuts.
- Explicit blade kerf, start trim, end trim and reusable remainder threshold.
- Metric and imperial decimal/fraction input, locale-aware display.
- Bulk paste and CSV import with preview/validation; CSV and PDF results.
- Deterministic feasible plan, clear objective, purchase summary, bar-by-bar
  patterns, cut lengths, remainder, kerf and trim losses.
- Two candidate plans: available stock + purchased stock vs purchased-only
  (comparison optional when there is no existing stock or no purchase stock).
- Versioned JSON project backup/restore via Android Storage Access Framework.
- No ads, account, external storage permission, network calls in core runtime.
- English and externalized strings; accessible large-touch-target UI.

P1 (only after P0 is verified; commercial release gate):
- Google Play Billing one-time non-consumable Pro entitlement. Free core
  planning, preview, project save/restore; Pro unlocks repeated PDF/CSV plan
  export. At least one complete sample PDF export before purchase. Price
  and entitlement details require owner approval. Any localized price comes
  from Play, never hard-coded. Price and gates are not validated demand.
- Closed testing, field-job validation and store release checklist.

Explicitly out of scope: 2D nesting, angle/miter cuts, machine control,
G-code/DXF/DSTV, welding/splicing, tolerance-based undersizing, structural
calculations, supplier pricing feeds, cloud sync, accounts, multi-user
inventory, inventory reservation/depletion, labels/printer SDKs, quotation
taxes/labor, OCR, AI features, and broad app-factory abstractions. Do not
create an inventory ledger in MVP; a remainder can be manually copied into
another project. Do not claim machine readiness or safety certification.

## 3. Workflow and UX

1. Projects: create or duplicate; sample project accessible without
   registration; sort by modified time.
2. Project editor: title, display unit, optional currency; selectable named
   material/profile groups. Per group: kerf, trim allowances, reuse threshold.
3. Parts: editable table, add/duplicate/delete/reorder, labels optional, length
   and quantity required. Paste/import preview maps columns, shows errors and
   preserves valid rows; commit explicitly, atomically. Do not silently discard
   duplicates or merge unlike labels. Keep keyboard entry easy.
4. Stock: existing (available count, length, label) and purchase stock
   (length, maximum quantity or unlimited, optional price per whole bar).
   Existing stock includes usable offcuts, counted as physically available.
5. Calculate: validate, run on background dispatcher, show progress/cancel.
   Never show a stale plan as current. Editing any input invalidates current
   plan; preserve previous result separately if wanted, clearly marked stale.
6. Result: coverage, objective, purchase list, used existing stock, losses and
   reusable offcuts. Show a bar diagram plus the exact ordered cut list;
   group identical patterns only if individual bar IDs/part allocations can
   still be recovered. Text is authoritative, diagram schematic.
7. Compare: toggle between valid candidates, explain purchase cost/length
   differences, do not equate different coverage. Show unavailable candidate
   honestly. Export only complete verified plan as workshop cut sheet;
   incomplete results may be viewed, not exported as valid plans.
8. Export: preview PDF, choose A4/Letter, create file/share using system picker.
   CSV for machine-readable reporting; it is not a CNC instruction file.

UI acceptance: start screen -> sample -> calculate -> view plan without login
or network; values readable with system font scale 200%; dark/light themes;
screen-reader labels for every interactive control and cut diagram equivalent
text; no color-only status. Use original Material 3-based design.

## 4. Domain model (normative)

All dimensional values are nonnegative signed Long nanometres internally
(except lengths must be positive). 1 mm = 1,000,000 nm; 1 inch = 25,400,000 nm.
Accept mm with up to 3 decimal places; inch decimals up to 4 places;
mixed fractions with denominators 2,4,8,16,32,64. All accepted inputs map
exactly to integer nm. Use decimal/integer arithmetic, never binary floating
point for feasibility, unit conversion, objective or money. Locale decimal
separator accepted in UI; CSV is locale-independent. Reject unsupported
precision rather than silently rounding; unit changes preserve stored value.
For a display that cannot represent exact value, show approximation marker
and exact mm value on demand. Editing an approximated field requires explicit
new value; simply opening/switching units must not round the model.

Limits (initial, visible/documented): 20 material groups, total 500 expanded
required pieces per project, 200 stock rows, per length <= 20 m, per quantity
1..500; purchasable unlimited is bounded by number of outstanding pieces
for the solver. Cap backup at 5 MiB and input text at 1 MiB. Bound all label
lengths (project 120, group/part/stock 100 Unicode code points); reject
negative, zero required quantities/lengths, NaN, overflow, malformed fractions,
unsupported precision, impossible range and unknown schema versions. Zero
kerf/trims/threshold are allowed. Use checked arithmetic or domain bounds.
Do not truncate invalid values.

Model concepts (names illustrative; do not create unnecessary abstractions):
- Project(id, name, displayUnit, currencyCode?, groups, revision)
- MaterialGroup(id, label, kerfNm, startTrimNm, endTrimNm,
  reuseThresholdNm, parts, stock)
- PartRow(id, label, lengthNm, quantity)
- StockRow(id, label, lengthNm, origin EXISTING|PURCHASE,
  maxQuantity? [null only for unlimited purchase], priceMinor? [purchase only])
- Plan(inputRevision, mode, objective, groups, outcome, algorithmVersion)
- BarAllocation(stockRowId, instanceOrdinal, orderedPieceIds, losses,
  remainderNm, remainderClassification)
- PieceInstance(partRowId, ordinal) — stable identity within input snapshot.

No implicit mixing across groups, even if the numeric dimensions match.
No extra pieces, no split/splice, no undersizing, no negative remainder.
Each used stock instance belongs to one stock row, has unique ID and respects
that row's quantity. Existing stock cannot be used by purchase-only mode.
A group has its own settings; no cross-group borrowing or global inventory
mutation. Stock not selected remains unchanged. Empty project -> validation
message, not a successful plan.

Currency: one ISO 4217 currency per project, integer minor-unit prices with
explicit fractional digits as defined for the selected currency; reject
out-of-range values (max 100,000,000 minor units per bar). Existing material
has zero incremental purchase cost (not zero historical value). No FX or taxes.
Missing price means unknown, never zero. Do not compare monetary totals if
any purchased bar used has missing price; distinguish unknown from no purchases.

## 5. Physical model and invariants

Model a conservative sequential saw workflow, square cuts only.
Trim allowances are **total material consumed**, including any blade loss
from trimming itself. Apply each configured trim once per used bar; never
add kerf for trim a second time. Each produced piece reserves one kerf,
including the last piece, with one exception: a single piece exactly matching
an untrimmed full stock bar is a no-cut allocation (zero kerf, zero losses).
This convention intentionally may reject some physically possible cuts
using an existing end face; do not switch to n-1 kerfs implicitly.
Explain the convention next to settings; show diagram and numeric breakdown.
User must independently confirm actual blade width, trim, workholding,
dimensions and suitability before cutting. No machine-control output.

For a normal used bar B with n >= 1 pieces:
- trimLoss = startTrim + endTrim
- cutLoss = n * kerf
- used = sum(pieceLengths) + trimLoss + cutLoss
- used <= B.length
- remainder = B.length - used
For pass-through: n=1, pieceLength=B.length, both trims=0,
cutLoss=0 and remainder=0. No-cut does not imply any fabricated operation.

Reusable tail = remainder > 0 AND remainder >= reuseThreshold.
Otherwise positive remainder is scrap. Zero tail is neither scrap nor reusable.
Irrecoverable waste = trimLoss + cutLoss + scrap.
Report separately: part length, total used stock length, trim, kerf,
reusable remainder, scrap. Sum of these component lengths equals used stock
length, per bar and project. Yield = finished length / used stock length;
do not call reusable remainder scrap. Percentages are displayed rounded only.
No unused stock in denominator. No division by zero.

Independent PlanValidator: check snapshot IDs, per-group demand quantities,
every unique part instance, every unique stock instance, allowed mode,
quantity caps, arithmetic and classification; recompute totals and compare
declared values. Every complete plan passes before presentation or export.
Fail closed with a diagnostic if validator disagrees. Validation must not call
the optimizer, trust cached result, or silently repair it.

Incomplete plan: show assigned and unassigned demand separately, never mark
complete. Proven infeasibility only from a sound certificate (e.g. an
individual part cannot fit any available stock type, accounting for
pass-through; or fully exhausted exact search). A greedy failure is
SEARCH_INCOMPLETE, not proof of impossibility. Timeout/cancel must not turn a
partial result into a complete plan.

## 6. Solver contract

Pure deterministic Kotlin/JVM module. No Android types, Room, UI or network
dependencies. Public API takes immutable input + search options and cancellation
token; returns validated result or explicit error/status. Objective is
lexicographic, lower is better:

- PURCHASE_LENGTH (default): purchased gross length; total consumed gross
  stock length; count of used bars; irrecoverable waste; stable canonical
  tie-break (ordered stock IDs and part IDs).
- PURCHASE_COST (optional): total incremental purchase price; purchased
  gross length; total consumed gross stock length; count of used bars;
  irrecoverable waste; same tie-break. Enable only if every allowed purchase
  stock row has price. Cost must be per whole bar, not prorated.
- No purchase rows => purchased length 0; optimize existing consumption.
- These objectives prioritize reducing new purchases, not historical stock
  valuation or maximum reuse regardless of waste. State objective in UI and PDF.

Optimize independently per material group. Report aggregate objective; additive
numeric scores support independent group optimization. Canonical tie-break
must be deterministic (do not use random UUID ordering as a hidden
algorithmic decision; use stable persisted row order and ordinals).

Algorithm minimum:
1. Expand required pieces into stable instances, order descending length,
   tie by stable row order/ordinal.
2. Generate feasible greedy candidates using first-fit and best-fit
   decreasing, with deterministic choices among eligible unused stock rows
   (e.g. shortest feasible and goal-preferred choice). Handle pass-through
   as an explicit case. Never allocate beyond supply.
3. Compare complete validated candidates by exactly the objective above.
4. For small instances (<= 10 pieces/group), implement bounded exhaustive
   enumeration or branch-and-bound, with documented state/pruning,
   deterministic max 100,000 expanded nodes/group. Must not miss solutions
   due to unsafe pruning. A separate brute-force oracle in tests is required;
   it must not reuse production search/pruning.
5. For larger inputs, use greedy candidates; bounded improvement optional
   only if simple and verified. No external native solver dependency in MVP.

Optimality status:
- OPTIMAL only if exhaustive enumeration terminates with proof for all groups
  under the specified objective (or a documented mathematically sufficient
  lower bound matches the candidate). Time/node capped search => BEST_FOUND.
- COMPLETE_BEST_FOUND for valid full allocation with no proof.
- INFEASIBLE_PROVEN only with sound proof, SEARCH_INCOMPLETE otherwise.
- CANCELLED for explicit user cancellation (do not overwrite saved plan).
- INVALID_INPUT for invalid data; INTERNAL_ERROR on invalid solver output.
Show "Best plan found" instead of "optimal" when optimality is unproven.
Do not claim savings versus an invented baseline.

Performance target (acceptance experiment): typical 100-piece, 5-stock-row
project in <=1 s on documented mid-range physical Android device; 500-piece
job should return valid best-found or explicit search incomplete within 5 s.
Use monotonic wall clock deadline (5 s per candidate mode per project) and
cooperative cancellation. Deterministic node bounds are primary; timeouts
may lead to different best-found outcomes on different devices; never claim
bit-for-bit determinism across interrupted runs. Benchmark on emulator too,
but disclose device and test results. No blocking main thread.

## 7. Persistence, imports and exports

Room transactional project writes, foreign keys or equivalent integrity;
DataStore for preferences. Export versioned UTF-8 JSON snapshot with integer
dimensions and minor-unit prices; export includes inputs, not trusted cached
plans. Restore validates schema + all fields before inserting; preview
and create independent project IDs on import. Never overwrite user data
without explicit confirmation; v1 import always creates a new project.
Use a single transaction; malformed/cancelled imports leave DB unchanged.
Do not store file paths as trusted references. Avoid broad permissions.
Test migrations when schema changes; never use destructive migration fallback.

CSV input v1: UTF-8 RFC 4180, optional BOM, header label,length,quantity;
length uses decimal dot in currently selected input unit or explicitly mapped
unit; preview displays unit, all parsed rows/errors, total counts before commit.
Clipboard accepts TSV or same CSV with explicit mapping and units. No fuzzy
automatic unit guesses. Import errors show row and field; commit disabled
until fixed. Duplicate lengths/rows preserved. No XLSX in MVP.

CSV output: versioned documented columns including project/group/bar id,
origin, stock length, part row label/id, sequence, part length, kerf and trims
and remainder; use canonical integer nm or explicitly named exact decimal
units. Include summary CSV separately if needed. Escape CSV formula injection
in user-controlled text fields (leading =,+,-,@, tab, CR/LF incl leading
whitespace); prefer documented reversible text handling. Do not alter numeric
columns. PDF: project name, timestamp/input revision, mode/objective,
units, purchased quantities and prices/unknown, material settings, complete
bar patterns, cut sequence/dimensions, loss reconciliation, page numbers,
status and verification reminder. No clipped content; paginate long tables;
export tested with maximum supported labels and several pages. Export only
from validated snapshot; stale or invalid plan cannot masquerade as current.
Atomic output where feasible; report provider failure, never claim successful
save until it succeeds.

## 8. Architecture and constraints

- Native Android Kotlin, Jetpack Compose Material 3, coroutines, Room,
  DataStore, Gradle Kotlin DSL, JDK version compatible with selected AGP.
- Proposed minSdk 26, target/compile SDK meeting the current Play requirement
  at publication (as of 2026-12, target API 36 for ordinary new submissions;
  recheck official docs before release). Use stable compatible versions;
  pin dependencies, Gradle wrapper and JDK in CI.
- Modules: :app (UI/storage/export), :solver (pure JVM). Add more modules
  only when clear need; no DI framework unless repository already uses it.
- Use ViewModel + state flow; immutable project/input snapshots; all disk/solver
  work off main dispatcher; lifecycle-safe cancellation.
- Unit tests (JUnit/Kotest), property tests, Compose UI/instrumentation tests,
  Android Lint, optional Detekt if already configured.
- No Firebase, advertising IDs, telemetry, remote config, backend, account,
  dynamic code loading or external analytics SDK. Core flavor may omit INTERNET.
  Billing/network in commercial flavor only as required for Play; verify merged
  manifest, do not claim zero network permission if billing introduces it.
- Billing P1: use official current Play Billing library; query ProductDetails,
  local price, non-consumable purchase/restore; verify purchased status,
  acknowledge promptly, never unlock pending/cancelled transactions; cache
  last verified entitlement for offline use, reconcile when Play is available.
  No mandatory server for MVP: local verification has tampering/refund
  reconciliation limitations; document them, never block available saved work.
  Do not implement billing with fake production entitlement. Test with Play
  license testers; approval required before live publication or purchases.

## 9. Acceptance tests and quality gates

Fixed fixtures (mm, zero trims and kerf unless specified):
- stock 6000 x 1, parts 2400,1800,1500, kerf 3 -> used 5709,
  remainder 291, cut loss 9, yield 95%; all IDs exactly once.
- stock 6000 x 1, parts 3000 x 2, kerf 3 -> cannot fit both.
- stock 6006 x 1, parts 3000 x 2, kerf 3 -> remainder 0, loss 6.
- stock 6000 x 1, single part 6000, kerf 3, no trims -> pass-through,
  no cutting loss. Same with nonzero trim -> does not fit.
- stock 6000, trims 10+15, parts 2000/2000, kerf 3 ->
  used 4031, remainder 1969; loss 25 trim + 6 kerf.
- same case threshold 1970 -> scrap 1969; threshold 1969 -> reusable 1969.
- stock 4000 (purchase price 8.00), 6000 (purchase price 9.00),
  parts 3000, 2900 -> PURCHASE_LENGTH and PURCHASE_COST both select
  6000; add case 4000 price 2.00, 6000 price 9.00, quantities unlimited:
  LENGTH selects 6000, COST selects 2 x 4000.
- existing 3000 x 1, purchasable 6000 unlimited, parts 2500 x 2 ->
  PURCHASE_LENGTH selects one 6000 bar (purchased length equal whether
  existing used or not; total used stock is lower without existing).
  Add existing 3000 x 2 -> selects existing only, purchase cost 0.
- two materials with same lengths -> no mixing; unavailable material must
  remain unassigned even if another has surplus.
- same required length with different labels -> both preserved.
- bounded stock, impossible piece, empty/invalid inputs, maximum quantities,
  exact one-inch conversion, fraction 1/64, locale commas, unit toggles.
- greedy counterexample: stock 10 unlimited, demand 6,5,3,2,2,2;
  FFD can use 3 bars; exhaustive small solver finds 2 (6+2+2, 5+3+2).
- compare complete vs partial, cancel, timeout, invalid solver candidate,
  multi-group deadline, unknown price and price objective disabled.
- sample fixture PDF/CSV totals reconcile with solver.

Property tests (seeded, reproducible): generate bounded mixed-stock projects
and compare with independent oracle for small cases. Check conservation,
exact instance coverage, stock bounds, no negative lengths, deterministic
complete output, correct objective comparator, unit round-trip, and that
increasing kerf cannot create new feasible allocations (pass-through
exception remains unaffected). Validate every candidate; intentionally
corrupt result to prove validator rejects it. Test oracle on hand-computed
examples independently. If an exact search is exhausted it must match
oracle objective; bounded search cannot report false optimality.

Integration: fresh install airplane mode; create/edit/reopen after process
death; CSV with commas/quotes/duplicate rows/malformed input/huge counts;
backup restore roundtrip; invalid restore leaves DB unchanged; stale plan
blocked; PDF preview/save cancellation/failure; multi-page PDF text/visual
inspection; system font scale; billing pending/restore/offline if P1.
Test UI and accessibility on emulator and at least one physical Android
device before publication. Do not fabricate test outcomes.

## 10. Delivery sequence for Codex

1. Inspect repository and applicable AGENTS.md. If empty, scaffold minimal
   app and solver; choose compatible versions using official docs.
2. Implement pure domain and validator; fixed fixtures and independent
   brute force oracle FIRST. Demonstrate tests fail for deliberately
   corrupted plan, then pass.
3. Implement solver and objectives; property tests and performance evidence.
4. Implement project persistence and input/validation; sample project.
5. Implement original Compose UI, comparison, cancellation and stale handling.
6. Implement import/export/backup; integration and security review.
7. Perform independent correctness, test adequacy and security review
   (scale review to risk; avoid ceremony). Fix confirmed findings.
8. P1 separately after P0: billing and store preparation, internal/closed
   testing; no publication, spending or credentials without owner approval.

Definition of done P0: source builds with Gradle wrapper; local unit, solver
oracle/property, lint and relevant instrumented tests pass; app works
offline; tested valid outputs reconcile; documented limitations, build
instructions, algorithm semantics, import/export schemas, reproducible
benchmarks and known failures. Report actual commands and results with
file/line references. If environment cannot run emulator, report unverified
UI tests, do not claim P0 release-ready. No unrelated framework, no speculative
shared app-factory code. Keep solution understandable and modular.

## 11. Product validation and release decisions

Before public release, obtain at least 5 representative real cut lists
(preferably from 3 independent users), including nonzero kerf, multiple
stock lengths, offcuts and mixed profiles. Compare plans against independent
manual/desktop baseline with same assumptions. Ask users to validate
cut lengths, purchase quantities and PDF usability; do not treat synthetic
fixtures as proof of market demand. Track anonymous aggregate store metrics
and voluntary feedback rather than adding telemetry by default.
Review competitor price/feature changes and verify current brand name,
Play policies, billing requirements and API deadlines at release time.

MVP commercial test: price is provisional; do not assume installs or revenue.
Choose price, free/Pro split, target regions, name/package ID and developer
account identity with owner before release. No claim of global optimality,
realized savings or regulatory compliance unless supported by evidence.

## 12. Research inputs (public pages, accessed 2026-12-21)

These describe competitors, not implementation requirements or copied design:
- Cutter: https://play.google.com/store/apps/details?id=com.embarcadero.OptimizaCorte
- Cutter public review mirror (partial): https://chrome-stats.com/d/com.embarcadero.OptimizaCorte/reviews
- Bar Cutting Optimizer: https://play.google.com/store/apps/details?id=com.steel.bar.cut.list.optimizer
- Bar Cutting Optimizer public review mirror: https://chrome-stats.com/d/com.steel.bar.cut.list.optimizer/reviews
- Linear Cut List Optimizer: https://play.google.com/store/apps/details?id=com.cutlistoptimizer.linearcutlistoptimizer
- Profile Cut Optimizer: https://play.google.com/store/apps/details?id=com.mestan.ayyildiz.kesimhesaplama
- BarCut: https://play.google.com/store/apps/details?id=com.niexg.barcut
- Offcut Ledger: https://play.google.com/store/apps/details?id=com.mohdshayan.offcutledger
- EveryPiece: https://play.google.com/store/apps/details?id=com.everycutstudio.everypiece
- Kerfo: https://play.google.com/store/apps/details?id=com.cutlist.optimizer
- Linear Nesting: https://play.google.com/store/apps/details?id=com.linearnesting.app
- Google Play target API policy: https://support.google.com/googleplay/android-developer/answer/11926878
- Google Play closed testing: https://support.google.com/googleplay/android-developer/answer/14151465
