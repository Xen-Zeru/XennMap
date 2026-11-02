# XennMap v1.0.4 verification record

Pre-publication verification record for versionName **1.0.4**, versionCode **6**,
package `com.xennmap`. The maintainer authorized final review, commit, an exact-
commit production rebuild, a normal branch push, a new v1.0.4 tag and publication.
Published v1.0.3 remains unchanged.

**The candidate size/checksum below record the earlier uncommitted build.**
The final APK is rebuilt after this report is committed; its authoritative
checksum is the `XennMap-v1.0.4.apk.sha256` attached to the GitHub release. The
release/tag and embedded APK revision identify the final source commit. This
avoids embedding a self-referential final commit/checksum in the same commit.

## Findings and changes

`XennMapApplication.onCreate` launched `seedDemoPlaces()` on every process start.
The repository checked whether Saved Places was empty, then inserted four samples.
Deleting all places therefore allowed them to return on the next startup.

Removed that startup call, its injection and the seeder implementation/interface.
No startup path now inserts locations. Locations shows a real total count and a
helpful empty state with **Save your first place**, opening Map to mark GPS or
long-press a position. Empty search/filter results are distinguished from an
empty collection. The default map camera remains unchanged.

The historical rows have ordinary IDs, timestamps and visible fields, with no
trusted fixture-origin marker. Even exact names/coordinates do not establish
ownership. **No legacy rows are automatically removed.** Genuine records,
including ones named Home Dock, are preserved. Users can delete unwanted old
samples explicitly, and the app will not recreate them. Android backup/transfer
can restore pre-existing records; fresh-install empty-state checks use a fresh
app database without restored data. Backup policy was not changed.

There is one track-delete UI path, the history-card icon on Tracks. There is no
separate track detail delete screen; View on Map adds no deletion action. That
icon now requests confirmation rather than deleting directly. The shared
`ConfirmDialog` is reused with **Delete track?**, the track name, permanent-point
removal explanation and Cancel/Delete actions. Its added optional busy/error
parameters preserve existing saved-location dialog behavior by default.

Before confirmation, Cancel, Back and outside dismissal make no repository call.
Confirmation claims an in-progress state synchronously, preventing duplicate
submissions; buttons/dismissal are disabled while the confirmed operation is
running. Success is shown only after a positive DAO row count. A missing track
or exception is shown visibly, with retry available and no false success.
Errors use a polite accessibility live region. Request and confirmation both
check the live tracking controller; recording or paused current tracks cannot
be deleted, and their list icon is disabled.

The existing Room `track_points.trackId` foreign key cascades deletion from
one selected parent track. That atomic cascade is retained. The DAO now returns
its affected-parent count, exposed as a repository Boolean. No database schema,
version or migration was changed; no bulk-delete or startup cleanup was added.

## Files changed

- `app/build.gradle.kts`: 1.0.4 / code 6; existing signing identity retained.
- `XennMapApplication.kt`, `data/repository/SavedPlaceRepositoryImpl.kt`,
  `domain/repository/SavedPlaceRepository.kt`: remove automatic samples.
- `domain/model/Units.kt`: remove obsolete seeded-place comment.
- `presentation/locations/LocationsViewModel.kt`, `LocationsScreen.kt`: total
  count, helpful empty state/action and empty-filter distinction.
- `presentation/tracks/TracksViewModel.kt`, `TracksScreen.kt`: confirmation state,
  duplicate protection, failure feedback and active-recording checks.
- `domain/repository/TrackRepository.kt`, `data/repository/TrackRepositoryImpl.kt`,
  `data/local/dao/TrackDao.kt`: affected-row result; existing cascade retained.
- `ui/components/Common.kt`: optional async confirmation/error/busy support.
- Android test runner and `map/Patch104RegressionChecks.kt`: focused database,
  ViewModel and real Compose dialog regression coverage without new dependencies.
- `README.md`, `RELEASE_NOTES.md`, this report: current patch behavior/results.

Java paths above are relative to `app/src/main/java/com/xennmap/`; tests are under
`app/src/androidTest/java/com/xennmap/`.

## Executed automated checks

Used the existing project-scoped Temurin JDK 17; system Java was unchanged.
Executed Debug and production-signed Release assembly, both lint variants,
Android test APK assembly and `testDebugUnitTest`. Builds passed. Lint results:
**0 errors / 80 Debug warnings**, **0 errors / 60 Release warnings**.
`testDebugUnitTest` was **NO-SOURCE**, not an executed passing JVM suite.

The platform Instrumentation runner's new `patch104` mode executed **11/11 checks**
on a dedicated XennMapPatch104Debug AVD. It uses its own file-backed Room database,
real repositories, a controlled failure/delay wrapper, an isolated ViewModel and
actual TracksScreen/ConfirmDialog UI. It never deletes target-app/user records.
The fixture database is closed and only its newly created test cache directory
is removed afterward.

Checks passed:

1. Empty storage and a user-created Home Dock survive database reopen; emptying
   it remains empty after another reopen.
2. Requesting/dismissing a deletion makes no delete call or data change.
3. Repeated confirmation calls submit once; only the selected track/points
   disappear, with other tracks/points and saved places unchanged.
4. Injected failures remain visible and retryable without data loss or success.
5. A missing track does not report success.
6. Active and paused recordings reject deletion.
7. Actual dialog Cancel preserves all rows.
8. Actual dialog Back preserves all rows.
9. Actual dialog outside dismissal preserves all rows.
10. Actual dialog failure is visible and leaves all rows unchanged.
11. Actual dialog confirmation deletes only the selected parent and points.

Run only on an authorized test emulator:

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s TEST_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s TEST_SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s TEST_SERIAL shell am instrument -w -e stage patch104 \
  com.xennmap.test/com.xennmap.bathymetry.BathymetryRegressionInstrumentation
```

Do not install a Debug APK over a differently signed existing app or clear data
to bypass signature checks. These tests verify database/software behavior, not
physical-device sailing or background-recording reliability.

## Earlier signed candidate verification

Local artifact: **`dist/XennMap-v1.0.4.apk`**, **71,519,076 bytes**.

```text
APK SHA-256:
5f8fc079a1e4c364100de2fb5c1f8f4a1a0c9993c7c869ccc2ea3667a354a7d8

Production certificate SHA-256 (same as v1.0.3):
B2:EF:03:AB:8B:72:55:F9:46:FA:FA:50:F8:4C:34:DF:07:B2:6D:AD:88:71:5D:7A:22:9D:BB:9E:01:AA:F2:56
```

`apksigner verify --verbose --print-certs` passed with the existing production
signer. Binary badging verifies `com.xennmap`, 1.0.4/code 6, minimum SDK 26 and no
debuggable flag. ZIP alignment passed. The checksum sidecar is beside the APK.
This checksum belongs to the pre-commit candidate. The final publication
procedure rebuilds from the release commit and generates a fresh checksum. Private signing configuration and keys
remain excluded from Git; no secret was displayed or uploaded.

The original v1.0.3 APK still has SHA-256
`25c36100465372cc09a28d51afed810e42bedff6f5e16838ff05a667c3b3d561`.
Source datasets, 198 grids, MBTiles, coastline, provisioning/query infrastructure,
downloaded-map infrastructure and layer restrictions were preserved.

Local evidence is excluded from Git under `$HOME/.cache/xennmap-patch-104/`,
including build/test logs, `regressions.log`, signature/badging/alignment results,
and screenshots. Existing emulator/application data was not cleared or removed.

## Executed signed-release UI checks

On the separate **XennMapPatch104Release** API 37 AVD, installed the signed APK
fresh, without touching the existing XennMapProduction103 AVD:

- Saved Places showed **0 saved on this device**, **No saved places yet** and
  **Save your first place**. Restarting still showed zero.
- The action opened Map; a manually saved **Home Dock** survived a process restart.
  Explicitly deleting that user fixture emptied the list, which stayed empty
  after another restart. No sample reappeared.
- Saved another user place by long-pressing Map, demonstrating the non-GPS save
  path. Started a test recording; its deletion control was disabled both while
  recording and paused, then enabled after Stop.
- Requested deletion of the stopped track, checking the title, selected name and
  permanent-deletion explanation. Cancel, Back and tapping outside preserved the
  track. Explicit Delete removed it; the other saved place remained.

The emulator supplied an initial GPS fix, but new fixes became intermittent after
repeated process restarts. The later UI recording had zero points. Nonzero-point
cascade/preservation was verified in the real Room regression fixtures (two
points per track), not inferred from that zero-point UI recording. GPS/tracking
source was not modified to work around the emulator behavior. No physical-device
GPS/background recording reliability is claimed.

Local UI harness adjustments handled asynchronous GPS acquisition and inherited
accessibility enabled state correctly; these were outside the repository and did
not change app behavior. A headless emulator port collision required restarting
only the new test AVD on another free port, without a data wipe. Existing app data
was not cleared. Screenshots include `release/fresh-empty.png`,
`release/emptied-restarted.png` and `release/confirm-Cancel.png` under the local
evidence directory.

## Executed signed upgrade check

On the separate **XennMapPatch104Upgrade** API 37 AVD, installed the original
v1.0.3 production APK, observed its four historical sample rows, and explicitly
created a new user place also named **Home Dock**, with the note **Genuine upgrade
fixture**. This produced five saved places. The note/search distinguished the
user-owned record from the pre-existing same-name row.

Installed the signed v1.0.4/code 6 APK using `adb install -r`, with no uninstall
or data clearing. All five places remained. Searching the genuine note still
showed the user-created Home Dock. Cleared the temporary search afterward. The
four ambiguous legacy rows were retained intentionally, since the database has
no reliable fixture provenance. Screenshots and logs are under `upgrade/` and
`upgrade-flow.log` in the local evidence directory.

## Final review and remaining limits

`git diff --check` passed. No source asset, dataset, compressed source package,
user-data file, database schema, backup configuration, Android dependency or
tracking/GPS implementation was removed or changed. Credential values were
checked against candidate source files and remained absent. Signing files and
APKs stay ignored. These preparation checks ran before the final release commit. The v1.0.3 tag
and release must remain on their original commit; v1.0.4 is created separately.

The patch deliberately leaves unmarked legacy samples for users to remove
explicitly, rather than risking genuine data. The emulator GPS caveat above and
physical-device/background-recording limits remain. Bathymetry/download
restrictions, cache-dependent offline coverage and straight-line guidance
limitations are unchanged. Final publication verifies the production certificate
against the v1.0.3 public artifact, confirms version/code and non-debuggable
status, then checks both public downloads against the fresh local checksum.
