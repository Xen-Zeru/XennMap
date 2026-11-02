"""Data consistency checks, not a claim of real-world depth accuracy."""
import array
import bisect
import io
import math
import hashlib
import json
from pathlib import Path
import sqlite3
import struct
import unittest
import zipfile
from contextlib import closing

from netcdf_classic import NC

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / 'app/src/main/assets'
BATHY = ASSETS / 'bathymetry'
RASTER = BATHY / 'mbtiles/gebco2024_ph_whole.mbtiles'


class BundledAssetsTest(unittest.TestCase):
    def test_all_grid_cells_match_existing_netcdf(self):
        nc = NC(ROOT / 'gebco-pipeline/GEBCO_2024_PH.nc')
        try:
            ys, xs = nc.array('lat'), nc.array('lon')
            offset = nc.vars['elevation'][3]
            for lat in range(4, 22):
                for lon in range(116, 127):
                    expected = bytearray(struct.pack('<h', -32768) * 57600)
                    columns = [i for i, x in enumerate(xs) if lon <= x < lon + 1 and x < 127]
                    for i, y in enumerate(ys):
                        if not lat <= y < min(lat + 1, 21.5):
                            continue
                        nc.f.seek(offset + (i * len(xs) + columns[0]) * 2)
                        row = array.array('h')
                        row.frombytes(nc.f.read(len(columns) * 2))
                        # Source bytes are big-endian; output must be little-endian on any host.
                        row.byteswap()
                        j = int((lat + 1 - y) * 240)
                        expected[j * 480:j * 480 + len(columns) * 2] = row.tobytes()
                    path = BATHY / f'gebco2024_tiles/gebco_N{lat}_E{lon}.bin'
                    self.assertEqual(path.read_bytes(), expected, path.name)
        finally:
            nc.f.close()

    def test_manifest_covers_exact_assets_and_hashes(self):
        entries = json.loads((BATHY / 'bundled_manifest.json').read_text())['files']
        self.assertEqual(len(entries), 199)
        self.assertEqual(len(set(e['path'] for e in entries)), 199)
        for entry in entries:
            p = ASSETS / entry['path']
            self.assertEqual(p.stat().st_size, entry['bytes'], str(p))
            with p.open('rb') as f:
                self.assertEqual(hashlib.file_digest(f, 'sha256').hexdigest(), entry['sha256'])

    def test_generator_places_partial_northern_tile_by_coordinates(self):
        import sys
        sys.path.insert(0, str(ROOT / 'gebco-pipeline'))
        from generate_binary_grid import read_gebco_netcdf, extract_tile
        elevation, dataset = read_gebco_netcdf(ROOT / 'gebco-pipeline/GEBCO_2024_PH.nc')
        try:
            tile = extract_tile(elevation, dataset, 21, 120)
            self.assertEqual(tile.astype('<i2').tobytes(),
                             (BATHY / 'gebco2024_tiles/gebco_N21_E120.bin').read_bytes())
        finally:
            dataset.close()

    def test_raster_coverage_preserves_keys_and_uses_tms(self):
        # The source package's baked colors are wrong. Preserve coverage, not those pixels.
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            with zipfile.ZipFile(ROOT / 'gebco-pipeline/gebco2024_ph_whole_mbtiles.zip') as archive:
                archive.extract('gebco2024_ph_whole.mbtiles', tmp)
            with closing(sqlite3.connect(f'file:{RASTER}?mode=ro', uri=True)) as db:
                db.execute('ATTACH DATABASE ? AS original', (str(Path(tmp) / RASTER.name),))
                self.assertEqual(db.execute('PRAGMA quick_check').fetchone()[0], 'ok')
                self.assertEqual(db.execute('SELECT count(*) FROM tiles').fetchone()[0], 138130)
                missing = db.execute('''SELECT count(*) FROM original.tiles o LEFT JOIN main.tiles n
                    ON n.zoom_level=o.zoom_level AND n.tile_column=o.tile_column
                    AND n.tile_row=(1 << o.zoom_level)-1-o.tile_row
                    WHERE n.zoom_level IS NULL''').fetchone()[0]
                self.assertEqual(missing, 0)
                self.assertEqual(db.execute("SELECT value FROM metadata WHERE name='scheme'").fetchone()[0], 'tms')

    def test_raster_pixels_match_source_depth_bands(self):
        from PIL import Image
        colors = [(23, 96, 124, 255), (19, 81, 99, 255), (16, 66, 82, 255),
                  (13, 53, 68, 255), (11, 42, 56, 255), (9, 33, 45, 255), (7, 24, 35, 255)]
        nc = NC(ROOT / 'gebco-pipeline/GEBCO_2024_PH.nc')
        ys, xs = nc.array('lat'), nc.array('lon')
        offset = nc.vars['elevation'][3]
        def nearest(axis, value):
            i = min(bisect.bisect_left(axis, value), len(axis) - 1)
            return min((max(i - 1, 0), i), key=lambda j: abs(axis[j] - value))
        try:
            with closing(sqlite3.connect(f'file:{RASTER}?mode=ro', uri=True)) as db:
                for lat, lon in [(11.19, 123.86), (11.5, 123.5), (12.5, 121.5),
                                 (21.2, 120.2), (10.315, 123.885), (21.49, 120.2)]:
                    for zoom in (0, 4, 9, 12, 13):
                        n = 1 << zoom
                        xf = (lon + 180) / 360 * n
                        yf = (1 - math.asinh(math.tan(math.radians(lat))) / math.pi) / 2 * n
                        x, y = int(xf), int(yf)
                        data = db.execute('SELECT tile_data FROM tiles WHERE zoom_level=? AND tile_column=? AND tile_row=?',
                                          (zoom, x, n - 1 - y)).fetchone()[0]
                        image = Image.open(io.BytesIO(data)).convert('RGBA')
                        # Sample target plus tile corners and center, including outside coverage.
                        for px, py in [(int((xf-x)*256), int((yf-y)*256)), (0, 0), (255, 255), (128, 128)]:
                            sample_lon = (x + (px + .5) / 256) / n * 360 - 180
                            sample_lat = math.degrees(math.atan(math.sinh(math.pi * (1 - 2*(y+(py+.5)/256)/n))))
                            expected = (0, 0, 0, 0)
                            if 4 <= sample_lat < 21.5 and 116 <= sample_lon < 127:
                                row, col = nearest(ys, sample_lat), nearest(xs, sample_lon)
                                nc.f.seek(offset + (row * len(xs) + col) * 2)
                                value, = struct.unpack('>h', nc.f.read(2))
                                if -32768 < value < 0:
                                    expected = colors[min(bisect.bisect_right([5, 10, 20, 50, 100, 200, 11000], -value), 6)]
                            self.assertEqual(image.getpixel((px, py)), expected,
                                             (lat, lon, zoom, px, py, sample_lat, sample_lon))
        finally:
            nc.f.close()

    def test_sea_reference_cells_and_northern_boundary(self):
        for lat, lon, expected in [(11.19, 123.86, -107), (11.5, 123.5, -32), (12.5, 121.5, -57), (21.2, 120.2, -2620)]:
            data = (BATHY / f'gebco2024_tiles/gebco_N{int(lat)}_E{int(lon)}.bin').read_bytes()
            x, y = int((lon % 1) * 240), 239 - int((lat % 1) * 240)
            self.assertEqual(struct.unpack_from('<h', data, 2 * (y * 240 + x))[0], expected)
        data = (BATHY / 'gebco2024_tiles/gebco_N21_E120.bin').read_bytes()
        self.assertEqual(data[:120 * 480], struct.pack('<h', -32768) * 120 * 240)
        self.assertNotEqual(set(struct.unpack('<57600h', data)), {-32768})


if __name__ == '__main__':
    unittest.main()
