# XennMap v1.0.3

A fresh-start release for GPS position, saved fishing spots, docks/ports,
straight-line destination guidance and trip recording. It uses a dedicated
production signing identity; compatibility with the historical v1.0.2
certificate is intentionally not required. Retain the new identity for future
updates.

## Changes

- Fixed Philippine map visibility by removing the opaque custom land fill and
  unavailable bathymetry raster footprint that obscured the base map.
- Added distinct Light/Dark base styling and improved city/town label readability
  while retaining camera position, saved markers, GPS and guidance state during
  theme changes.
- Temporarily turned bathymetry and dependent depth labels OFF regardless of
  older saved preferences. Their controls stay OFF, disabled and labeled
  “Temporarily unavailable”; legends and charted-depth sections are hidden.
- Removed Offline Maps and download actions from the interface and reflowed the
  remaining dashboard actions. Obsolete offline destinations return to Map.
- Preserved saved fishing spots, docks/ports, place categories/editing,
  straight-line destination guidance and trip recording.
- Retained internal GEBCO asset preparation, query and safe provisioning repairs
  for future use. Bathymetry remains unavailable in this release.
- Corrected privacy/background-recording text and removed the release build's
  silent debug-key signing fallback.

No data migration or intended deletion is introduced. Existing maps, saved
places, tracks, files and GEBCO source packages are retained.

## Installation and upgrades

Requires Android 8.0/API 26 or later. Download
**XennMap-v1.0.3.apk** from this repository's GitHub Releases page, verify its
published SHA-256 and open it on Android. Allow installation from the chosen
browser/file manager if prompted. Enable location and grant permission; precise
location is recommended.

Fresh installations use the new production identity. Future in-place upgrades
require the same application ID (`com.xennmap`) and this production certificate.
This version uses versionName `1.0.3`, versionCode `5`.
Debug builds may have an incompatible signature. If installation reports a
signature conflict, stop rather than uninstalling or clearing app data. Do not
replace the release key to work around an upgrade failure.

## Known limitations

- GPS can operate without internet; detailed maps require online or already
  cached/stored tiles and supporting resources. Nationwide offline base-map
  coverage is not provided, and there is no download UI. Cached Cebu detail
  worked offline in emulator checks; Basco/Dapa street detail was missing.
- Guidance is a straight line, not a calculated safe path around land, reefs or
  hazards. There is no routing engine, automatic dock discovery or live sonar.
- Background/screen-off recording and recording resumption after process death
  are not guaranteed. No foreground tracking service/background location
  permission is implemented. Keep the app visible while recording.
- Android backup remains enabled. Current rules do not exclude saved places,
  trips, location history or the actual DataStore path. Backup/device transfer
  may include them; online maps also contact the map provider.
- The emulator's SwiftShader backend showed a glyph-color anomaly. Matching
  final map comparisons used the host GPU. Physical-device testing is pending.

## Testing

The map-change validation executed 40 matching before/after views across Light
and Dark themes, Manila, Cebu, Bacolod, Sipalay and nearby Negros coast at country,
regional, city and street zoom. Emulator checks covered theme/camera/source
preservation, disabled controls with old ON preferences, obsolete offline-route
handling, saved-place editing/categories, simulated GPS, destination guidance,
trip recording and networking-disabled cache behavior. Seven instrumented GEBCO
regressions executed and passed. These validate source-data consistency and
software behavior, not real-world depth accuracy.

Release build/signature verification and isolated-emulator checks passed for
the production-signed/minified APK: startup, Light/Dark themes, disabled controls,
saved-place/category UI, simulated GPS, guidance and recording. Reinstalling that
same signed APK retained places and the validation trip. Release lint reported
0 errors and 60 warnings. Physical-device and real sailing tests remain pending;
no bug-free guarantee is claimed.

`testDebugUnitTest` has no test sources (**NO-SOURCE**); it is not an executed
passing JVM suite. The [preparation report](https://github.com/Xen-Zeru/XennMap/blob/v1.0.3/docs/RELEASE_PREPARATION.md) records
the detailed checks and distinguishes earlier working-tree builds from the final
post-commit release artifact. Use the checksum attached to this GitHub release
for the final APK. The production key must be retained for all future releases.

Earlier published release descriptions remain in
[GitHub Releases](https://github.com/Xen-Zeru/XennMap/releases); their offline and
bathymetry claims do not describe this version's current interface.
