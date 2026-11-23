# XennMap v1.0.5 release preparation

**Release decision: stable publication authorized with known defects accepted.** The physical stationary
recording test exposed substantial GPS-drift distance accumulation.

Release metadata: `com.xennmap`, version **1.0.5 / code 7**, min API 26,
target/compile API 35. The final release commit and artifact are identified by the GitHub release.
This report supersedes the historical v1.0.3 release-preparation report for this
candidate. Detailed historical evidence remains in PATCH_1.0.5_VERIFICATION.md.

## Scope and provenance

Preparation started from main at `53021e39f9453d0b8eb8dda79f9ffce5a1372691`,
preserving the existing unpublished working tree. The checkpoint at
`~/Projects/XennMap-checkpoints/20261108-v1.0.5-pre-offline` still contains its
source snapshot, Git history bundle, diff and inventories. No national map was
regenerated. Current map: 563,662,848 bytes, 1,143,439 tiles, source zooms 0–14,
2026-11-07 OSM extract; SHA-256
`f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11`.
Whole-Philippines base-map preparation, coastline derivation and license notices
are described in `tools/basemap/README.md` and the bundled `basemap` notices.

## Focused release fix

MapLibre Android 11.5.1 builds its default attribution menu from HTML anchors;
the retained MBTiles metadata credits are plain text. Adding attribution to an
inline GeoJSON source did not reach the native source on the emulator, so that
attempt was reverted. The existing attribution button now supplies an explicit
bundled-map credit menu with OpenStreetMap copyright, ODbL, MapLibre and Shortbread
links. The database bytes and rendering resources are unchanged. Custom online
styles continue using the provider/SDK attribution menu. Opening a legal web page
requires networking; the credit names remain visible offline.

## Release concerns and gates

- **High: stationary recording overcounts distance.** Owner confirmed the phone
  stayed stationary. A 27 min 39 sec Samsung session saved 116 points and
  **885.34 m**, although all points remained within **16.39 m** of the median
  position and reported accuracy was **13.27–23.50 m**. The verified 904.55-second
  locked interval contained 67 persisted points and **500.24 m** of accumulated
  drift. Haversine recomputation matches the database total; IDs/timestamps are
  unique and increasing. The problem is movement/noise discrimination, not
  fabricated timestamps or an arithmetic mismatch. Both v1.0.4 TrackingController
  and the current SessionCoordinator use a 4 m movement threshold, smaller than
  the observed uncertainty. No recording-policy change was made during this audit:
  it needs a focused accuracy-aware policy and replay/physical validation before
  release. The new test trip (ID 6, “Trip Nov 23, 13:14”) is preserved on the phone.
- Physical acceptance was executed on **SM-A035F, Android 13/API 33, ARM64**.
  Signed v1.0.4→v1.0.5 migration preserved all four genuine places, the original
  track/203 points, every pre-existing history row, and initial raw preferences.
  Both map themes, attribution, km/h measuring, actual notification Pause recording
  and Stop guidance, independent recording continuation, Resume and final cleanup
  passed offline. Android confirmed asleep, securely locked and foreground service
  present at all 15 minute checks. The physical gate is **not passed for distance
  accuracy**, despite successful continuity. This was USB charging, not an
  unplugged/OEM-Doze or at-sea test; OS fused fixes do not establish satellite
  acquisition accuracy. No battery exemption or pattern change was made.
- Android backup remains enabled. The shared-preference exclusion does not cover
  DataStore under `files/datastore`; database/user data and provisioned map files
  remain eligible. The large map can exceed Android cloud backup's 25 MB quota.
  This is a source-level risk; backup transport/restore has not been tested.
  No backup or data-retention policy was changed.
- MapLibre can retain an open MBTiles connection until process death. Live repair
  is safely refused when a descriptor remains open; save/stop sessions, force-stop
  and reopen. Do not clear app data. Hot replacement is not promised.
- Historical missing-track evidence remains unresolved. New controlled tests do
  not explain or close that historical discrepancy.
- A short physical test cannot establish marine accuracy, all Samsung battery
  policies, prolonged Doze behavior or every Android/OEM version.

## Source hygiene and reproducibility

Secrets, keystores, local properties, APKs, MBTiles, Gradle/build caches and dist
outputs are ignored. Required Kotlin, styles, glyphs, sprites, notices, manifests,
preparation scripts, regression sources and GEBCO source packages belong in the
reviewed source changes. There were no tracked-file deletions at audit start.
The actual signing-password bytes were scanned privately against publish-candidate
files and decompressed APK entries, without printing credentials. Evidence is in
`~/.cache/xennmap-release-105/`, outside Git. Helpers and private device database
snapshots also stay outside Git and are not release assets.

A fresh clone needs the ignored prepared MBTiles at the manifest's exact path:
restore the verified package or follow `tools/basemap/README.md` with the dated
inputs. Run `python3 gebco-pipeline/prepare_android_assets.py` for retained GEBCO
packages. Preparation must match manifest sizes/checksums; raw national generation
was not repeated in this release audit. The MIT application license does not
relicense OSM/ODbL data, Shortbread CC0, Noto OFL or GEBCO data. Distribute the
required notices and provide the derived database under ODbL; it is included in
the APK at `assets/basemap/ph/philippines.mbtiles` and can be extracted as a ZIP
entry. Do not upload private signing material.

## Candidate artifact and validation

Clean-source build with prepared assets and cached dependencies passed using scoped
JDK 17.0.21 in **5 min 56 sec**: production-signing validation, Release/Debug and
Android-test assembly, Debug/Release lint, and the unit-test task. Lint has zero
errors, 96 Debug/78 Release warnings and one informational item per variant. JVM
unit tests are **NO-SOURCE**, not executed passing tests. Six Python style checks
passed. The final test-only accessibility-wait rebuild also passed; its first
attempt failed compilation and was corrected before producing the test APK.

Final candidate: `dist/XennMap-v1.0.5.apk`, **603,603,554 bytes** (575.64 MiB).
SHA-256: `f770deabcf7073ca759d9cfc4e0a4f66ca47f13bb6ed2b6bfebe3fe2f3803834`.
APK metadata: `com.xennmap`, **1.0.5/code 7**, min 26/target 35, non-debuggable.
V2 signature and APK 16 KiB alignment verification passed. Certificate SHA-256:
`b2ef03ab8b7255f946fafa50f84c34df07b26dad88715d7a229dbb9e01aaf256`.
No signing identity was replaced. Actual 16 KiB-page runtime remains untested.

All **405** final packaged basemap manifest entries match their hashes. All
retained GEBCO/bathymetry entries match the preceding candidate. No APK entries
were removed. Compared with the physically tested attribution-only APK, final
changes are the local-storage footer wording, compiled DEX/baseline profile, and
AGP VCS metadata (`NO_SUPPORTED_VCS_FOUND` in the clean snapshot); no map or depth
data changed. The footer now says saved locations are stored locally, consistent
with the existing backup disclosure. No privacy or backup policy was altered.

The physical Samsung passed the background-continuity and preservation checks on
attribution-only SHA-256 `78e8dda60b3a2839637051c15b00f5ecbf7b7d637bd11771628e1c4f9c0baa7b`,
but failed stationary-distance acceptance. It was restored to original non-camera
preferences exactly and camera within 1e-9 degrees, original connectivity and
notification-permission state; audit helper packages were removed. Its test trip
was retained. The newer footer-only APK passed isolated production API 37 in-place installation,
installed-hash comparison, cold repair and repeated same-size corruption recovery,
row/preference preservation and offline Light/Dark smoke checks. It was left open
with Current Location expanded, connectivity/System theme restored and no service.
Do not imply the physical phone ran that exact final hash.

API 26 passed 14/21 distinct Debug stages; seven failed/incomplete UI, rendering
and dependent background-proof checks remain. Some failures are established
harness limits (unsupported GPS shell command, short style timeout); other causes
remain unconfirmed. Full minimum-API acceptance is not established. API 35 was
not run. Dark-theme labels show a red/green software-emulator rendering anomaly
not present in the physical Samsung capture; investigate before publication.

Detailed per-scenario execution and remaining lower-API limitations are recorded
in `PATCH_1.0.5_VERIFICATION.md`. Source-level review is not device verification.
The owner explicitly chose stable publication as-is after reviewing these defects.
This acceptance does not turn failed checks into passes. Earlier candidate hashes
in this report remain historical; use the public release checksum for the final build.
