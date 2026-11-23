#!/usr/bin/env python3
"""Assemble the dated Philippines Shortbread package for XennMap.

Inputs are a Planetiler MBTiles file and the VersaTiles Noto Sans archive.
The output is an assets directory plus a manifest containing every checksum.
This script never modifies its inputs and refuses to overwrite an existing
output directory unless --force is supplied.
"""
import argparse
import hashlib
import json
import shutil
import sqlite3
import subprocess
import tarfile
import tempfile
from datetime import datetime, timezone
from pathlib import Path

FONT_FACES = {
    "noto_sans_regular": (0x0000, 0x3000, 0xFFF0),
    "noto_sans_bold": (0x0000, 0x3000, 0xFFF0),
    "noto_sans_regular_italic": (0x0000, 0x3000, 0xFFF0),
}
EXTRA_RANGES = [(0x3000, 0x3100), (0x4E00, 0xA000), (0xFF00, 0xFFF0)]
BUNDLED_BOUNDS = (110, 3, 130, 23)


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(4 * 1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def tile_range_starts() -> list[int]:
    starts = {start for start in range(0, 0x3000, 256)}
    for low, high in EXTRA_RANGES:
        starts.update(range(low, high, 256))
    return sorted(starts)


def style(dark: bool) -> dict:
    water = "#172d42" if dark else "#a8c5ed"
    land = "#292f35" if dark else "#f7f3eb"
    landcover = "#334936" if dark else "#dce9cf"
    ink = "#e5e9ed" if dark else "#263b45"
    halo = "#252d35" if dark else "#fffdf8"
    road = "#a2a09a" if dark else "#ffffff"
    pier = "#d6caaa" if dark else "#858680"
    boundary_country = "#b08a5a" if dark else "#9c6b3f"
    boundary_region = "#8a7355" if dark else "#c8a97a"

    layers = [
        {"id": "background", "type": "background", "paint": {"background-color": water}},
        # Preserve the original land-colored base only where the bundled ocean
        # polygons can carve its coastlines. Outside coverage is ocean context.
        {"id": "coverage-land", "type": "fill", "source": "coverage-base",
         "paint": {"fill-color": land, "fill-antialias": False}},
        {"id": "ocean", "type": "fill", "source": "base", "source-layer": "ocean",
         "paint": {"fill-color": water}},
        {"id": "landcover", "type": "fill", "source": "base", "source-layer": "land",
         "paint": {"fill-color": landcover, "fill-opacity": 0.65}},
        {"id": "water", "type": "fill", "source": "base", "source-layer": "water_polygons",
         "paint": {"fill-color": water}},
        {"id": "rivers", "type": "line", "source": "base", "source-layer": "water_lines",
         "paint": {"line-color": water, "line-width": 1.5}},
        {"id": "boundary-country", "type": "line", "source": "base", "source-layer": "boundaries",
         "filter": ["all", ["==", ["get", "admin_level"], 2], ["!=", ["get", "maritime"], True]],
         "paint": {"line-color": boundary_country, "line-width": 1.1, "line-opacity": 0.85}},
        {"id": "boundary-region", "type": "line", "source": "base", "source-layer": "boundaries",
         "filter": ["all", ["==", ["get", "admin_level"], 4], ["!=", ["get", "maritime"], True]],
         "paint": {"line-color": boundary_region, "line-width": 0.6, "line-opacity": 0.7}},
        {"id": "dams", "type": "fill", "source": "base", "source-layer": "dam_polygons",
         "minzoom": 12, "paint": {"fill-color": water}},
        {"id": "dam-lines", "type": "line", "source": "base", "source-layer": "dam_lines",
         "minzoom": 12, "paint": {"line-color": water, "line-width": 1.5}},
        {"id": "buildings", "type": "fill", "source": "base", "source-layer": "buildings",
         "minzoom": 13, "paint": {"fill-color": "#4b555e" if dark else "#ddd6cc"}},
        {"id": "street-areas", "type": "fill", "source": "base", "source-layer": "street_polygons",
         "minzoom": 11, "paint": {"fill-color": "#555f68" if dark else "#e8e1d7"}},
        {"id": "streets", "type": "line", "source": "base", "source-layer": "streets",
         "paint": {"line-color": road, "line-width": ["interpolate", ["linear"], ["zoom"], 6, 0.4, 10, 0.7, 14, 1.5, 18, 4.5]}},
        {"id": "bridges", "type": "line", "source": "base", "source-layer": "bridges",
         "paint": {"line-color": road, "line-width": ["interpolate", ["linear"], ["zoom"], 12, 1.0, 14, 1.8, 18, 5.0]}},
        {"id": "piers", "type": "line", "source": "base", "source-layer": "pier_lines",
         "paint": {"line-color": pier, "line-width": ["interpolate", ["linear"], ["zoom"], 6, 0.5, 14, 2, 18, 6]}},
        {"id": "pier-areas", "type": "fill", "source": "base", "source-layer": "pier_polygons",
         "paint": {"fill-color": pier}},
        {"id": "ferries", "type": "line", "source": "base", "source-layer": "ferries",
         "minzoom": 7, "paint": {"line-color": "#7aa6c9", "line-dasharray": [2, 2], "line-width": 1}},
        {"id": "aerialways", "type": "line", "source": "base", "source-layer": "aerialways",
         "minzoom": 12, "paint": {"line-color": "#8d9298" if dark else "#a9a39a", "line-dasharray": [1, 2], "line-width": 0.8}},
    ]
    text = {"text-color": ink, "text-halo-color": halo, "text-halo-width": 1.2}
    label = ["coalesce", ["get", "name_en"], ["get", "name"]]
    sort = ["*", -1, ["to-number", ["coalesce", ["get", "population"], 0]]]
    # Administrative relation label anchors in this regional extract can lie
    # offshore (including province names). Use place_labels for populated places;
    # do not render boundary_labels or maritime administrative outlines.
    layers.extend([
        {"id": "street-names", "type": "symbol", "source": "base", "source-layer": "street_labels",
         "minzoom": 12, "paint": text,
         "layout": {"symbol-placement": "line", "text-field": label, "text-font": ["noto_sans_regular"],
                    "text-size": 11, "text-keep-upright": True}},
        {"id": "water-names", "type": "symbol", "source": "base", "source-layer": "water_polygons_labels",
         "minzoom": 9,
         "paint": {"text-color": "#9fbdcf" if dark else "#526d7e", "text-halo-color": halo, "text-halo-width": 1},
         "layout": {"text-field": label, "text-font": ["noto_sans_regular_italic"], "text-size": 12}},
        {"id": "ports", "type": "symbol", "source": "base", "source-layer": "public_transport",
         "minzoom": 12, "paint": text,
         "filter": ["==", ["get", "kind"], "ferry_terminal"],
         "layout": {"icon-image": "ferry", "icon-size": 0.8, "text-field": label,
                    "text-font": ["noto_sans_regular"], "text-size": 11, "text-offset": [0, 1.7],
                    "text-anchor": "top"}},
        {"id": "places", "type": "symbol", "source": "base", "source-layer": "place_labels",
         "minzoom": 3,
         "filter": ["in", ["get", "kind"], ["literal", ["capital", "state_capital", "city", "town"]]],
         "paint": text,
         "layout": {"text-field": label, "text-font": ["noto_sans_bold"], "text-padding": 4,
                    "symbol-sort-key": sort,
                    "text-size": ["interpolate", ["linear"], ["zoom"], 5, 11, 10, 14, 15, 16]}},
        {"id": "places-local", "type": "symbol", "source": "base", "source-layer": "place_labels",
         "minzoom": 11,
         "filter": ["in", ["get", "kind"], ["literal", ["suburb", "quarter", "neighbourhood", "village", "hamlet", "island", "locality"]]],
         "paint": text,
         "layout": {"text-field": label, "text-font": ["noto_sans_regular"], "text-padding": 3,
                    "symbol-sort-key": sort,
                    "text-size": ["interpolate", ["linear"], ["zoom"], 11, 10, 14, 12, 16, 14]}},
    ])
    west, south, east, north = BUNDLED_BOUNDS
    return {
        "version": 8,
        "name": f"XennMap Philippines {'Dark' if dark else 'Light'}",
        "glyphs": "asset://basemap/glyphs/{fontstack}/{range}.pbf",
        "sprite": "asset://basemap/sprites/map",
        "sources": {
            "base": {"type": "vector", "url": "__XENNMAP_MBTILES__"},
            "coverage-base": {"type": "geojson", "data": {
                "type": "Feature", "properties": {}, "geometry": {
                    "type": "Polygon", "coordinates": [[
                        [west, south], [east, south], [east, north],
                        [west, north], [west, south],
                    ]],
                },
            }},
        },
        "layers": layers,
    }


def copy_glyphs(fonts: Path, output: Path) -> int:
    starts = tile_range_starts()
    copied = 0
    with tempfile.TemporaryDirectory(prefix="xennmap-fonts-") as temp:
        with tarfile.open(fonts) as archive:
            for member in archive.getmembers():
                parts = Path(member.name).parts
                if len(parts) != 2 or parts[0] not in FONT_FACES or not parts[1].endswith(".pbf"):
                    continue
                start = int(parts[1].split("-")[0])
                if start not in starts:
                    continue
                stream = archive.extractfile(member)
                if stream is None:
                    continue
                destination = output / "glyphs" / parts[0] / parts[1]
                destination.parent.mkdir(parents=True, exist_ok=True)
                destination.write_bytes(stream.read())
                copied += 1
    return copied


def copy_sprites(output: Path) -> None:
    source = Path(__file__).resolve().parent / "resources" / "sprites"
    if not source.is_dir():
        raise SystemExit(f"Missing sample sprites: {source}")
    target = output / "sprites"
    target.mkdir(parents=True, exist_ok=True)
    for name in ("map.png", "map@2x.png", "map.json", "map@2x.json"):
        shutil.copyfile(source / name, target / name)


def write_metadata(mbtiles: Path, args: argparse.Namespace) -> None:
    with sqlite3.connect(mbtiles) as database:
        database.execute("CREATE TABLE IF NOT EXISTS metadata(name TEXT, value TEXT)")
        values = {
            "name": "XennMap Philippines Shortbread",
            "description": "Dated OpenStreetMap extract rendered with the Shortbread schema for offline use in XennMap.",
            "version": "1.0",
            "type": "baselayer",
            "format": "pbf",
            "minzoom": "0",
            "maxzoom": "14",
            "bounds": ",".join(str(value) for value in BUNDLED_BOUNDS),
            "center": "122.0,12.5,6",
            "attribution": "OpenStreetMap contributors, ODbL 1.0; Shortbread schema CC0; coastline derived from OpenStreetMap.",
            "license": "Open Database License 1.0",
            "xennmap:osm_date": args.osm_date,
            "xennmap:osm_sha256": args.osm_sha256,
            "xennmap:coastline_date": args.coastline_date,
            "xennmap:coastline_sha256": args.coastline_sha256,
            "xennmap:generated_at": datetime.now(timezone.utc).replace(microsecond=0).isoformat(),
            "xennmap:generator": "Planetiler 0.10.2 + Shortbread schema",
        }
        database.executemany("INSERT OR REPLACE INTO metadata(name, value) VALUES (?, ?)", values.items())
        database.commit()


def manifest_entry(path: Path, base: Path) -> dict:
    return {"asset": "basemap/" + path.relative_to(base).as_posix(), "bytes": path.stat().st_size, "sha256": sha256(path)}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--mbtiles", type=Path, required=True)
    parser.add_argument("--fonts", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--osm-date", required=True)
    parser.add_argument("--osm-sha256", required=True)
    parser.add_argument("--coastline-date", required=True)
    parser.add_argument("--coastline-sha256", required=True)
    parser.add_argument("--force", action="store_true")
    args = parser.parse_args()

    if args.output.exists():
        if not args.force:
            raise SystemExit(f"Refusing to overwrite existing output: {args.output}")
        shutil.rmtree(args.output)
    args.output.mkdir(parents=True)

    database = args.output / "ph" / "philippines.mbtiles"
    database.parent.mkdir(parents=True)
    shutil.copyfile(args.mbtiles, database)
    write_metadata(database, args)

    styles = args.output / "styles"
    styles.mkdir()
    for dark in (False, True):
        (styles / ("dark.json" if dark else "light.json")).write_text(
            json.dumps(style(dark), ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )

    glyph_count = copy_glyphs(args.fonts, args.output)
    copy_sprites(args.output)

    licenses = args.output / "licenses"
    licenses.mkdir()
    notice = (
        "XennMap offline base map\n"
        f"OSM extract: {args.osm_date} (SHA-256 {args.osm_sha256})\n"
        f"Coastline: {args.coastline_date} (SHA-256 {args.coastline_sha256})\n"
        f"Styles and package generated: {datetime.now(timezone.utc):%Y-%m-%d}\n\n"
        "Map data (c) OpenStreetMap contributors, licensed under ODbL 1.0.\n"
        "https://www.openstreetmap.org/copyright\n"
        "https://opendatacommons.org/licenses/odbl/1-0/\n\n"
        "Shortbread schema by Geofabrik, released under CC0.\n"
        "https://shortbread.geofabrik.de/\n\n"
        "Coastline water polygons derived from the same OpenStreetMap extract under ODbL.\n"
        "Font data: Noto Sans, Copyright 2012-2025 Google Inc., SIL Open Font License 1.1.\n"
        "Fonts packaged by VersaTiles fonts v3.0.0.\n"
    )
    (licenses / "NOTICE.txt").write_text(notice, encoding="utf-8")
    font_license = Path(__file__).resolve().parents[1] / "offline-map-sample" / "licenses" / "NotoSans-OFL.txt"
    if not font_license.is_file():
        raise SystemExit(f"Missing font license: {font_license}")
    shutil.copyfile(font_license, licenses / "NotoSans-OFL.txt")

    files = sorted(path for path in args.output.rglob("*") if path.is_file())
    resources = [manifest_entry(path, args.output) for path in files if path != database]
    manifest = {
        "version": 1,
        "database": manifest_entry(database, args.output),
        "resources": resources,
    }
    (args.output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")

    with sqlite3.connect(database) as db:
        count = db.execute("SELECT count(*) FROM tiles").fetchone()[0]
        zooms = db.execute("SELECT min(zoom_level), max(zoom_level) FROM tiles").fetchone()
    report = {
        "output": str(args.output.resolve()),
        "databaseBytes": database.stat().st_size,
        "databaseSha256": manifest["database"]["sha256"],
        "tiles": count,
        "zoomRange": zooms,
        "glyphFiles": glyph_count,
        "glyphBytes": sum(p.stat().st_size for p in (args.output / "glyphs").rglob("*.pbf")),
        "resourceFiles": len(resources),
        "resourceBytes": sum(item["bytes"] for item in resources),
        "totalBytes": database.stat().st_size + sum(item["bytes"] for item in resources),
    }
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
