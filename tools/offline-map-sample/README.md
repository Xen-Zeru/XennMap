# Disposable offline vector-map feasibility sample

This is a standalone test surface, **not** a module of the XennMap application.
It uses the same MapLibre **11.5.1** and aligned runtime versions, with its own
`com.xennmap.offlinesample.v2` package, debug signing and private data. It requests
no Internet permission. It does not access XennMap records, preferences or services.
The production v1.0.5/code 7 APK is unchanged. No production signing material is
needed by this sample.

See [the feasibility report](../../docs/OFFLINE_BASE_MAP_FEASIBILITY_1.0.5.md)
for measured scope, date/coverage gaps, sizes, licensing and the proposed national
package. The sample's style is deliberately basic and not the final cartography.

## Inputs

Save these in a developer cache directory outside the repository:

- `https://download.geofabrik.de/asia/philippines-shortbread-1.0.mbtiles`
  — 519,008,256 bytes, SHA-256
  `1675bfd52b123754c218fd6ab93f63ac9f4e96a8a4b2d19844810959e7279e5b`.
- `https://github.com/versatiles-org/versatiles-fonts/releases/download/v3.0.0/noto_sans.tar.gz`
  — SHA-256 `f58be6be2eb3d127b6ff1c90d828b69ff4807d1d88cd13a43930943fda0e334e`.

**The map URL is mutable and has no verified embedded OSM date.** The preparer
requires the audited hash. If the server has replaced it, use the retained audited
copy or review a new snapshot; do not disable the hash assertion. No immutable
mirror has been published. The future production generator must use dated raw
inputs as described in the report. These are developer input requirements, not
steps for a user installing the final APK.

## Prepare and build

From the repository root, substitute the actual SDK and project-scoped JDK paths:

```bash
export JAVA_HOME="$HOME/.local/share/xennmap-validation/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME="$HOME/Android/Sdk"
sample_work="$HOME/.cache/xennmap-offline-package"
python3 tools/offline-map-sample/prepare.py \
  --mbtiles "$sample_work/philippines-shortbread-1.0.mbtiles" \
  --fonts "$sample_work/noto_sans-v3.0.0.tar.gz" \
  --output "$sample_work/sample-assets-new"
./gradlew -p tools/offline-map-sample \
  -PsampleAssets="$sample_work/sample-assets-new" \
  :app:assembleDebug :app:lintDebug --no-daemon
python3 tools/offline-map-sample/verify_sample.py \
  "$sample_work/sample-assets-new" \
  --analysis "$sample_work/sample-analysis.json" \
  --apk tools/offline-map-sample/app/build/outputs/apk/debug/app-debug.apk
```

The preparer refuses an existing output map. Use a new output directory for a new
experiment. It reads the input archive read-only, copies whole MVT tiles, bundles
three complete BMP font faces and generates local style/sprite files. No original
asset is modified. The analysis JSON is generated next to the output directory;
retain each run's evidence before choosing the same parent for another run.

`runtime-versions.properties` records the application's resolved dependencies at
the time of the spike. It avoids fetching older transitive variants; no production
dependency has been upgraded. A build on a new development machine may fetch Gradle,
SDK/compiler dependencies. That does not make the resulting APK internet-dependent.
On the prepared workstation the final build also passed with Gradle `--offline`.

## Runtime test

Use an isolated emulator. Replace `emulator-5558` if necessary. Do not clear or
uninstall XennMap. This sample cannot collide with `com.xennmap`.

```bash
adb -s emulator-5558 shell cmd connectivity airplane-mode enable
adb -s emulator-5558 shell svc wifi disable
adb -s emulator-5558 shell svc data disable
adb -s emulator-5558 shell dumpsys connectivity
# Wait until Active default network: none, before installing/launching.
adb -s emulator-5558 install -r \
  tools/offline-map-sample/app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5558 shell am instrument -w \
  com.xennmap.offlinesample.v2/com.xennmap.offlinesample.SampleCheck
adb -s emulator-5558 pull \
  /sdcard/Android/data/com.xennmap.offlinesample.v2/files/proof ./sample-proof-fresh
adb -s emulator-5558 shell am force-stop com.xennmap.offlinesample.v2
adb -s emulator-5558 shell am instrument -w \
  com.xennmap.offlinesample.v2/com.xennmap.offlinesample.SampleCheck
adb -s emulator-5558 pull \
  /sdcard/Android/data/com.xennmap.offlinesample.v2/files/proof ./sample-proof-cold
```

A **fresh** run requires a package that was never previously launched; using `-r`
on an already used package is an upgrade, not a fresh-install test. Use a new
isolated AVD for repetitions; do not clear the user's app data. The cold run is
intentionally the same retained sample installation. Restore prior connectivity
after testing. The 80 poses include the eight primary areas at zooms 6/9/12/16
and four outlying probes at 12/16, in both themes. Tests record camera zoom,
rendered features, screenshots and network/permission/provisioning conditions;
nonempty counts alone are not a guarantee of completeness or accuracy.

The sample APK is debuggable and uses a debug certificate. It is **not** the
production-signed XennMap release, contains no XennMap feature flows, and must not
be published as v1.0.5. Local output/build/cache directories remain excluded from Git.
