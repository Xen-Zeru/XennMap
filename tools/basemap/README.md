# Bundled Philippine base-map preparation

The APK contains all required map resources. This is a developer preparation step,
not a first-launch download. Do not regenerate an already verified national package
for ordinary application builds. Gradle checks the bundled manifest before building.

Inputs used for the current package:

| Input | Version / SHA-256 |
| --- | --- |
| Geofabrik `philippines-261107.osm.pbf` | 2026-11-07; `d77770941067c133c46ff98c98aed74c746883677c0d02fae6fd94ec0912abfc` |
| Planetiler release JAR | v0.10.2; `f310bd0413e2e4512b27f4046d418664e8e1d3bf31603c2a70e23de06c167e4d` |
| VersaTiles `noto_sans.tar.gz` | v3.0.0; `f58be6be2eb3d127b6ff1c90d828b69ff4807d1d88cd13a43930943fda0e334e` |
| Derived water polygons `.shp` | `0879db66388099f6e5a39cd0ee67d41d178c37cc70768b1a33dd920889680354` |
| Final bundled MBTiles | 563,662,848 bytes; `f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11` |

Obtain the dated PBF from `https://download.geofabrik.de/asia/philippines-261107.osm.pbf`,
Planetiler from its official GitHub v0.10.2 release, and fonts from
`https://github.com/versatiles-org/versatiles-fonts/releases/download/v3.0.0/noto_sans.tar.gz`.
Verify these hashes before using the inputs. Do not silently substitute current
OSM data. If an archive is unavailable, restore a retained copy or document a new
source version explicitly.

Use a separate JDK 21 for Planetiler; Android builds continue to use scoped JDK 17.
The coastline helper was run with Python 3.14 and the versions in `requirements.txt`.
From the repository root, with input files in an external `$XENNMAP_MAP_WORK` directory:

```sh
python3 -m venv "$XENNMAP_MAP_WORK/venv"
"$XENNMAP_MAP_WORK/venv/bin/pip" install -r tools/basemap/requirements.txt
"$XENNMAP_MAP_WORK/venv/bin/python" tools/basemap/make_coastline.py \
  --pbf "$XENNMAP_MAP_WORK/philippines-261107.osm.pbf" \
  --output "$XENNMAP_MAP_WORK/coastline-261107" --bounds 110,3,130,23
"$XENNMAP_GENERATOR_JDK/bin/java" -Xmx6g -jar "$XENNMAP_MAP_WORK/planetiler-v0.10.2.jar" \
  --schema=tools/basemap/shortbread.yml \
  --osm_path="$XENNMAP_MAP_WORK/philippines-261107.osm.pbf" \
  --ocean_path="$XENNMAP_MAP_WORK/coastline-261107/water_polygons.shp" \
  --output="$XENNMAP_MAP_WORK/philippines.mbtiles" \
  --bounds=110,3,130,23 --minzoom=0 --maxzoom=14 --download=false
python3 tools/basemap/generate_assets.py \
  --mbtiles "$XENNMAP_MAP_WORK/philippines.mbtiles" \
  --fonts "$XENNMAP_MAP_WORK/noto_sans.tar.gz" \
  --output "$XENNMAP_MAP_WORK/prepared-basemap" \
  --osm-date 2026-11-07 \
  --osm-sha256 d77770941067c133c46ff98c98aed74c746883677c0d02fae6fd94ec0912abfc \
  --coastline-date 2026-11-07 \
  --coastline-sha256 0879db66388099f6e5a39cd0ee67d41d178c37cc70768b1a33dd920889680354
```

Inspect the prepared manifest and SQLite metadata, then copy the complete prepared
folder into `app/src/main/assets/basemap/` in a fresh clone. Preserve existing
assets when updating a working checkout. Generation timestamps, SQLite layout and
compression can change output bytes; regenerate the manifest for any intentionally
rebuilt package. These commands were reconstructed from retained source/logs;
the nationwide package was not regenerated during the corruption fix.

The styles intentionally omit `boundary_labels` and maritime administrative
outlines. In this regional extract, both country and province relation labels
can have offshore anchors; filtering country names alone exposes province names
at the same positions. City/town/local labels use `place_labels` independently.
Validate packaged styles, their manifest entries and this display policy with:

```sh
python3 -m unittest discover -s tools/basemap/tests -v
```

The global style background is ocean-colored. An inline coverage-base polygon
provides the original land color only inside the same 110,3,130,23 bounds as the
database, beneath the existing ocean polygons. Their holes retain the original
island coastlines; no separate geographic land mask is placed above the map.
This removes the contrasting coverage rectangle without a new dataset or map
regeneration. Outside coverage, blue is context rather than mapped features.

The retained coastline helper polygonized 23,091 OSM ways using all 1,592,280
referenced nodes into 7,919 closed polygons, then subtracted their union from
110–130°E, 3–23°N. Open chains do not become land polygons. This is neither an
international boundary nor a nautical survey. Surrounding sea has context, not
invented roads or docks outside the extract. Source detail stops at zoom 14;
overzoom adds no detail. The current package has 1,143,439 tiles.

Data and derived water polygons: OpenStreetMap contributors, ODbL 1.0. Retain
attribution and satisfy ODbL derived-database sharing obligations when distributing
the database. The Shortbread schema is CC0; Noto Sans is SIL OFL 1.1. Source
inputs, helper/schema and notices provide preparation provenance; do not claim
that the MIT application license relicenses these data.
