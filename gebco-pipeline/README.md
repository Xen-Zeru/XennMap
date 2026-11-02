# GEBCO 2024 Android asset preparation

Bathymetry display is currently forced OFF and its controls are temporarily
unavailable. This pipeline is retained to reproduce the APK's bundled assets and
regression-check the query/provisioning infrastructure. These data are not an
offline base map, live sonar, or suitable for navigation/safety at sea.

## Existing source data and outputs

Preserve all original NetCDFs, compressed packages and binary grids. The app uses
the existing Philippine source subset `GEBCO_2024_PH.nc`, covering 4–21.5°N and
116–127°E at 15 arc-second spacing. Do not replace missing values with synthetic
sea depths. Grids contain signed little-endian int16 elevations: negative values
below mean sea level, positive land and -32768 NoData.

The preparation script is the supported APK path. Historical regional ZIPs and
metadata remain as source packages, not active download services. No production
bathymetry download CDN is configured; the current interface exposes no download
flow. The old generic gdal2tiles recipe did not reproduce the app's corrected
color-band raster or TMS row indexing and should not be used for APK preparation.

For future dataset regeneration, `generate_binary_grid.py --help` and
`generate_mbtiles.py --help` describe the generators. Normal fresh-clone builds
do not require downloading global GEBCO or installing GDAL.

## Android assets from a fresh clone

The app uses the checked-in `app/src/main/assets/bathymetry/gebco2024_tiles/`
for point queries. Before building, use Python 3.12+ and the existing pipeline's
NumPy, Pillow and netCDF4 packages in a virtual environment outside the clone:

```bash
python3 -m venv "$HOME/.cache/xennmap-gebco-venv"
"$HOME/.cache/xennmap-gebco-venv/bin/pip" install -r gebco-pipeline/requirements-assets.txt
"$HOME/.cache/xennmap-gebco-venv/bin/python" gebco-pipeline/prepare_android_assets.py
"$HOME/.cache/xennmap-gebco-venv/bin/python" -m unittest discover -s gebco-pipeline/tests -v
```

Run these commands from the repository root. No GEBCO data download is needed;
installing the Python tools requires network access unless already available.
The preparation script verifies the existing whole-country raster ZIP, its
unpacked checksum, and the checked-in `GEBCO_2024_PH.nc` checksum. The historical
raster has incorrect baked depth colors as well as XYZ row keys. Preparation
preserves the original package, rebuilds all PNGs from that NetCDF with the
existing depth bands and Web Mercator pixel coordinates, converts the row keys
to standard TMS, and writes the ignored
`app/src/main/assets/bathymetry/mbtiles/gebco2024_ph_whole.mbtiles`. It also writes
the tracked `bundled_manifest.json` covering that output and all 198 bundled grids.
Preparation can take several minutes and needs temporary disk space for the
raster database. PNG/SQLite output bytes may vary with Python library versions;
the manifest always describes the assets actually prepared. Gradle verifies all manifest
hashes before building and fails with the preparation command if an asset is
missing or mismatched. Keep generated `.mbtiles` files out of Git; preserve the
original ZIPs, NetCDFs, grids, coastline and metadata.

The historical compressed grid packages are **not** the app's query source: the
whole-country ZIP contains only NoData cells. The bundled grid files were checked
cell-for-cell against `GEBCO_2024_PH.nc`; the partial northern tiles now place real
21–21.5°N cells in the correct rows and retain NoData above coverage. The generator
also positions partial tiles by their actual coordinates and writes explicit
little-endian int16 values. Use the existing scientific dependencies documented
above only if regenerating these data from NetCDF in future.

Provisioning owns `files/bathymetry/bundled/` only. Legacy download paths under
`files/bathymetry/mbtiles/` and `files/bathymetry/gebco2024_tiles/` remain untouched,
even when they use the same GEBCO filenames. Existing installations may retain
both copies; this deliberately spends additional storage rather than deleting
or guessing ownership of old files.

Provisioning validates each managed internal file against the APK manifest, copies only
missing or damaged bundled files into a staging file, verifies and syncs it, then
atomically renames it over that file. A failed copy leaves the destination intact;
a later launch retries it. No database, preferences, MapLibre offline packs or
unrelated bathymetry files are cleared. Queries can read validated APK grids while
provisioning runs or if an internal grid is damaged. NoData and land stay distinct
from sea depth. Grid values remain signed GEBCO elevations (negative below MSL).

### Regression checks on an isolated emulator

The project includes a small platform `Instrumentation` runner with no additional
library dependencies. Build and run it against a dedicated test AVD:

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s emulator-5554 install app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w \
  com.xennmap.test/com.xennmap.bathymetry.BathymetryRegressionInstrumentation
```

Select the intended emulator serial explicitly; install these only on an isolated
AVD. The runner exercises decoding, pre-provision queries, corrupt-file fallback,
partial recovery, injected read failures, and idempotence in its own fixture
directory. `testDebugUnitTest` currently has no JVM unit test sources. Python tests
compare every grid cell to the checked-in source NetCDF, all raster tile keys to
the original ZIP, and sampled PNG pixels at multiple locations and zooms to
source elevations and the documented color bands. These are consistency and software-behavior checks, **not** an
independent validation of GEBCO's real-world depths or navigation suitability.

## Attribution and limits

GEBCO Compilation Group (2024), GEBCO 2024 Grid,
[doi:10.5285/1c44ce99-0a0d-5f4f-e063-7086abc0ea0f](https://doi.org/10.5285/1c44ce99-0a0d-5f4f-e063-7086abc0ea0f).
GEBCO places the grid in the public domain under its
[conditions of use](https://www.gebco.net/data-products-gridded-bathymetry-data/gebco2024-grid),
including acknowledgment and no implied endorsement. GEBCO's grid must not be
used for navigation or safety at sea. Regression checks establish consistency
with that source, not independent real-world depth accuracy.
