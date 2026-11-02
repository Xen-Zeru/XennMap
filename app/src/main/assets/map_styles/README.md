# Bundled base styles

The styles use the existing OpenFreeMap/OpenStreetMap vector source. Only style
JSON is bundled; vector tiles, sprites and glyphs still require networking or an
existing MapLibre cache/offline pack. No nationwide offline map is included.

Sources (retrieved 2026-11-01):
- https://github.com/hyperknot/openfreemap-styles/blob/main/styles/liberty/style.json
- https://github.com/hyperknot/openfreemap-styles/blob/main/styles/dark/style.json

The provider domain placeholder is resolved to tiles.openfreemap.org. Light uses
Liberty. Dark uses the Dark base with Liberty's current place-label rules, light
text and dark halos, with more distinct water and road colors for coastal use. Place labels are text-only, so unavailable sprites do not
suppress city/town names. Original style licenses are included alongside these
files. Data attribution remains supplied by the source and MapLibre attribution
control.

Do not use these style files as evidence of offline base-map coverage.
