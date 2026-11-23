"""Display-policy and packaged-style regressions; no map regeneration required."""
import hashlib
import importlib.util
import json
import sqlite3
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[3]
SPEC = importlib.util.spec_from_file_location(
    "basemap_assets", ROOT / "tools/basemap/generate_assets.py"
)
GENERATOR = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(GENERATOR)
ASSETS = ROOT / "app/src/main/assets/basemap"


def accepts(expression, properties):
    """Evaluate the small subset used by the administrative layer filters."""
    if not isinstance(expression, list):
        return expression
    operation, *arguments = expression
    if operation == "get":
        return properties.get(arguments[0])
    values = [accepts(argument, properties) for argument in arguments]
    if operation == "all":
        return all(values)
    if operation == "==":
        return values[0] == values[1]
    if operation == "!=":
        return values[0] != values[1]
    raise AssertionError(f"Unsupported filter: {expression}")


class BasemapStyleChecks(unittest.TestCase):
    def test_ocean_surround_and_land_base_order(self):
        for dark in (False, True):
            layers = GENERATOR.style(dark)["layers"]
            self.assertEqual([layer["id"] for layer in layers[:3]], ["background", "coverage-land", "ocean"])
            self.assertEqual(layers[0]["paint"]["background-color"], layers[2]["paint"]["fill-color"])
            self.assertEqual(layers[1]["paint"]["fill-color"], "#292f35" if dark else "#f7f3eb")
            self.assertFalse(layers[1]["paint"]["fill-antialias"])

    def test_land_base_matches_actual_database_coverage(self):
        with sqlite3.connect(f"file:{ASSETS / 'ph/philippines.mbtiles'}?mode=ro", uri=True) as database:
            bounds = tuple(float(v) for v in database.execute(
                "SELECT value FROM metadata WHERE name='bounds'"
            ).fetchone()[0].split(","))
        self.assertEqual(bounds, GENERATOR.BUNDLED_BOUNDS)
        west, south, east, north = bounds
        for dark in (False, True):
            source = GENERATOR.style(dark)["sources"]["coverage-base"]
            self.assertEqual(source["type"], "geojson")
            self.assertEqual(source["data"]["geometry"]["coordinates"], [[
                [west, south], [east, south], [east, north], [west, north], [west, south]
            ]])

    def test_administrative_relation_labels_hidden(self):
        for dark in (False, True):
            layers = GENERATOR.style(dark)["layers"]
            labels = [layer for layer in layers if layer.get("source-layer") == "boundary_labels"]
            self.assertEqual(labels, [], "Offshore province labels must not replace hidden country names")

    def test_maritime_outlines_hidden_and_land_boundaries_retained(self):
        for dark in (False, True):
            layers = GENERATOR.style(dark)["layers"]
            boundaries = [layer for layer in layers if layer.get("source-layer") == "boundaries"]
            self.assertNotIn("boundary-country-maritime", {layer["id"] for layer in layers})
            for level in (2, 4):
                self.assertFalse(any(accepts(layer["filter"], {"admin_level": level, "maritime": True})
                                     for layer in boundaries))
                self.assertTrue(any(accepts(layer["filter"], {"admin_level": level, "maritime": False})
                                    for layer in boundaries))

    def test_coasts_places_roads_and_ports_preserved(self):
        expected = {"ocean", "water", "streets", "street-names", "places", "places-local", "ports", "piers", "pier-areas"}
        for dark in (False, True):
            layers = {layer["id"]: layer for layer in GENERATOR.style(dark)["layers"]}
            self.assertTrue(expected.issubset(layers))
            self.assertEqual(layers["places"]["source-layer"], "place_labels")
            self.assertEqual(layers["places-local"]["source-layer"], "place_labels")
            self.assertEqual(layers["ocean"]["source-layer"], "ocean")

    def test_packaged_styles_match_generator_and_manifest(self):
        manifest = json.loads((ASSETS / "manifest.json").read_text())
        entries = {entry["asset"]: entry for entry in manifest["resources"]}
        for dark in (False, True):
            name = "dark" if dark else "light"
            path = ASSETS / "styles" / f"{name}.json"
            data = path.read_bytes()
            self.assertEqual(json.loads(data), GENERATOR.style(dark))
            entry = entries[f"basemap/styles/{name}.json"]
            self.assertEqual(entry["bytes"], len(data))
            self.assertEqual(entry["sha256"], hashlib.sha256(data).hexdigest())


if __name__ == "__main__":
    unittest.main()
