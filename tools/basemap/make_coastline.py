#!/usr/bin/env python3
import argparse, json, time
from pathlib import Path
import osmium
import shapefile
from shapely.geometry import LineString, box, Polygon, MultiPolygon
from shapely.ops import polygonize, transform
from shapely import union_all
from pyproj import Transformer

WEB_MERCATOR = 'PROJCS["WGS_1984_Web_Mercator_Auxiliary_Sphere",GEOGCS["GCS_WGS_1984",DATUM["D_WGS_1984",SPHEROID["WGS_1984",6378137.0,298.257223563]],PRIMEM["Greenwich",0.0],UNIT["Degree",0.0174532925199433]],PROJECTION["Mercator_Auxiliary_Sphere"],PARAMETER["False_Easting",0.0],PARAMETER["False_Northing",0.0],PARAMETER["Central_Meridian",0.0],PARAMETER["Standard_Parallel_1",0.0],PARAMETER["Auxiliary_Sphere_Type",0.0],UNIT["Meter",1.0]]'

class Ways(osmium.SimpleHandler):
    def __init__(self):
        super().__init__(); self.ways=[]; self.needed=set()
    def way(self, w):
        if w.tags.get('natural') == 'coastline' and len(w.nodes) >= 2:
            refs=[n.ref for n in w.nodes]
            self.ways.append((w.id, refs)); self.needed.update(refs)

class Nodes(osmium.SimpleHandler):
    def __init__(self, needed):
        super().__init__(); self.needed=needed; self.coords={}
    def node(self, n):
        if n.id in self.needed:
            self.coords[n.id]=(n.location.lon, n.location.lat)

def main():
    p=argparse.ArgumentParser()
    p.add_argument('--pbf', type=Path, required=True)
    p.add_argument('--output', type=Path, required=True)
    p.add_argument('--bounds', default='110,3,130,23')
    args=p.parse_args()
    started=time.time()
    ways=Ways(); ways.apply_file(str(args.pbf), locations=False)
    print('ways', len(ways.ways), 'nodes', len(ways.needed), flush=True)
    nodes=Nodes(ways.needed); nodes.apply_file(str(args.pbf), locations=False)
    print('located', len(nodes.coords), flush=True)
    lines=[]
    for wid, refs in ways.ways:
        coords=[nodes.coords[r] for r in refs if r in nodes.coords]
        if len(coords) >= 2:
            lines.append(LineString(coords))
    print('lines', len(lines), flush=True)
    polygons=list(polygonize(lines))
    print('polygons', len(polygons), flush=True)
    land=union_all(polygons)
    print('land area', land.area, 'geoms', len(land.geoms) if hasattr(land,'geoms') else 1, flush=True)
    west,south,east,north=[float(x) for x in args.bounds.split(',')]
    clip=box(west,south,east,north)
    water=clip.difference(land)
    print('water area', water.area, 'geoms', len(water.geoms) if hasattr(water,'geoms') else 1, flush=True)
    transformer=Transformer.from_crs(4326, 3857, always_xy=True)
    water=transform(transformer.transform, water)
    from shapely.geometry.polygon import orient
    polys=[orient(g, sign=-1.0) for g in (water.geoms if isinstance(water, MultiPolygon) else [water]) if not g.is_empty]
    args.output.mkdir(parents=True, exist_ok=True)
    w=shapefile.Writer(str(args.output/'water_polygons'), shapeType=5)
    w.field('id','N',10,0)
    for i,poly in enumerate(polys):
        parts=[list(poly.exterior.coords)]
        parts.extend(list(r.coords) for r in poly.interiors)
        w.poly(parts); w.record(i)
    w.close()
    (args.output/'water_polygons.prj').write_text(WEB_MERCATOR)
    report={'pbf':str(args.pbf.resolve()),'ways':len(ways.ways),'nodes':len(ways.needed),'located':len(nodes.coords),
            'lines':len(lines),'polygons':len(polygons),'water_polygons':len(polys),'bounds':[west,south,east,north],
            'seconds':round(time.time()-started,1)}
    (args.output/'coastline-report.json').write_text(json.dumps(report,indent=2))
    print(json.dumps(report,indent=2), flush=True)

if __name__=='__main__': main()
