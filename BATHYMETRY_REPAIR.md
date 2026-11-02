# Bathymetry repair verification — 2026-11-01

> Historical report for the asset/provisioning repair. The later map/UI requirements
> supersede its enabled-display behavior: bathymetry is now forced off while
> unavailable, depth UI is hidden, and download entry points are removed. See
> [current map verification](MAP_RENDERING_VERIFICATION.md).

This report describes the bundled GEBCO repair. The pre-existing temporary UI
restrictions remain in place. No commit or push was made.

## Verified failures

- The APK asset expected at `bathymetry/mbtiles/gebco2024_ph_whole.mbtiles` was
  missing. The existing whole-country raster ZIP was structurally valid, but its
  tile rows used XYZ and its baked depth colors were wrong. For example, the
  −2,620 m reference location used the shallowest color. Simply unpacking it
  would preserve that error. MapLibre 11.5.1's
  [native MBTiles reader](https://github.com/maplibre/maplibre-native/blob/android-v11.5.1/platform/default/src/mbgl/storage/mbtiles_file_source.cpp)
  queries TMS row keys.
- The historical whole-country grid ZIP contained only NoData cells. It was not
  a usable replacement for the APK's existing binary grids.
- The APK's 187 complete-degree grids matched the existing NetCDF. Eleven
  partial `N21` tiles placed the real 21–21.5°N data in the wrong half of each
  tile. These eleven files were corrected from that same source.
- Provisioning attempted the missing raster first and stopped before copying
  grids. Its completion check accepted file sizes/counts rather than contents;
  copying directly over destinations could leave incomplete files.
- The reader's APK fallback used `bathymetry/tiles/`, whereas the assets live in
  `bathymetry/gebco2024_tiles/`. Single reads did not guarantee complete data,
  and corrupt internal files did not fall back to the APK.
- Signed-byte decoding corrupted some int16 values: a source value of −107 m
  decoded as −363 m. Latitude row selection was also off by one at exact cell
  boundaries.
- The raster was appended above place, navigation and GPS layers. It now sits
  below the custom land layer and those markers.
- Download workers and the old provisioner shared destination filenames. Repair
  now uses a separate managed directory to avoid overwriting downloaded files.

## Current data path

1. `gebco-pipeline/GEBCO_2024_PH.nc` remains the source of elevations. Original
   NetCDFs, compressed packages, metadata and coastline assets are unchanged.
2. `prepare_android_assets.py` verifies the historical ZIP, unpacked database and
   source NetCDF checksums. It preserves the ZIP's tile coverage, regenerates PNG
   colors from source elevations at Web Mercator pixel centers, writes TMS keys,
   and produces the ignored APK MBTiles asset plus a 199-file checksum manifest.
   No GEBCO replacement was downloaded. Intermediate databases stay outside APK
   assets. The generator caches identical solid-color PNGs to reduce preparation
   time and rejects resuming old XYZ databases as TMS.
3. Gradle verifies asset sizes and SHA-256 hashes before `preBuild`. A missing
   generated raster fails with asset-preparation instructions.
4. Application startup runs provisioning on IO. Only
   `files/bathymetry/bundled/` is managed. Each missing or damaged file is copied
   to staging, synced, hash-checked and atomically renamed. Failed copies leave
   destinations intact; later launches retry. Grids are independent of raster
   failures. Legacy download directories, databases and preferences are untouched.
5. The grid reader validates managed grid bytes, otherwise reads the matching
   validated APK grid, then caches it. It preserves signed elevations and
   distinguishes sea, land, NoData and outside coverage. Coverage is
   `[4,21.5)°N × [116,127)°E` at 15 arc-seconds.
6. `RealBathymetryRepositoryImpl` continues to supply map, saved-point,
   dashboard and navigation queries. `MapViewModel` observes provisioning state;
   `MapRenderer` loads the managed MBTiles through MapLibre's native `mbtiles://`
   source. Existing layer preferences, opacity and zoom limits remain in force.
   Legacy raster lookup remains as a fallback. There is no synthetic depth source.

## Changed files

- `app/build.gradle.kts`: asset preflight and dependency-free platform test runner.
- `app/src/main/assets/bathymetry/bundled_manifest.json`: new exact asset inventory.
- `app/src/main/assets/bathymetry/gebco2024_tiles/gebco_N21_E116.bin` through
  `gebco_N21_E126.bin`: eleven corrected partial grids; no assets removed.
- `app/src/main/java/com/xennmap/data/maps/bathymetry/source/`:
  `BathymetryAssetProvisioner.kt`, `BathymetryBinaryGridReader.kt`,
  `BathymetryTile.kt`, and new `BundledBathymetryAssets.kt`.
- `app/src/main/java/com/xennmap/presentation/map/MapRenderer.kt`: managed raster
  lookup and layer ordering.
- `app/src/androidTest/java/com/xennmap/bathymetry/BathymetryRegressionInstrumentation.kt`:
  seven focused device regression cases using an isolated fixture directory.
- `gebco-pipeline/prepare_android_assets.py`, `generate_binary_grid.py`,
  `generate_mbtiles.py`, `tests/netcdf_classic.py`, `tests/test_android_assets.py`.
- `README.md`, `gebco-pipeline/README.md`, and this report.
- Generated locally, intentionally ignored:
  `app/src/main/assets/bathymetry/mbtiles/gebco2024_ph_whole.mbtiles`.

The earlier uncommitted availability setting and UI/navigation/viewmodel
restrictions were preserved. Their eight existing presentation-file diffs were
compared against the starting snapshot and are unchanged. Backup behavior,
tracking, dependency versions, signing and app version settings were not changed.

## Checks actually run

Scoped JDK: `$HOME/.local/share/xennmap-validation/jdk17`, Temurin
17.0.21+9. `./gradlew --version` confirmed both launcher JVM 17 and that daemon
JVM directory. The system default remains `java-26-openjdk`.

```bash
JAVA_HOME=$HOME/.local/share/xennmap-validation/jdk17 \
PATH=$HOME/.local/share/xennmap-validation/jdk17/bin:$PATH \
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug \
  :app:testDebugUnitTest :app:assembleDebugAndroidTest \
  --console=plain --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2048m
```

- All requested build tasks succeeded. Lint: zero errors, 86 warnings in existing
  categories; no dependency upgrades or unrelated warning fixes were attempted.
- `testDebugUnitTest`: **NO-SOURCE**, not passing executed JVM tests.
- Six executed Python regression tests passed: every grid cell against NetCDF
  (11,404,800 bundled cells including coverage padding), partial-tile generation,
  manifest hashes, all 138,130 raster tile keys, sampled raster pixels against
  source depth bands at zooms 0/4/9/12/13, and sea/boundary reference cells.
  The raster-color test first failed against the historical package, then passed
  after regeneration.
- Seven executed instrumentation cases passed: exhaustive signed int16 decoding,
  queries before provisioning, corrupt-grid fallback, provisioning, partial
  recovery preserving legacy files, injected mid-copy failures/retry, and leaving
  valid files unchanged. The runner uses platform Instrumentation; no Android
  test library dependency was added.
- Both final APKs were opened and all 199 embedded assets checked against their
  manifest hashes. No preparation/staging files were packaged.
- Missing-raster preflight was tested by temporarily moving the generated asset:
  Gradle failed with the intended preparation instructions, then the asset was
  restored unchanged.
- Python compilation checks and `git diff --check` passed. Final review confirmed
  no tracked deletions or changes to original ZIP/NetCDF files, Android manifest,
  dependency versions, signing or version settings.

## Emulator behavior actually tested

Only isolated API 37 x86_64 AVDs under
`$HOME/.cache/xennmap-bathymetry/avds/` were installed or modified. The
existing user AVD/application was not downgraded, uninstalled or cleared.

- A clean installation of the final APK provisioned all 199 managed files;
  device-side hashes matched the APK manifest. Default bathymetry remained on.
  The rendered depth bands, coastline and pins were visually inspected.
- Actual startup recovered a same-length zeroed grid, truncated northern grid,
  truncated MBTiles and stale staging file without app-data deletion. Preferences
  and all application database records matched their snapshots, and unrelated
  sentinels survived. All 199 legacy GEBCO file hashes stayed unchanged across
  the storage-layout update and recovery.
- Nondefault preferences (bathymetry off, depth labels on) survived recovery and
  changing saved-place visibility. Numeric charted depth continued working with
  the overlay off. The existing UI displays depth labels unchecked when
  bathymetry is off; the stored depth-label preference remained on.
- Dashboard Offline Maps and map bathymetry controls remained visibly unavailable.
  The fresh default bathymetry switch was checked and disabled. Existing route
  guards were preserved and reviewed; this repair did not change them.
- Map depth values matched the source cells below. Saving a northern point and
  selecting it in navigation also displayed −2,620 m. GPS was emulator-injected.

| Latitude N | Longitude E | GEBCO elevation / charted depth |
| --- | --- | --- |
| 11.19 | 123.86 | −107 m |
| 12.50 | 121.50 | −57 m |
| 21.20 | 120.20 | −2,620 m |

The final clean install displayed −107 m near Bantayan. After disabling Wi-Fi and
mobile data, it displayed −2,620 m at the northern location and rendered the local
raster there. Renderer logs confirm the managed MBTiles path. Screenshots were
inspected; this was emulator behavior, not a physical-device or sea trial.

Detailed logs, UI dumps, screenshots, before/after preference and database
snapshots, and APK size measurements are in
`$HOME/.cache/xennmap-bathymetry/`.

## Size and fresh-clone preparation

Compared with the saved APKs from the prior restriction-only validation:

| APK | Before bytes | After bytes | Increase |
| --- | ---: | ---: | ---: |
| Debug | 77,962,835 | 91,756,411 | 13.15 MiB |
| Release | 59,356,930 | 71,523,133 | 11.60 MiB |

The prepared raster is 114,102,272 bytes (108.82 MiB) uncompressed. Managed raster
plus grids occupy about 130.57 MiB before filesystem overhead. A raster repair
also needs staging space. Older files are deliberately retained, so upgrading
an existing installation can temporarily or permanently use additional storage.

See [fresh-clone preparation](gebco-pipeline/README.md#android-assets-from-a-fresh-clone)
for virtual-environment setup, NumPy/Pillow/netCDF4 requirements, preparation and
regression commands. No GEBCO data download is required. Preparation can take
several minutes. The generated MBTiles stays ignored and must be prepared locally
before building a fresh clone; the manifest is regenerated for the actual output.

## Remaining limits and next step

1. These checks establish consistency with the bundled GEBCO source, **not
   real-world depth accuracy**, coastal survey quality or safe-navigation fitness.
   The 15-arc-second grid and existing seven-color ramp remain coarse. No physical
   device, live GPS accuracy, power-loss-at-rename or disk-full trial was run.
2. Historical downloadable grid/raster packages remain unchanged and unsuitable
   as automatic replacements. Audit and rebuild the regional/download packages
   in a separate change before making downloads available again.
3. No real pre-existing MapLibre offline packs were available in the isolated
   emulators. Their storage and rendering paths were not changed; actual reuse of
   a user's downloaded basemap still needs device validation. Tracking lifecycle
   was left unchanged and was not retested as part of this repair.
4. Base-map network tile/sprite timeouts were observed during earlier emulator
   runs. Local GEBCO queries/raster worked offline after loading the map style;
   the app's existing base-style startup/network dependence remains outside scope.
5. Existing numeric contour-label rendering remains disconnected; this change
   restores point-query values and the raster, without implementing a new label
   feature. Backup privacy and other historical audit findings remain outside scope.

Both controls remain disabled in
`presentation/common/FeatureAvailability.kt`. To re-enable Offline Downloads,
set `offlineDownloadsEnabled = true`; to re-enable bathymetry controls, set
`bathymetryControlsEnabled = true`, then rebuild. Provisioning and queries already
run independently of these switches. Recommended next step: validate on a physical
device with an existing offline pack, then separately repair and validate the
historical download packages before changing either switch.
