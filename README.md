# XennMap

GPS position, saved fishing spots and straight-line destination guidance for
Philippine coastal travel. Save docks, ports, places and waypoints, then record
trip breadcrumbs while using readable Light/Dark maps.

XennMap v1.1.1 (code 13) targets Android 15 (API 35) and supports **Android 8.0 (API 26)
or later**. See [release notes](RELEASE_NOTES.md). Local release gates and source-hygiene checks are in
[release preparation](docs/RELEASE_PREPARATION_1.0.5.md) and
[v1.0.5 verification](docs/PATCH_1.0.5_VERIFICATION.md).

## Current features

- Five tabs: **Home, Map, Navigate, Locations, Settings**. Home is the launch screen
  (current GPS, saved-place count, last trip, Open Map and a month calendar) and hides
  the tab bar; the tab bar appears once you open the map.
- GPS position, accuracy, speed and heading, with a Play Services provider and
  an Android LocationManager fallback.
- A **compass dial** on the map cards: true north, turning with the phone's compass.
  While navigating it adds a red arrow to the destination and a red arc showing how
  far off course you are.
- Map cards start **compact** so most of the screen stays map (speed or distance,
  heading or bearing, a small compass and Mark Location or Pause/End). Tap the card
  header to expand it for coordinates, accuracy, depth, speed, travel time and the
  trip record.
- Saved places: Fishing spot, Home port, Dock, Danger, Waypoint, Favorite and
  Other; search, editing and favorites. Each place records when it was saved (and
  edited); new places get an editable default name such as "Dock · Dec 31, 11:40 AM".
- Distance, bearing, compass direction, live speed and estimated travel time to a
  selected destination.
- **Navigate Records:** navigating to a place records the trip automatically, titled
  by its destination. Pause/Resume act on guidance and recording together; End saves
  the record. **Record trip** records a free trip with no destination. Navigate →
  Records lists every trip with View on Map and Delete. Deleting a record requires
  confirmation and removes only that record and its points.
- **Sail Mode** (Settings → GPS, on by default): keeps the screen on while XennMap is open, so the
  map stays visible at the helm. The screen still turns off with the power button or
  when you leave or close the app. The choice is remembered.
- Foreground-service guidance and recording through app switches and screen lock,
  with independent notification controls and explicit interrupted-session recovery.
- Fresh installations start with no saved places; save your own fishing spots,
  docks and waypoints from the empty-state action or map. Samples are not inserted
  on startup or recreated after deleting your places. Existing/restored records
  are preserved; unmarked legacy samples are not automatically removed.
- Dated, whole-Philippines offline base map (OpenStreetMap 2026-11-07, z0–14)
  rendered with MapLibre, Light/Dark/System theme, adjustable units and independent
  saved-place visibility. Custom online style URLs remain supported.

The bundled styles omit administrative-relation labels (country/province names)
and dashed maritime administrative outlines that cluttered the surrounding sea.
Philippine city/town and local place names, islands, roads and ports remain
available at their style zooms; map features and source data are retained.

The bundled map stops zooming out at approximately **3.6257**, the Philippine
overview scale. Pinch zoom into places and normal panning remain available;
existing valid camera positions are retained. The surrounding background matches
the ocean in Light/Dark mode. Blue beyond the map's coverage is visual context,
not additional mapped coverage. Source detail still stops at zoom 14.

**Numeric charted depth:** The expanded Current Location card (tap its header; it
starts compact) shows estimated depth
at the current GPS position below Accuracy/Speed/Heading and above Mark Location. Collapse the card to
hide its depth details. An inspected point (tap/long-press the map) has its own
compact depth row in Selected Location. Measuring and guidance have no floating
GPS-depth banner. Read **Settings → About → About charted depth** for the source
resolution and limitations. GEBCO 2024 signed grid elevations
below zero are displayed as positive water-depth magnitudes in metres, feet or
fathoms. Change units in Settings. Land/zero elevation, outside coverage, NoData,
loading, unavailable GPS and failed queries have explicit states. Grid reads run
in the background; obsolete results cannot replace a newer point's reading.

The bundled 15-arc-second grid (roughly 450 m) covers 4°–21.5°N and 116°–127°E
(upper bounds excluded). Numeric depth works without networking after installation,
including during automatic asset provisioning. It is **estimated charted depth,
not a live measurement**, does not account for current tides and does not measure
clearance beneath a boat. Source consistency tests do not establish real-world
accuracy or suitability for navigation.

**Map depth labels (default ON since v1.0.9):** Turn Depth labels on or off in Map
layers or Settings. Scattered numbers show **GEBCO estimated depths**, with the same
metre/feet/fathom preference as the numeric cards. Samples are fixed to real grid
cell centres; changing units reformats cached elevations rather than reading grids
again. Labels are hidden below zoom 9 and use sparse, collision-aware placement.

Labels are restricted to the intersection of PAGASA's **Philippine Area of
Responsibility (PAR)** and valid underwater cells in the existing bundled grids.
PAR is a meteorological responsibility region, **not Philippine territorial waters**.
The grids do not cover all PAR: there is no bundled depth east of 127°E or north
of 21.5°N, and PAR's southern/diagonal boundaries also exclude some bundled cells.
GPS and selected-point readings retain their original coverage independently.
The land/water classification is coarse GEBCO classification, not a precise
coastline; nearby hazards, shoals and real shorelines may differ substantially.
Depth numbers and measurement A/B labels use locally drawn text images in
MapLibre symbol layers, so they do not require a previous online font download.
Base-map city/street labels, glyphs and sprites are bundled with the offline base
map; GEBCO grids do not supply those resources.

PAR coordinates and rhumb-line boundaries are attributed to
[DOST-PAGASA](https://www.pagasa.dost.gov.ph/learning-tools/philippine-area-of-responsibility)
and its [tropical-cyclone report](https://pubfiles.pagasa.dost.gov.ph/pagasaweb/files/tamss/weather/tcsummary/ARTC2019_web.pdf).
No additional depth data is downloaded or extrapolated to fill gaps.

**Bathymetry shading (v1.0.9):** the bundled GEBCO 2024 grid is drawn as a
translucent depth shading over the sea, below roads and labels. It is ON by default
and can be turned off in Settings → Map or the map's layers sheet. It fades in from
regional zoom, so the grid's rectangular edge is not drawn when the whole country is
in view. Contour lines remain absent. GPS does not measure
depth; this app is not sonar. Displayed numbers are estimated depths, not surveyed
nautical-chart soundings or clearance beneath your boat.

Offline Maps and download controls remain absent. The nationwide base map is
bundled and provisioned on first launch; there is no in-app map downloader. Old
offline destinations return to Map. Previously stored maps/files/records are retained.

## Recording distance accuracy

**Fixed in v1.0.6:** The v1.0.5 physical Samsung stationary test accumulated 885 m
over about 28 minutes from GPS drift. v1.0.6 drops fixes worse than 30 m, counts
movement only when it exceeds both fixes' combined accuracy, rejects implied
speeds above 25 m/s, and re-anchors the track after five rejected fixes in a row.
See the
[release preparation report](docs/RELEASE_PREPARATION_1.0.5.md); existing trips are
preserved. Background continuity tests do not prove real-world distance accuracy.

## Measure distance

Use the ruler-shaped **Measure distance** map control. Tap A — Start and B — End,
then drag either marker; drag elsewhere to pan. **A Start/B End** open compact
coordinate dialogs. Distance follows your kilometre/nautical-mile preference.
Initial true bearing is rounded into 0–359° with a compass direction; coincident
and antipodal bearings are unavailable. Enter a positive finite speed in the
selected speed unit (**km/h** or **kn**) for duration—there is no assumed speed
and GPS speed is not substituted. Duration is distance metres / (speed m/s):
10 km at 20 km/h is 30 minutes.
Updating from the unpublished knots prototype clears its temporary measurement.

Swap exchanges endpoints; Reset clears both points and speed; Close/Back exits.
State survives theme/style reloads and Settings visits within the running process,
but is not saved to the database and is cleared on process death. Measurement
works without networking or GPS; A/B letters use local marker images. Detailed
base maps use the bundled Philippine package; custom online styles still depend on their resources. This is a spherical geographic
estimate, not surveyed distance or obstacle-aware routing:
**Straight-line estimate; does not account for obstacles, currents, or stops.**

## Install or upgrade

Open the repository's
[GitHub Releases](https://github.com/Xen-Zeru/XennMap/releases) page and download
**XennMap-v1.1.1.apk**. Use the release's SHA-256 checksum to verify the download.
Open the APK on Android and allow installation from your browser/file manager
if prompted. Enable device location and grant the location permission requested
by XennMap; precise location is recommended for useful guidance.

The APK is about 580 MB because the whole-Philippines offline map and GEBCO depth
grids are inside it; keep about **1.3 GB free**, since first launch copies the map
into app storage. It runs on ARM phones (64- and 32-bit), the processors in practically
all Android phones, and supports Android 15+ devices with 16 KB memory pages.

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

Local v1.1.1 metadata: `versionName=1.1.1`, `versionCode=13`. The prepared signed APK
and checksum are in ignored `dist/`; the release checksum file identifies the published artifact. The production certificate
fingerprint and signing-backup instructions are documented below. Published
v1.0.3–v1.0.7 and v1.1.0 remain unchanged; v1.0.8 and v1.0.9 were not published
separately and are included in v1.1.0.

## GPS, maps and guidance limitations

GPS positioning can work without internet, subject to hardware, permission,
location settings and satellite reception. The bundled base map (unchanged since v1.0.6) includes
whole-Philippines OpenStreetMap-derived tiles at zoom 0–14, with styles, glyphs,
sprites and notices stored in the APK. First launch copies the 563,662,848-byte
map database into private storage; after that no network is required for the
bundled style. Fresh API 37 airplane-mode cold starts rendered all seven tested
regions in both themes. There is still no in-app map downloader or guarantee of
detail beyond zoom 14. Custom online style URLs and provider metadata/fonts remain
network dependencies, and ordinary MapLibre cache is evictable. See the
[final verification](docs/PATCH_1.0.5_VERIFICATION.md) for coverage, storage,
upgrade/recovery evidence and native-reader recovery limitations.
The older [offline-readiness audit](docs/OFFLINE_READINESS_1.0.5.md) documents the
superseded cache-only build and is retained as historical evidence.

Destination guidance follows a **straight line**. It does not calculate safe
paths around land, reefs or hazards, and there is no routing engine or automatic
dock-discovery service. Use official nautical charts and appropriate marine
navigation equipment; do not rely on this app for safety at sea.

Location access is requested at runtime (coarse/fine). Start guidance or recording
while XennMap is visible. A single location foreground service maintains either
or both sessions across app switches and screen locking. Its ongoing notification
opens the app and provides independent stop and pause/resume controls. Pausing
recording does not pause guidance. Screen-off does not mean a powered-off phone.

Android 13+ notification permission is requested contextually; denial permits a
session with an in-app warning, but drawer actions may be hidden. Background
location permission is not requested: the foreground service starts from a
visible user action. Approximate location is supported with reduced precision.
Disabled GPS, denied permission and stale/provider failures are displayed; no
stale fixes are written as new track points.

Reopening reconnects to a running service without duplication. Swiping the task
away does not intentionally stop sessions. Process termination, Android Task
Manager Stop, force-stop and reboot can interrupt work; the next launch offers
explicit Resume/End, rather than automatically restarting. Recording Resume uses
the same trip and a new segment. A GPS dropout under 60 s is joined to the line
only when the next fix is reachable at a realistic boat speed; longer losses,
impossible jumps, Pause/Resume and recovery start a new segment with no invented
distance, drawn on the map as a dotted connector. Recording defaults to a 1 s
interval with a 4 m movement floor (tighter spacing while GPS reports movement):
fresh stationary fixes update location/guidance, but only the first point of a
segment is saved until the movement threshold is met.

Android or manufacturer restrictions can still interrupt execution. Samsung
was tested for 15 minutes locked while USB charging, with service continuity and
persisted points verified; stationary distance accumulation failed. Unplugged
Doze and broader Samsung battery restrictions remain unverified. No
battery-optimization exemption is requested by default.

## Storage, network and Android backup

Room v3 stores durable session state, segmented trips/points, saved places, offline-region records and position
history in the app's private `xennmap.db`. Position history can be written roughly
once per minute while GPS consumers are active, independently of explicit trip
recording. The existing maintenance worker trims passive position history older
than seven days; it does not apply that retention rule to saved places or trips.
DataStore stores settings and camera/layer preferences in
`files/datastore/xenn_settings.preferences_pb`. Bundled GEBCO data is provisioned
to `files/bathymetry/bundled/`; the bundled base map is verified into
`files/basemap/bundled/`. MapLibre maintains its own map cache/offline data.
No account, analytics or application cloud-sync service is implemented.

The default bundled map makes no network requests for tiles, sprites or fonts.
Custom online style URLs (or legacy remote styles) contact OpenFreeMap and reveal
ordinary network information such as IP address and requested map areas to the
provider. Internet and network-state permissions are declared.
Dependencies also merge Wi-Fi-state, wake-lock, boot and foreground-service
permissions for their infrastructure. XennMap explicitly declares foreground-service/location
permissions and POST_NOTIFICATIONS for active sessions. Custom map-provider URLs use HTTPS; there is no custom trust override or cleartext
network exemption. Google Play Services may provide fused location on devices
where it is available. “Nothing ever leaves the device” is not an accurate
privacy claim.

Durable session snapshots include the active destination and recording identifier.
They stay in the same backup-eligible Room database; restored unfinished work
appears Interrupted and never automatically restarts location collection.

**Android backup is enabled.** Existing cloud-backup and device-transfer rules
only exclude a shared-preferences filename; they do not exclude the Room database
or the actual DataStore file-domain path. Places, tracks, location history and
settings may therefore be included in Android backup/transfer, subject to Android,
user settings, size limits and device behavior. This release preparation does
not change backup or retention policy. Room v3 uses additive v1→v2→v3 and v2→v3
migrations. Unsupported migration paths fail without deleting the database;
there is no destructive fallback. Review backup policy before expanding distribution.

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
the APK**; the map's bathymetry shading reads it directly. From the repository root:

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

### Bundled Philippine base map

The large national MBTiles is also ignored and required. Follow
[base-map preparation](tools/basemap/README.md) for the pinned input hashes,
coastline derivation, Shortbread schema, fonts and complete preparation commands.
Keep a verified prepared package for routine builds; regeneration is unnecessary.
The package covers 110–130°E, 3–23°N with Philippine OSM detail at source zooms
0–14. Context sea is not a claim of mapped features throughout that rectangle.

At each process start, the installed base map is SHA-256 checked and SQLite/MBTiles
validated before MapLibre receives its path. Recovery verifies a staging copy,
then atomically replaces the invalid bundled copy; it does not remove saved places,
tracks, preferences or unrelated downloaded files. Preparation requires at least
563,662,848 bytes of additional free space while keeping the previous copy.
A failed attempt is retryable after freeing storage; a partial staging copy is
replaced on the next attempt.

MapLibre 11.5.1 can retain a database connection for the lifetime of the process.
If damage is discovered while such a reader is already open, XennMap stops that
map view and refuses replacement until all descriptors close. Save/stop active
sessions, then force-stop and reopen the app to repair it; **do not clear app data**.
Ordinary Activity reopening alone may not release this native cache. This is a
safe recovery limitation, not a promise of hot replacement of an in-use database.

### Build and checks

```sh
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug \
  :app:testDebugUnitTest :app:assembleDebugAndroidTest
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
Without local release credentials, Release produces
`app/build/outputs/apk/release/app-release-unsigned.apk`, which is **not
installable or ready for public distribution**. `./gradlew :app:testDebugUnitTest`
runs the JVM unit tests for geodesy, track filtering, active time, ETA/VMG,
compass maths and measurement units. The pipeline guide describes the seven
Android instrumented asset/provisioning regressions. Map
checks are also available through that platform-only runner's `stage` argument;
run UI tests only on an authorized isolated emulator with test saved places.
Background stages include `background-run`, `background-notifications-denied`,
`background-permission-denied`, `background-fix-policy`, `background-stale-actions`, `background-task-dismiss`,
`background-storage-failure`, `background-interrupt-live`, `background-recover`
and `background-persisted`. `migration-session` checks both supported migration
paths and transaction rollback; `background-locked` checks secure screen locking.
Provide varying emulator geo fixes every 1–2 seconds
for live movement checks; hold one coordinate for fix-policy state fixtures.
The secure-lock check requires a temporary PIN on an isolated AVD, restored afterward.
`background-interrupt-live` intentionally waits for a host kill/reboot; its runner
aborts as expected, then `background-recover` validates explicit recovery.
See the verification report for the executed API coverage and controlled upgrade audit.
`pinch-isolated` compares slow/faster multi-touch on a standalone MapLibre surface;
`refine` checks normal/measurement pinch, endpoint invariance and Map controls.
`overview` checks the bundled minimum zoom, real pinch/pan and endpoint dragging,
theme reloads and restoring a legacy camera below the minimum on an isolated AVD.
`recording-live` requires host-sent emulator geo fixes (about four seconds apart)
and retains a clearly named test trip. Run `recording-persisted` after restarting
the process to verify its exact saved points. See the v1.0.5 report for executed
values and local evidence.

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
`dist/XennMap-v1.1.1.apk` and generate its SHA-256. The production certificate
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

### Numeric depth and bathymetry switches

`numericDepthEnabled = true` enables the Map readings and unit selector.
`depthLabelsEnabled = true` independently makes the map-label controls available;
the saved label preference defaults ON (since v1.0.9).
It does not enable any rendered depth layer. `bathymetryControlsEnabled = true`
(since v1.0.9, in
`app/src/main/java/com/xennmap/presentation/common/FeatureAvailability.kt`) enables
the bathymetry raster and its Settings and layers-sheet switches; the saved layer
preference defaults ON. Set it back to `false` and rebuild to hide the raster and its
controls again. Do not clear data.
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
app/src/main/assets/  GEBCO grids, bundled offline basemap and legacy base styles
gebco-pipeline/       Source packages, asset preparation and consistency tests
```

## Attribution and licenses

XennMap source code is [MIT licensed](LICENSE). Third-party data/assets retain
their own terms; the MIT license does not replace them.

- Offline base-map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright),
  ODbL (2026-11-07 extract). Tiles generated with Planetiler and the Shortbread
  schema; water polygons derived from the same OSM extract. Noto Sans fonts are
  bundled under the SIL Open Font License 1.1. Custom online style URLs use
  [OpenFreeMap](https://openfreemap.org/).
- App fonts [Nunito](https://fonts.google.com/specimen/Nunito) and
  [Inter](https://rsms.me/inter/) are bundled under the SIL Open Font License 1.1
  (static weights instanced and subset to Latin). App icons are
  [Lucide](https://lucide.dev) icons, ISC license, generated into Kotlin by
  `tools/lucide_to_vector.py`. License texts are in `app/src/main/assets/licenses/`.
- [MapLibre Native](https://github.com/maplibre/maplibre-native) renderer, BSD
  2-Clause. Legacy Liberty/Dark style assets remain under
  [map_styles](app/src/main/assets/map_styles/README.md) for custom-style reference,
  with their original BSD 3-Clause, CC BY 4.0 and CartoDB CC BY 3.0 notices.
- Retained GEBCO data: GEBCO Compilation Group (2024), GEBCO 2024 Grid,
  [doi:10.5285/1c44ce99-0a0d-5f4f-e063-7086abc0ea0f](https://doi.org/10.5285/1c44ce99-0a0d-5f4f-e063-7086abc0ea0f).
  GEBCO places the grid in the public domain under its
  [conditions of use](https://www.gebco.net/data-products-gridded-bathymetry-data/gebco2024-grid),
  including acknowledgment and no implied endorsement. It is not live sonar and
  must not be used for navigation or safety at sea.
- Retained simplified coastline asset: geoBoundaries gbOpen PHL ADM0, CC BY 4.0,
  as recorded in the asset. This custom fill is no longer drawn over the base map.
- The bundled offline database is not tracked in git (`*.mbtiles`); regenerate it
  with `tools/basemap/generate_assets.py` from the pinned PBF and coastline
  provenance. See the current verification report for the rebuilt APK size and checksum.

Floating +/− controls and the depth-label text banner are absent. Pinch gestures
zoom the map. API 37 emulator pinch-in/out checks passed in normal and measurement
modes after correcting a test gesture that was below MapLibre’s minimum speed.
API 26 normal-mode pinch passed, but its measurement-drag regression remains
unresolved; full minimum-API interaction acceptance is not established.
Physical-device gesture testing remains pending. Map layers shows depth-label units, adjustable in Settings. Required
map-provider attribution remains available.
