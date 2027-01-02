# XennMap v1.1.1

Stable release: **1.1.1 / code 13**, `com.xennmap`, Android 8.0 (API 26) or later,
target API 35. Same production signing identity. Includes everything in v1.1.0.

- **Navigate goes straight to the map:** tapping Navigate on a saved place (Locations,
  the Navigate tab or the map) now opens the map already navigating and recording.
  The extra place card asking you to Navigate again no longer pops up.
- **"Navigate" label fixed:** the bottom tab bar and the Map/Navigate buttons on
  Locations cards no longer cut words off ("Naviga", "Locatio") on narrow phones or
  with large system text; the label shrinks slightly to fit instead.

# XennMap v1.1.0

Stable release: **1.1.0 / code 12**, `com.xennmap`, Android 8.0 (API 26) or later,
target API 35. Same production signing identity. v1.0.8 and v1.0.9 were not published
separately; their changes (below) ship in this release.

- **Map locked to the PAR:** the map can no longer be dragged away from the
  Philippines. Its centre stays inside the Philippine Area of Responsibility box
  (5°N–25°N, 115°E–135°E), so the map never scrolls off into empty space.
- **Light theme by default:** new installs start in the Light theme (was System).
  A theme you already picked is kept.

# XennMap v1.0.9

Stable release: **1.0.9 / code 11**, `com.xennmap`, Android 8.0 (API 26) or later,
target API 35. Same production signing identity. Includes everything in v1.0.8.

- **Sail Mode:** a new switch in Settings → GPS keeps the screen from timing out while
  XennMap is open, so the map stays visible at the helm. Pressing the power button
  still turns the screen off, and leaving or closing the app lets it sleep normally.
  No extra permission is needed. It is on by default and the choice is remembered.
- **Bathymetry is back:** the bundled GEBCO 2024 depth grid is shaded over the sea,
  under roads and labels. It is **on by default**; turn it off in Settings → Map or the
  map's layers sheet. The shading fades in from regional zoom, so no rectangle is drawn
  over the whole-country view.
- **Settings:** the disabled "Satellite imagery" row is removed. Depth-label text now
  says "units in Settings".
- **About:** shows "Developed by Xenn-Jan".
- **New defaults** for a fresh install: Theme System, distance Kilometers, depth
  Meters, speed **km/h** (was knots), Bathymetry on, **Depth labels on** (was off),
  Saved places on, **Sail Mode on**, High accuracy and a 1 s tracking interval.
  Settings you already changed on an upgraded phone are kept; settings you never
  touched follow the new defaults.

# XennMap v1.0.8

Stable release: **1.0.8 / code 10**, `com.xennmap`, Android 8.0 (API 26) or later,
target API 35. Same production signing identity.

- **Heading line:** a red line runs 200 km ahead of the position arrow on the map, so
  you can see where the boat is pointing. It follows the arrow (GPS course while
  moving, phone compass when stopped) and shows whenever the arrow does.
  Phones without a compass sensor (for example Galaxy A03) keep the last GPS course
  while stopped, so the arrow and line stay visible after the boat has moved once.
- **Depth while navigating is back:** the map's navigation card shows the charted depth
  at your position again, even when the card is collapsed. The expanded card also shows
  the depth at the destination.
- **Continuous, more accurate tracks:**
  - A short GPS dropout (under 60 s: canopy, pocket, one bad fix) no longer breaks the
    trip into pieces. If the boat could really have covered the distance, the line
    continues and the distance counts. After a longer loss, or an impossible jump,
    a new piece starts as before.
  - Pieces of a trip (after a long GPS loss or a pause) are joined on the map by a thin
    dotted line, so the trip reads as one path without guessing the route in between.
  - While GPS reports the boat moving (about 2 kn or more), points are kept closer
    together, so turns keep their shape. When stopped, the anti-drift rule is unchanged.
  - New installs record a point every **1 s** (was 3 s). If you already chose an
    interval in Settings, it is kept; choose 1 s there for the most detail.

# XennMap v1.0.7

Stable release: **1.0.7 / code 9**, `com.xennmap`, Android 8.0 (API 26) or later,
target API 35. Same production signing identity.

## Navigate Records (Navigate and Tracks merged)

- Navigating to a place now records the trip automatically. The trail is saved as a
  **Navigate Record** titled by its destination ("To Home Dock · Dec 31, 11:40 AM").
- Pause and Resume act on guidance and recording together. **End** stops both and
  saves the record. Nothing stops automatically; within 50 m the cards show
  "Arrived — tap End to save this record".
- The navigation cards (map and Navigate tab) show live **Speed** and a "● REC distance ·
  time" line; the free-trip card shows Speed too.
- After an interruption, a Navigate Record shows a single "Resume navigation" /
  "End navigation" row instead of separate guidance and recording rows.
  The notification offers "Pause navigation" / "End navigation" for a Navigate Record.
- The Navigate tab has **Go** (destinations, active navigation, Record trip) and
  **Records** (every trip, newest first, with View on Map and Delete).
- **Record trip** still records a free trip with no destination. Starting navigation
  during a free trip turns it into that navigation's record instead of starting a second one.
- Trips recorded before 1.0.7 appear in Records as "Free trip". No data is lost.
  Room migrates to v5, adding columns only.
- Renaming a trip no longer resets its active time.

## Tab bar

- Tabs are now **Home, Map, Navigate, Locations, Settings**. The Dashboard is Home; the
  Profile tab is now Settings.
- Home is the launch screen and hides the tab bar: it keeps Open Map (the tab bar appears
  from there) and its Last trip card opens Navigate → Records.
- Home has a month calendar below Open Map: today is highlighted, arrows change the
  month, and "Today" jumps back.
- The map no longer has a top bar (title, Online/GPS chips, search and menu); Locations
  and Settings are reached from the tab bar.
- The "Navigation assistance only" notice is removed from the Navigate tab and the map's
  navigation card to save space.
- The map's Current Location and navigation cards show a compass dial (true north) that
  turns with your heading; while navigating it adds a red arrow to the destination and a
  red arc for how far off course you are. The map buttons moved to the top right.
  The dial follows the phone's compass, so it turns as you turn the phone, even while
  moving; the Heading number still uses the GPS course while moving.
- Small stats (Speed, Est. travel time, Direction, Accuracy, REC) are larger and darker.

### Redesign
- New look: Lucide line icons throughout, Nunito for titles and the big helm numbers, Inter
  for text and labels. Both fonts and the icons are bundled, so everything works offline.
- More map: the Current Location and navigation cards start compact (speed or distance,
  heading or bearing, a small compass, and Mark Location or Pause/End). Tap the card header
  to expand it for coordinates, accuracy, depth, speed, travel time and the trip record.
- Slimmer tab bar, smaller map buttons and tighter card padding; records show their stats
  and View on Map on one row.
- New app icon: the XennMap navigator robot with a map pin and compass.
- Home no longer shows the Notify Locations list or the safety notice. The Notify feature is hidden for now: its buttons are gone from
  Navigate; the stored flag is kept so it can return without a migration.

## Saved locations

- The save sheet shows the date and time ("Saved: Dec 31, 2026 · 11:40 AM") and fills in
  an editable name such as "Fishing Spot · Dec 31, 11:40 AM". Until you type a name, changing
  the category updates it.
- Locations and the place sheet show when a place was first saved (favoriting or editing
  no longer changes it). Edited places also show when they were edited.

## Tests

- New JVM tests for linked commands, record naming, default place names and the
  date/time format (48 in total). New instrumentation stage `background-linked`.

---

# XennMap v1.0.6

Stable release: **1.0.6 / code 8**, `com.xennmap`, Android 8.0 (API 26) or later,
target API 35. Same production signing identity. Layout and navigation are unchanged.

## Accuracy

- Trip distance no longer grows while anchored. Fixes worse than 30 m are dropped,
  and a move only counts when it is larger than both fixes' accuracy combined.
  Implied speeds above 25 m/s are rejected; after five in a row the track re-anchors.
- Distances use the WGS-84 ellipsoid (Vincenty) instead of a sphere, about 0.3 %
  more accurate. 999.6 m now reads "1.0 km".
- Trip duration counts only active time: paused time is excluded and the live
  timer ticks every second. Room migrates to v4, adding columns only.
- Compass heading follows screen rotation and upright mounting, uses true north
  (magnetic declination applied) and is smoothed. A "calibrate" hint shows when
  the sensor reports low accuracy. While moving, GPS course is shown instead.
- ETA uses velocity made good (speed toward the destination), smoothed over about
  15 s. Heading away shows "—". When stopped it assumes 8 kn and says so
  ("~… @8 kn"). Long times read "7 h 10 min" rather than "430 min".
- Charted depths are positive everywhere and honour the chosen depth unit on the
  Navigate tab. The measure tool's planned speed follows the speed unit (km/h or kn).

## Performance

- The compass no longer pushes ~16 updates/s through the GPS state. It runs only
  while the app is visible and publishes at most 4 times a second, and only when it
  turns by at least 2°.
- The map skips unchanged layer updates, caches track GeoJSON, caps breadcrumb
  dots at 400 and no longer loads the unused coastline file. The depth card keeps
  the last reading for small moves instead of flashing "Loading…".
- Second and later launches trust a size/mtime verification stamp instead of
  re-hashing ~670 MB of bundled maps and depth grids. A full check runs after a
  copy, after 30 days or when anything changes.
- The battery-saver accuracy setting now takes effect: 3 s / 5 m GPS updates.
- Track points get a (trackId, timestamp) index. Release builds ship only ARM ABIs.

## Design (marine high-contrast)

- New **Sunlight** theme (high contrast for bright decks) and **Night (red)** theme
  (red on black; dims the map) in Profile → Theme.
- Complete Material colour roles: sheets, menus and snackbars no longer turn purple.
  Launch screen matches the theme.
- Helm-readable numbers: speed/heading on the map card, and distance/bearing in
  guidance (map and Navigate tab), are 28–44 sp. The Navigate tab now shows live
  distance, bearing and ETA while navigating.
- Touch targets: at least 48 dp, map controls 56 dp, in-motion actions 52 dp.
  The place sheet's action row no longer overflows on narrow phones.
- Fixed doubled status/navigation bar spacing. Snackbars sit just above the
  bottom card. The first-launch map status and the location prompt no longer overlap.
- Tabs stay visible on the Dashboard. Search fields have icons and a clear button.
  Coordinates use one format. One shared safety disclaimer. The place editor
  scrolls above the keyboard and has Cancel.

## Tests

- New JVM unit tests (`./gradlew testDebugUnitTest`, 40 tests): geodesy, track
  filter (2-hour anchor drift stays under 60 m), ETA/VMG, compass maths,
  active-time banking and measure-tool units.

---

# XennMap v1.0.5

Stable release: **1.0.5 / code 7**, `com.xennmap`, Android 8.0
(API 26) or later, target API 35. Uses the existing production signing identity.
Published v1.0.3/v1.0.4 remain unchanged.

## Changes

- Restored usable bundled-map attribution links on the existing map attribution
  button, including OpenStreetMap contributors and the ODbL license. Credits
  remain visible offline; opening the linked legal websites requires internet.
- Limited bundled-map zoom-out to the Philippine overview (approximately 3.6257),
  retaining closer zoom and panning. Matched the surrounding background to each
  theme's ocean color while preserving island/land colors beneath existing water
  geometry. Blue outside the bundled extent is context, not new map coverage.
- Removed administrative country/province labels with offshore anchors and
  dashed maritime administrative outlines from both bundled themes, retaining
  city/town/local place labels, coastlines, roads and ports. The underlying
  national map dataset is unchanged.
- Bundled a dated Philippine OpenStreetMap/Shortbread base map (2026-11-07,
  source zooms 0–14), with local Light/Dark styles, Noto Sans glyphs, sprites and
  attribution. Maps do not need an initial online visit or an in-app download.
  Download controls remain absent; custom online styles remain network-dependent.
- Fixed same-size corrupt bundled maps bypassing size/marker checks. Each process
  verifies SHA-256 and SQLite/MBTiles structure before MapLibre receives the path.
  Recovery validates staging before atomic replacement. Storage errors are visible
  and retryable; partial staging is recovered without deleting app data.
- Coordinated native map shutdown with recovery. Replacement waits for zero open
  database descriptors. MapLibre 11.5.1 can retain a connection for the process
  lifetime: corruption discovered after opening a map can require saving/stopping
  sessions, force-stopping and reopening XennMap. It is safely refused in-process;
  hot repair of an in-use database is not promised.
- Added independent numeric GEBCO depth readings in expanded Current Location and
  Selected Location, plus optional PAR-restricted scattered map labels (default
  OFF). Metres, feet and fathoms are supported. Raster, contours and legends remain
  disabled; Bathymetry stays OFF and “Temporarily unavailable.” Source explanations
  are consolidated in Profile → About. No standalone GPS-depth banner remains.
- Added two-point measuring with draggable A/B markers, geographic distance,
  true bearing, coordinate editing, Swap/Reset/Close, and planned speed in km/h.
  Duration uses distance / (speed / 3.6): 10 km at 20 km/h is 30 minutes.
  Floating zoom buttons remain removed; pinch zoom is supported.
- Added shared foreground-service guidance and recording across app switching
  and screen locking, with notification controls, independent stopping,
  Pause/Resume, interrupted-session recovery and segmented tracks. Room v3
  migrations are additive; no destructive fallback is used.
- Preserved empty fresh-install Saved Places, genuine saved locations, dock/port
  categories and markers, editing, straight-line guidance, trip recording and
  track-deletion confirmation.

## Known issues — read before use

This stable release is published with the following accepted known defect. A stationary Samsung test recorded
885 m of GPS drift over about 28 minutes, despite positions staying within roughly
16 m of their median. Background recording, notifications and data preservation
passed, but distance accuracy did not. The retained 4 m movement policy needs
focused review; no silent change to recording filters or existing records was made.

## Installation and storage

Download `XennMap-v1.0.5.apk` and its SHA-256 file from the
GitHub release, verify the checksum and install in place over a compatible
production-signed XennMap. Package identity and certificate must match. Do not
uninstall or clear data to work around an incompatible prototype/debug app.

Use the attached `XennMap-v1.0.5.apk.sha256` to verify the final signed APK.
The preceding candidate measured approximately 576 MiB; the release assets
provide the final size and checksum.
The base-map database alone is 563,662,848 bytes / 1,143,439 tiles. Installation
and private provisioning together use roughly 1.3 GB before system overhead;
recovery needs another 563,662,848 bytes free while retaining the previous copy.
See [preparation instructions](tools/basemap/README.md) for reproducible inputs
and [the verification report](docs/PATCH_1.0.5_VERIFICATION.md) for measured results.

## Limits and verification

Coverage follows the dated Geofabrik Philippine extract inside 110–130°E,
3–23°N. Surrounding sea does not imply detailed mapped features everywhere in
that rectangle. Overzoom adds no source detail beyond zoom 14; OSM features,
including ports/docks, may be absent or outdated. This is not a nautical chart,
automatic dock-discovery service or safe routing engine. Guidance and measuring
are straight-line estimates without obstacle, current or stop handling.

GEBCO is estimated charted depth at 15 arc seconds (roughly 450 m), not sonar,
current tide-corrected depth or under-keel clearance. Bundled numeric coverage is
4–21.5°N and 116–127°E, with upper bounds excluded. Map labels additionally
intersect PAGASA PAR, a meteorological region rather than territorial waters;
complete PAR coverage is not supplied. Source consistency is not real-world
accuracy or coastline precision. No missing depth data is synthesized.

Scoped JDK 17 builds and Debug/Release lint passed. JVM unit tests are NO-SOURCE.
Current API 37 production-signed tests include same-size corruption recovery,
real low-storage Retry, actual copy interruption, fresh offline rendering in
seven regions/both themes, offline cold restart, depth conversions, measuring,
saved-place creation, guidance and segmented recording through app switching and
screen-off movement. The verification report distinguishes these from debug
instrumentation, historical runs, corrected harness failures and remaining gaps.

The latest November 22 map update passed six Python style regressions,
Debug/Release builds and lint, plus three Android regression stages for overview
zoom/gestures/legacy-camera restoration, measurements and numeric depth. Actual
signed API 37 offline checks include normal/measurement pinch and pan in both
themes, eight after views and a cold restart. The overview has a continuous ocean
surround with preserved islands; country/province clutter and maritime outlines
remain absent. City/local labels, coastlines and roads remain. That earlier presentation update did not rerun broader session suites.
The November 23 release audit subsequently passed 22 API 37 Debug stages and
physical Samsung/API 33 upgrade, map/theme/measuring, notification and 15-minute
locked continuity checks. The physical stationary-distance test failed as noted
above. The exact final APK additionally passed isolated API 37 signed installation,
installed-hash matching, cold/same-size corruption recovery, data preservation and
offline theme smoke checks. API 26 passed 14/21 distinct stages; seven UI/render
and dependent background-proof checks remain failed/incomplete. API 35 runtime
was not tested. See the latest report for causes established versus unconfirmed
and for the final-hash/earlier-physical-build distinction.

Screen-off continuity does not guarantee execution through force-stop, process
termination, reboot or OEM restrictions. Background location and battery-exemption
permissions are not requested. Android backup remains enabled under the existing
policy. The software-rendered API 37 emulator showed red/green Dark-theme label colors
that differ from the bundled palette; Samsung labels were legible in the physical
capture. This emulator anomaly needs follow-up. Unplugged Samsung battery restrictions,
remaining lower-API runtime gaps,
real satellite acquisition accuracy and at-sea behavior remain unverified. Historical
missing-track evidence remains unresolved separately. Security hosting is paused.

# XennMap v1.0.4

VersionName `1.0.4`, versionCode `6`, application ID `com.xennmap`. This release
uses the same production signing certificate as v1.0.3. Existing saved places
are preserved on upgrade; fresh installations start empty. Published v1.0.3 is
unchanged.

## Fixes

- New installations start with **zero saved places**. Removed automatic sample
  insertion, including the startup path that recreated samples after the list
  was emptied. The empty state offers “Save your first place” and explains
  marking GPS positions or long-pressing the map.
- Track deletion now opens **“Delete track?”**, names the selected track and
  explains permanent deletion of its points. Cancel, Back and outside dismissal
  close an unconfirmed request without deleting data. Confirmation disables
  repeat submissions; failures stay visible and retryable without a success
  message. Current recordings, including paused ones, cannot be deleted.

## Data and limitations

Existing saved places, tracks and points are preserved on upgrade. Legacy sample
rows have no reliable provenance marker and cannot be distinguished safely from
user-created records; this patch does not automatically remove them. It never
deletes places based on names or coordinates. Users can delete unwanted legacy
samples themselves; they will not be recreated at the next launch. Android backup
or device transfer may restore existing data, so “first installation is empty”
means a fresh app database without restored records.

Map styling, saved-place categories, GPS, straight-line guidance and recording
are retained. Bathymetry/depth controls remain OFF and unavailable; depth UI and
download controls remain hidden. Detailed offline maps still depend on cached or
stored resources, and background/screen-off recording is not guaranteed. No
routing engine, automatic dock discovery or sonar is provided.

Download **XennMap-v1.0.4.apk** and **XennMap-v1.0.4.apk.sha256** from this
release and verify the APK against the checksum before installing. It
requires Android 8.0/API 26 or later and uses the v1.0.3 production certificate.
Use normal in-place installation only when certificate/package identity match;
do not uninstall or clear data to work around conflicts.

## Verification

**11/11 Android regression checks passed**, including real Room point cascades,
other-row preservation, duplicate submissions, failures and actual dialog
Cancel/Back/outside/confirmation interactions. Debug/Release builds and lint
passed (0 errors; 80 Debug / 60 Release warnings). Signed-release fresh-install,
restart/empty-list and user-place persistence checks passed. A signed v1.0.3→1.0.4
upgrade retained a user-created Home Dock sharing a legacy name, plus all four
unmarked old rows.

See [v1.0.4 verification](https://github.com/Xen-Zeru/XennMap/blob/v1.0.4/docs/PATCH_1.0.4_VERIFICATION.md) for exact scope,
evidence, and the emulator's intermittent GPS-fix limitation. Physical-device
testing remains pending. There are no JVM unit-test sources; NO-SOURCE is not
an executed passing suite.

---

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
