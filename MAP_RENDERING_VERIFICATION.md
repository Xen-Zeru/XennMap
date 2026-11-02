# Map rendering and interface verification — 2026-11-01

This report supersedes the enabled-display behavior in `BATHYMETRY_REPAIR.md`.
The existing uncommitted asset/provisioning repairs were preserved. No commit,
push, app-data clearing, dependency upgrade, signing change or version change
was made during this map/UI task.

## Verified causes and changes

Three separate rendering problems combined:

1. `MapRenderer` appended an opaque, simplified coastline GeoJSON land fill
   above the vector base map. It covered the provider's detailed islands,
   roads and labels. The fill is no longer installed; the existing vector base
   style now owns land and coastlines. The original coastline asset remains.
2. A stored enabled bathymetry preference still installed the GEBCO raster
   despite the unavailable controls. Its rectangular dataset footprint covered
   the Philippines and was above base-map labels. The availability policy now
   prevents raster-source creation and forces both bathymetry and dependent
   depth-label visibility off. Future enabled rasters are ordered above base
   water and below roads and labels.
3. Theme changes reloaded the same Liberty light style and changed only the
   custom land fill. Light and Dark now load separate bundled style JSON using
   the existing OpenFreeMap vector source, fonts and sprites. No paid provider
   or API key was added. Place labels are text-only to avoid icon-dependent
   suppression; both themes use consistent place-label zoom rules. Dark water,
   roads, text and halos have suitable contrast.

Style reloads retain the same MapView/camera and repopulate marker, GPS,
navigation and track sources. A generation check rejects stale style callbacks.
Initial saved camera application also waits for asynchronous settings instead
of missing the first available value. System-bar icon appearance follows the
app theme.

`FeatureAvailability.visibleLayers` masks old enabled preferences in both map
and profile state. Layer writes also apply that policy while preserving the
independent Saved places setting. Bathymetry/Depth labels remain visibly OFF,
disabled and marked “Temporarily unavailable.” Legends and charted-depth
sections are hidden in the map, saved-place list/editor, guidance screens and
profile. The depth reader, GEBCO assets and automatic provisioning remain intact.

Offline Maps cards, statistics, menu entries and buttons were removed, and the
remaining dashboard actions reflow to equal widths. The retained obsolete
`offline` destination redirects to Map without constructing its screen or
viewmodel. Download-area previews cannot render under the false availability
flag. Existing local maps, repositories, workers, records and files remain.

## Files changed in this task

These are the changes since the saved start-of-task diff, rather than all
uncommitted files shown by Git:

- `app/src/main/java/com/xennmap/presentation/common/FeatureAvailability.kt`:
  centralized effective display policy.
- `presentation/map/MapEngine.kt`, `MapRenderer.kt`, `MapScreen.kt`,
  `MapViewModel.kt`, `MapOverlays.kt`: style selection/order, camera handling,
  effective state, hidden depth UI and removed download menu wiring.
- `presentation/XennApp.kt`: obsolete-route redirect and injectable navigation
  controller for the integration check.
- `presentation/dashboard/DashboardScreen.kt`: remove download UI and reflow.
- `presentation/profile/ProfileScreen.kt`, `ProfileViewModel.kt`: OFF controls,
  hidden depth units, effective state and removed offline callback.
- `presentation/locations/LocationsScreen.kt`,
  `presentation/navigation/NavigationScreen.kt`,
  `ui/components/PlaceEditorSheet.kt`: hide charted-depth sections.
- `MainActivity.kt`, `res/values/strings.xml`: theme-aware system bars and current
  GPS/docks/fishing-spots tagline.
- `app/src/main/assets/map_styles/{light.json,dark.json,README.md,
  liberty-LICENSE.txt,dark-LICENSE.txt}`: provider-derived styles, attribution
  and provenance.
- `app/src/androidTest/java/com/xennmap/map/MapRenderingChecks.kt` and the
  existing `bathymetry/BathymetryRegressionInstrumentation.kt`: platform-only
  rendering, route and lifecycle checks; no test dependency added.
- `README.md`, `BATHYMETRY_REPAIR.md`, this report: current behavior, re-enabling
  instructions and verification evidence.

Paths beginning `presentation/`, `ui/` and `MainActivity.kt` above are relative
to `app/src/main/java/com/xennmap/`. Earlier grid, provisioning, pipeline and
Gradle changes remain separate prior work, unchanged by this task.

## Executed build and regression checks

Gradle 8.9 reported Launcher JVM **17.0.21**, with Daemon JVM
`$HOME/.local/share/xennmap-validation/jdk17`. The system Java default was
not changed. Command used from the repository:

```sh
JAVA_HOME=$HOME/.local/share/xennmap-validation/jdk17 \
PATH=$HOME/.local/share/xennmap-validation/jdk17/bin:$PATH \
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug \
  :app:testDebugUnitTest :app:assembleDebugAndroidTest \
  --console=plain --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2048m
```

| Check | Result |
| --- | --- |
| Debug and Release assembly | Passed |
| Debug lint | Passed: 0 errors, 86 warnings remain |
| Debug JVM unit tests | **NO-SOURCE**; no JVM tests executed |
| Android test APK assembly | Passed |
| Existing GEBCO instrumented regressions | 7/7 executed and passed |
| Final diff whitespace check | Passed |

The seven GEBCO checks exercise real APK assets and isolated fixture directories,
including decoding, known grid queries, fallback, damaged/partial provisioning
and retaining valid assets. Their numeric comparisons establish consistency
with the bundled source data, not real-world sounding accuracy.

Produced APKs:

- `app/build/outputs/apk/debug/app-debug.apk`: 92,346,079 bytes.
- `app/build/outputs/apk/release/app-release.apk`: 71,519,228 bytes.

## Executed emulator checks

Used the existing `XennMapBathymetryClean` AVD on `emulator-5554`, installing with
`adb install -r`. The other existing AVD/app was not downgraded or cleared.
The app remains open, with networking restored and recording/guidance ended.

- Captured **40 matching before/after pairs**: Light/Dark × Metro Manila,
  Cebu, Bacolod, Sipalay and nearby Negros coast × country (5.5), regional (9),
  city (12) and street (16) zoom. Both final sets use the same host GPU backend
  and matching coordinates/zooms. Reviewed images and rendered-feature results;
  the rectangle/opaque custom land fill are absent, roads/coasts are visible,
  and city/town names appear at appropriate scales. Country-scale collision
  rules intentionally do not show every town at once.
- Live theme changes on the same MapView preserved camera and marker/GPS/
  navigation/track source data. A separate active-guidance check verified a
  nonempty destination line, GPS point and saved markers across both themes.
- Seeded the older raw bathymetry and depth-label preferences ON without
  replacing other preference fields. Rendering and controls stayed OFF across
  restarts and style/theme reloads. Saved-place visibility remained usable;
  toggling it did not enable bathymetry.
- Tapped disabled controls, checked their OFF/disabled accessibility state and
  supporting message, and checked dashboard, menus, profile, saved-place editor
  and guidance UI for removed downloads/depth sections.
- Navigated an actual NavController to the obsolete offline route: it returned
  to Map and removed the obsolete back-stack entry.
- Opened an existing Home Dock for editing without saving changes. All seven
  existing categories remain available. Simulated GPS and direct destination
  guidance worked. Guidance is straight-line assistance, not obstacle-aware
  routing.
- Started recording, supplied GPS fixes and stopped recording: one validation
  trip with four points (about 245 m) was retained. No test trip was deleted.
- Compared database snapshots: all four pre-existing saved places and existing
  rows were preserved. Automatic location history grew normally during testing.
- Compared bundled-manifest assets against the earlier APK and both final
  APKs: all 199 managed assets were preserved, as was the original coastline
  file. Source datasets/packages were not deleted. No tracked deletions appear.
- Final online app Logcat showed no relevant errors and no GEBCO raster-source
  addition while unavailable.

The initial SwiftShader emulator backend rendered Dark glyphs red despite
correct native color values. Running the same APK on this machine's host GPU
fixed that rendering anomaly. Final before/after comparisons and acceptance
checks used `-gpu host`; this is an observed emulator-backend limitation,
not evidence of a physical-device graphics fix.

## Actual offline base-map coverage

With Wi-Fi and mobile data disabled before starting the test process, the
existing MapLibre cache contained 103 tiles across zooms 0–14 and **zero offline
packs/regions**. Six views were checked:

| Area | Zoom | Rendered roads | Observed result |
| --- | --- | ---: | --- |
| Cached Cebu | 12 | 1,876 | Detailed cached map and labels |
| Cached Cebu | 16 | 98 | Cached streets still usable |
| Basco | 12 / 16 | 0 / 0 | Coarse parent tiles/labels; detailed streets missing |
| Dapa | 12 / 16 | 0 / 0 | Detailed map and place labels missing |

These counts describe rendered features in the viewport, not unique roads or
a coverage guarantee. Some coarse parent tiles were already cached nationwide;
Basco and Dapa lacked detailed coverage. Bundled style JSON and GEBCO grids do
not supply offline vector base tiles, fonts or sprites. Existing offline-pack
rendering code was retained by source review, but there was no existing pack on
this AVD to test. Nationwide offline coverage is **not** available or claimed.

## Evidence and remaining limits

Artifacts are under `$HOME/.cache/xennmap-map-fix/`:

- `comparison.html`: filterable, matching before/after screenshot gallery.
- `map-verification-before/`, `map-verification-after/`: 40 PNGs each and
  camera/rendered-feature JSON.
- `map-verification-offline/`: six offline images and feature results.
- `final-layers-off.png`, `final-profile-map.png`, `final-dashboard.png`,
  `guidance-final-verified.png`, `app-left-open.png`: final UI evidence.
- `build-final.log`, `gradle-jvm.log`, `bathymetry-regressions.log`,
  `capture-after-host.log`, `lifecycle.log`, `retired-route.log`, `offline.log`,
  `manual-ui.log`, `trip-check.log`, `data-preservation.json`,
  `final-logcat.log`: check evidence.

Older failed UI-harness cleanup attempts are historical artifacts; the final
checks above used corrected navigation/dump handling. No physical device or
real GPS/sailing conditions were tested. Preservation of arbitrary other-device
offline packs is supported by unchanged storage/rendering code, rather than an
executed pack test here. No new routing or dock-discovery service was added.

## Re-enabling later

Set `bathymetryControlsEnabled = true` in
`app/src/main/java/com/xennmap/presentation/common/FeatureAvailability.kt`,
rebuild and install normally. This restores the bathymetry/depth controls,
informational sections and rendering policy. Enable Bathymetry in Map layers
or Profile if its saved value is OFF; then enable Depth labels if desired.
Existing raw ON preferences can take effect once the flag is true. No dataset
replacement or data clearing is required.

Offline Maps UI was deliberately removed, not hidden behind a restoration
switch. Leave `offlineDownloadsEnabled = false`. Changing that constant alone
does not restore dashboard/menu entries or the retired route; restoring a
download flow would require a separate, explicit product change.

The next development step should address dependable base-map availability for
the actual operating areas, with an explicit coverage requirement and offline
acceptance tests, before making any broader offline claims.
