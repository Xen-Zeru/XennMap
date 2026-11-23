# Whole-Philippines bundled base-map feasibility — v1.0.5/code 7

Current status: implemented; unpublished. See
[release preparation](RELEASE_PREPARATION_1.0.5.md) and
[latest verification](PATCH_1.0.5_VERIFICATION.md) for the current artifact and
acceptance gates. The figures in the original feasibility record below identify
its historical build, not the final candidate.

Historical implementation record:
The APK works on first launch without an internet connection, account, activation,
download UI or user preparation. The verified release artifact is
`app/build/outputs/apk/release/app-release.apk` (603,587,094 bytes, SHA-256
`e6fbcf7c53e70020156f1fb3da03515a5ff4c07098db10f80b22f2064ec78898`); it is not
yet copied to `dist/` or published. Existing unpublished work, GEBCO assets,
preferences, saved places and trips remain unchanged.

Implementation record: OSM extract `philippines-261107.osm.pbf` (2026-11-07,
SHA-256 `d77770941067c133c46ff98c98aed74c746883677c0d02fae6fd94ec0912abfc`),
water polygons derived from the same extract (SHA-256
`0879db66388099f6e5a39cd0ee67d41d178c37cc70768b1a33dd920889680354`), Planetiler
0.10.2 + Shortbread, zoom 0–14, 1,143,439 tiles, 563,662,848-byte MBTiles. The
release APK compresses the database in the APK and provisions it once into
app-private storage; first-launch provisioning took about 25 s on the test
emulator.

## Recommendation for review

Use **local vector MBTiles through MapLibre Android 11.5.1's native `mbtiles://`
reader**, automatically provisioned from the APK into a dedicated private directory.
Bundle Light/Dark JSON, glyph PBFs, sprites and notices. No localhost server,
service, API key, provider connection or evictable map cache is needed for this
base map. Keep application overlays/session code separate.

For the data pipeline, prefer a **dated OSM extract → pinned Planetiler Shortbread
profile → MBTiles** build, with local styles adapted to its schema. The sample
proves this schema/format/resource approach on the actual SDK. It does **not**
justify shipping the experimental Geofabrik tile file without a source date.
Before production generation, freeze the coastline input's source timestamp and
checksum and validate every required island group, not just the archive bounds.

The measured full-detail archive and conservative fonts project to approximately
**535 MB for the existing application's APK**, before broader sea-context changes
and final integration overhead. Budget **roughly 550–650 MB APK / 1.2–1.4 GB installed**
for planning, not as a measured final nationwide artifact. There is no fixed size
cap from the user. Retaining source zoom 14 is recommended over silently losing
higher-detail features to meet a smaller download size.

| Approach | Advantages | Tradeoffs / decision |
| --- | --- | --- |
| Dated Shortbread MBTiles + local styles | Native SDK support; representative data and offline rendering measured; lean documented schema; ferry terminals, piers and dock polygons present | Adapt styles and label priorities; schema does not retain every OSM tag. Recommended, subject to dated coastline/coverage gates. |
| Generate OpenMapTiles MBTiles | Closest match to current Liberty/Dark source layers and existing styling | Additional generation inputs and pipeline; national size/runtime not measured here. Retain existing BSD/CC-BY style notices and OpenMapTiles attribution if reused. Viable alternative if minimizing cartography changes takes priority. |
| PMTiles | Efficient archive format and distribution | Built-in Android support was added in **11.8.0**, newer than the project's **11.5.1**. Not recommended under the current dependency constraint. |

These are proposals for review, not approvals inferred from the size preference.
Full package generation/integration is a subsequent step.

## Current implementation inspected

`gradle/libs.versions.toml` pins `org.maplibre.gl:android-sdk:11.5.1`.
`MapEngine.loadStyle` reads local Light/Dark JSON, while their TileJSON, vector
and low-zoom raster tiles, Noto glyphs and sprites reference OpenFreeMap. Existing
native cache/region infrastructure is distinct from a redistributable MBTiles
asset. The [offline-readiness audit](OFFLINE_READINESS_1.0.5.md) correctly records
blank fresh-offline base maps and partial cached coverage. The existing depth
MBTiles/grids do not supply a street/coastline base map.

The pinned native [MBTiles reader](https://github.com/maplibre/maplibre-native/blob/android-v11.5.1/platform/default/src/mbgl/storage/mbtiles_file_source.cpp)
reads metadata/TileJSON and gzip-compressed PBF tiles, including TMS row conversion.
It requires an absolute filesystem path. Putting a SQLite file inside a compressed
APK asset does not make it a directly openable SQLite database. The sample copies
it locally, then uses `mbtiles:///data/user/0/<sample-package>/files/sample.mbtiles`.
Glyphs and sprite variants use `asset://` paths and remain inside the APK.

Numeric depth/PAR labels, saved markers, measuring and sessions are application
layers independent of the base schema. No application source, signing/version,
database, backup policy or dependency was changed by this feasibility work.

## Data and exact scope

### Measured candidate input

- [Geofabrik Philippines Shortbread 1.0 MBTiles](https://download.geofabrik.de/asia/philippines.html),
  downloaded as a country data archive, **not scraped from a public tile server**.
- **519,008,256 bytes**, SHA-256
  `1675bfd52b123754c218fd6ab93f63ac9f4e96a8a4b2d19844810959e7279e5b`.
- Metadata bounds, west/south/east/north:
  **112.1661, 4.382696, 127.0742, 21.53021**.
- The separate Geofabrik `.poly` is a nonrectangular extract mask with 16 listed
  vertices including its repeated closing vertex; preserve that mask with input
  provenance. Point-in-polygon checks include the corrected Mavulis/Panguan,
  Pag-asa and Scarborough probes. This is a data-extract extent, not a maritime
  jurisdiction or a claim that every feature inside is mapped.
- **730,059 tiles**, source zooms **0–14**, gzip MVT in SQLite MBTiles.
- HTTP Last-Modified was **2026-11-08 04:05:13 UTC**. **The archive has no embedded
  OSM snapshot timestamp. This date must not be represented as the data date.**
  Geofabrik describes these archives as experimental; a recent server timestamp
  is insufficient release provenance.

### Proposed generated package

Use the immutable dated raw input
`https://download.geofabrik.de/asia/philippines-261107.osm.pbf`.
Its OSM HeaderBlock was fetched and parsed: replication timestamp
**2026-11-07 21:21:36 UTC**, sequence **4963**, declared size **613,252,038 bytes**.
The publisher's MD5 file is `00157580977b199f19c42231772a9f91`; the full raw file
was **not** downloaded or checksum-verified here. Production preparation must
verify the complete download and record SHA-256, not only the header.

Proposed coverage contract:

- Philippine mapped features across Luzon, Visayas, Mindanao, Palawan, Batanes,
  the Sulu archipelago and mapped outlying islands within the verified input
  footprint. Validate actual geometry and names, not a country-name filter.
- **Sea-context output box: 110°E–130°E, 3°N–23°N**. This is an explicit cartographic
  scope, not territorial waters or PAR. Ocean/coastline context may include
  neighboring land. Roads/POIs beyond the audited Philippine input are not promised.
- Include suitable generalized overview coasts at zooms 0–5; retain detailed
  regional coasts/roads/places through source zoom 14. Audit tile-edge behavior:
  clipping ocean polygons must not create a false rectangular land fill. A
  sea background plus a dedicated OSM coastline-land layer is a candidate for
  the expanded context, and needs its own rendering check before adoption.
- The current sample uses the existing archive's ocean geometry. Its successful
  views do **not** validate the expanded box or the proposed coastline-land layer.
- Planetiler's ordinary Shortbread input uses OSM-derived coastline polygons from
  OSMData. The exact coastline snapshot date/hash, expanded-context size, and
  authoritative completeness checks for remote islands are **outstanding before
  generation**. The OSMData pages timed out during research; no replacement source
  or assumed snapshot was silently introduced.

Do not add invented docks or infer a surveyed harbor from an icon. The sample
contains actual ferry-terminal features, pier lines/polygons, breakwaters and
`waterway=dock` polygons. It does not preserve every OSM harbor/fishing-port tag.
Production must audit those tags against the raw source; any added symbol/name
must come from a retained source object. Missing tags/data remain missing.

### Detail levels and overzoom

| Source zoom | Intended information |
| --- | --- |
| 0–5 | Generalized islands/coasts and broad orientation |
| 6–9 | Main roads, cities/towns and regional context |
| 10–12 | More settlements/local roads, waterways and mapped piers/terminals |
| 13–14 | Finest retained geometry; available buildings, street labels, POIs and addresses according to the source/profile |
| Camera 15–18 | **Overzoom of source zoom 14**; useful magnification, no new source information |

The [Shortbread 1.0 schema](https://shortbread-tiles.org/schema/1.0/) defines zoom
selection per feature class. Camera zoom 16/18 does not create extra streets,
more precise coastlines, more docks, hazard information or greater positional
accuracy. Excluding source zoom 14 also excludes features first emitted there.

## Local resource package and first launch

Suggested asset layout: `assets/basemap/ph/manifest.json`, map MBTiles, Light/Dark
styles, `glyphs/<fontstack>/<range>.pbf`, sprite JSON/PNG and @2x variants, notices
and an offline attribution page. Replace every fetchable style resource with its
local counterpart; remove the online Natural Earth raster dependency rather than
leaving a cold-start hole. Local metadata must carry the actual sources/date and
license attribution, since the current candidate lacks an attribution field.

Provision automatically off the UI thread into a separate `files/basemap/bundled/`
namespace. Use a manifest/version/size/SHA-256, same-filesystem staging, fsync and
atomic rename. Validate before activating; keep the prior valid bundled version
on interruption or disk exhaustion. An interrupted copy retries from the APK,
not a server. Reuse verified data on cold starts rather than hashing half a GB on
every Map composition. Do not overwrite legacy downloaded maps, Room or GEBCO files.
The disposable sample demonstrates automatic copying, not this production-quality
manifest/recovery contract.

No second download, user tile-selection flow, activation or external map server
is part of this design. Automatic asset extraction is internal work, not a user
preparation step. Base-map data must not be placed in an evictable cache directory.
Keep all current depth/raster availability decisions unchanged.

## Measured package/storage estimates

Measurements use actual byte counts and the same level-1 raw DEFLATE payloads
observed in AGP 8.7.3's sample APK. APK central-directory/signature overhead and
future generated geography are additional. Decimal MB/GB below are not MiB/GiB.

| Item | Raw bytes | APK compressed payload bytes |
| --- | ---: | ---: |
| Current nationwide candidate, source z0–14 | 519,008,256 | 412,532,218 |
| Lower-detail z0–13 analysis database | 138,264,576 | 109,635,730 |
| All 768 glyph ranges / three faces | 114,853,239 | 50,620,192 |
| Representative v2 tile cutout, 3,343 tiles | 32,907,264 | 31,754,703 |

The representative disposable debug APK is **128,683,017 bytes**. It contains its
own SDK/runtime as well as the sample assets, so do not add its entire size to
XennMap. Its three font families include every BMP range 0–65535 and shared-script
fallbacks. This intentionally conservative pack can later be reduced only after
checking every text source/range, including punctuation and local names.

Existing signed XennMap APK **71,568,360** + measured z0–14 payload + glyph payload
= **534,720,770 bytes**, before small style/sprite/notice/integration overhead.
The corresponding z0–13 arithmetic is **231,824,282 bytes**, but has a real detail
tradeoff and was **not** rendered as a national alternative in this experiment.
The z0–13 database is an analysis copy; its copied layer metadata is not a
production manifest.

Installed full-detail lower-bound arithmetic: ~535 MB APK + 519 MB provisioned
base map + **136,911,872 bytes** of existing GEBCO provisioning = **~1.19 GB**.
Fonts/styles stay compressed in the APK; do not add another 114.9 MB private font
copy. The current release has `extractNativeLibs=false`. ART, preferences, user
records, existing maps/caches and expanded context add storage. Plan ~1.2–1.4 GB
steady-state, with additional headroom for Android installation staging and a new
verified map copy during future upgrades. Keeping the downloaded installer in
Downloads adds another APK-sized file; data reset is never the space-recovery plan.

The sample's first local copy took **352 ms** on the emulator. Nationwide startup
copy/checksum time, low-end-device storage pressure, update peaks, rendering FPS
and generation runtime are **not measured**. Fixed camera waits in the test are
not time-to-first-render measurements.

## Reproducible preparation requirements

The sample source lives in `tools/offline-map-sample/`; its README gives exact
commands. Data and generated APKs remain outside Git/under ignored build outputs.
Its input hashes are enforced. The experimental map URL is mutable: retaining the
exact audited input is necessary to reproduce it; if the URL changes, preparation
fails rather than silently using a new source date.

For the eventual generated build, pin **Planetiler v0.10.2**, its jar SHA-256,
Shortbread profile/config revision, raw OSM/date/hash, extract mask, coastline
input/date/hash, glyph archive/license notices and style/sprite revisions. The
[v0.10.2 instructions](https://github.com/onthegomap/planetiler/blob/v0.10.2/README.md)
require **Java 21+**. A JBR 21 installation is already present and can be scoped to
the generator; Android builds continue using the existing scoped **JDK 17**.
Do not use an unpinned `main` profile or latest tool: current Planetiler main has
moved to Java 25, unlike the proposed stable version.

The documented generator minimum is 1 GB free SSD plus 5–10 times PBF size and RAM
at least half the PBF size. For this project, reserve **10–20 GB scratch and 4–8 GB
available RAM** for input/coastline archives, processing and output; this is a
planning allowance, not a benchmark. This workstation has ample disk; stop the
isolated emulator while generating if memory is tight. Docker access was denied
for this user; the Java jar avoids a Docker requirement. Full generation was not
run during the feasibility spike.

Preparation is a developer/build task. A fresh **user** installation gets all
results in its one APK and performs no network preparation. The build must fail
if required package assets or checksums are absent, rather than quietly shipping
an online fallback. Keep the private signing identity and existing application ID.

## License and attribution review

[OSM permits redistribution under ODbL](https://www.openstreetmap.org/copyright).
Treat the vector archive as an OSM-derived database: distribute it under ODbL,
retain notices and provide the license and machine-readable database/alteration
method. Bundle an extractable, unencrypted archive plus preparation instructions;
make its location and rights clear. A downloadable legal copy may be offered for
compliance, but must never become an installation dependency. The separate app
code and private saved places/trips are not relicensed by mixing them into this
archive; keep those databases separate. See [ODbL sections 4.2–4.7](https://opendatacommons.org/licenses/odbl/1-0/).

Use visible `© OpenStreetMap contributors` credit and an accessible local page
with ODbL, provenance and dates; preserve MapLibre's attribution control.
[OSMF attribution guidance](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines)
allows an accessible attribution mechanism, but an offline user must be able to
read the required information without opening a website. Provider websites are
optional links, not needed map resources.

Shortbread's [schema is CC0](https://shortbread-tiles.org/copyright/). Geofabrik
credits are retained. Sample styles and ferry sprite are authored here under the
project's MIT license; no provider tile/sprite scraping was used. Retain current
Liberty/Dark/OpenMapTiles notices if their code/design is reused in production.

The glyph input is [VersaTiles fonts v3.0.0](https://github.com/versatiles-org/versatiles-fonts/releases/tag/v3.0.0),
`noto_sans.tar.gz`, SHA-256
`f58be6be2eb3d127b6ff1c90d828b69ff4807d1d88cd13a43930943fda0e334e`.
Font data is SIL OFL 1.1, not covered merely by the packaging repository's MIT
license. The sample includes OFL text. Production preparation must retain original
copyright notices for all merged script fonts as well as OFL text; collect these
with the pinned source fonts rather than assuming a website link alone suffices.

No tiles were bulk-fetched from `tile.openstreetmap.org`,
`vector.openstreetmap.org` or an online commercial/provider tile API. The
[OSMF vector policy](https://operations.osmfoundation.org/policies/vector/)
explicitly prohibits scraping for offline archives. Downloadable source/database
archives are a different distribution mechanism.

## Executed sample verification

The corrected v2 sample ran on **Android 17 / API 37 Google Play x86_64**, with
Android's default network **none**, airplane mode on and Wi-Fi/cellular data off.
Its final manifest has **no INTERNET permission**, verified from the APK and at
runtime. It was never primed online. Fresh Map activity: native cache absent;
during the cold run its native cache had **0 resources / 0 tiles / 0 regions**.
Data came from the APK's automatic private MBTiles copy and local glyph/sprite
assets, not the older XennMap installation or a shared provider cache.

- **80 fresh-offline + 80 cold-process captures**: eight main areas at zooms
  6/9/12/16, plus four outlying probes at 12/16, in both themes.
- All **128 main-area poses** rendered roads and place labels. Fresh/cold counts
  can vary slightly with collision/loading timing; counts are not completeness.
- Local source graph checks passed for both styles, every referenced source layer,
  both sprite density variants, 768 glyph ranges, all **122 distinct sample
  place-name characters** in each face, and every APK asset byte.
- Final sample Debug build and lint passed with **scoped JDK 17**, also with Gradle
  `--offline`. Lint has **0 errors / 7 warnings** (prototype UI/icon/target/backup
  declarations). No production target/backup policy changed to silence these.
- The current application's dependency report confirms the sample's resolved
  MapLibre version matches **11.5.1**. No full XennMap build or its feature suites
  were rerun for this prototype; those sources and signed artifact are unchanged.
- Native camera coordinates/zoom and rendered features were queried after fixed
  waits, and screenshots inspected. These are coverage checks, **not gesture or
  FPS benchmarks**. First v2 local copy: **352 ms**; cold reuse: **1 ms**.

Light-mode rendered counts below are examples, not unique object counts.
Dark mode and the cold run cover the same poses. MVT fragments/style collisions
can change counts; the archive is not a count of real streets/buildings.

| Area | Camera latitude, longitude | z9 roads / place labels | z16 roads / buildings |
| --- | --- | --- | --- |
| sipalay | 9.7502, 122.403 | 8 / 5 | 56 / 25 |
| bantayan | 11.165, 123.724 | 17 / 17 | 34 / 413 |
| cebu | 10.296, 123.904 | 44 / 33 | 338 / 1025 |
| manila | 14.5995, 120.9842 | 104 / 52 | 353 / 728 |
| batanes | 20.451, 121.969 | 2 / 5 | 127 / 887 |
| palawan | 9.7392, 118.7353 | 13 / 2 | 61 / 593 |
| eastern-visayas | 11.244, 125.0037 | 23 / 29 | 170 / 1425 |
| mindanao | 7.0731, 125.6128 | 25 / 27 | 284 / 502 |

Extra probes: Pag-asa (11.0528,114.2831) rendered Kalayaan and mapped roads/buildings;
Panguan (4.71056,119.03139) showed its coastline, buildings and the actual source
**Panguan Dock** ferry-terminal name/icon. Mavulis (21.11306,121.95167) showed its
coastal outline but no populated-place label at the inspected poses. Scarborough
(15.1833,117.7667) had coastal/sea geometry without rendered roads or place labels.
No missing name, road, terminal or hazard was invented. The outlying cases show
why a bounding box and uniform tile presence cannot prove uniform information.

Two initial extra-probe coordinates were wrong; those early captures were
superseded by the corrected complete v2 runs above. Initial standalone build
issues (older transitive dependency cache, Java accessor and manifest runner name)
were corrected in the disposable harness; none required changing XennMap.
An earlier experimental target-package failure is retained in logs, not counted
as a passing product test.

Private local evidence: `$HOME/.cache/xennmap-offline-package/`:
`sample-analysis.json`, `closure-check.log`, `sample-build-verified.log`,
`render-verified-fresh.log`, `render-verified-cold.log`, `comparison.json`,
`sample-native-cache.db`, `sizes-agp.json`, `z13-size.json`, and
`verified-fresh/` / `verified-cold/` (80 PNGs, results/conditions JSON each).
Useful screenshots: `Light-sipalay-z12.0.png`, `Dark-batanes-z12.0.png`,
`Light-manila-z16.0.png`, `Dark-bantayan-z12.0.png`, `Light-panguan-z16.0.png`
and `Light-mavulis-z12.0.png`. The sample is a basic style for evaluation,
not a redesign already accepted for the production app.

## Prototype cartography findings — not production-ready styling

The offline resource/format tests passed; that does not make this minimal style
ready to replace XennMap's current cartography. Two findings require resolution:

- The demo's `coastline` line layer strokes **ocean polygons**, which include
  clipping edges at tile boundaries. The inspected Batanes/Davao images show
  straight tile-edge lines over sea. Those are not coastlines or navigation
  boundaries. Remove that polygon stroke or use actual coastline geometry in the
  final style; do not hide it under another fill/raster. Existing XennMap styles
  were not modified and do not acquire this demo layer.
- The archive contains **Davao City** place-label features at source zooms 6–14;
  the z9 point decodes to approximately 7.06495,125.60789. The demo did not place
  that exact city name in its inspected Davao poses, despite rendering neighboring
  towns and neighborhoods. This is an unresolved placement/style finding, not
  proof of missing city data or an unavailable internet font. Other checked city
  names include Sipalay, Bantayan, Cebu City, Manila, Basco, Puerto Princesa and
  Tacloban. A substring such as “Davao Park District” is **not** counted as a
  Davao City-label pass. Tune/test exact major-city label placement before adopting
  this schema/style in production.

The sample therefore validates self-contained offline rendering, not uniform
city-label quality, a polished style, all-island completeness or marine safety.

## Gates before the final nationwide signed APK

1. Agree on schema/style direction and source z14, with measured size allowance.
2. Freeze full raw OSM and coastline snapshots, licenses, masks and checksums.
   Resolve the missing source-date problem rather than labeling the experimental
   archive as current. Audit island names, fishing-port/harbor tags and extract edges.
3. Generate and inspect the expanded-context package; measure its actual APK and
   installed/upgrade storage. Verify country overview and boundary views have no
   clipping rectangles or fictitious land. Tune real Light/Dark label priorities.
4. Implement local fallback/provisioning in the existing app without changing
   session/measurement/depth logic or deleting legacy maps/data. Preserve legacy
   style preferences and ensure a failed external custom style cannot prevent
   opening the bundled base map. Persist no user data in the bundled map database.
5. Build one APK with the existing production identity. On **fresh isolated
   installations launched offline before any map visit**, test Sipalay/Negros,
   Bantayan/Cebu, Manila, Batanes, Palawan, eastern Visayas and Mindanao at camera
   6/9/12/16/18 and both themes; include remote-island and coverage-edge probes.
   Repeat cold restart, Activity recreation and style/theme reload. Inspect fonts,
   punctuation/local names, sprite icons, coasts and attribution with empty native
   caches. No manual asset push or preparing maps online counts as this test.
6. Verify checksum failure, interrupted extraction, low disk and safe retry without
   app-data deletion; validate signed upgrades preserve records and layer preferences.
   Recheck numeric GEBCO depth/PAR labels, measuring, saved places, guidance and
   background recording. Keep raster/contours and download UI disabled. Test pan and
   actual pinch gestures after integration, not merely programmatic camera moves.
7. Exercise API 26/35 where images are available and physical Samsung/OEM behavior;
   this sample only establishes API 37 runtime compatibility. Physical GPS/nautical
   accuracy, every outlying island, final nationwide generation and final app
   integration remain unverified.

No commit, push, tag, publication, activation or security hosting was performed.

## Local handoff

- Feasibility APK: `dist/feasibility/XennMap-offline-map-sample.apk`,
  **128,683,017 bytes**, SHA-256
  `3639f50102768df5dc2f6e84595af41ad239dd7c60bd00b5b9f6a6136792fd69`.
  **Debug-signed disposable sample, not a production release.**
- Existing signed `dist/XennMap-v1.0.5.apk` remains byte-identical:
  `b01bc9b0cc78da189b205c0b45eaa64276b84a41ad902177b573d1ed0b0ae6a1`.
- New repository files are this report and the standalone sample source/build/
  preparation/verification instructions under `tools/offline-map-sample/`.
  Large inputs, generated resources, build caches and APKs remain ignored/outside Git.
- Isolated-emulator connectivity was restored. No XennMap records, preferences,
  sessions or databases were changed for the sample. The original emulator was
  reopened with no guidance/recording session; no app-data clearing or uninstall.
