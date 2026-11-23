> Historical cache-only audit (2026-11-08). The current APK bundles Philippine
> base maps. See [current verification](PATCH_1.0.5_VERIFICATION.md) and
> [preparation instructions](../tools/basemap/README.md) for current coverage,
> corruption recovery, and explicitly identified validation limitations.

# XennMap v1.0.5 offline-readiness audit

Unpublished **1.0.5 / code 7**, `com.xennmap`. This audit inspects the current source
and production-signed APK and adds new emulator evidence; it does not infer offline
readiness from bundled bathymetry or earlier reports. No publication is authorized.

## What is actually bundled or stored

| Resource | Current source/APK/storage | Offline implication |
| --- | --- | --- |
| Light/Dark styles | `assets/map_styles/light.json` (105,024 bytes) and `dark.json` (45,027 bytes) | Local style definitions, not base-map data. Default style tested. Custom style URLs may require networking. |
| GEBCO depth queries | 198 bundled 240×240 signed-int16 grids, 22,809,600 raw bytes | Estimated depth within 4°–21.5°N, 116°–127°E, upper bounds excluded; available directly from assets during provisioning. |
| GEBCO raster MBTiles | 114,102,272 raw bytes; 12,143,597 compressed bytes in the APK | Preserved for future use; rendering remains disabled. This is not a street/coastline base-map pack. |
| Retained coastline | `assets/geo/coastline_ph.geojson`, 190,844 bytes | Retained source asset; not used to manufacture offline base-map coverage or restore opaque land fills. |
| Application symbols | GPS, saved-place and A/B marker images; local depth/A/B text images | Generated on device without a font service or prior online visit. One MapLibre symbol layer per label type. |
| Saved places/trips/session state | Private Room v3 database; DataStore preferences | Local operation. Existing backup policy unchanged. Passive location history retains the existing seven-day maintenance policy. |
| Ordinary MapLibre cache | `files/mbgl-offline.db`, with resource/tile rows | Evictable SDK cache, despite its on-disk persistence. Visiting online does not guarantee future offline availability. |
| Persistent downloaded regions | Native MapLibre region references, independently of Room `offline_regions` | Must be inventoried separately; a Room region name alone does not prove a complete native pack. Results below. |

The default styles reference these existing OpenFreeMap resources:

- TileJSON/source metadata: `https://tiles.openfreemap.org/planet`, which supplies
  versioned vector-tile URLs and attribution metadata.
- Light low-zoom imagery: `https://tiles.openfreemap.org/natural_earth/ne2sr/{z}/{x}/{y}.png`.
- Base-map fonts: `https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf`
  (`Noto Sans Regular`, `Bold`, `Italic` and required Unicode ranges).
- Sprite JSON/PNG and density variants: `https://tiles.openfreemap.org/sprites/ofm_f384/ofm`.
- Provider attribution/legal links can open internet pages. Profile About contains
  local data-source and charted-depth explanations; it is not an offline copy of
  the providers' websites.

Reliable regional offline base maps would require persistently storing the
chosen area's tiles at defined zooms, required TileJSON metadata, glyph ranges,
sprite variants and attribution, with a tested packaging/update policy. No new
map dataset/provider, country extract or download UI is introduced here. A future
package needs an explicit geographic/zoom scope, measured size and preparation
procedure, existing style licenses and OpenStreetMap ODbL attribution compliance.
See the existing [map-style attribution](../app/src/main/assets/map_styles/README.md)
and [OpenFreeMap source](https://openfreemap.org/).

## Reproduced defects and focused fixes

On a fresh offline cache, GEBCO label generation succeeded but MapLibre rendered
zero depth labels. The measurement model also contained correctly placed A/B
coordinates while its loaded source contained zero marker features. Both symbol
sources depended on remotely requested Noto glyphs. GPS markers and numeric depth
cards worked independently. This was not a grid, coordinate or touch-placement
failure.

`MapTextBitmapFactory` now draws the existing depth/name text with the Android
system font, matching prior sizes, colors and halos. `MapRenderer` supplies those
images to the existing symbol layers. Depth collision handling/order and geographic
sampling are unchanged; the current visible unique values occupy at most 128
images and obsolete unit/viewport images are removed. Two fixed A/B name images
are recreated per style. Units reformat cached elevations without new grid reads.
No bitmap map coverage, contour source or synthetic depth values were added.

A further actual-coordinate probe with a retained saved place found that hidden
markers still intercepted taps: the layer had visibility `none`, but the resolver
hit-tested every saved place. `MapScreen` now supplies only visible saved places
to that resolver. Records and preferences are untouched; showing markers again
restores their normal tap behavior. The regression asserts hidden layer visibility
before tapping the selected-point coordinate.

The red test recorded **0** depth labels / **0** loaded measurement endpoints.
The new offline checks rendered **12** depth labels per theme and **2** placed
endpoints, then passed real dragging, panning and pinch gestures. The temporary
font-URL redirection experiment was unsuitable: the SDK transform acts inside its
network loader rather than rerouting requests to the asset loader. It was removed;
no downloaded font assets or new font dependency remain in the APK.

## Executed offline readiness

Runtime coverage: **Android 17 / API 37 Google Play x86_64 emulators**, using the fused provider. The AOSP/no-Play-Services fallback was source-reviewed, not runtime-tested. New isolated
signed/debug AVDs protect existing user data. Android Wi-Fi and cellular data were
disabled, airplane mode enabled, the active default network was **none**, and an
Android IP probe failed with `Network is unreachable`. Offline instrumentation
stages additionally check Android connectivity. Simulated GNSS fixes travel through
the actual Android location provider; they do not test physical satellite acquisition,
real-world accuracy, marine safety or Samsung/OEM battery management.

| Feature/scenario | Result | Executed evidence/conditions | Dependency or limitation |
| --- | --- | --- | --- |
| Fresh offline base map | **Fail: no bundled coverage** | Signed first launch before any online map visit: Sipalay, Bantayan and Basco, zooms 6/9/12/16, both themes, no rendered roads/place labels | Styles and GEBCO are not base maps. |
| Previously viewed areas / unvisited Basco | **Partial cached coverage, not guaranteed** | Controlled signed-APK cache experiment described below | Ordinary cache is not guaranteed coverage. |
| Offline cold start and style reload | **Pass for local functions** | New process launches and actual Light/Dark style-name assertions; native local layers continue rendering | Base-map resources still need storage; signed cache matrix below. |
| Internet loss / local UI | **Pass for exercised local flows** | Numeric readings, CRUD, measurement and sessions completed without a server, activation gate or blocking network spinner; captured crash buffers had no application crash | Missing base-map resources generate expected fetch errors; native full-load completion can remain false offline. |
| Offline network indicator | **Pass** | Header Offline agrees with Android's absent default network | Online indicates Android validation, not success of every map-provider request. |
| GPS position/accuracy/speed/heading | **Pass with simulated fixes** | 5 m reported accuracy; stationary and moving provider callbacks. Secure-lock final example: 20.053886 m/s, 280.90677° | Simulator metadata, not measured vessel motion or satellite accuracy. |
| GPS charted depth and units | **Pass** | 11.1899983 N, 123.8599983 E: 107 m, 351 ft, 58.5 fm | Source-grid consistency, roughly 450 m resolution, no current tides/clearance. |
| Selected-point depth / land / outside data, including GPS disabled | **Pass** | Twelve actual coordinate/theme UI checks, including source-cell 57/32/2620 m, land/zero and outside coverage | No extrapolation; NoData/error/loading/stale-result paths also have isolated fixtures. |
| PAR depth labels | **Pass after fix** | 32 coverage/theme/zoom scenarios; rendered labels in each unit, current images and obsolete-image cleanup; rapid camera changes | Valid underwater bundled cells intersect PAGASA PAR, not territorial waters or complete PAR coverage; coarse land/water classification. |
| Saved-place create/edit/delete/persistence | **Pass** | Real offline UI: keep ID 1 edited and retained through cold reopen; separately created ID 2 deleted only after confirmation. Back/Cancel/outside preserve it. | Isolated new records; existing tracks untouched. |
| Guidance alone / recording alone / both | **Pass** | Real foreground service, Home/Settings, display-off, changing distance and true bearing, independent controls | No route around obstacles; permissions/location required. |
| Notification/location permission denial | **Pass** | Actual permissions denied; notification warning permits sessions; denied location rejects Start without a trip/service | Host preconditions were corrected after tests initially refused to run with permissions still granted. |
| Measurement, including GPS disabled | **Pass after fix** | Actual placement, both marker drags, panning, speed edit, coordinate editor, Swap/Reset/Close and themes; 10 km / 20 km/h = 30 min | Straight-line geographic estimate; no assumed speed. |
| Two-finger pinch | **Pass** | Injected multi-pointer spread/pinch changes actual zoom in normal and measurement modes; A/B model unchanged | Emulator injection, not physical multi-touch hardware. |
| Trip recording / pause/resume / persistence | **Pass** | Real provider/Room, paused count stable, same trip resumes in a new segment, Stop finalizes, cross-process point-ID/coordinate/timestamp checks | Existing 4 m movement/interval policy retained; fresh stationary callbacks are not duplicate points. |
| Track view/deletion confirmation | **Pass** | Real offline track display; known owned trip 16 / points 202–205 preserved through request, Back, Cancel and outside dismissal, then removed only on explicit Delete | Every other track/point/place unchanged. Sixteen pre-delete trip totals independently recomputed from within-segment edges. |
| Offline secure screen lock | **Pass, five-minute interval** | Track 15: 3→82 points over 300,005 ms; added point timestamps span 297,039 ms, maximum gap 4,022 ms, final fix age 90 ms. PIN-secure keyguard and noninteractive display confirmed | Continuous simulated feed, not overnight Doze/OEM reliability. Temporary PIN restored. |
| Activity recreation / task dismissal | **Pass** | Live service owner retained; reopening reconnects without duplicate session | Process termination is distinct from Activity lifecycle. |
| Interrupted recovery / gaps | **Pass** | Actual host force-stop and offline emulator reboot, explicit per-feature Resume, same trip ID/new segment, original point IDs and totals preserved; no points during interruption | No promise through termination/force-stop/reboot. Recovery does not fabricate fixes. |
| GPS loss / storage errors | **Pass** | Device location off/on, stale/duplicate/pre-Resume fixtures, atomic SQLite failure rollback/recovery and visible errors | State fixtures distinguished from real provider delivery. |
| Migrations / existing records | **Pass** | v1→v3, v2→v3, v3 reopen, unknown-path refusal, transaction rollback and separate segment renderer checks | No destructive migration fallback. |
| APK assets / provisioning | **Pass** | Six Python source consistency checks; seven Android provisioning fixtures executed offline | All 206 source APK assets preserved; provisioning uses bundled assets. |
| Physical device / API 26/33/35 / Samsung | **Unverified** | No runtime results claimed for unavailable images or physical hardware | Build/lint success does not establish lower-API or OEM behavior. |

The first extended-lock attempt was interrupted by **host workstation suspend**
from 17:44:29 to 19:58:14 Singapore. Track 14 retained 64 points up to the feed
stoppage; its ending freshness assertion correctly failed after the long host gap.
The repeat used a temporary host sleep inhibitor, without changing Android battery
settings, and passed the full interval. The failed run was not counted as a pass
or treated as evidence of an Android service defect.

Local text-image creation for eleven actual visible values took approximately
0.67–1.44 ms in a warmed emulator run. This excludes native image upload, rendering,
network latency and FPS. Native/GPU/physical-device performance is not established
by that microbenchmark.

## Signed map-cache experiment

The production-signed APK completed **88 matching camera captures**: 24 fresh
offline, 16 finite online visits, 24 offline cached and 24 after explicit offline
force-stop/restart. The two offline cached/cold matrices matched. Online visits
waited 7.5 seconds per pose; some first-pass resources arrived later, so early
online zero counts must not be mistaken for proof of absent geographic data.

The fresh native database had **0 resources, 0 tiles, 0 regions**. After the first
online pass it contained **6 resources, 12 tiles, 0 regions**. Ordinary caching
produced readable Sipalay/Negros and Bantayan geometry/labels, including street
features at the listed zooms; unvisited Basco remained blank at every tested zoom
in both themes. Those snapshots are point/viewport observations, not coverage of
all Negros/Cebu or every intervening tile. No persistent offline pack was created.

A targeted Dark Bantayan zoom-16 case initially had 0 road/building features even
though Light mode could show them. Logcat identified an uncached/timed-out
`Noto Sans Regular/8192-8447.pbf` glyph range. Waiting online for native loading
completion added that resource; with networking disabled again the same view
rendered **14 road features and 2 building features**. Tile count stayed **12**,
resource count rose to **7**: this specifically demonstrates a font dependency,
not a need for a replacement geographic dataset. The later native full-load flag
was false offline despite visible streets, so these results do not establish
complete resources or future cache availability. Provider-attribution metadata,
@2x sprite JSON/PNG, Regular/Bold/Italic 0–255 glyphs and the extra Regular range
were actually present in the cache. Native cache file size after that probe was
**679,936 bytes**.

R/P/B below counts rendered road/place-label/building features, including multiple
style layers and possible merged geometries. They are not unique street/building
counts or a completeness metric. The final Dark Bantayan probe supersedes that
one row's incomplete-cache result, and is documented separately above.

| Theme / area / zoom | Fresh offline R/P/B | First online visit R/P/B | Offline cold restart R/P/B |
| --- | --- | --- | --- |
| Light / sipalay / 6 | 0/0/0 | 0/0/0 | 0/21/0 |
| Light / sipalay / 9 | 0/0/0 | 0/0/0 | 2/1/0 |
| Light / sipalay / 12 | 0/0/0 | 0/0/0 | 25/4/0 |
| Light / sipalay / 16 | 0/0/0 | 0/0/0 | 19/1/4 |
| Light / bantayan / 6 | 0/0/0 | 0/0/0 | 0/1/0 |
| Light / bantayan / 9 | 0/0/0 | 0/0/0 | 10/8/0 |
| Light / bantayan / 12 | 0/0/0 | 58/22/0 | 58/22/0 |
| Light / bantayan / 16 | 0/0/0 | 8/0/0 | 14/0/2 |
| Light / basco / 6 | 0/0/0 | Not visited online | 0/0/0 |
| Light / basco / 9 | 0/0/0 | Not visited online | 0/0/0 |
| Light / basco / 12 | 0/0/0 | Not visited online | 0/0/0 |
| Light / basco / 16 | 0/0/0 | Not visited online | 0/0/0 |
| Dark / sipalay / 6 | 0/0/0 | 0/21/0 | 0/21/0 |
| Dark / sipalay / 9 | 0/0/0 | 1/1/0 | 1/1/0 |
| Dark / sipalay / 12 | 0/0/0 | 27/4/0 | 27/4/0 |
| Dark / sipalay / 16 | 0/0/0 | 17/1/4 | 17/1/4 |
| Dark / bantayan / 6 | 0/0/0 | 0/1/0 | 0/1/0 |
| Dark / bantayan / 9 | 0/0/0 | 5/8/0 | 5/8/0 |
| Dark / bantayan / 12 | 0/0/0 | 12/4/0 | 12/4/0 |
| Dark / bantayan / 16 | 0/0/0 | 0/0/0 | 0/0/0 |
| Dark / basco / 6 | 0/0/0 | Not visited online | 0/0/0 |
| Dark / basco / 9 | 0/0/0 | Not visited online | 0/0/0 |
| Dark / basco / 12 | 0/0/0 | Not visited online | 0/0/0 |
| Dark / basco / 16 | 0/0/0 | Not visited online | 0/0/0 |

The controlled locations are Sipalay/southwest Negros (9.7502,122.4030),
Bantayan/Cebu (11.1650,123.7240), and unvisited Basco (20.4510,121.9690), at
zooms 6, 9, 12 and 16. Only Sipalay/Bantayan are primed online. Country-scale tiles
can overlap an unvisited location, so coarse fallback is distinguished from
actually available street details. Camera zoom/coordinates and rendered roads,
place labels/buildings are recorded; counts are observations, not completeness.

## Build, artifact and evidence

Scoped JDK **17.0.21**: Debug, AndroidTest and Release assembly, Debug/Release lint,
release-signing validation passed. Lint: **0 errors, 80 Debug / 62 Release warnings**.
JVM test task: **NO-SOURCE**, not executed passing tests. Python's system environment
lacked NumPy/Pillow; the existing asset-preparation virtualenv ran all six checks
successfully without a dependency upgrade.

`dist/XennMap-v1.0.5.apk`: **71,568,360 bytes**, version 1.0.5/code 7,
`com.xennmap`, minSdk 26/target 35, non-debuggable, valid APK v2 production signature
and ZIP alignment. SHA-256:

```text
b01bc9b0cc78da189b205c0b45eaa64276b84a41ad902177b573d1ed0b0ae6a1
```

Certificate SHA-256 remains
`b2ef03ab8b7255f946fafa50f84c34df07b26dad88715d7a229dbb9e01aaf256`.
APK size is unchanged from the previous background-session candidate. All 206
source assets are byte-identical; generated dexopt profiles can differ. The new
text images are generated at runtime and add no source dataset/font package.

Private evidence (outside Git): `$HOME/.cache/xennmap-offline/`, including
`offline-local-red.log`, `measure-offline-red.log`, `offline-suite*.log`,
`final-background.log`, `secure-lock-repeat.log`, `post-suite.log`,
`emulator-5554-background-*.log`, migration/numeric/label/gesture logs,
`crud.log`, `pipeline-tests-venv.log`, `assets-provisioning.log`,
`build-final.log`, `signature.log`, and protected database/proof snapshots.
The expected instrumentation abort during intentional force-stop is separate from
passing recovery tests. Earlier harness/development failures remain retained.

Screenshots in its `screenshots/` include `offline-depth-light.png`,
`offline-depth-dark.png`, `offline-measure-light.png`, `offline-measure-dark.png`,
`offline-saved-created.png`, `offline-saved-edited.png` and
`offline-place-delete-confirm.png`, `offline-persisted-track-map.png` and
`offline-track-delete-confirm.png`. Signed captures are in `signed-fresh/`, `signed-prime/`,
`signed-cached/`, `signed-cold/` and `signed-probe-before/online/after/`, each with
`offline-audit-<mode>/results.json`, source-style snapshots and PNGs. Native camera
coordinates/zoom were asserted. Fresh and cached screenshots use the same poses. Screenshots of a blank base map are evidence of the coverage gap.

Changed for this audit: `MapRenderer.kt`, new `MapTextBitmapFactory.kt`,
new `OfflineReadinessChecks.kt`, `MapRenderingChecks.kt`,
`BackgroundSessionChecks.kt`, the instrumentation runner, README, release notes,
`MapScreen.kt`, this report, the v1.0.5 verification report and the audit plan. Earlier uncommitted
v1.0.5 changes are preserved. No dependencies/signing/version/backup policy changed.

## Signed smoke and original-instance preservation

The final production-signed APK passed a separate fresh isolated offline UI smoke:
GPS 107 m / 351 ft / 58.5 fm, optional labels, actual A/B placement, a saved dock,
selected-point depth, guidance and recording together. Settings was foregrounded
and the display switched off for 20 seconds; recording alone continued through a
further 12 seconds offscreen. Guidance continued while recording was paused.
Stopping guidance preserved recording; final Stop removed the service. Trip ID 1
retains point IDs 1–14, source coordinates/timestamps and segment IDs 0/2, with
2,243.51 m reported. The read-only cross-process inventory confirmed idle sessions.
The signed smoke does not replace the longer debug secure-lock/provider tests or
the exact SQLite totals verification above. Evidence: `signed-smoke.log`,
`signed-smoke-after.json`, `signed-smoke-offscreen-service.log`; screenshots in
`signed/screenshots/` include both unit changes, selected point, measurement,
guidance, paused recording and the saved trip.

The original signed Upgrade AVD was independently inventoried before updating:
**192 cached tiles, 44 resources, zero native regions or region references**,
11,808,768-byte SDK database; Room also has zero offline-region rows. These are
ordinary cache resources, not a persistent downloaded map pack. The update used
`adb install -r` after verifying the same production certificate. All five saved
places, zero tracks/points, offline-region rows, native-cache inventory and exact
preference-file SHA-256 matched immediately before/after installation. The installed original-instance APK checksum equals the dist artifact. Original
notification permission remains denied. No original sessions or test trips were
created. The original app is open with Current Location expanded, 107 m, networking
and GPS enabled, its existing System/metres/labels-ON preferences retained, and no
foreground session. Isolated signed settings returned to System/metres/labels-OFF
and connectivity enabled before that AVD was stopped.

**Separate evidence discrepancy:** the initial read-only snapshot had 380 passive
location-history rows; after restarting that AVD, the pre-install inventory already
had 379. The single absent newest row is ID 380, timestamp 1794126505419. The 379
remaining rows were byte-value identical before/after installation; it is not an
old row eligible for seven-day retention. No deletion was issued, no current code
path explains this isolated missing-row observation, and it is not attributed to
the new APK. Full baseline preservation therefore cannot be claimed for passive
history across that emulator restart. Snapshots are retained privately; do not
fabricate/reinsert a row to conceal the discrepancy. The earlier three-track
historical screenshot discrepancy also remains a separate provenance blocker;
neither is explained by the background feature without evidence.

All 206 source APK assets were preserved; no database deletion,
uninstall or destructive migration was used. Final restoration: the isolated debug AVD was restored to System theme/metres, labels OFF, saved pins ON, GPS/connectivity enabled and no sessions. Its retained final data has one saved place, sixteen trips and 206 points; native base-map resources/tiles/regions are all zero, independently confirming these local tests did not use a prewarmed map cache.
No commit, push, tag, release publication or security hosting was performed.
