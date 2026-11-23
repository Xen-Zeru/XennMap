# XennMap v1.0.5 — current production validation


## Release audit — 2026-11-23

**Release decision: owner authorized stable publication with known defects accepted.** The owner confirmed the physical Samsung remained
stationary. Recording continuity passed, but accumulated track distance failed.
Earlier dated sections identify historical artifacts, not this final candidate.
The final commit/tag and checksum are supplied by the GitHub release. No app-data
clearing or national-map regeneration is part of publication.

### Build, signature and source review

The clean source snapshot with prepared assets and cached dependencies built with
scoped **JDK 17.0.21** in **5 min 56 sec**. Release-signing validation,
Release/Debug assembly, Android-test assembly, Debug/Release lint passed. Lint:
zero errors, **96 Debug/78 Release warnings and one information item each**.
JVM tests: **NO-SOURCE**, not executed passing tests. Six Python style tests passed.
Final Android-test-only assembly passed after correcting a compile error in an
accessibility-wait adjustment. A longer wait did not fix the API 26 deletion UI
failure; that failure remains open.

Pre-publication candidate: `dist/XennMap-v1.0.5.apk`, **603,603,554 bytes** (575.64 MiB).
SHA-256: `f770deabcf7073ca759d9cfc4e0a4f66ca47f13bb6ed2b6bfebe3fe2f3803834`.
`com.xennmap`, **1.0.5/code 7**, min API 26/target 35, non-debuggable.
Production certificate SHA-256:
`b2ef03ab8b7255f946fafa50f84c34df07b26dad88715d7a229dbb9e01aaf256`.
V2 signature and APK 16 KiB alignment passed. Native 64-bit LOAD alignment was
reviewed; actual 16 KiB-page runtime remains untested. Samsung uses 4 KiB pages.

All **405** final packaged basemap manifest entries match their hashes, including
563,662,848-byte MBTiles SHA-256
`f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11`.
All **200** packaged bathymetry entries (198 grid-package entries, manifest and
retained MBTiles) match the preceding candidate. No APK entries were removed.
The final build differs from attribution-only SHA `78e8dda6…` in DEX, generated
baseline profile and clean-snapshot AGP VCS metadata. No datasets changed.

Focused source changes in this audit:

- MapLibre's default attribution parser omitted plain MBTiles metadata credits.
  The existing i button now supplies bundled OSM/ODbL, MapLibre and Shortbread
  links; custom online styles retain provider attribution. Actual offline credit
  dialogs passed in both themes on Debug API 37 and production Samsung. An
  attempted GeoJSON attribution field was reverted; styles/data remain unchanged.
- Selected Location's footer now says locations are **stored locally**, consistent
  with the existing backup disclosure. Backup policy is unchanged.
- Test-only cold-style wait increased from 30 to 90 seconds after API 26 measured
  31,999 ms for validation. The injected storage-failure fixture now advances file
  mtime before corruption, matching API 26's second-level timestamp precision.
  Cold-process validation still hashes content. The in-process trusted snapshot
  uses size/mtime/marker; continuous detection of same-mtime external tampering is
  not promised.

### Runtime results and conditions

**API 37 x86_64 Debug: 22 stages passed**, including GEBCO assets, basemap,
migrations v1→v3/v2→v3/v3 reopen/unknown-path preservation, numeric-depth validation
and stale results, km/h calculation tests, 28 compact-depth fixtures, empty-start/
delete confirmations, actual pinch/pan/A-B dragging, PAR labels/source-cell checks,
legacy raster-ON preferences staying off, offline local functions, reader barrier/
cold repair, background persisted points/fix policy/stale notification actions/
transaction rollback/task dismissal, notification denial and location denial.
Actual force-stop and emulator reboot recovery passed with explicit Resume and
new segments; Activity recreation retained the live service owner. Original
point IDs/timestamps/totals and unrelated data were preserved without gap bridges.

**Production API 37, attribution-only build (`78e8dda6…`):**

- Same-size corruption overwrote 1,048,576 bytes, retaining 563,662,848-byte size
  and marker. Checksum rejection preceded zero-reader acknowledgement, atomic
  replacement and style loading. Recovery took **5,945 ms**, restored `f00666…`,
  and preserved two places/two tracks/three points. Non-camera preferences exact;
  camera round trip differed about 2.6e-14 degrees, checked within 1e-9 tolerance.
- Real filesystem storage pressure used an isolated AVD filler to leave about
  350 MiB free, producing a visible storage error. Removing only that filler and
  Retry recovered in the same process. This was **real free-space pressure**;
  separate fixture I/O/transaction failures were injected and are not equivalent.
- Actual partial-copy process kill observed **331,776 staging bytes**. Cold retry
  recovered and preserved rows/preferences. Earlier incorrectly timed attempts
  remain evidence and are not counted as successful interruption tests.
- Live native-reader test retained **one descriptor** after view destruction.
  Retry safely refused replacement after the 15-second timeout with Restart
  XennMap instruction. No rename occurred while a reader remained open.
- Fresh offline installation before online map visits: 22 views (11/theme),
  Philippine overview z3.6257; Sipalay, Bantayan, Cebu, Manila, Basco/Batanes,
  Puerto Princesa/Palawan, Tacloban/eastern Visayas and Davao/Mindanao at z11.5;
  Manila z14 and z16 overzoom. Styles/fonts/icons/tiles rendered without a default
  network. Cold restart and theme changes were exercised. Most matrix views used
  **device GPS off** after native isFullyLoaded remained false with active GPS
  despite visible tiles. GPS-on performance across that full matrix is not proven.
  A software-renderer Dark-theme red/green label anomaly differs from the style
  palette; physical Samsung labels were legible. Cause remains unverified.

**Physical Samsung SM-A035F, Android 13/API 33, ARM64:**

- Signed v1.0.4/code 6→candidate/code 7 upgrade preserved four genuine places,
  the original track/203 points, all 34 existing history rows, and initial raw
  preferences. Later location-history additions were legitimate new rows.
- Both native map themes/credits, offline measuring **10 km at 20 km/h = 30 min**,
  Swap, app switching, actual notification Pause recording/Stop guidance, Resume,
  independent stopping and final service cleanup passed. Android reported no
  active default network. This used `78e8dda6…`, not the footer-only final hash.
- Two initial screen-off attempts woke early and do not count. The verified hold
  lasted **904.55 seconds**, with Android Asleep, securely locked and service
  present at all 15 minute samples. USB charging; not prolonged unplugged Doze.
- New retained track **ID 6**, “Trip Nov 23, 13:14”: **116 points**, segments
  **[0,2]**, increasing unique IDs/timestamps; duration **1,659.134 seconds**,
  distance **885.343426 m**. Independent same-segment haversine sum agrees.
  During the verified lock: **67 points**, **500.244139 m**. All session points
  stayed within **16.387889 m** of the median, reported accuracy **13.274–23.498 m**.
  **Owner stationary throughout: FAIL for distance accuracy.** The retained 4 m
  movement threshold admits GPS noise. No policy or old totals were silently
  changed; accuracy-aware filtering needs controlled moving/stationary replay and
  physical acceptance before release.
- Original non-camera settings restored exactly, camera within 1e-9; connectivity
  and original notification permission restored, helpers removed, no test service
  running. The test trip remains for owner review. No app uninstall/data clearing.

### Lower-API and final-artifact follow-up

**API 26 x86_64: 14 of 21 distinct stages passed; seven remain failed.**
Attribution and GEBCO asset checks passed on the prior test build; final-source
checks passed basemap (7/7), all migration/transaction fixtures, numeric values/
stale protection, measurement calculations, 28 depth-layout cases, native-reader
barrier/cold repair, fresh-fix policy, stale actions, transaction-storage rollback,
task dismissal and denied location permission. The app ran under its normal UID;
ADB root was used only on this isolated AVD to disable connectivity. It was
unrooted before shutting down. Simulated GPS is not satellite acquisition.

| Failed API 26 stage | Executed evidence / remaining gap |
| --- | --- |
| Saved-place/track UI (`patch104`) | Seven checks passed, then the selected-track Delete button was absent after Cancel. A longer accessibility-window wait did not fix it. Later Back/outside/confirmation UI checks are incomplete here. |
| Overview/gestures | Normal-mode actual pinch zoom changed 3.6257→5.2514→3.6257 and pan passed; measurement endpoint-drag assertion failed. Do not claim both-mode API 26 acceptance. |
| PAR labels | Bundled-cell comparisons passed at z9/z12; no source features at z15 failed the test. Narrow viewport/sampling cause is unconfirmed. |
| Numeric map | First selected point displayed the correct 107 m; later probe reported Map view not visible. Remaining coordinates/theme interactions incomplete. |
| Offline local UI | Its separate 30-second style wait expired; this harness was not updated with the longer MapRenderingChecks wait. Normal offline map rendered after measured ~32-second cold validation. Full stage not passed. |
| Combined background lifecycle | Guidance alone, recording alone, both, screen off/Home, notification Pause/Resume, Activity recreation and independent stops executed. Provider-loss test then used unsupported API 26 `cmd location` syntax, so the stage failed before final proof/cleanup assertion. |
| Persisted proof | Dependent proof JSON was absent because the preceding stage aborted; do not count this as an independent persistence/data-loss finding. |

These failures require targeted harness/viewport investigation and reruns; their
existence is a release-verification gap, not proof that each is a product defect.
The standalone migration/persistence and physical upgrade checks remain separate.
API 35 AVD was prepared but **not exercised**; installed images are not runtime
proof. Runtime coverage actually executed: partial API 26 Debug, API 33 physical
production, API 37 Debug/production. No full lower-API acceptance is claimed.

**Exact final APK (`f770deab…`), isolated production API 37:** signed in-place
installation passed; installed APK SHA-256 equals `dist`. Cold startup repaired
the same-size corrupt copy left by live-reader refusal, then a new first-MiB
corruption retaining size/marker was repeated. In each case content rejection
preceded zero-reader acknowledgement, validated atomic replacement and native
style loading. Recovery took **6,255 ms / 6,226 ms**. MBTiles hash restored to
`f00666…`; all fixture places/tracks/points/offline-region rows and non-camera
preferences were preserved (camera tolerance 1e-9). Offline Light/Dark smoke
captures passed with GPS off; no raster/contours or download controls appeared.
No session service remained. Connectivity, GPS and System theme were restored
and the isolated app left open with Current Location expanded.

A SystemUI ANR dialog initially obscured Open Map on this final run; the captured
dialog was dismissed with Wait and the app check continued. The recovered map was
already valid underneath; this delay is not counted in copy timing. Final runtime
screenshots and `final-production-results.json` identify this hash. Broader feature
and physical continuity suites used the attribution-only APK: the final product
delta is the local-storage wording, not a rerun of every feature on the final hash.

### Failures, safety and evidence

Host emulator SIGSEGV was in gfxstream TextureResize (coredump PID 55103), not an
Android application crash. No core upload. After software-renderer restart,
first-boot Debug instrumentation encountered JNI/BIND APPLICATION and SystemUI
ANRs under load; failed attempts remain evidence. Later API 37 checks passed;
no product workaround was introduced. Some private camera helpers needed corrected
initial-style waits, camera-cache synchronization and explicit reopening between
instrumentation runs. Programmatic camera commands do not prove pinch gestures;
separate actual multi-pointer tests did so on API 37.

Backup remains enabled and unmodified. Existing exclusion does not cover
`files/datastore`; user database and provisioned assets are eligible. Large assets
can exceed cloud-backup quota; transport/restore remains untested. Historical
missing-track evidence remains unresolved independently. OS fused/simulated fixes
do not establish satellite acquisition, marine accuracy, prolonged unplugged OEM
behavior or complete coverage of all supported devices.

Private evidence: `~/.cache/xennmap-release-105/` (mode 0700), with clean-source
build, final signature/assets, per-API results, production recovery, matrix JSONs,
Samsung baseline/final preservation and minute-by-minute sleep/service proofs.
Device records and signing helpers are excluded from Git. See
[release preparation](RELEASE_PREPARATION_1.0.5.md) for gates and reproducibility.

## Philippine overview minimum and ocean surround — 2026-11-22

This historical section identifies the November 22 APK. Earlier corruption/background results
below remain historical evidence; those full suites were not rerun for this
camera/style update. No dataset regeneration, app-data clearing or publication.

### Behavior and implementation

- Bundled MapLibre minimum zoom is **3.6257**, rounded from the screenshot's
  saved camera value 3.6256934739723397. Zoom-in and panning remain available.
  The minimum is applied before camera restoration; pending/fly-to and bounds-fit
  commands honor it. Valid closer cameras and the existing starting view are
  retained. Custom remote styles retain their existing zoom behavior.
- The style background now matches its ocean color: Light `#a8c5ed`, Dark
  `#172d42`. A coverage-bounded land base sits underneath the existing ocean
  polygons, whose holes preserve island/land shapes and original land colors.
  It uses the same **110–130 E / 3–23 N** bounds as the database. It does not
  overlay roads, labels, markers or coastlines with another geographic mask.
- Outside the package, blue is visual context, not newly mapped ocean/land
  coverage. The national MBTiles and all GEBCO assets remain unchanged. APK
  comparison found no removed entries; changes are DEX/baseline profile, the two
  styles and their manifest. The database inside the final APK was independently
  hashed to `f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11`.

### Executed checks

- Scoped **JDK 17.0.21**: signing check, Debug/Release assembly, instrumentation
  assembly, Debug/Release lint passed. Full product build took **5 min 52 sec**.
  Final test-harness assembly/Debug lint passed after capture/gesture refinements.
  Lint: zero errors, 96 Debug / 78 Release warnings and one informational item each.
  JVM tests: **NO-SOURCE**, not executed passing tests.
- Python style checks: **6/6 passed**, including database-bounds consistency,
  ocean/land foundation ordering and generator/manifest parity.
- **Actual production APK**, isolated `XennMapStyleReview105`, API **37 x86_64**,
  host GPU, **720×1600 / 280 dpi**. Networking was disabled and Android reported
  no default network. Two before overview captures and eight after views cover
  both themes at the exact screenshot camera, plus Manila, Cebu and Sipalay/Negros
  at z11.5. An additional offline cold-process restart retained the 3.6257 floor.
- Real two-pointer spread/pinch, normal mode, Light:
  **3.6257 → 4.950634 → 3.6257 → 3.6257**; measuring:
  **3.6257 → 5.347826 → 3.6257 → 3.6257**.
  Dark normal: **3.6257 → 4.893722 → 3.6257 → 3.6257**; measuring:
  **3.6257 → 5.110455 → 3.6257 → 3.6257**. One-finger pan passed in all four
  cases; measuring readings stayed unchanged by pinch. Programmatic camera moves
  were used to establish repeatable views, not as proof of gesture operation.
- Final overview images show continuous ocean with preserved white/dark islands
  and GPS marker. Closer city views retain land colors, roads and labels. Runtime
  JSON checks confirmed the new land foundation, matching ocean background,
  minimum bound and continued absence of raster/administrative clutter layers.
- **Debug regressions**, separate fresh `XennMapOverview105Debug`, API 37 x86_64,
  **1080×2400 / 420 dpi**: `overview`, `measure`, `numeric` passed. Overview checks
  real pinch/pan in both modes, exact endpoint invariance, dragging A and B
  independently, theme/source preservation, fly-to below the bound, and a new
  Activity/MapEngine restoring a stored legacy zoom of **1.0 at 3.6257**.
  Calculation and numeric-depth state regressions also passed.

Harness corrections are retained separately: Android network shutdown is
asynchronous, so the host now waits for no default network. A fresh package lookup
returns exit 1 when absent; the guard was corrected. API 37 emits this custom
runner's raw stream without an INSTRUMENTATION_CODE trailer, so exact terminal
success markers were used. An initial overview screenshot followed a final camera
reset before GeoJSON tiles finished rendering; waiting for final tile/render
completion and repeating both themes restored the islands in the captures.
These required test-harness changes, not additional product changes.

### Artifact, cleanup and limits

- `dist/XennMap-v1.0.5.apk`: **603,603,554 bytes** (575.64 MiB), **272 bytes**
  above the preceding label-cleanup APK.
- SHA-256: `94e1e710dfacce69d3b64bcd9331233747f54d696da95a500a691bc3230c2dcf`.
- `com.xennmap`, **1.0.5 / code 7**, minSdk 26, target/compile 35,
  non-debuggable. Production v2 signature and `zipalign -c -P 16 4` verified.
  Certificate SHA-256 remains
  `b2ef03ab8b7255f946fafa50f84c34df07b26dad88715d7a229dbb9e01aaf256`.
  Installed production APK hash matches dist and its checksum file.
- System theme/metres restored, optional depth labels remain OFF. Airplane mode
  disabled and Wi-Fi/data re-enabled on both isolated AVDs; the production device
  reports default network 101. Debug AVD stopped. Production app remains open at
  the overview with Current Location expanded, simulated **11.19 N / 123.86 E →
  107 m**, no session service running. Crash buffers are empty. Original connected
  debug AVD/app data was not modified. Simulated fixes do not test satellite
  acquisition or real-world depth accuracy.
- Evidence: `~/.cache/xennmap-overview-105/`; `production.log`, `after-results.json`,
  `recapture.log`, `debug-overview.log`, `debug-results.json`, build/signature logs,
  `apk-content-comparison.json`, `installed-apk-sha256.txt`. Matching overview
  images: `screenshots/before-{light,dark}-overview.png` and
  `screenshots/overview-review/after-{light,dark}-overview.png`. Final screen:
  `screenshots/final-expanded-overview.png`.
- Source changes: MapEngine, MapRenderingChecks, style generator, two styles and
  manifest, Python style tests, README, RELEASE_NOTES, base-map preparation guide
  and this report. Production identity and version settings were preserved.
- Physical Samsung/OEM, lower-API and marine tests remain unverified. Full
  recording/migration/corruption suites and custom online styles were not rerun.
  Historical missing-track evidence and live native-reader repair limitations
  below remain unresolved. No commit, push, tag or release publication occurred.

## Previous map label and maritime-outline cleanup — 2026-11-22

This section records the preceding artifact. The dated corruption/background results below remain
evidence for the previous candidate; those full suites were not rerun for this
style-only change. Existing unpublished work and the production identity remain.

### Cause and change

The screenshot's country names come from Shortbread `boundary_labels`, which uses
administrative polygon point-on-surface anchors. Decoded z5 tiles locate China at
15.162 N / 117.779 E, Philippines at 10.777 N / 115.812 E and Taiwan at
10.374 N / 114.357 E; these are administrative-label anchors, not populated-place
coordinates. Dashed outlines came from `boundary-country-maritime`, not GEBCO.

The initial country-only filter exposed province names (Hainan, Kaohsiung, Sabah)
at the same offshore anchors once country labels no longer occupied those slots.
The final styles therefore omit the entire administrative `boundary_labels`
display layer and the maritime outline layer. This also omits administrative
province names inland. Independent city/town/village/island place-label layers,
streets, ports, piers, water/coastline geometry and non-maritime boundary lines
are unchanged. Ferry lines remain. No country-name blacklist, replacement
overlay, geographic mask or new dataset was introduced.

The generator, both packaged styles and their manifest entries agree. The
563,662,848-byte national database was not regenerated or modified; SHA-256 remains
`f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11`.
APK comparison with the November 9 candidate identifies only three changed ZIP
entries: Light style, Dark style and base-map manifest. Executable DEX, GEBCO
assets and the national database are unchanged.

### Executed checks

- Scoped JDK 17.0.21: production signing check, Debug/Release assembly,
  Debug/Release lint and JVM test task completed successfully. Final build:
  **2 min 55 sec**. Lint: zero errors, 96 Debug / 78 Release warnings and one
  informational diagnostic each. Existing warnings were not broadly changed.
- JVM tests: **NO-SOURCE**. Python style regressions: **4/4 executed and passed**
  (`python3 -m unittest discover -s tools/basemap/tests -v`). These check absence
  of administrative labels/maritime outlines, retained land boundaries and
  place/coast/road/port layers, generator parity and packaged checksums.
- Gradle validated the complete asset manifests. All 404 base-map resources were
  also checked independently; the two final style hashes are covered by the
  Python tests. No national generation was run.
- Actual production-signed APK, isolated **XennMapStyleReview105**, Android
  **API 37 x86_64**, host GPU, 720×1600 / 280 dpi. No default Android network,
  airplane mode on and Wi-Fi/mobile data off throughout capture testing.
- **10 matching geographic camera cases before and 10 after**, across Light and
  Dark: sea labels (12 N, 116 E, z5.0), overview (13 N, 118 E, z4.8), wider overview
  (same centre, z3.8), Manila (14.5995 N, 120.9842 E, z11.5), and Negros/Sipalay
  (9.75 N, 122.40 E, z11.5). Camera zoom was set for repeatable visual checks;
  these are not new gesture tests. OS/window insets differed across emulator
  restart, so images are not pixel-identical layouts.
- The original sea screenshot reproduced all five unwanted country names and
  dashed loops. Final Light/Dark screenshots show neither those names nor the
  replacement provincial names. Puerto Princesa, Manila-area/local names,
  Negros place names, coastlines, roads and piers remain visible. Runtime native
  style JSON asserts both removed layers and bathymetry raster are absent in
  every final case. Host-GPU Dark label text was gray; the older SwiftShader
  color anomaly is not thereby resolved for other renderers/devices.
- In-place signed installation succeeded. Installed APK hash matches the final
  dist artifact. The existing connected debug AVD and its app were untouched;
  no application data was cleared or app uninstalled.
- Final cleanup: System theme and metres restored, optional depth labels left
  OFF, airplane mode disabled and Wi-Fi/mobile data re-enabled. Android reported
  default network 101. Map remains open with Current Location expanded at
  11.1900 N / 123.8600 E, displaying **107 m**. No foreground session service is
  running; final crash buffer is empty. `restore.log`, `installed-apk-sha256.txt`
  and `screenshots/final-expanded.png` record the observed result. This short
  numeric-depth smoke does not replace the older full depth/session regressions.

The older isolated AVD did not reach a usable display; it was stopped without
clearing its data. A new isolated AVD was used. Initial capture-helper failures
were caused by R8-renamed classes; the private helper was corrected using the
actual release mapping, without adding product reflection/keep rules. The
country-only attempt and failed harness logs remain as evidence, not final passes.

### Artifact and evidence

- `dist/XennMap-v1.0.5.apk`: **603,603,282 bytes** (575.64 MiB), 196 bytes smaller
  than the previous November 9 candidate.
- SHA-256: `28ab49d4e93840c5586780327fa17def053402063709720744c96728d0a99cc3`.
- `com.xennmap`, **1.0.5 / code 7**, minSdk 26 / target 35, non-debuggable.
  Production v2 signature verifies; certificate SHA-256 remains
  `b2ef03ab8b7255f946fafa50f84c34df07b26dad88715d7a229dbb9e01aaf256`.
  `zipalign -c -P 16 4` passed. Checksum file and ignored dist metadata updated.
- Evidence: `~/.cache/xennmap-map-cleanup-105/`, including `final-build-checks.log`,
  `style-tests.log`, `final-signature.log`, `final-apk-content-comparison.json`,
  before/after result JSON and runtime logs. Screenshot pairs are under
  `screenshots/map-cleanup-review/`, especially `before-light-sea-labels.png`,
  `after-light-sea-labels.png` and the corresponding Dark pair.

Changed files: `tools/basemap/generate_assets.py`, `tools/basemap/tests/test_styles.py`,
`tools/basemap/README.md`, both `app/src/main/assets/basemap/styles/*.json`,
`app/src/main/assets/basemap/manifest.json`, README, RELEASE_NOTES and this report.
The local-only signed test helper is outside the repository and release APK.

This change affects bundled styles; custom remote styles retain their provider's
display policy. Physical-device/lower-API checks, historical missing-track evidence
and the native live-repair limitation remain as documented below. No broader
recording, migration or gesture regression suite was rerun for this asset-only
change. No commit, push, tag or publication occurred.

## Previous corruption-fix candidate — 2026-11-09

This section supersedes the earlier candidate results below. Source, artifacts and
logs were inspected directly; historical reports were not assumed current. No
commit, push, tag, publication, app-data clearing or national-map regeneration occurred.
HEAD remains `53021e39f9453d0b8eb8dda79f9ffce5a1372691`; unpublished work is retained.

### Artifact

- `dist/XennMap-v1.0.5.apk`: **603,603,478 bytes** (575.64 MiB).
- SHA-256: `3cbb5840240135e3b537f2702d6fe06f1369c081cbf727d92d9e968e27c26993`.
- Package `com.xennmap`, version **1.0.5 / code 7**, minSdk 26, target/compile 35;
  non-debuggable. `aapt` confirms metadata and absence of the debuggable flag.
- Valid production v2 signature, certificate SHA-256
  `b2ef03ab8b7255f946fafa50f84c34df07b26dad88715d7a229dbb9e01aaf256`.
  Existing signing identity retained. ZIP alignment (`zipalign -c -P 16 4`) passed;
  ARM64 ELF LOAD segments independently show `0x4000` alignment. This is static
  verification, not execution on an ARM64/16 KiB physical device.
- Build output, dist copy, checksum file and installed production APK match.
  Size increased **16,384 bytes** over the reported pre-fix candidate. That
  previous `e6fbcf7c…` APK was retained in the private evidence directory.

### Cause, implementation and native-reader limitation

The old fast path trusted the verification marker and file length. A same-size
invalid SQLite file therefore reached MapLibre and caused a native abort.
The current provisioner hashes the installed file on each process start, checks
read-only SQLite integrity and MBTiles structure, and exposes Ready only afterward.
An unchanged in-process validated snapshot is cached; this is not continuous
filesystem tamper detection. Hashing, database checks and copying run on IO threads.

Recovery copies into a sibling staging file, syncs it, verifies its length/hash
and SQLite/MBTiles structure, then uses an atomic rename. Failed copying removes
staging and preserves the destination and unrelated data. Interrupted staging is
replaced on the next attempt. A coroutine mutex serializes attempts.

A status notification alone did not acknowledge renderer release. Recovery now
requests native-view shutdown and explicitly verifies **zero matching process file
descriptors before replacement**. A new native view is deferred until Ready and
uses ViewModel-owned state. A timeout fails visibly without copying/replacing.

**Observed limitation:** MapLibre 11.5.1 retains an MBTiles connection beyond a
style swap and even native-view destruction. Actual signed testing found one
reader still open after 65 seconds. In this case recovery safely refuses replacement
with “Restart XennMap…”; save/stop sessions, force-stop and reopen the process.
Ordinary Activity reopening may retain the cache. No data deletion is required.
Hot repair of an already-open corrupt database is therefore **not supported**.
Cold startup corruption recovery passed. No dependency upgrade or private native
cache-reset hack was introduced.

### Executed production checks (isolated Android API 37, x86_64)

| Scenario | Result and evidence |
| --- | --- |
| Same-size corruption, marker intact | Passed: overwrote the first 1,048,576 bytes while retaining 563,662,848-byte length and marker. Logs show checksum rejection → zero descriptors → validated rename → Ready → native style load. Final recovery took 3,993 ms. No native abort. |
| Live native reader | Safety guard passed; hot repair refused. Signed helper observed one descriptor before and after shutdown, UI displayed restart requirement, destination hash stayed damaged, and no replacement occurred. |
| Real insufficient storage | Passed: filesystem allocation reduced `/data` to about 350 MiB free. Visible storage error; GPS depth still 107 m. Filler removed in cleanup; same-process Retry recovered in 9,266 ms with zero readers. This was actual filesystem pressure, distinct from injected ENOSPC fixtures. |
| Actual interrupted copy | Passed: signed isolated helper killed its process during a real copy at **1,048,576 staging bytes**. Instrumentation reported expected process termination. Next cold launch recovered in 6,761 ms; installed database hash matched source. |
| Data through failures | Two test places, two tracks, three points, the session snapshot and offline-region records exactly matched the pre-upgrade dump after the corruption/storage/interruption sequence. No original user AVD was modified. |
| Signed code-7 upgrade | Passed: pre-fix production code 7 → fixed production code 7, preserving fixture records and session state. |
| Signed v1.0.4 upgrade | Passed: isolated production code 6 / Room v2 → code 7 / Room v3. Two places, two tracks, three points and raw preference bytes preserved; added segment IDs default to zero. |
| Fresh offline installation | Passed: app absent before install, no default Android network, Wi-Fi/data disabled. First startup had zero saved places; no prior online map visit/cache was possible. Bundled provisioning took 5,359 ms. |
| Fresh map matrix | 14 captures: Sipalay, Bantayan/Cebu, Manila, Batanes, Palawan, eastern Visayas and Mindanao, both themes. Camera zoom 14.5 (overzoom of source z14); initial overview also captured. Roads, labels and local resources were visually inspected in representative images. This is a regional smoke matrix, not an exhaustive atlas survey. |
| Offline cold restart/style reload | Passed: new process while still offline, Dark rendering followed by Light style reload. No download UI or raster footprint returned. |
| Numeric GPS depth/units | Passed signed UI: 11.1900 N, 123.8600 E → 107 m, 351 ft, 58.5 fm; source grid cell elevation is −107 m. |
| Optional PAR labels | Signed toggle smoke and screenshot passed; detailed coverage/cell/unit/stale-result assertions executed in debug stages below. Raster/contours stayed absent. |
| Measuring | Signed UI coordinate editing, Swap, Close and **10.0 km at 20 km/h → 30 min** passed. Detailed marker-drag/pan/pinch checks ran in debug. |
| Saved dock/guidance | Created “Offline v105 final dock” through the UI. Guidance started, updated under simulated movement and remained active while recording was paused. |
| Recording/background | Real signed session: Settings foreground for at least 12 s and screen off for 20 s during simulated movement. Reopened with 15 points; Pause/Resume created separate segments. Stopping guidance left recording active; stopping recording cleaned up the foreground service. |
| Persisted recording | Track ID 1, “Trip Nov 9, 13:55”: **24 points**, IDs/timestamps strictly increasing, segments **0 and 2**, 1,825.050793908 m. Independent haversine sum within segments matched stored total; no distance fabricated across the pause gap. Recording span about 105 s. Final durable phases IDLE, owner null; no service running. |

Simulated GPS delivery does **not** test satellite acquisition, at-sea accuracy or
physical speed/heading accuracy. Source-grid agreement does **not** establish real
water depth, current tides, under-keel clearance or coastline precision.

### Builds and regressions

Scoped Temurin JDK **17.0.21** at `~/.local/share/xennmap-validation/jdk17` was
confirmed by Gradle's launcher/daemon JVM output. System Java was unchanged.

- Passed: release signing check; Debug/Release assembly; Debug instrumentation
  assembly; Debug/Release lint. Zero lint errors; **96 Debug / 44 Release warnings**,
  plus one informational diagnostic each. Existing warnings were not broadly fixed.
- `:app:testDebugUnitTest`: **NO-SOURCE**, not executed/passing JVM tests.
- Python GEBCO source/asset consistency: **6/6 passed** in the existing Pillow
  validation environment. Initial system-Python attempt had two missing-Pillow
  errors; retained separately.
- **15 executed debug stages passed:** GEBCO provisioning (7/7), basemap provisioning
  (7/7), live-reader refusal, cold recovery, both migration paths, numeric depth,
  measurement calculations, depth layout (28 fixtures), v1.0.4 saved-place/track
  regressions (11/11), PAR labels, numeric Map (12 coordinate/theme checks), actual
  pinch refinement, measurement gestures, offline-local features and recording
  freshness/filter policy.
- Actual pinch: normal zoom **10 → 11.785 → 9.560**; measurement **10 → 11.743 →
  9.664**. Exact A/B model coordinates stayed fixed. One-finger pan and independent
  endpoint dragging passed. These were injected two-pointer events, not camera
  setter proof. The intentionally slow pinch was rejected as expected.

Corrected harness failures are retained: fixture checksum assertions leaked streams,
which the new descriptor barrier detected; assertions now close them. The deletion
suite's outside tap at (8,100) hit SystemUI on API 37; the corrected point lies below
system bars inside app content. It then passed 11/11. An early two-AVD/build attempt
caused severe host memory pressure/SystemUI trouble; aborted/device-disconnected
runs were rerun serially and are not counted as product passes or failures.

No formal map-FPS measurement was made. Observed provisioning/validation times
above exclude complete UI startup and are affected by host load; one overloaded
attempt took about 36 s to validate. `pm get-package-storage-stats` emitted values
but ended with a shell permission error, so it is not a fully passing storage-API
check. APK size, staging requirement and app-private file sizes were checked
independently; steady installation plus provisioned files is roughly 1.3 GB.

### Data provenance, preparation and retained work

National map unchanged: **563,662,848 bytes / 1,143,439 tiles**, SHA-256
`f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11`, z0–14,
metadata bounds 110–130°E / 3–23°N. Raw dated PBF SHA-256
`d77770941067c133c46ff98c98aed74c746883677c0d02fae6fd94ec0912abfc` and
coastline `.shp` SHA-256 `0879db66388099f6e5a39cd0ee67d41d178c37cc70768b1a33dd920889680354`
were independently rechecked. The retained generation log names those inputs.
The coastline helper used all 1,592,280 referenced nodes, 23,091 ways and 7,919
closed polygons from that extract; it is not an authoritative boundary/survey.

[Preparation instructions](../tools/basemap/README.md) now retain the actual
coastline helper, Shortbread schema, pinned tool/input hashes and portable sprite
inputs. Generated styles/sprites were compared with the existing bundle. Full
national generation was **not rerun**, and a clean-machine end-to-end regeneration
remains unverified. OSM/derived data retain ODbL obligations; Shortbread CC0 and
Noto Sans OFL notices remain. No dataset or required source asset was deleted.

Checkpoint confirmed at
`~/Projects/XennMap-checkpoints/20261108-v1.0.5-pre-offline`: source tree (901 entries),
813-entry source checksum inventory, history bundle, dirty diff/status, artifact
checksums and 33 verification files. It remains untouched. Credentials and
keystores remain external/ignored; actual password-byte scans found no matches
in publishable source or the release APK. An old temporary helper's inline
credentials were replaced with private configuration reads, without key rotation.

### Evidence and changed files in this continuation

Private local evidence: `~/.cache/xennmap-final-105/`.
Key files: `final-build-checks.log`, `final-harness-checks.log`, `debug-results.json`,
`final-corruption-logcat.log`, `live-final-logcat.log`, `storage-*.txt`,
`storage-*-logcat.log`, `interrupt-proof.json`, `interruption-kill.log`,
`recovered-hash.json`, `after-recovery.json`, `upgrade104-before/after.json`,
`fresh-matrix.json`, `fresh-data.json`, `recording-consistency.json`,
`installed-production-sha256.txt`, `final-signature.log`, `final-badging.txt`.
Screenshots are in `screenshots/`: fresh Light/Dark regional pairs, cold restart,
real-storage error/recovery, signed depth conversions, PAR labels, 10km/20kmh,
saved dock, active guidance, recording pause/resume/cleanup and final expanded Map.

Implementation: `BasemapAssetProvisioner.kt`, new `BasemapReaderCoordinator.kt`,
`MapEngine.kt`, `MapScreen.kt`, `MapViewModel.kt`. Tests: `BasemapProvisioningChecks.kt`,
`MapRenderingChecks.kt`, `Patch104RegressionChecks.kt`. Documentation: README,
RELEASE_NOTES, this report, historical-audit banner in OFFLINE_READINESS and
`tools/basemap/README.md`. Preparation: portable `generate_assets.py`, retained
`make_coastline.py`, Shortbread YAML/schema examples, requirements and four sprite
inputs. Final APK/checksum/metadata are ignored dist outputs. Other dirty files
predate this continuation and were retained.

### Final cleanup

The GUI emulator `XennMapFinal105Fresh` is left open with Current Location expanded
at 11.1900 N / 123.8600 E, reading 107 m. Theme System, depth metres, map depth labels
OFF and connectivity restored (Android default network 101). Both durable session
phases are IDLE and no foreground service runs. Its isolated test dock and trip
are retained. The other isolated AVDs are stopped; the user's original AVD/data
were not changed. Final crash buffer was empty. Final diff whitespace check passed;
no tracked deletion or signing secret was found.

### Remaining limits / release review

- Live native-cache corruption requires a **process restart**; in-process hot
  repair remains unavailable. Cold repair, partial-copy recovery and storage Retry passed.
- **Visual follow-up:** some Dark-theme base-map labels appeared red/magenta
  in the emulator captures although the bundled JSON specifies pale gray. The
  text is present, but exact color fidelity is not validated. Cause is not yet
  established; this was not changed as part of provisioning. Review
  `screenshots/fresh-dark-manila.png` before public release.
- Existing downloaded-region rendering was not exercised: isolated AVDs had no
  pre-existing downloaded regions. Their storage/repositories remain unchanged;
  fresh bundled rendering was tested independently of cache.
- Runtime coverage is **API 37 x86_64 only**. Lower API versions, ARM64 physical
  devices, Samsung battery management and real marine/satellite conditions remain
  unverified. No uninterrupted process-death/force-stop/reboot guarantee is made.
- Notification action PendingIntents, denial/GPS-loss cases, extended PIN-secure
  lock and reboot recovery retain historical evidence; they were not all rerun
  during this continuation. Current signed background run was about 105 s total,
  including 20 s display-off; it is not an overnight or OEM endurance test.
- Historical missing-track evidence remains unresolved. Controlled preservation
  and recording tests do not establish what happened in that earlier incident.
- Source detail ends at z14. Seven-region checks are not proof that every outlying
  feature or dock exists. Depth labels cover PAR ∩ bundled underwater GEBCO cells,
  not all PAR or territorial waters. No new depth data was downloaded.
- Backup policy, dependencies, signing/version settings and tracking architecture
  were preserved. Android backup remains enabled; do not infer a guaranteed backup.
  Security/activation hosting stays paused. The artifact remains unpublished for review.

---

## Historical results below

The following sections describe earlier artifacts and attempts, including the
pre-fix native crash. They do not override the current results above.

# XennMap v1.0.5 — depth, measuring and background sessions

Unpublished local build: **1.0.5 / code 7**, `com.xennmap`, minSdk 26,
target/compile SDK 35. Based on v1.0.4 commit
`53021e39f9453d0b8eb8dda79f9ffce5a1372691`. No commit, push, tag or release
publication was performed. Published v1.0.3/v1.0.4 remain unchanged.

## Pre-fix national basemap candidate — historical validation (2026-11-09)

This section supersedes the 2026-11-08 offline audit below for base-map coverage
claims. The final candidate bundles a dated whole-Philippines offline Shortbread
vector base map and was exercised through signed in-place upgrades, storage
failures, interrupted/missing/corrupt provisioning, fresh offline cold starts and
production-app feature checks on Android 17 / API 37 emulators. Physical devices,
including Samsung battery behavior, remain unverified.

### Artifact and generation

- Final candidate: `app/build/outputs/apk/release/app-release.apk`, also copied
  byte-for-byte to `dist/XennMap-v1.0.5.apk`; **603,587,094 bytes** (575.6 MiB),
  SHA-256 `e6fbcf7c53e70020156f1fb3da03515a5ff4c07098db10f80b22f2064ec78898`.
- `dist/XennMap-v1.0.5.apk.sha256` was regenerated for the copied file; the two
  APK copies and their checksum match. `apksigner` and `zipalign -c 4` passed.
- Production certificate SHA-256
  `b2ef03ab8b7255f946fafa50f84c34df07b26dad88715d7a229dbb9e01aaf256`,
  matching published v1.0.3/v1.0.4. Package `com.xennmap`, 1.0.5/code 7,
  minSdk 26/target 35, non-debuggable.
- Bundled base map: **563,662,848 bytes**, **1,143,439 tiles**, SHA-256
  `f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11`,
  OpenStreetMap/Shortbread extract **2026-11-07**, zoom 0–14. Source PBF
  `philippines-261107.osm.pbf`: 613,252,038 bytes, SHA-256
  `d77770941067c133c46ff98c98aed74c746883677c0d02fae6fd94ec0912abfc`.
- Release build time was 6 h 18 m 46 s. `verifyBasemapAssets` runs on `preBuild`;
  clean clones must generate the large basemap assets before building.

### Signed upgrades

- Published `dist/XennMap-v1.0.4.apk` (code 6) installed over in place with the
  final code-7 APK (**4.594 s**). Room migrated v2→v3; saved places, tracks,
  track points and preferences were preserved; `session_state` was created empty
  because v1.0.4 had no session table. New GPS-history rows were appended only.
- The obsolete local code-7 v1.0.5 build installed over in place with the final
  code-7 APK (**16.678 s**). Saved places, tracks, track points, an active
  `guidancePhase=ACTIVE` / `recordingPhase=RECORDING` session with
  `trackId=1`, `segment=2`, owner token and all preference bytes were preserved
  exactly. The final base map provisioned 563,662,848 bytes after launch.
- Tested preference preservation included Light theme, nautical miles, fathoms,
  knots, depth labels and saved-place visibility. Production-signed probe JSON
  evidence is under `$HOME/.cache/xennmap-verification/upgrade/`.

### Offline coverage and features

- Fresh API 37 AVD with airplane mode enabled, Wi-Fi/data disabled and no active
  network (`ping` returned `Network is unreachable`) rendered the bundled map
  after cold launch. Base-map provisioning plus GEBCO completed in about 9.7 s
  on this warmed emulator; an earlier fresh release test took about 25 s.
- Cold-start coverage was captured for **all seven** named locations in both
  Light and Dark themes: Sipalay/Negros, Bantayan/Cebu, Manila, Batanes, Palawan,
  Eastern Visayas and Mindanao. Each captured run showed `Offline`, `GPS Strong`
  and coordinates matching the requested location. Bantayan Light was repeated
  after an initial no-fix run. Batanes, Bantayan and Sipalay were visually
  spot-checked; the remaining captures are automated offline smoke evidence, not
  exhaustive landmark/coastline surveys. Screenshots:
  `$HOME/.cache/xennmap-verification/coverage/`.
- At **9.7000 N, 122.3500 E**, the production app offline reported **375 m**
  depth from GEBCO, with the map centered on water. Numeric charted-depth labels
  were visible at zoom 14 inside the PAGASA PAR ∩ bundled-grid coverage. At
  **9.8025 N, 122.4167 E**, the selected-point card correctly reported land /
  zero elevation with no water depth. The earlier apparent-land Sipalay capture
  was a stale camera position; a cold center-on-me start resolved it.
- The offline **Measure distance** tool placed A/B on the map and reported
  **634 m, 90° true, E**, with draggable markers and the documented no-routing
  disclaimer. Active guidance showed **11.8 km, 48 min, 38°**, `Navigating`,
  notification enabled and `Offline`; Map and Navigate views both updated.
- Recording started offline, accumulated points while the app was backgrounded,
  and survived returning to the app: **1 → 6 points / 570 m** while backgrounded,
  then **7 points / 574 m** after Stop and save. Screenshots:
  `measure-distance-offline.png`, `guidance-offline-sipalay.png`,
  `guidance-active-map-offline.png`, `tracking-active-map-offline.png` and
  `tracking-saved-offline.png`; structured evidence is in
  `feature-checks.json` in the coverage evidence directory.

### Storage and recovery

- `pm get-package-storage-stats` reported code **607,649,792 B**, data
  **703,610,880 B**, cache **704,512 B**, APK **603,587,094 B**; total
  **1,311,965,184 B** (~1.22 GiB). The app-private file set was about
  700,640,399 B, including the 563,662,848-byte map and 114,102,272-byte GEBCO
  asset. Base-map staging peak was 563,662,848 B.
- With 216,256 KB free after an 8,100 MiB filler, first launch showed
  `Offline map unavailable` and `write failed: ENOSPC (No space left on device)`
  with a Retry action. Removing the filler and tapping Retry provisioned the base
  map; GEBCO required the next cold launch to provision successfully.
- A provisioned map truncated to 1,024 B was repaired on relaunch from staging /
  re-copy without losing user data. Deleting the map and marker also re-provisioned
  on relaunch, preserving saved places, tracks and session data.
- **Release blocker:** if the marker and file size are intact but the SQLite file
  is corrupt, `BasemapAssetProvisioner` treats it as current. MapLibre then
  aborts with `mapbox::sqlite::Exception: file is not a database` (SIGABRT).
  A test overwrote 1,048,576 bytes with `0xA5` while preserving marker/size and
  reproduced the crash. Missing and truncated maps recover, but same-size
  corruption does not. Manual recovery required deleting/truncating the map.
  This artifact is therefore a packaging candidate, **not release-clear** until
  that guard/recovery path is fixed or the limitation is explicitly accepted.

### Remaining limits

- Physical-device, Samsung background/battery, at-sea GPS accuracy and lower-API
  runtime behavior remain unverified.
- The base map is OSM-derived, date-stamped and zoom-limited to 0–14; it is not
  an official nautical chart and does not provide safe routing around hazards.
- Depth labels are PAR ∩ bundled GEBCO grid coverage, not territorial-water or
  complete PAR coverage; GEBCO is estimated at roughly 450 m resolution.
- No commit, push, tag or release publication was performed. Published
  v1.0.3/v1.0.4 remain unchanged; security hosting remains paused.

## Earlier offline audit (2026-11-08, superseded)

The [offline-readiness report](OFFLINE_READINESS_1.0.5.md) documented the prior
cache-only build and is retained as historical evidence. Its fresh-offline
base-map failures were superseded by the integrated bundled map validated above.
Fresh pre-bundle signed installations had no usable base-map coverage at the
tested Sipalay, Bantayan and Basco zooms 6/9/12/16. Finite online visits yielded
partial evictable cache, with an additional demonstrated Dark-mode glyph
dependency. No persistent native regions existed in the original or isolated AVD
inventories. That cache-only build made no nationwide offline claim.

Fresh-cache regressions exposed remote-glyph-dependent depth labels and A/B
measurement text. Local Android text images in the existing MapLibre symbol layers
remove that dependency. Hidden saved markers also no longer intercept selected-point
taps. Red/green checks, offline units/numeric/labels/real marker drag/pan/pinch,
CRUD/deletion, migrations, process/reboot recovery and five-minute secure-lock
movement passed on API 37. The final signed APK also passed an independent offline
UI/background smoke. Physical devices and lower Android API runtime remain unverified.

Current Gradle Debug/AndroidTest/Release builds, both lint variants and signing
checks passed using scoped JDK 17.0.21; lint zero errors, 80 Debug/62 Release warnings.
JVM unit task is NO-SOURCE. Six Python source checks and seven Android provisioning
checks executed; all 206 source APK assets are unchanged. The report distinguishes
source-grid consistency from real-world depth accuracy and documents all remaining
coverage/resource dependencies, screenshots, restored settings and the separate
passive-history/older-track evidence discrepancies. Five original saved places,
tracks/points and preferences were preserved across the certificate-compatible update.

## Background guidance and recording — earlier verification (2026-11-08)

This section and the final artifact section supersede earlier lifecycle, schema,
warning-count and APK claims below. Earlier sections retain the evidence from
prior unpublished builds; their APK hashes are historical, not the current build.

### Implementation and lifecycle

A single non-exported location foreground service now owns active destination
guidance and/or recording. `SessionCoordinator` serializes commands and durable
writes in application scope; screen ViewModels observe it. `MainActivity` owns a
separate foreground-screen location lease. The repository combines those leases
into one provider subscription. Leaving Map or the Activity is not an explicit
Stop; task dismissal leaves the service running (`stopWithTask=false`).

Guidance and recording have independent Pause/Resume/Stop. Pausing recording
keeps active guidance updating. With only a paused recording, GPS is released
when the Activity is not foreground, while the service keeps the notification's
Resume/Stop actions available. With neither session, the service and notification
stop; GPS remains only if a foreground screen requires it. No continuous wake
lock or battery-optimization exemption was added.

Starts/recovery require an explicit visible-app action. The manifest declares
foreground-service/location and notification permissions. Android 13+ notification
permission is requested contextually; denial allows the session with a warning.
No background-location permission is requested. Disabled location, permission
denial, stale fixes and provider errors have visible state. Notification actions
use immutable, per-session tokens so old actions cannot stop a replacement trip
or destination. Notification updates are deduplicated; compass/GPS callbacks no
longer flood Android's notification enqueue quota.

Room **v3** adds `session_state` and `track_points.segmentId`, with additive
v1→v2→v3 and v2→v3 migrations. Destructive fallback is removed. Atomic transactions
commit point, totals and session checkpoint together. Durable session data is
inside the existing backup-eligible database; backup/retention policy is unchanged.

Actual service ownership distinguishes a running session from process recovery.
Activity recreation/reopening retains the live owner and does not mark Interrupted.
Process initialization restores unfinished work as Interrupted; explicit per-feature
Resume retains the trip and begins a new segment. The service is non-sticky and
has no boot restart. No points/distance bridge known loss, Pause/Resume, clock
rollback, recovery or write failures. Source timestamps/monotonic sample IDs reject
duplicate/compass callbacks. Start/Resume reject a cached sample captured before
the action. Freshness is separate from the existing configured-interval and 4 m
movement filters: stationary fixes update GPS/guidance, while recording saves the
first point of a segment and then waits for qualifying movement. A loss generation
survives conflated lost→fresh emissions, preventing a hidden gap bridge.

### Executed checks and scope

Runtime coverage is **Android 17 / API 37, Google Play x86_64 emulators**. Movement
uses host-sent emulator geo fixes and the real fused provider; it is simulated
travel, not physical GPS accuracy testing. Runtime checks below used an isolated
debug AVD, except the explicitly identified production-signed upgrade/smoke.

| Check | Executed result |
| --- | --- |
| Migration preservation | v1→v3, v2→v3, v3 reopen preserve legacy rows, values and isolated DataStore bytes; unknown version 99 fails without deletion. Session/point/totals rollback and two-segment renderer checks passed. |
| Guidance alone, recording alone, both | Guidance distance changed and Room points accumulated after Home/Settings and display off. One service/provider, independent stopping and final cleanup passed. |
| Pause/Resume | Paused point count remained unchanged. Guidance continued while recording paused; recording-only Pause released the background GPS lease. Resume began a new segment. |
| Notifications | Actual service PendingIntents paused/resumed/stopped the intended feature. Old guidance/recording actions could not affect replacement sessions. Notification-denied scenarios continued with visible warnings. |
| Activity/task lifecycle | Activity recreation and `finishAndRemoveTask` retained the live service/owner; reopening reconnected without a duplicate session. |
| Secure screen lock | Temporary PIN on the isolated AVD: secure keyguard plus noninteractive display confirmed; guidance changed and track 25 accumulated 3 points, 307.5 m. Original no-credential/lock/timing settings restored. |
| Process interruption | Host intentionally force-stopped a live session, then separately rebooted a live session. Both instrumentation aborts are expected interruptions, not passing test counts. After reopen, explicit independent Resume retained track IDs 20/21, added a new segment, and preserved pre-interruption point IDs/coordinates/timestamps. No automatic service after reboot. |
| Permission/location loss | Denied coarse and fine permission rejected Start without creating a trip/service. Device location off/on produced visible loss and a new segment. Grants/settings restored. |
| Freshness fixtures | Isolated injected GPS-state fixtures checked duplicate/compass rejection, fresh stationary policy, stale 16 s rejection, cached pre-Resume rejection and coalesced lost→fresh gap handling. These are state fixtures, not real provider deliveries. |
| Storage failure | Temporary SQLite abort triggers checked owner-save cleanup and point/totals rollback, visible notification errors, same-trip Resume and zero-distance first point after recovery. Triggers removed; no user records deleted. |
| Earlier regressions | 11 saved-place/delete checks; numeric states; 12 numeric Map cell/theme checks; 32 label coverage/theme/zoom scenarios plus units/pan/toggle; measurement calculations and real marker drags/pan/actions/themes; 28 depth layout fixtures all passed. |
| Real multi-touch | Normal spread 10.000→11.622, pinch 11.622→9.415; measurement spread 10.000→11.634, pinch 11.634→9.449. A/B model coordinates unchanged. One-finger pan passed. No floating zoom buttons restored. |
| Historical named trip | Original debug trip ID 1, 5 points, 321.702 m retained exactly across schema/process checks. Test trip rows retained; other baseline rows snapshot-compared. |

Final Gradle validation with project-scoped JDK **17.0.21** passed:
`:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:app:assembleRelease`,
`:app:lintDebug`, `:app:lintRelease`, `:app:testDebugUnitTest`, and
`:app:verifyReleaseSigning`. The JVM test task is **NO-SOURCE**; no JVM tests were
executed. Instrumentation stages above are the executed tests. Lint has **0 errors,
80 Debug / 62 Release warnings**. The debug-only Compose fixture Activity is
non-exported and absent from the release manifest.

Failures found and corrected during implementation: notification enqueue flooding
and action-token generation race; API-26-incompatible location-settings call
(replaced with the existing AndroidX compatibility helper); warning priority;
coalesced GPS-loss gap detection; cached pre-Resume admission; and cleanup after
an ownership-write failure. The presentation test's occasionally empty accessibility
tree now uses an isolated debug-only Activity. No dependency upgrade was needed.

API 26/33/35 runtime image installation could not complete because SDK downloads
failed/timed out. The partial downloads are outside Git and download processes
were stopped. Lower-API runtime behavior is **not verified** by lint/build success.
Physical devices, Samsung battery management, prolonged Doze/manufacturer limits,
Android Task Manager Stop, abrupt low-memory kills and every accessibility/layout
configuration remain unverified. Force-stop/reboot recovery does not promise
uninterrupted execution or fabricate points across the interruption.

### Controlled signed upgrade and historical track evidence

Before installing over `XennMapPatch104Upgrade`, a local read-only instrumentation
helper signed with the existing identity captured its actual Room v2 rows. The
baseline was **5 saved places, 0 tracks, 0 points**. An in-place install of the
production-signed APK upgraded v2→v3 and preserved every saved-place field,
offline-region row and preexisting location-history row; only new location-history
samples were appended. Original empty track/point sets remained empty. The
helper and private snapshots stay outside Git and are not included in the APK.

Earlier screenshots showing three tracks do not have a matching database/AVD
snapshot establishing their provenance. That historical discrepancy remains an
**evidence blocker**, separate from this feature; no rows were recreated, removed
or inferred from names/screenshots. Controlled upgrade preservation is verified
against the current captured baseline, not against those historical screenshots.

The final production-signed app passed a guidance smoke check in the app, with
Settings foreground and display off. Reopening retained guidance; End removed
the service. It has **no active test session**, Current Location expanded and
GPS 11.19 N, 123.86 E → **107 m**. Notification permission was restored to its
prior denied state; connectivity, density 420, System theme/metres and test GPS
were restored. Debug AVD preferences were restored byte-for-byte; its retained
25 trips/121 points include only controlled additions to its original trip. The
debug AVD is stopped. No application data was cleared or existing records deleted.

### Files and evidence

Background-specific files (all under `app/src/main/java/com/xennmap/` unless noted):

- New `data/session/{SessionCoordinator,SessionForegroundService,SessionCommands}.kt`,
  `data/local/SessionStore.kt`, `data/local/dao/SessionDao.kt`,
  `data/local/entity/SessionEntity.kt`, `presentation/SessionBanner.kt`.
- Updated location data source/repository and interface, GPS models, Room database,
  track point entity/model/mappers and DI registration; thin NavigationSession and
  TrackingController facades; navigation state model.
- Updated `MainActivity.kt`, `app/src/main/AndroidManifest.xml`, AppViewModel/XennApp,
  screen ViewModels that previously owned location, Map shared guidance/segmented
  rendering, Navigation/Tracks interrupted-state text and Profile GPS explanation.
- New Android `MigrationSessionChecks.kt` and `BackgroundSessionChecks.kt`, updated
  platform runner/Patch104/DepthLayout checks, plus non-exported debug fixture host
  `app/src/debug/AndroidManifest.xml` and `testing/FixtureActivity.kt`.
- `README.md`, `RELEASE_NOTES.md`, this report. Earlier uncommitted numeric-depth,
  label, measuring and layout work is preserved; see historical sections below for
  those changes. Signing/version/dependency settings were not changed by this step.

Evidence directory: `$HOME/.cache/xennmap-background/` (outside Git). Principal logs:
`build-handoff.log` (final rerun: success in 18 s), `build-final.log`,
`build-presentation-host.log`, `regression-migration-session.log`,
`emulator-5558-background-*.log`, `more-checks.log`, `secure-lock.log`,
`regression-*.log`, `signed-upgrade-preservation.log`, `signed-smoke.log`,
`signature.log`, `lock-settings-restored.log`, `debug-preferences-restored.log`.
Intentional interruption aborts are documented in `more-checks.log`; earlier failed
runs are retained there as development evidence, not counted as final passes.
Private JSON snapshots contain exact persisted IDs, coordinates and timestamps.
Screenshots in its `screenshots/` directory:

- `signed-before-session.png`: signed Map before the session.
- `signed-guidance.png`, `signed-notification.png`: active guidance and notification.
- `signed-reopened.png`: reconnected session after app switch/display off.
- `signed-final-expanded.png`: final restored Current Location with 107 m; no session.

### Current working-tree inventory

The following is the complete unpublished v1.0.5 inventory, including work already
present before the background-session extension. It is not a claim that every file
was newly changed by the last step. Generated APKs, signing files, emulator data
and private evidence stay ignored/outside Git.

- `app/src/androidTest/java/com/xennmap/map/BackgroundSessionChecks.kt`
- `app/src/androidTest/java/com/xennmap/map/DepthLayoutChecks.kt`
- `app/src/androidTest/java/com/xennmap/map/LiveRecordingChecks.kt`
- `app/src/androidTest/java/com/xennmap/map/MeasurementChecks.kt`
- `app/src/androidTest/java/com/xennmap/map/MigrationSessionChecks.kt`
- `app/src/androidTest/java/com/xennmap/map/NumericDepthChecks.kt`
- `app/src/debug/AndroidManifest.xml`
- `app/src/debug/java/com/xennmap/testing/FixtureActivity.kt`
- `app/src/main/java/com/xennmap/data/local/SessionStore.kt`
- `app/src/main/java/com/xennmap/data/local/dao/SessionDao.kt`
- `app/src/main/java/com/xennmap/data/local/entity/SessionEntity.kt`
- `app/src/main/java/com/xennmap/data/session/SessionCommands.kt`
- `app/src/main/java/com/xennmap/data/session/SessionCoordinator.kt`
- `app/src/main/java/com/xennmap/data/session/SessionForegroundService.kt`
- `app/src/main/java/com/xennmap/presentation/SessionBanner.kt`
- `app/src/main/java/com/xennmap/presentation/map/ChartedDepthQuery.kt`
- `app/src/main/java/com/xennmap/presentation/map/DepthLabelSamples.kt`
- `app/src/main/java/com/xennmap/presentation/map/Measurement.kt`
- `app/src/main/java/com/xennmap/presentation/map/MeasurementCard.kt`
- `docs/PATCH_1.0.5_VERIFICATION.md`
- `.gitignore`
- `README.md`
- `RELEASE_NOTES.md`
- `app/build.gradle.kts`
- `app/src/androidTest/java/com/xennmap/bathymetry/BathymetryRegressionInstrumentation.kt`
- `app/src/androidTest/java/com/xennmap/map/MapRenderingChecks.kt`
- `app/src/androidTest/java/com/xennmap/map/Patch104RegressionChecks.kt`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/xennmap/MainActivity.kt`
- `app/src/main/java/com/xennmap/data/local/Mappers.kt`
- `app/src/main/java/com/xennmap/data/local/XennDatabase.kt`
- `app/src/main/java/com/xennmap/data/local/entity/TrackPointEntity.kt`
- `app/src/main/java/com/xennmap/data/location/LocationDataSource.kt`
- `app/src/main/java/com/xennmap/data/location/LocationRepositoryImpl.kt`
- `app/src/main/java/com/xennmap/data/maps/bathymetry/source/BathymetryBinaryGridReader.kt`
- `app/src/main/java/com/xennmap/data/navigation/NavigationSession.kt`
- `app/src/main/java/com/xennmap/data/preferences/PreferencesRepositoryImpl.kt`
- `app/src/main/java/com/xennmap/data/tracking/TrackingController.kt`
- `app/src/main/java/com/xennmap/di/AppModule.kt`
- `app/src/main/java/com/xennmap/domain/model/Gps.kt`
- `app/src/main/java/com/xennmap/domain/model/Navigation.kt`
- `app/src/main/java/com/xennmap/domain/model/Track.kt`
- `app/src/main/java/com/xennmap/domain/repository/LocationRepository.kt`
- `app/src/main/java/com/xennmap/domain/repository/PreferencesRepository.kt`
- `app/src/main/java/com/xennmap/presentation/AppViewModel.kt`
- `app/src/main/java/com/xennmap/presentation/XennApp.kt`
- `app/src/main/java/com/xennmap/presentation/common/FeatureAvailability.kt`
- `app/src/main/java/com/xennmap/presentation/dashboard/DashboardViewModel.kt`
- `app/src/main/java/com/xennmap/presentation/locations/LocationsViewModel.kt`
- `app/src/main/java/com/xennmap/presentation/map/MapEngine.kt`
- `app/src/main/java/com/xennmap/presentation/map/MapOverlays.kt`
- `app/src/main/java/com/xennmap/presentation/map/MapRenderer.kt`
- `app/src/main/java/com/xennmap/presentation/map/MapScreen.kt`
- `app/src/main/java/com/xennmap/presentation/map/MapViewModel.kt`
- `app/src/main/java/com/xennmap/presentation/navigation/NavigationScreen.kt`
- `app/src/main/java/com/xennmap/presentation/navigation/NavigationViewModel.kt`
- `app/src/main/java/com/xennmap/presentation/profile/ProfileScreen.kt`
- `app/src/main/java/com/xennmap/presentation/profile/ProfileViewModel.kt`
- `app/src/main/java/com/xennmap/presentation/tracks/TracksScreen.kt`
- `app/src/main/java/com/xennmap/presentation/tracks/TracksViewModel.kt`
- `app/src/main/java/com/xennmap/utils/GeoUtils.kt`

## Earlier pinch and recording investigation (historical verification)

The failed pinch check was a **test-injection problem**, not a product zoom
regression. No application source, dependencies, datasets or gesture settings
were changed for this investigation. Floating zoom buttons remain removed.

### Cause and controlled comparison

Inspected the bundled MapLibre 11.5.1 SDK source: `ScaleGestureListener.onScaleBegin`
requires a minimum span-change speed of **0.6 dp/ms** (0.9 dp/ms for angled motion
when rotation takes priority). At 420dpi the basic threshold is **1.575 px/ms**.
The old test expanded span by 18px per 25–50ms, below the threshold. Valid pointer
IDs 0/1, DOWN → POINTER_DOWN(index 1) → MOVE → POINTER_UP(index 1) → UP,
coordinates, timestamps and touchscreen source were checked. The corrected input
uses 40px span increments roughly every 8ms, with both pointers inside the open
map around screen y=1050 and x=180–820 on the 1080×2400 emulator.

The identical slow gesture was ignored by both an isolated MapLibre MapView
(no XennMap engine, measurement routing or overlay cards) and the real app. The
faster gesture worked in both. SDK zoom is enabled; camera bounds allow the tested
range. Parent/Compose interception is ruled out for this tested open area by
actual delivered gesture results. Programmatic camera positioning only establishes
the initial test pose; all following zoom changes come from injected multi-touch.

Final executed zoom values (spread increases zoom; pinch decreases it):

| Surface/mode | Slow spread | Fast spread | Fast pinch |
| --- | --- | --- | --- |
| Isolated MapLibre | 10.000 → 10.000 | 10.000 → 11.667 | 11.667 → 9.444 |
| Normal Map | 10.000 → 10.000 | 10.000 → 11.710 | 11.710 → 9.540 |
| Measurement with A/B present | — | 10.000 → 11.685 | 11.685 → 9.519 |

Inertia makes the final decimals vary between runs. Normal single-finger panning
passed. The exact measurement model was unchanged through both pinches. A native
`querySourceFeatures` equality assertion initially failed because tile geometry
is quantized differently at different zooms (example latitude 11.3300525 became
11.3300946); checking the actual navigation-entry MapViewModel confirms A/B never
moved. This test correction avoids weakening precision checks or changing product
behavior. Separate real drag tests assert each endpoint moves while the other
stays fixed, and that background panning leaves both unchanged. Planned-speed
editing, 10 km / 20 km/h = 30 min, coordinate editing, Swap, Reset, Close, both
themes and Map layers interactions passed. Closing measurement returns Current
Location; required attribution and removed-button/banner behavior remain intact.

### Live recording and persistence

On the separate debug AVD, `recording-live` exercised the actual app tracking
controller/repositories, real fused provider and Room database while the host
sent emulator geo fixes near 11.19N,123.86E every four seconds. Pause preserved the
point count; Resume recorded another point; Stop finalized the trip. Only that
newly owned track was renamed through the existing repository API:

**XennMap v1.0.5 pinch validation 1794100428057** — ID 1, **5 persisted points,
321.702 m**. Actual delivered fixes range from (11.1899983,123.8599983) to
(11.1899983,123.8629475); fused filtering means they need not equal the emulator
command coordinates exactly. This is simulated movement, not physical travel.

After force-stopping/restarting the app, `recording-persisted` verified the name,
completion state and exact point IDs, coordinates and timestamps. Existing track
rows/points and saved-place rows were snapshot-compared; none changed. This debug
AVD had no pre-existing tracks. Production records were not part of this recording test and were not modified.
A follow-up on XennMapPatch104Upgrade showed an empty Tracks list, unlike the
earlier three-track screenshots. Those historical rows were not verified here;
AVD/history continuity needs reconciliation before relying on that evidence. The named debug test trip is retained;
no app data was cleared. The previous production-UI-only history capture was
insufficient to prove a newly saved trip; these real persistence checks close that
gap without making tracking lifecycle changes.

### Checks and artifacts

Scoped JDK 17 builds: `assembleDebugAndroidTest`, `assembleRelease`, `lintDebug`,
`lintRelease`, `verifyReleaseSigning` passed; final test-source changes were rebuilt
and linted. Lint: zero errors, 78 Debug / 60 Release warnings. `testDebugUnitTest`
remains **NO-SOURCE**. Final runs of isolated pinch, normal/measurement pinch,
measurement gestures/calculations and cross-process recording persistence passed.
No debug crash was captured. Physical-device/multi-touch hardware testing, all
screen sizes, background tracking reliability and at-sea accuracy remain pending.

Changed in this investigation: MapRenderingChecks.kt, new LiveRecordingChecks.kt,
BathymetryRegressionInstrumentation.kt, README.md, RELEASE_NOTES.md and this report.
All earlier uncommitted product changes remain intact. No product source changed,
so the validated production APK is byte-for-byte unchanged: 1.0.5/code 7,
71,551,844 bytes, SHA-256 `b127c5abd746ebbe7ed31a656f364ab48fd12a3087b8d1b8d94f9f5b67177411`.
Release build/signature/metadata/zip alignment were reverified and the checksum
file regenerated. Signing certificate remains the existing production identity.
The signed app is left open on XennMapPatch104Upgrade with Current Location
expanded and GPS 107 m at 11.19,123.86. Five saved places remain. Density 420 and
connectivity remain unchanged; System theme/metre preferences were retained. The
debug AVD GPS fixture was restored and its named test trip retained. No commit,
push, tag, release publication, asset deletion or data clearing was performed.

Evidence outside Git: `$HOME/.cache/xennmap-pinch/`. Logs include
`pinch-isolated-verified.log`, `refine-final.log`, `measure-gestures-final.log`,
`measure-final.log`, `recording-live.log`, `recording-persisted-final.log`,
`recording-proof.json` and build/signature logs. Screenshots under
`screenshots/map-verification-refine/` show normal/measurement spread/pinch
before/after; `screenshots/map-verification-pinch-isolated/` shows the control
surface. `screenshots/named-trip-persisted.png` shows the retained named trip.

## Earlier UI refinement (historical verification)

Charted-depth explanations now live in Profile → About, after Data sources.
Required map attribution and existing source/license statements are retained.
Current Location and Selected Location share a compact icon/value/Depth/source
row with the existing validated state and unit formatter. The depth info dialog,
dedicated buttons, map-label text overlay, floating zoom buttons and standalone
GPS banners in measuring/guidance are removed. Depth-label units are shown in
Map layers and remain adjustable in Profile. Raster and contours remain disabled.

Planned speed is km/h throughout the measurement model/card. Duration uses
`distanceMetres / (speedKmh / 3.6) * 1000` milliseconds. The calculation test checks
10,000 m at 20 km/h equals 1,800,000 ms and formats as **30 min**. Nonfinite,
nonpositive and invalid speed/overflow checks passed. Updating restarts the
process and clears the old unpersisted measurement rather than reinterpreting
knots input. Endpoint and gesture interactions remain independent of GPS/depth.

Executed on scoped JDK 17: Debug, AndroidTest and Release builds; Debug/Release
lint (0 errors, 78/60 warnings), signing validation. JVM task: **NO-SOURCE**.
The first build caught and then corrected an Add import and misplaced argument.
Android emulator checks passed: 28 depth-state/theme/collapse fixtures; numeric
regressions; 12 selected coordinate/theme checks; measurement calculations and
real placement/both drags/pan/speed/editor/Swap/Reset/Close/theme checks; 32 PAR
label coverage/theme/zoom scenarios plus units, rapid camera changes and toggling;
11 isolated saved-place/track-delete regressions. A fixture initially read an empty
accessibility tree; foregrounding and waiting for idle produced 28 passing cases.

**Historical injection failure (resolved by latest checks above):** real injected multi-pointer DOWN/POINTER_DOWN/MOVE/
POINTER_UP/UP events reached the map, but camera zoom stayed 10.0 → 10.0.
Horizontal and diagonal injections failed. The test verified the SDK zoom gesture
setting was enabled. A diagnostic listener observed 23 events, including two
pointers; it was removed afterward. No gesture/dependency changes were made to
mask this result. The `refine` instrumentation stage retains the failing camera
assertion. Pinch usability is not verified and needs investigation before release.
A first event builder also had a coordinate naming collision; correcting it did
not resolve this failure. No physical-device pinch test was performed.

Production-signed API 37 emulator checks passed both themes, normal and roughly
346dp layouts, Profile About, expanded/collapsed Current Location, compact
Selected Location with its coordinates/actions, measuring and Home Dock guidance.
Removed banners/dialog/buttons were absent, and no GEBCO raster returned. GPS
showed 107 m at 11.19,123.86. Five existing saved places remained listed. Signed UI conversions displayed
107 m, 351 ft and 58.5 fm; metres were restored. Recording Start/Pause/Resume/Stop
controls were exercised, but the resulting history capture still listed only the
three previous tracks; new persisted points were not verified in this pass. The
required map-provider attribution button remained visible. No data was cleared.
Connectivity was not changed during these refinements; earlier offline results
below remain historical evidence, not new execution. Screenshot evidence is under
`$HOME/.cache/xennmap-refine/screenshots/`: matching before/after Light/Dark
expanded/collapsed views, after-selected-*, after-about-*, after-measure-*,
after-small-* and final-expanded. The eight user-provided images additionally
serve as the pre-change reference for the other targeted components.

Changed for this refinement: MapOverlays, MapScreen, Measurement,
MeasurementCard, ProfileScreen, DepthLayoutChecks, MeasurementChecks,
MapRenderingChecks, README, RELEASE_NOTES and this report. Prior uncommitted
v1.0.5 work and all datasets remain present. System theme, density 420, metres and GPS 11.19/123.86 were restored.
Connectivity stayed enabled. The app is open with Current Location expanded.
The crash buffer was empty and selected runtime tags showed no relevant errors.
The installed release is signed by
the existing production identity; metadata and size/checksum are recorded below.

## Earlier Current Location depth layout (superseded presentation)

The working coordinate-validated GPS depth now lives inside expanded Current
Location, below Accuracy/Speed/Heading and above Mark Location. The row uses a
waves icon, positive value with the existing unit formatter, Depth label and
GEBCO chart data supporting text. An accessible info button opens the source,
resolution and tide/clearance explanation. Collapsing hides the entire depth row.
Measuring/guidance keep their existing single compact GPS card because their
cards replace Current Location. Selected-point content and the map-label key
are unchanged. Querying, stale-result validation, grids and rendering are untouched.

Changed for this layout: MapScreen.kt, MapOverlays.kt, new DepthLayoutChecks.kt,
the existing instrumentation runner, README.md, RELEASE_NOTES.md and this report.
Earlier uncommitted v1.0.5 changes remain present.

Executed with scoped JDK 17.0.21 (Gradle 8.9 confirmed that launcher/daemon JDK):

- `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:app:assembleRelease`,
  `:app:lintDebug`, `:app:lintRelease`, `:app:verifyReleaseSigning`: passed.
  Lint: zero errors, 78 Debug / 60 Release warnings. Lint was rerun after adding
  the new presentation fixtures.
- `:app:testDebugUnitTest`: **NO-SOURCE**, no JVM tests executed.
- Android instrumentation on the existing isolated Debug AVD: 28 presentation
  fixtures passed (7 depth states × 2 themes × expanded/collapsed). These cover
  water/loading/unavailable GPS/land/outside coverage/NoData/query failure;
  missing-data and failure fixtures are isolated UI inputs, not invented grid data.
- Numeric regressions, 12 real selected-point/theme checks, measurement
  calculations and actual placement/both marker drags/panning/speed/Swap/theme/
  coordinate editor/Reset/Close checks passed. Preferences changed by those
  suites are restored in their existing cleanup blocks.

The production-signed APK was installed in place on the existing API 37 Upgrade
AVD, without uninstalling or clearing data. Live simulated GPS displayed 107 m
at 11.19,123.86, changed to 57 m at 12.5,121.5, showed land at 10.315,123.885,
and returned to 107 m. These remain the previously grid-verified coordinates.
Light/Dark expanded and collapsed views passed; no standalone GPS card remains
in normal Map mode. The map-label key remains visible while collapsed. Mark
Location opened its editor and was dismissed without saving. The info dialog
showed the source/limitations. Measuring retained one separate GPS card and Close
returned to the embedded row.
Guidance was also opened and ended: one compact GPS depth appeared, followed
by the embedded row after End. The saved-place list remained available.
System theme, metres, original label/saved-place settings and density 420 were
restored; connectivity remained enabled throughout. The signed app is left open
with Current Location expanded at 11.19,123.86 (107 m). The installed APK SHA-256
matches the local artifact. Captured crash buffer was empty; selected bathymetry,
depth-label, MapLibre HTTP and AndroidRuntime logs contained no relevant errors.

Narrow-layout checks used 1080px / 500dpi, approximately 346dp wide. The depth row
and Mark Location remained visible. Existing header/menu and bottom-tab crowding
at that width remains outside this layout change. Physical devices, every font
scale and API 26 runtime were not tested. GPS unavailable/NoData/query-error
presentation was fixture-tested; those failure conditions were not forced into
the production data pipeline in this layout pass. Offline connectivity was not
changed or retested here; earlier offline results below retain their stated scope.

Matching before/after camera captures and logs are outside Git at
`$HOME/.cache/xennmap-depth-layout/`. Screenshots include
`before-Light-expanded.png`, `after-Light-expanded.png`, Dark equivalents,
both collapsed variants, `after-small-expanded.png`,
`after-small-Light-expanded.png`, `after-source-explanation.png`,
`after-mark-location.png`, `after-measure.png` and `after-final-expanded.png`
in its `screenshots/` directory. Build/test logs are in the same cache directory.

## Two-point measurement extension

Added `Measurement.kt`, `MeasurementCard.kt` and `MeasurementChecks.kt`; extended
MapEngine touch routing, MapRenderer sources/images/layers, MapScreen controls,
MapOverlays and MapViewModel temporary state. GeoUtils clamps haversine rounding
at its numeric limits. Instrumentation runner/MapRenderingChecks and documentation
were updated. Existing pending numeric-depth and PAR-label work was preserved.

- A/B state and planned speed are in the Map ViewModel, independent of Room,
  preferences, GPS, navigation and tracking. Theme reloads and tab round trips
  retain it; Reset clears points/speed/results, Close clears the active tool,
  and process death discards it.
- Taps place A then B; endpoint press/drags capture their pointer while outside
  gestures retain MapLibre panning. Ordinary point/place inspection is bypassed
  in measuring mode. Coordinate dialogs provide a non-drag editing alternative.
- The measurement card replaces expanded location details; numeric GPS depth
  remains visible. Active guidance uses a compact summary with Pause/End controls.
  Map controls become a horizontal row while measuring. A/B letters are local
  bitmap icons, independent of downloaded glyphs; optional full marker captions
  and the detailed base map still use available map resources.
- Distance uses the existing spherical geographic utility and unit formatter.
  Bearing is initial true bearing, rounded modulo 360; coincident/antipodal
  endpoints have no unique displayed bearing. Antipodes are detected from
  coordinates, avoiding distance-roundoff errors. Ordinary connections follow
  sampled spherical geometry and are split at the date line; the ambiguous
  antipodal connection is only a display guide, not a unique route.
- Knots must be finite and greater than zero. Empty/nonnumeric/zero/negative/
  nonfinite values show “Enter a valid speed” without duration. Duration is
  `(metres / 1852) / knots`; overflow yields unavailable duration. No GPS/default
  speed is used. Converted units and these spherical estimates do not imply
  surveyed accuracy or safe passage around hazards.

### Executed measurement checks

The final Debug/Release builds, lint and signing checks passed with scoped JDK17.
Lint has zero errors and 78/60 warnings. JVM tests remain NO-SOURCE.

The `measure` instrumentation stage passed known equatorial/north/south distances
and bearings, swapping, coincident points, equatorial/nonequatorial/polar
antipodes, longitude wraparound, date-line segment splitting, invalid speed,
duration conversion and overflow. A 1° equatorial arc tested approximately
111195.08023 m; 10 knots gives 21614594 ms. Bearing 359.9° displays 0°, not 360°.

The `measure-gestures` stage passed real placement, dragging A and B, unchanged
endpoints during background panning, speed editing, Swap, both live themes,
coordinate Apply/Cancel, Reset and Close/source removal. It checked that marker
moves did not open point inspection. Initially the speed assertion read stale
emulator accessibility nodes despite a correct on-screen duration; the runner
now refreshes the accessibility cache before assertions. An independent review's
nonequatorial antipodal finding was fixed and covered by regression tests.

Existing suites were rerun: numeric regression stage, 32 label scenarios, 12
numeric point/theme checks, 11 saved-place/track-deletion checks, 7 provisioning
checks and 6 asset-consistency checks passed. No asset preparation was changed.

On the production-signed API37 emulator, actual keyboard entry, coordinate edits,
invalid zero speed, kilometre/nautical-mile preference changes, Light/Dark and
Profile round trips passed. A 500-density setting on the 1080px emulator tested
approximately 345dp width; the compact card controls remained usable. Existing
header/menu and bottom-navigation crowding at that width remains a broader layout
limitation. Default density420 was restored.

With system location disabled, after process restart to exclude a retained fix,
and with Wi-Fi/mobile data disabled/airplane mode ON, measurement still showed
**9.8 km / 63° true ENE / 1h 3m at an explicitly entered 5 knots**, using A
(11.19,123.86) and B (11.23,123.94). The GPS card correctly showed unavailable.
This tests local measurement, not uncached offline base-map coverage.

After the location-off test, emulator fused GPS failed to reacquire through an
app restart. A cold boot of the same AVD (no wiping/uninstalling) restored 107 m
GPS depth. The signed app then passed compact guidance Pause/Resume/End and
recording Pause/Resume/Stop alongside active measurement, producing an isolated
4-point / 222 m trip while retaining the earlier 221 m and 331 m tracks. Signed
endpoint drags were also exercised before restoring the final geographic example.
This emulator reacquisition limitation remains; no location lifecycle code was
changed.

System location/connectivity, System theme and kilometre preference were restored.
That earlier measurement session left the app open with that temporary example. Its APK's installed
hash was checked against the local artifact. No records were created by measuring;
five existing places remained present. Real-world/physical-device accuracy,
all accessibility scales, antipodal/date-line marker gestures and native-map FPS
remain unverified. Background tracking limitations are unchanged.

Measurement evidence is under `$HOME/.cache/xennmap-measure/`: calculations.log,
gestures-final.log, final-build.log, production.log and screenshots including
`final-example-Light.png`, `final-example-Dark.png`, `production-small.png`,
`production-offline.png` and `final-open-example.png`. The app crash buffer was
empty. The following depth/label details and prior signed-build guidance/recording
observations remain applicable; measuring does not change those data pipelines.

## Current behavior and changes

The completed GPS-position and inspected-point numeric cards remain available.
Scattered map labels are now independently available through Depth labels in
Map layers and Profile. An unset preference defaults **OFF**; explicit saved
values are retained. Switches synchronize through the existing DataStore key.
Field-specific writes preserve unrelated stored layer settings, including raw
legacy raster preferences. Raster rendering is still forcibly masked OFF;
contours and raster legends remain absent.

New `DepthLabelSamples.kt` implements the regional mask, stable cell samples and
unit-independent eight-batch LRU cache. `MapEngine.kt` requests work after camera
idle, debounces for 200 ms and cancels/invalidate requests on movement, disabling
or destruction. Generation and grid reads run on IO; request generation and
cancellation prevent late publication. Country views below zoom 9 have no labels.
Sampling uses a globally anchored power-of-two cell stride targeting roughly
96 dp spacing, coarsened to at most **128 candidate reads/output samples** per
viewport (stricter than the planned 512-read ceiling). Small pans retain cell
anchors; unit changes only reformat cached elevations.

`MapRenderer.kt` adds one GeoJSON source and SymbolLayer, below base symbols and
application markers. It uses the existing Noto Sans font, theme-specific colors
and halos, native collision handling and no overlap/ignore-placement overrides.
Best-effort marker suppression projects up to 512 prioritized obstacles; it does
not query rendered city features or grids per frame. Top controls and bottom
information panels also suppress labels. These rules do not guarantee perfect
placement for every viewport, device size or marker count.

Other extension edits: MapScreen/MapOverlays, MapViewModel, ProfileScreen/
ProfileViewModel, FeatureAvailability, PreferencesRepository/interface and
implementation, NumericDepthChecks and MapRenderingChecks, README, release notes
and this report. Earlier pending numeric-depth/version changes remain included:
ChartedDepthQuery, BinaryGridReader error handling/classification, instrumentation
runner, version 1.0.5/code 7 and `.kotlin/` ignore rule. No dependency, signing,
manifest, backup-policy, schema, tracking-lifecycle or map-style changes were made.

## Geographic definition and actual gaps

Boundary source: [DOST-PAGASA's official PAR explanation](https://www.pagasa.dost.gov.ph/learning-tools/philippine-area-of-responsibility),
verified 2026-11-07. Its six vertices in **latitude, longitude** order are
(5,115), (15,115), (21,120), (25,120), (25,135), (5,135), closed back to the first.
[PAGASA's tropical-cyclone report](https://pubfiles.pagasa.dost.gov.ph/pagasaweb/files/tamss/weather/tcsummary/ARTC2019_web.pdf)
describes rhumb-line edges. The implementation evaluates the diagonal in Mercator
coordinates, rather than treating it as a straight latitude/longitude segment.
PAGASA supplies the responsibility-region definition, not these depth values.

**PAR is meteorological responsibility, not Philippine territorial waters.**
Only label samples inside PAR and valid underwater bundled GEBCO cells are used.
The original grids cover [4,21.5)°N × [116,127)°E. Thus labels have a southern
limit of 5°N, the PAR diagonal removes a northwest wedge, and there is no label
data for PAR north of 21.5°N, east of 127°E or in its unbundled western strip.
No extra depth dataset was downloaded, and nothing is extrapolated into gaps.
The schematic coastline asset is not used as a maritime boundary.

| Coordinate | Bundled signed elevation | Coverage result |
| --- | ---: | --- |
| 11.19,123.86 | −107 m | PAR/grid overlap; GPS 107 m; labels sample nearby distinct cell centres |
| 12.5,121.5 | −57 m | PAR/grid overlap |
| 11.5,123.5 | −32 m | PAR/grid overlap |
| 21.2,120.2 | −2620 m | Northern PAR/grid overlap |
| 10.315,123.885 | +36 m | Source-classified land; no depth label |
| 4.5,123.0 | −4982 m | Valid grid, outside PAR: numeric GPS works, map labels excluded |
| 20.0,116.5 | −1068 m | Valid grid, outside PAR diagonal: map labels excluded |
| 23,130 | No bundled tile | Inside PAR, outside bundled coverage: no labels |

Label values were checked at **the feature's own coordinates**, not the GPS fix.
Integer negative elevations become positive magnitudes. Nonnegative cells,
−32768 NoData, unavailable tiles and errors produce no labels. The retained
15-arc-second source is roughly 450 m resolution: land/water classification is
coarse and does **not** provide coastline precision. Conversion decimals in feet/
fathoms do not add source precision. GEBCO estimates are not surveyed nautical
soundings, live sonar, tide-adjusted depths or under-keel clearance.

A full scan from the numeric implementation found no NoData cells within bundled
coverage (11,088,000 cells; 316,800 northern padding cells outside coverage).
Isolated signed-int16 fixtures test NoData and zero; no source assets were edited
to manufacture these cases. Source-grid consistency is not real-world accuracy.

## Executed build and regression checks

Scoped Eclipse Adoptium JDK **17.0.21**; Gradle 8.9, installed Android SDK 35.
Launcher/Daemon JVM selection was confirmed; system Java was not changed.

- Debug APK, debug instrumentation APK, Release APK and release-signing check:
  **passed**.
- `:app:lintDebug` / `:app:lintRelease`: **passed**, zero errors;
  **78 Debug / 60 Release warnings** remain.
- `:app:testDebugUnitTest`: **NO-SOURCE**, no JVM unit tests executed.
- Python asset consistency: **6/6 passed**; checks include all grid cells against
  retained NetCDF, all 199 asset hashes, raster coverage/TMS keys and pixels.
- GEBCO/provisioning instrumentation: **7/7 passed**, including corrupt/partial
  recovery and preservation of unrelated files in isolated fixtures.
- Existing saved-place/track-deletion regressions: **11/11 passed**, including
  empty/reopened databases, user-place persistence, selected-track point cascades,
  dialog Cancel/Back/outside/confirmation, failure and duplicate handling.
- Updated numeric regression stage: **passed**; includes PAR exclusions, bounded
  samples, exact-cell elevations, cache reuse, all units, sign/NoData/zero/error
  handling, query deduplication and stale-result protection.
- Label runtime stage: **32/32 coverage/theme/zoom scenarios passed** at zooms
  6/9/12/15, with individual source-feature coordinates checked against grids.
  It also checked all units, rapid 12-position pan/zoom and toggle-OFF cancellation.
- Existing numeric Map stage: **12/12 coordinate/theme checks passed**, including
  land/outside coverage, camera/MapView preservation and raster absence.
- Actual Map/Profile switch synchronization, enabled/disabled states and label
  ON persistence across process restart: **passed** on the debug AVD.

Platform runner stages: `numeric`, `labels`, `patch104`, `numeric-map`; no stage
argument runs provisioning checks. For example, on an isolated compatible debug
app/test pair:

```sh
adb shell am instrument -w -e stage labels \
  com.xennmap.test/com.xennmap.bathymetry.BathymetryRegressionInstrumentation
```

Initial build failures (MapLibre setter API, a missing test import and indentation
lint errors) were corrected; the final full build/lint run passed. A read-only
review found no important functional blocker; its bounded-work, obstacle and
stable-thinning observations were addressed.

## Production-signed emulator verification

Existing API 37 AVDs `XennMapPatch104Debug` and production-compatible
`XennMapPatch104Upgrade` were used sequentially, without wiping or uninstalling.
The final signed APK installed in place with the existing identity; the installed
APK hash matched the local checksum reported below. Five places,
including the genuine Home Dock sharing a legacy name, remained intact.

The signed build displayed labels, GPS 107 m, conversions to 351 ft/58.5 fm,
and readable Light/Dark maps. Both switch locations and restart persistence were
checked on the debug build; the signed build's Map control enabled the layer and
its Profile unit controls reformatted it. Raster remained OFF/unavailable.

With Wi-Fi/mobile data disabled and airplane mode enabled, Android reported
**Active default network: none**. Cached-font labels remained visible around
Bantayan. GPS 4982 m still worked at 4.5,123 while labels were absent at that
outside-PAR camera; returning to Bantayan restored labels offline. Connectivity
was restored. The existing Online badge can lag rapid toggles, so system network
state was used as evidence. Neither bundled grids nor these labels provide
nationwide offline base maps; fresh/uncached glyphs and detailed map resources
can require networking. Earlier Basco checks showed missing uncached streets,
then usable cached streets after reconnecting.

With labels enabled, Home Dock guidance still showed its straight-line bearing/
distance and the independent numeric GPS card. Recording/pause/resume/stop created
an isolated **4-point / 221 m** test trip while preserving the original
5-point / 331 m trip. No saved places or tracks were deleted. Guidance is not
obstacle-aware routing. Background/screen-off tracking remains unsupported.

During the earlier label-only verification, System theme, metres, saved-place visibility and label-OFF setting were
restored on the production AVD; the debug AVD's original DataStore bytes were
restored. That earlier run left the signed app open with the 107 m GPS reading; the current
measurement example is described above. No production
crash appeared in the captured crash buffer.

### Measured performance and limits

Final debug runtime captured 35 idle generation/update requests: **0–11 ms,
median 1 ms**, excluding the 200 ms debounce. Nonempty requests were 1–11 ms on
the warmed emulator. An earlier initial run reached **137 ms**. These timings
include background generation plus publication, not time spent fetching map
resources or a MapLibre frame-rate measurement. Production unit/theme returns
logged zero candidate reads for cached batches, confirming cache reuse.

Six signed-build swipe gestures completed without a freeze. Framework gfxinfo
captured only **7 frames, 4 deadline misses**, p50 16 ms / p95 32 ms; that tiny
framework sample is not statistically meaningful and does not measure the native
map surface's FPS. No 60-fps or physical-device responsiveness claim is made.
Broader profiling on real devices remains necessary.

### Screenshots and logs

Local evidence: `$HOME/.cache/xennmap-105/`, outside Git. Useful screenshots:

- `screenshots/labels-production-Light.png`, `labels-production-Dark.png`:
  matched signed-build camera with numeric GPS, map labels and both themes.
- `screenshots/labels/LIGHT-bantayan-6.0.png`, `LIGHT-bantayan-9.0.png`,
  `LIGHT-bantayan-12.0.png`, `LIGHT-bantayan-15.0.png`, plus DARK equivalents:
  country exclusion/density and legible text. Source-feature checks alone are
  not treated as proof that glyphs rendered; these captures were also inspected.
- `screenshots/labels-production-offline-final.png`,
  `labels-production-outside-par-offline.png`: offline labels and a mask gap
  where numeric GPS still works.
- `screenshots/labels-restart-on.png`, `labels-guidance.png`,
  `labels-recording.png`, `labels-final-open.png`.

Logs include `labels-verified-build.log`, `labels-runtime-final.log`,
`labels-numeric-final.log`, `labels-point-regressions.log`, `labels-controls.log`,
`labels-production.log`, `labels-preservation.log` and performance logs.

## Verified local artifact and remaining limits

- `dist/XennMap-v1.0.5.apk`: **603,587,094 bytes** (575.6 MiB), byte-identical
  to `app/build/outputs/apk/release/app-release.apk`. The former 71,568,360-byte
  cache-only v1.0.5 artifact has been replaced; v1.0.4 remains unchanged.
- SHA-256: `e6fbcf7c53e70020156f1fb3da03515a5ff4c07098db10f80b22f2064ec78898`.
- Checksum file: `dist/XennMap-v1.0.5.apk.sha256`, regenerated after the copy and
  matching both APK copies.
- Same-size corrupt-map native crash remains a release blocker; see the final
  integrated-basemap section above. This is a packaging candidate, not release-clear.
- `apksigner`: valid APK v2 signature, one production signer. Certificate SHA-256
  `b2ef03ab8b7255f946fafa50f84c34df07b26dad88715d7a229dbb9e01aaf256`,
  matching published v1.0.3/v1.0.4. Signing material stays outside Git.
- `aapt`: `com.xennmap`, 1.0.5/code 7, minSdk 26/target 35.
  `apkanalyzer manifest debuggable`: false. `zipalign -c 4`: passed.

Physical-device/at-sea accuracy, precise coastline exclusion, every accessibility
scale and device layout, API 26/33/35 runtime behavior and native-map FPS remain
unverified. Collision handling is best effort, including at most 512 marker
obstacles; beyond that, full marker avoidance is not guaranteed. No complete PAR
or nationwide offline depth/base-map coverage is claimed. Static query failures
in the numeric card still require movement/GPS restart or point reselection.

Availability: keep `numericDepthEnabled=true`, `depthLabelsEnabled=true`, and
`bathymetryControlsEnabled=false`. The map-label preference is independently
opt-in. Turning label availability false masks the layer and disables its
controls; it must not be used to enable raster. Future raster restoration requires
a deliberate flag change and review of dormant raster-dependent information
panels; raw ON preferences may then apply. Do not clear data. Download UI remains
removed and needs a separate explicit product decision.
