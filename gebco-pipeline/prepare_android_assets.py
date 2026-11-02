#!/usr/bin/env python3
"""Inspect the historical raster and rebuild its incorrect colors from existing GEBCO data."""
import hashlib
import json
import os
from pathlib import Path
import sqlite3
import tempfile
import zipfile
from contextlib import closing
from types import SimpleNamespace

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
BATHY = ASSETS / 'bathymetry'
PACKAGE = ROOT / 'gebco-pipeline/gebco2024_ph_whole_mbtiles.zip'
PACKAGE_SHA256 = '44e10f4e96f2fb5a104457f51276b837af48ee84c95a616ee55463cdef0c23f9'
SOURCE_SHA256 = 'b8d992af074f5d2a3feadb5bec261df93e9073e285dce412ac9b0005d58dc47b'
NETCDF = ROOT / 'gebco-pipeline/GEBCO_2024_PH.nc'
NETCDF_SHA256 = '21517fb2384a9ef7785de9a7a3b27663e29276d94344c4eababcb0d15d56c293'
NAME = 'gebco2024_ph_whole.mbtiles'


def sha256(path):
    with path.open('rb') as source:
        return hashlib.file_digest(source, 'sha256').hexdigest()


def prepare():
    if sha256(PACKAGE) != PACKAGE_SHA256:
        raise ValueError('GEBCO raster package checksum mismatch; refusing to substitute data')
    if sha256(NETCDF) != NETCDF_SHA256:
        raise ValueError('GEBCO source NetCDF checksum mismatch; refusing to substitute data')
    destination = BATHY / 'mbtiles' / NAME
    destination.parent.mkdir(parents=True, exist_ok=True)
    # Keep intermediate SQLite files outside APK assets, on the same filesystem for rename.
    working = ROOT / '.gradle/gebco-assets'
    working.mkdir(parents=True, exist_ok=True)
    fd, staging = tempfile.mkstemp(dir=working, suffix='.preparing')
    os.close(fd)
    staging = Path(staging)
    try:
        with zipfile.ZipFile(PACKAGE) as archive, archive.open(NAME) as source, staging.open('wb') as out:
            while block := source.read(1024 * 1024):
                out.write(block)
        if sha256(staging) != SOURCE_SHA256:
            raise ValueError('Unpacked GEBCO raster checksum mismatch')
        # The inspected ZIP has both XYZ keys and incorrect baked depth colors.
        # Preserve it; regenerate pixels from the checked-in NetCDF, never inferred depths.
        try:
            import numpy as np
            from generate_mbtiles import read_gebco_netcdf, generate_tile_image
        except ImportError as error:
            raise SystemExit('Asset preparation needs the existing pipeline packages: numpy Pillow netCDF4. '
                             'Install these in a Python virtual environment; see gebco-pipeline/README.md.') from error
        elev, dataset = read_gebco_netcdf(NETCDF)
        try:
            coordinates = SimpleNamespace(variables={name: np.asarray(dataset.variables[name][:])
                                                    for name in ('lat', 'lon')})
            elevation = np.asarray(np.ma.filled(elev, -32768))
        finally:
            dataset.close()
        with closing(sqlite3.connect(staging)) as db:
            if db.execute('PRAGMA quick_check').fetchone()[0] != 'ok':
                raise ValueError('Invalid source MBTiles database')
            # The historical package stores XYZ rows. MapLibre reads MBTiles as TMS.
            # Two updates avoid unique-key collisions even for globally populated tiles.
            db.execute('UPDATE tiles SET tile_row = -tile_row - 1')
            db.execute('UPDATE tiles SET tile_row = (1 << zoom_level) + tile_row')
            for zoom in range(14):
                keys = db.execute('SELECT tile_column, tile_row FROM tiles WHERE zoom_level=? ORDER BY tile_column,tile_row', (zoom,)).fetchall()
                for x, tms_y in keys:
                    png = generate_tile_image(elevation, coordinates, x, (1 << zoom) - 1 - tms_y, zoom)
                    db.execute('UPDATE tiles SET tile_data=? WHERE zoom_level=? AND tile_column=? AND tile_row=?',
                               (png, zoom, x, tms_y))
                db.commit()
                print(f'Rendered GEBCO source colors at zoom {zoom}: {len(keys)} tiles', flush=True)
            db.execute("INSERT OR REPLACE INTO metadata VALUES ('scheme', 'tms')")
            db.execute("INSERT OR REPLACE INTO metadata VALUES ('xennmap_layout', 'tms-source-colors-v3')")
            db.commit()
            db.execute('VACUUM')
        os.replace(staging, destination)
    finally:
        staging.unlink(missing_ok=True)
    grids = [BATHY / 'gebco2024_tiles' / f'gebco_N{lat}_E{lon}.bin'
             for lat in range(4, 22) for lon in range(116, 127)]
    if any(not p.exists() or p.stat().st_size != 115200 for p in grids):
        raise ValueError('Expected 198 bundled grids of 115200 bytes each')
    files = grids + [destination]
    manifest = {'dataset': 'GEBCO 2024 / bundled-v3-tms-source-colors', 'files': [
        {'path': p.relative_to(ASSETS).as_posix(), 'bytes': p.stat().st_size, 'sha256': sha256(p)}
        for p in files]}
    (BATHY / 'bundled_manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
    print(f'Prepared {destination.relative_to(ROOT)} ({destination.stat().st_size:,} bytes)')
    print('Wrote checksum manifest for raster and 198 existing source grids')


if __name__ == '__main__':
    prepare()
