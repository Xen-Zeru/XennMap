# XennMap

GPS position, saved fishing spots and straight-line destination guidance for
Philippine coastal travel. Save docks, ports, places and waypoints, then record
trip breadcrumbs while using readable Light/Dark maps.

XennMap v1.0.4 (code 6) targets Android 15 (API 35) and supports **Android 8.0 (API 26)
or later**. See [release notes](RELEASE_NOTES.md) and
[v1.0.4 verification](docs/PATCH_1.0.4_VERIFICATION.md).

## Current features

- GPS position, accuracy, speed and heading, with a Play Services provider and
  an Android LocationManager fallback.
- Saved places: Fishing spot, Home port, Dock, Danger, Waypoint, Favorite and
  Other; search, editing, favorites and dashboard notify list.
- Distance, bearing and compass direction to a selected destination.
- Trip recording with breadcrumbs, distance and duration; pause/resume/stop.
  Deleting a track requires confirmation and removes only that track and its points.
- Fresh installations start with no saved places; save your own fishing spots,
  docks and waypoints from the empty-state action or map. Samples are not inserted
  on startup or recreated after deleting your places. Existing/restored records
  are preserved; unmarked legacy samples are not automatically removed.
- OpenFreeMap/OpenStreetMap maps rendered with MapLibre, Light/Dark/System theme,
  adjustable units and independent saved-place visibility.

**Temporarily unavailable:** Bathymetry and dependent depth labels are forced OFF,
including when older saved preferences are ON. Their controls remain disabled
and labeled “Temporarily unavailable”; legends and charted-depth sections are
hidden. GEBCO assets, offline depth-query code and automatic asset provisioning
are retained for future use. GPS does not measure depth; this app is not sonar.

Offline Maps and download controls are absent. Old offline destinations return
to Map. Previously stored maps/files/records are retained.

## Install or upgrade

Open the repository's
[GitHub Releases](https://github.com/Xen-Zeru/XennMap/releases) page and download
**XennMap-v1.0.4.apk**. Use the release's SHA-256 checksum to verify the download.
Open the APK on Android and allow installation from your browser/file manager
if prompted. Enable device location and grant the location permission requested
by XennMap; precise location is recommended for useful guidance.

This release uses the **same production signing identity as v1.0.3**. Normal
in-place upgrades preserve existing saved places and app data. Historical
prototype/debug builds may have a different certificate; do not uninstall them
or clear their data to force an installation.

For future in-place upgrades that preserve app data, both the application ID
(`com.xennmap`) and signing certificate must match the installed app, and the
version code must permit the upgrade. A developer/debug build can have a
*different certificate* from a public build. If Android reports a signature
conflict, stop: do not uninstall or clear data to force installation. Keep a
copy of the previous APK and protect the production signing key. Historical
prototype/debug builds can have incompatible signatures; do not uninstall them
or clear their data to force this APK onto an existing test device.

Version metadata: `versionName=1.0.4`, `versionCode=6`. The signed APK and fresh
checksum are attached to the GitHub release. The production certificate
fingerprint and signing-backup instructions are documented below. Published
v1.0.3 remains unchanged.

## GPS, maps and guidance limitations

GPS positioning can work without internet, subject to hardware, permission,
location settings and satellite reception. Detailed base maps require online
tiles or data already cached/stored for that area and zoom. Fonts and sprites
also need networking or an existing cache. Bundled Light/Dark style JSON and
GEBCO grids do **not** provide offline base-map coverage. There is no nationwide
offline map included and no download flow in this version. In emulator testing,
cached Cebu streets remained usable with networking disabled; detailed streets
around Basco and Dapa were missing.

Destination guidance follows a **straight line**. It does not calculate safe
paths around land, reefs or hazards, and there is no routing engine or automatic
dock-discovery service. Use official nautical charts and appropriate marine
navigation equipment; do not rely on this app for safety at sea.

Location access is requested at runtime (coarse/fine). Recording uses an
application-scope coroutine, not a foreground location service, and no background
location permission is requested. It can continue across app tabs while the
process is alive. Reliable screen-off/background recording and automatic
recording resumption after process death are **not implemented or guaranteed**.
Keep the app visible while recording; Android may stop or restrict it otherwise.

## Storage, network and Android backup

Room stores saved places, trips/points, offline-region records and position
history in the app's private `xennmap.db`. Position history can be written roughly
once per minute while GPS consumers are active, independently of explicit trip
recording. DataStore stores settings and camera/layer preferences in
`files/datastore/xenn_settings.preferences_pb`. Bundled GEBCO data is provisioned
to `files/bathymetry/bundled/`; MapLibre maintains its own map cache/offline data.
No account, analytics or application cloud-sync service is implemented.

Online maps contact OpenFreeMap for vector tiles, sprites and fonts; those
requests reveal ordinary network information such as IP address and requested
map areas to the provider. Internet and network-state permissions are declared.
Dependencies also merge Wi-Fi-state, wake-lock, boot and foreground-service
permissions for their infrastructure; no foreground location tracking service is
implemented. The default map URLs use HTTPS; there is no custom trust override or cleartext
network exemption. Google Play Services may provide fused location on devices
where it is available. “Nothing ever leaves the device” is not an accurate
privacy claim.

**Android backup is enabled.** Existing cloud-backup and device-transfer rules
only exclude a shared-preferences filename; they do not exclude the Room database
or the actual DataStore file-domain path. Places, tracks, location history and
settings may therefore be included in Android backup/transfer, subject to Android,
user settings, size limits and device behavior. This release preparation does
not change backup or retention policy. Room has a v1→v2 migration but retains a
destructive fallback for unsupported schema transitions; no schema change is
introduced in v1.0.4. Review those policies before expanding distribution.

## Developer setup

The project uses Kotlin 2.0.21, Android Gradle Plugin 8.7.3, Gradle wrapper 8.9,
Compose, Hilt, Room, DataStore, WorkManager and MapLibre Native 11.5.1.
Dependencies and architecture are unchanged by release preparation.

Install **JDK 17**, Android SDK Platform 35 and compatible Android build tools.
Set `ANDROID_HOME` or the ignored `local.properties` SDK path. Keep JDK selection
scoped to your shell/project; do not change system Java defaults. For example:

```sh
export JAVA_HOME=/path/to/your/jdk17
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew --version
```

### Required assets for a fresh clone

The original datasets, compressed packages and 198 binary grids remain in Git.
The generated large `.mbtiles` file is intentionally ignored but **required for
the APK**, even while bathymetry UI is unavailable. From the repository root:

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r gebco-pipeline/requirements-assets.txt
.venv/bin/python gebco-pipeline/prepare_android_assets.py
.venv/bin/python -m unittest discover -s gebco-pipeline/tests -v
```

Python 3.12+ is required. Preparation verifies existing source-package/NetCDF
checksums, reconstructs raster colors and TMS row keys from that source, and
writes `app/src/main/assets/bathymetry/mbtiles/gebco2024_ph_whole.mbtiles` plus
`bundled_manifest.json`. No replacement dataset download or synthetic values are
used. Gradle verifies all 199 manifest entries before building. Preserve the
manifest alongside the grids/pipeline changes in the commit. See the
[pipeline guide](gebco-pipeline/README.md) for source consistency and recovery
checks. Library versions/platforms can affect generated PNG/SQLite bytes; the
manifest must describe the locally prepared assets.

### Build and checks

```sh
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug \
  :app:testDebugUnitTest :app:assembleDebugAndroidTest
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
Without local release credentials, Release produces
`app/build/outputs/apk/release/app-release-unsigned.apk`, which is **not
installable or ready for public distribution**. The JVM test task currently has
no test sources; this is not a passing executed test suite. The pipeline guide
describes the seven Android instrumented asset/provisioning regressions. Map
checks are also available through that platform-only runner's `stage` argument;
run UI tests only on an authorized isolated emulator with test saved places.

### Release signing

The fresh-start v1.0.3 release uses a dedicated production PKCS12 identity with
alias `xennmap-production` (RSA 3072, SHA256withRSA). The private keystore and
credentials are stored **outside the repository** under
`$HOME/.local/share/xennmap-signing/production/`. The repository's ignored
`keystore.properties` is a symlink to that directory's private properties file;
passwords are not stored in tracked source or passed as command-line values.
The directory is owner-only (`0700`), with private files `0600`.

On another build computer, securely restore that directory, update `storeFile`
in its private properties file to the restored keystore path, and link it from
the clone (adjust the path if restored elsewhere):

```sh
ln -s "$HOME/.local/share/xennmap-signing/production/keystore.properties" keystore.properties
./gradlew :app:verifyReleaseSigning :app:assembleRelease :app:lintRelease
```

The required property keys are `storeFile`, `storePassword`, `keyAlias` and
`keyPassword`; `keystore.properties.example` contains placeholders only. No
password entry is needed on the configured computer. Never display credentials
in logs, paste them into issues/chat, or commit signing material. There is no
debug-key fallback; missing credentials produce an unsigned validation build.

Verify with Android SDK `apksigner verify --verbose --print-certs` and
`aapt dump badging`, then copy only the verified release-signed APK to ignored
`dist/XennMap-v1.0.4.apk` and generate its SHA-256. The production certificate
SHA-256 fingerprint is:

```text
B2:EF:03:AB:8B:72:55:F9:46:FA:FA:50:F8:4C:34:DF:07:B2:6D:AD:88:71:5D:7A:22:9D:BB:9E:01:AA:F2:56
```

### Back up the production signing identity

Retain `xennmap-production.p12`, alias `xennmap-production`, and the store/key
credentials **permanently for future updates**. The generated PKCS12 uses the
same strong secret for the store and private-key entry; the secret is in the
private properties file, not in this README. Use a trusted local password
manager to import/store it without sharing it in conversation or logs.

Keep two encrypted backups on separate media, at least one off this computer.
Store the credential in a password manager separately from the keystore backup
where practical. Do not place private keys or plaintext properties in public
GitHub assets or an unencrypted sync folder. Back up the exported public
certificate/fingerprint as a verification reference; it cannot replace the
private key. Test a restore on a trusted computer by checking the fingerprint
and signing/verifying a local build before relying on the backup. A backup guide
also lives beside the private key. No off-machine backup has been performed by
this preparation. Losing this identity/password prevents normal APK updates to
installs made with it; generating a new key is not a recovery method.

### Restore bathymetry later

Set `bathymetryControlsEnabled = true` in
`app/src/main/java/com/xennmap/presentation/common/FeatureAvailability.kt`, rebuild,
and enable the desired layers in the app if their saved values are OFF. Existing
raw ON values may apply again after that flag is enabled. Do not clear data.
Download UI was removed and requires a separate explicit product change;
`offlineDownloadsEnabled = true` alone does not restore it.

## Source layout

```text
app/src/main/java/com/xennmap/
  data/          Room, DataStore, GPS, map storage, GEBCO and tracking
  domain/        Models, repository interfaces and use cases
  presentation/  Compose screens, ViewModels and navigation
  ui/            Theme and shared components
  di/            Dependency injection
  utils/         Geography, formatting and GeoJSON helpers
app/src/main/assets/  GEBCO grids, retained coastline and base styles
gebco-pipeline/       Source packages, asset preparation and consistency tests
```

## Attribution and licenses

XennMap source code is [MIT licensed](LICENSE). Third-party data/assets retain
their own terms; the MIT license does not replace them.

- Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright),
  ODbL, delivered through [OpenFreeMap](https://openfreemap.org/).
- [MapLibre Native](https://github.com/maplibre/maplibre-native) renderer, BSD
  2-Clause. Bundled Liberty/Dark styles derive from MapTiler/OpenMapTiles and
  CartoDB contributors; original code/design notices are included in
  [map_styles](app/src/main/assets/map_styles/README.md), including BSD 3-Clause,
  CC BY 4.0 and the Dark style's CartoDB CC BY 3.0 lineage.
- Retained GEBCO data: GEBCO Compilation Group (2024), GEBCO 2024 Grid,
  [doi:10.5285/1c44ce99-0a0d-5f4f-e063-7086abc0ea0f](https://doi.org/10.5285/1c44ce99-0a0d-5f4f-e063-7086abc0ea0f).
  GEBCO places the grid in the public domain under its
  [conditions of use](https://www.gebco.net/data-products-gridded-bathymetry-data/gebco2024-grid),
  including acknowledgment and no implied endorsement. It is not live sonar and
  must not be used for navigation or safety at sea.
- Retained simplified coastline asset: geoBoundaries gbOpen PHL ADM0, CC BY 4.0,
  as recorded in the asset. This custom fill is no longer drawn over the base map.
