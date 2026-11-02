# XennMap v1.0.3 — local release preparation

Verification record dated 2026-11-02, finalized for the release commit. The
maintainer authorized the dedicated production identity for this fresh-start
application and then authorized committing, rebuilding, pushing, replacing the
recorded tag, and publishing the release. Old v1.0.2 certificate compatibility is
not required.

**The candidate size/checksum below describe the earlier working-tree build.**
The final release is rebuilt after this report is committed; its commit/tag and
attached `XennMap-v1.0.3.apk.sha256` identify the authoritative published artifact.
This avoids embedding a self-referential final commit/checksum inside that same
commit. Signing and runtime checks below remain a dated record; the final
post-commit build and download verification are performed during publication.

## Pre-commit candidate verification

| Field | Verified value |
| --- | --- |
| Application ID | `com.xennmap` (unchanged) |
| versionName / versionCode | `1.0.3` / `5` |
| Minimum / target / compile SDK | `26` (Android 8.0) / `35` / `35` |
| Release debuggable | `false`; binary APK has no debuggable flag |
| Optimization | Existing R8 minification/resource shrinking retained |
| Signature | APK Signature Scheme v2 verifies; dedicated production signer |
| Key | RSA 3072, certificate SHA256withRSA, valid until 2054-03-20 |

Artifact: **`dist/XennMap-v1.0.3.apk`** (ignored output directory).

```text
Size: 71,519,080 bytes (about 68.2 MiB)
APK SHA-256:
cc72e59b86dbaf617d437fad2a1d677e81dc79b37b70152799e4446aa8677b2d

Production certificate SHA-256:
B2:EF:03:AB:8B:72:55:F9:46:FA:FA:50:F8:4C:34:DF:07:B2:6D:AD:88:71:5D:7A:22:9D:BB:9E:01:AA:F2:56
```

The checksum is also in `dist/XennMap-v1.0.3.apk.sha256`; public metadata is in
`dist/release-metadata.json`. `apksigner verify --verbose --print-certs`,
`aapt dump badging`, and `zipalign -c -v 4` passed. The signer subject is
`CN=XennMap, OU=Production, O=XennMap`, not Android Debug. The earlier
`dist/XennMap-v1.0.3-unsigned.apk` is retained historical validation output and
must not be distributed. `dist/README.txt` distinguishes the two artifacts.

Version code 5 exceeds the known prior builds. Historical repository tags
contain codes 1 and 2; the public asset named `XennMap-v1.0.2.apk` embeds
`versionName=1.0.1`, `versionCode=2`. That prototype's certificate no longer
constrains this fresh-start release. From v1.0.3 onward, updates must retain the
**new** production identity, application ID and increasing version codes.

## Production signing configuration and backup

Created outside the repository:

```text
$HOME/.local/share/xennmap-signing/production/
  xennmap-production.p12                private production key
  keystore.properties                  private alias and credentials
  xennmap-production-certificate.pem    public certificate
  certificate-info.txt                 public fingerprint/validity details
  BACKUP_README.txt                    local backup/restore guide
```

Alias: **`xennmap-production`**. The directory is mode `0700`, private files mode
`0600`. A cryptographically secure random 384-bit secret was generated without
printing it. PKCS12 uses the same secret for the store and private-key entry;
keytool received it through a child-process environment variable, never a
command-line password value. No interactive entry was required. Password values
are absent from build/test logs, tracked files and this report.

The ignored repository `keystore.properties` is a symlink to the private external
properties file; no private password copy is stored in the repository tree.
The existing Gradle signing path reads it normally. `verifyReleaseSigning` now
passes, and the silent debug-signing fallback remains removed. The tracked
`keystore.properties.example` contains placeholders only.

**Retain this identity permanently for all future APK updates.** Back up the
PKCS12, alias and credentials using two encrypted copies on separate media, at
least one off this computer. Store credentials in a trusted password manager,
separately from the keystore backup where practical. Import/view the private
properties only on a trusted local machine; do not paste it into chat/logs.
Do not put private keys or plaintext credentials in GitHub or unencrypted sync
folders. The public certificate/fingerprint is useful for verification but
cannot recover a private key. No off-machine backup has been made automatically.

Test restoration on a trusted machine: restore the protected directory, update
its `storeFile` path, set directory/file permissions to `0700`/`0600`, link the
clone's ignored `keystore.properties` to it, build with JDK 17, and compare the
signed APK's certificate with the fingerprint above. Do not discard the original
until the restored identity successfully signs/verifies. Losing the private key
or password prevents normal updates to installs signed with it; creating another
key does not restore that upgrade path. See also the README signing/backup guide.

## Recorded tag state and authorized finalization procedure

At the pre-finalization check, local and remote **v1.0.3** pointed to
`9d4411de079856a264e60114ac86bf9a8ccd1c4a` (a lightweight tag, also the v1.0.2
commit and original checkout HEAD). A fresh public GitHub API check returned
**404** for `releases/tags/v1.0.3` on 2026-11-02. There is no published v1.0.3
release/asset in that listing, but the remote Git tag already exists.

The earlier candidate APK was built from the uncommitted working tree. A tag
cannot record uncommitted changes. The maintainer authorized this procedure for
finalization; the actual release metadata records its resulting commit and APK:

1. Review and commit the intended source/assets/docs listed below, excluding all
   private configuration/generated outputs. That final commit must include the
   prepared map, provisioning and release changes. Push the reviewed commit to
   the intended branch only when authorized.
2. From that exact commit, rebuild/sign and verify the release again, then copy
   it to `dist/XennMap-v1.0.3.apk` and regenerate the checksum. AGP embeds version
   control metadata, so the post-commit APK/hash may differ from this working-tree
   candidate. Keep the final checksum alongside the release asset; don't assume
   this candidate's checksum survives a rebuild.
3. Confirm the remote tag still has the recorded old object ID. Once tag
   replacement is separately authorized, point the local tag at the final
   commit, then replace the remote tag with an explicit expected-value lease:

```sh
# Run only after reviewing/committing the final release and authorizing publication work.
release_commit=$(git rev-parse HEAD)
git ls-remote origin refs/tags/v1.0.3
# Stop if the remote ID differs from 9d4411de079856a264e60114ac86bf9a8ccd1c4a.
git tag --force --annotate v1.0.3 "$release_commit" --message "XennMap v1.0.3"
git push --force-with-lease=refs/tags/v1.0.3:9d4411de079856a264e60114ac86bf9a8ccd1c4a \
  origin refs/tags/v1.0.3:refs/tags/v1.0.3
git rev-parse 'v1.0.3^{commit}'
git ls-remote --tags origin 'refs/tags/v1.0.3' 'refs/tags/v1.0.3^{}'
```

The peeled local/remote commit must equal `release_commit`; an annotated tag's
object ID itself is different from its commit ID. **Yes, the remote tag needs
replacement** if v1.0.3 must identify a new final commit. An ordinary push won't
move an existing tag. The lease prevents replacing a tag someone else changed;
no delete-and-recreate operation is necessary. If GitHub tag rules prohibit
replacement, obtain explicit maintainer/rules approval or choose another version;
do not bypass protections. Update collaborators about any moved tag.

After the final commit/build/tag checks, publish the GitHub release titled
**XennMap v1.0.3**, using the corrected tag, reviewed release notes, signed
**XennMap-v1.0.3.apk** and its final checksum. Confirm a fresh public download
matches the local hash. Retain encrypted backups of the production identity as
documented above; never attach signing material or local build/test logs.

## Release cleanup and review

- Rewrote `README.md` and existing `RELEASE_NOTES.md` around implemented GPS,
  saved-place and trip features; documented straight-line guidance, cache-only
  offline limits, disabled depth UI, accurate backup/network behavior and
  background-recording limitations.
- Kept recent map fixes and availability policy intact. No routing/discovery,
  dependency upgrade, application-ID change, backup-policy change or database
  schema change was introduced.
- Removed unused/duplicate imports, an unused renderer callback/field and noisy
  lifecycle/asset-size logging. Raster diagnostics no longer print local paths
  or URI values. Useful failure/provisioning diagnostics remain.
- Corrected active privacy/background-recording copy and data attribution.
  GEBCO's own terms describe the retained grid as public domain with conditions
  of use, rather than the old README's CC BY 4.0 claim.
- Replaced a developer-specific absolute path in `generate_metadata.py` with
  the script directory, and generalized personal paths in historical reports.
- Added secret/environment/virtualenv/Python-cache and `dist/` ignore rules;
  removed the debug-keystore exception. No required input datasets are ignored.
- Two already tracked `gebco-pipeline/__pycache__/*.pyc` files were removed
  **from the index only**, leaving local files available. Those intentional
  generated-bytecode deletions are staged; no application data or asset was
  deleted. No other existing index work was changed.
- Scanned tracked/candidate text for common private-key, GitHub-token,
  Google-key and AWS-key patterns without printing matched values: no matches.
  This scoped scan is not a guarantee against every possible secret format.
  Keystores, private properties, local SDK config, APKs, virtualenvs and runtime
  evidence remain excluded. Historical source packages and screenshot files
  were retained; outdated screenshots were not embedded in the new README.

## Material concerns retained for review

**Backup/privacy:** `allowBackup=true`; both XML rule sets exclude a
shared-preferences filename, while DataStore is in the files domain and the Room
DB is not excluded. Android cloud backup/device transfer may include saved
places, trip points, position history and settings. UI/docs now explain this;
policy was deliberately not changed. Actual cloud restore/transfer was not tested.

**Recording lifecycle:** application-scope collection is not a foreground
tracking service. No background location permission or process-death recovery is
implemented. Screen-off/background recording is not guaranteed; no tracking
architecture change was made.

**Storage:** Room v1→v2 migration remains, alongside the existing destructive
fallback for unsupported transitions. Version 1.0.3 keeps schema v2; no new
migration or intended data deletion is introduced. Future schema upgrades need
a migration review.

**Permissions/network:** reviewed source and merged Release manifest. Source
requires internet, network state and coarse/fine location; dependencies add
Wi-Fi state, wake lock, boot and foreground-service permissions and protected
WorkManager/ProfileInstaller components. This does not implement a foreground
GPS recorder. Default map resource URLs are HTTPS; no custom trust bypass,
cleartext exemption or credential/API-key requirement was added. Online map
requests expose requested areas and ordinary connection information to the map
provider. No application analytics/account/cloud sync was found in source.

**Maps:** cached Cebu detail worked with networking disabled in the preceding
map verification, while detailed Basco/Dapa streets were absent. There were no
offline packs on the AVD to test. Neither GEBCO nor bundled style JSON supplies
nationwide offline base maps. SwiftShader showed a glyph-color anomaly;
acceptance captures use the emulator host GPU. Physical-device coverage remains
pending. During this release check the emulator host also segfaulted twice following
instrumentation runs. `coredumpctl` identifies the crashing host RenderThread
inside gfxstream texture/color-buffer creation; the host log reports null GL
contexts. No OOM kill was found. This is an emulator-host failure, not a captured
XennMap Java exception. The same AVD was restarted without a wipe; this limits
confidence in host-GPU test stability and warrants physical-device testing. No
system graphics configuration or emulator dependency was changed.

## Earlier source/build regression checks — 2026-11-01

Used the existing terminal-scoped Temurin JDK **17.0.21**, verified as both Gradle
launcher and daemon JVM; Gradle **8.9**, AGP **8.7.3**, platform **35**. System Java
was not changed. Executed:

```sh
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug \
  :app:lintRelease :app:testDebugUnitTest :app:assembleDebugAndroidTest \
  --console=plain --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2048m
```

- Earlier builds succeeded; the unsigned validation artifact from that stage is
  superseded by the new production-signed candidate above.
- Debug lint: **0 errors / 80 warnings**; Release lint: **0 errors / 60 warnings**.
  Remaining warnings concern locale formatting, target/tool/dependency versions,
  logging style and an obsolete SDK check; no dependency upgrades were attempted.
- `testDebugUnitTest`: **NO-SOURCE**, no JVM tests executed.
- Re-ran `prepare_android_assets.py`: reproduced the same 199-file manifest and
  114,102,272-byte raster from retained source packages.
- **6/6 Python consistency tests executed and passed**, including grid/source
  cells, raster colors/TMS keys and manifest hashes. These establish dataset
  consistency, not independent real-world depth accuracy.
- **7/7 Android asset/provisioning regressions executed and passed** in isolated
  fixture directories using actual bundled data.
- At that earlier stage, signing verification failed because credentials were
  absent. That blocker is now resolved with the explicitly authorized fresh-start
  production identity. The historical unsigned APK still correctly fails signature
  verification and must not be distributed.

## Earlier Debug emulator results — 2026-11-01

The existing authorized `XennMapBathymetryClean` AVD was upgraded with
`adb install -r` only after confirming its installed certificate matched the new
**Debug** APK. This is **Debug-build runtime verification**, not installation of
the final signed/minified release. No app was uninstalled and no app data was
cleared. Production-signed testing is reported separately below.

- Startup and 40 map views passed: Light/Dark × Manila, Cebu, Bacolod, Sipalay
  and nearby Negros coast × zooms 5.5, 9, 12 and 16. No custom opaque land or
  unavailable bathymetry raster layer returned.
- Live theme changes preserved the same MapView, camera and marker/GPS/navigation/
  track sources. A separate active-guidance check retained nonempty GPS,
  destination line and saved-marker data, then ended guidance.
- The actual obsolete offline-route assertion passed and removed that entry
  from the back stack. The host emulator subsequently crashed around teardown;
  see the gfxstream limitation above. Manual UI checks ran after restarting the
  same AVD without a wipe, with no further instrumentation teardown required.
- Disabled taps were ignored; Bathymetry/Depth labels stayed OFF and labeled
  unavailable. Download UI/depth sections were absent in checked screens.
  Saved-place visibility toggled off/on independently and all seven editor
  categories remained available.
- Simulated GPS worked; trip recording was started, supplied three simulated
  positions and stopped. One additional validation trip was retained, rather
  than deleting test history.
- Original DataStore bytes, including theme/camera/layer preferences, were
  restored after tests. Original simulated position was restored. Networking
  stayed enabled. All pre-existing database rows were compared before/after;
  saved places remained 4→4, tracks 1→2, points 4→9, and offline-region
  records 0→0. All earlier rows remained unchanged. The new validation trip
  therefore has five points; additional automatic position-history rows were
  retained. Final relevant online app Logcat contained no errors.

Earlier raw-ON-preference restart/style tests and networking-disabled coverage
checks are recorded in `MAP_RENDERING_VERIFICATION.md`. They were not repeated
as a new nationwide coverage claim. No physical-device testing, real GPS voyage,
cloud backup/restore or production-key upgrade was performed in those earlier
checks. Old prototype certificate compatibility is not required for this release.

Runtime logs, test-state snapshots and screenshots remain outside Git in the
local `$HOME/.cache/xennmap-release-v1.0.3/` verification directory. They include
`build.log`, `pipeline-tests.log`, `android-regressions.log`, `map-checks.log`,
`lifecycle.log`, `route.log`, `manual-ui.log`, `trip-check.log`,
`data-preservation.json`, `preferences-restored.txt` and `app-left-open.png`.
They are local evidence, not release assets.

## Production-signed build checks — 2026-11-02

Using the existing scoped Temurin JDK 17.0.21 (both launcher and daemon), executed:

```sh
./gradlew :app:verifyReleaseSigning :app:assembleRelease :app:lintRelease \
  --console=plain --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2048m
```

Build and signing preflight passed; Release lint passed with **0 errors and 60
warnings**. The asset preflight verified the unchanged 199-entry manifest. No
Android dependencies, assets, runtime features/restrictions, backup policy,
database schema or tracking behavior changed in this signing task. Android unit
and instrumentation tests from the previous source validation are historical
results above, not newly executed tests against the signed release. In
particular, NO-SOURCE is not counted as executed passing JVM tests.

Production signature verification, binary metadata inspection and ZIP alignment
checks passed. The APK's signer matches the newly generated production
certificate; it is not debug-signed. A check of actual private credential values
found none in tracked/candidate files, current build logs or APK ZIP entries.
Private directory/file permissions and the ignored symlink configuration were
also checked. No private key or password was printed or copied into tracked
source. No off-machine backup/restore was performed.

Evidence for this signing task is local and excluded from Git under
`$HOME/.cache/xennmap-release-signing-103/`: `build.log`, `gradle-jvm.log`,
`signature.txt`, `badging.txt`, `zipalign.txt`, `release-metadata.json` and emulator
screenshots/logs. Do not publish that directory as a release asset.

## Production-signed emulator verification — 2026-11-02

Created a separate **XennMapProduction103** AVD (Android API 37, x86_64, host GPU),
then installed the actual production APK fresh. Existing AVDs and their app data
were not opened, replaced, uninstalled or cleared. The four built-in sample
places were available on first launch; this is not automatic dock discovery.

Executed against the signed/minified APK:

- Fresh startup and the location permission request were observed; after location
  was granted, simulated GPS produced a strong fix and the expected coordinates.
- Checked Light, Dark and System map themes, with screenshots. Philippine coasts,
  cities, roads, saved markers and GPS remained visible; no rectangular GEBCO
  coverage appeared. System theme was restored after the checks.
- Bathymetry and Depth labels stayed visibly OFF, disabled and marked
  “Temporarily unavailable”; tapping them had no effect. Saved-place visibility
  remained independent. Checked dashboard, map menu, profile and place editor
  for absent download/depth sections and retained seven place categories.
- Started/stopped a recording using simulated movement; retained the validation
  trip on this isolated AVD. Tested Home Dock straight-line guidance, observed
  distance/bearing/direction and ended the session.
- Reinstalled the exact production APK with `adb install -r` using the same
  production certificate. Saved places and the recorded trip remained visible.
  No uninstall or data clearing was needed.
- Pulled the installed APK back and verified its SHA-256 equals the distributed
  local candidate and its certificate matches the exported production certificate.
  `run-as` correctly refused access because the installed package is not debuggable.
- Final relevant application Logcat showed no XennMap/MapLibre/AndroidRuntime
  errors. Networking remained enabled and the app was left open on Map with
  guidance/recording ended. No emulator host process crash occurred in these
  manual production checks; the earlier instrumentation/gfxstream issues remain
  a documented host limitation.

The UI harness initially expected mixed-case destination text while the map
card uses uppercase; that assertion was corrected and the actual guidance and
reinstall checks passed. This was a local test-harness adjustment, not a production
code change. Screenshots/logs include `signed-map-light.png`,
`signed-map-dark.png`, `signed-guidance.png`, `signed-reinstall-trips.png`,
`signed-app-left-open.png`, `signed-manual-ui.log`, `signed-trip-check.log`,
`signed-reinstall.log` and `final-logcat.log` in the local signing evidence directory.

No physical-device test or real GPS voyage was performed. The earlier networking-
disabled cache checks were not repeated, and no nationwide offline coverage is
claimed. Tests of release reinstallation used this new identity only; the old
prototype certificate deliberately does not need to match.

## Commit contents and excluded outputs

The release work must be committed together with the existing uncommitted map,
availability, GEBCO reader/provisioning, corrected northern grids, manifest,
styles/licenses and regression/pipeline changes. They are required for the
current app behavior and a reproducible fresh clone. The starting diff was
saved outside the repository; no earlier uncommitted feature work was reverted.

Include the modified source/docs/build files and the new files listed below.
The two `.pyc` paths represent intentional index removals, not files to add.
Only those removals were staged; other changes remain available for review.

```text
.gitignore
BATHYMETRY_REPAIR.md
MAP_RENDERING_VERIFICATION.md
README.md
RELEASE_NOTES.md
app/build.gradle.kts
app/src/androidTest/java/com/xennmap/bathymetry/BathymetryRegressionInstrumentation.kt
app/src/androidTest/java/com/xennmap/map/MapRenderingChecks.kt
app/src/main/assets/bathymetry/bundled_manifest.json
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E116.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E117.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E118.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E119.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E120.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E121.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E122.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E123.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E124.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E125.bin
app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E126.bin
app/src/main/assets/map_styles/README.md
app/src/main/assets/map_styles/dark-LICENSE.txt
app/src/main/assets/map_styles/dark.json
app/src/main/assets/map_styles/liberty-LICENSE.txt
app/src/main/assets/map_styles/light.json
app/src/main/java/com/xennmap/MainActivity.kt
app/src/main/java/com/xennmap/data/local/Mappers.kt
app/src/main/java/com/xennmap/data/local/dao/SavedPlaceDao.kt
app/src/main/java/com/xennmap/data/location/CompassDataSource.kt
app/src/main/java/com/xennmap/data/location/LocationRepositoryImpl.kt
app/src/main/java/com/xennmap/data/maps/bathymetry/download/BathymetryDownloadController.kt
app/src/main/java/com/xennmap/data/maps/bathymetry/download/BathymetryDownloadWorker.kt
app/src/main/java/com/xennmap/data/maps/bathymetry/source/BathymetryAssetProvisioner.kt
app/src/main/java/com/xennmap/data/maps/bathymetry/source/BathymetryBinaryGridReader.kt
app/src/main/java/com/xennmap/data/maps/bathymetry/source/BathymetryContourLabelGenerator.kt
app/src/main/java/com/xennmap/data/maps/bathymetry/source/BathymetryMbtilesProvider.kt
app/src/main/java/com/xennmap/data/maps/bathymetry/source/BathymetryTile.kt
app/src/main/java/com/xennmap/data/maps/bathymetry/source/BundledBathymetryAssets.kt
app/src/main/java/com/xennmap/data/preferences/PreferencesRepositoryImpl.kt
app/src/main/java/com/xennmap/domain/repository/LocationRepository.kt
app/src/main/java/com/xennmap/domain/usecase/ComputeTrackStatsUseCase.kt
app/src/main/java/com/xennmap/presentation/XennApp.kt
app/src/main/java/com/xennmap/presentation/common/FeatureAvailability.kt
app/src/main/java/com/xennmap/presentation/dashboard/DashboardScreen.kt
app/src/main/java/com/xennmap/presentation/locations/LocationsScreen.kt
app/src/main/java/com/xennmap/presentation/locations/LocationsViewModel.kt
app/src/main/java/com/xennmap/presentation/map/MapEngine.kt
app/src/main/java/com/xennmap/presentation/map/MapOverlays.kt
app/src/main/java/com/xennmap/presentation/map/MapRenderer.kt
app/src/main/java/com/xennmap/presentation/map/MapScreen.kt
app/src/main/java/com/xennmap/presentation/map/MapViewModel.kt
app/src/main/java/com/xennmap/presentation/navigation/NavigationScreen.kt
app/src/main/java/com/xennmap/presentation/offline/OfflineMapsScreen.kt
app/src/main/java/com/xennmap/presentation/offline/OfflineViewModel.kt
app/src/main/java/com/xennmap/presentation/profile/ProfileScreen.kt
app/src/main/java/com/xennmap/presentation/profile/ProfileViewModel.kt
app/src/main/java/com/xennmap/ui/components/PlaceEditorSheet.kt
app/src/main/res/values/strings.xml
docs/RELEASE_PREPARATION.md
gebco-pipeline/README.md
gebco-pipeline/__pycache__/generate_binary_grid.cpython-314.pyc
gebco-pipeline/__pycache__/validate_binary_grid.cpython-314.pyc
gebco-pipeline/generate_binary_grid.py
gebco-pipeline/generate_mbtiles.py
gebco-pipeline/generate_metadata.py
gebco-pipeline/prepare_android_assets.py
gebco-pipeline/requirements-assets.txt
gebco-pipeline/tests/netcdf_classic.py
gebco-pipeline/tests/test_android_assets.py
keystore.properties.example
```

Do not add `dist/`, `app/build/`, `.gradle/`, local SDK/signing properties,
private keystores, `.venv/`, Python bytecode or runtime device snapshots/logs.
The ignored `app/src/main/assets/bathymetry/mbtiles/gebco2024_ph_whole.mbtiles`
is reproduced using:

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r gebco-pipeline/requirements-assets.txt
.venv/bin/python gebco-pipeline/prepare_android_assets.py
```

Keep `bundled_manifest.json` in sync with that output. Source NetCDFs, compressed
packages and the 198 grid files remain in Git; no synthetic substitute or new
data download is needed. The pinned Python environment was validated with
Python 3.14; package requirements require Python 3.12 or later.

Final review passed `git diff --check` and the staged-diff whitespace check.
Local documentation links resolve. APK binary badging confirms the expected
package/version/minimum SDK and no debuggable flag. Original datasets, backup
XML/manifest, Android dependency catalog, schema and tracking implementation
remain unchanged by this release task. The only tracked deletions are the two
intentional generated-bytecode index removals. The emulator was left open on
Map, with recording/guidance stopped and connectivity restored/unchanged.
