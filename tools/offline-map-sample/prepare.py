#!/usr/bin/env python3
"""Read-only input analysis and tile-copy spike. Never touches XennMap assets/data."""
import argparse, collections, gzip, hashlib, json, math, pathlib, shutil, sqlite3, struct, tarfile, time, zlib

LOCATIONS = [
    ('sipalay', 9.7502, 122.4030), ('bantayan', 11.1650, 123.7240),
    ('cebu', 10.2960, 123.9040), ('manila', 14.5995, 120.9842),
    ('batanes', 20.4510, 121.9690), ('palawan', 9.7392, 118.7353),
    ('eastern-visayas', 11.2440, 125.0037), ('mindanao', 7.0731, 125.6128),
    ('pagasa', 11.0528, 114.2831), ('scarborough', 15.1833, 117.7667),
    ('panguan', 4.71056, 119.03139), ('mavulis', 21.11306, 121.95167),
]

def tile(lat, lon, z):
    n=2**z
    return int((lon+180)/360*n), int((1-math.asinh(math.tan(math.radians(lat)))/math.pi)/2*n)

def varint(b,p):
    v=0; shift=0
    while True:
        n=b[p];p+=1;v|=(n&127)<<shift
        if not n&128:return v,p
        shift+=7

def fields(b):
    p=0
    while p<len(b):
        tag,p=varint(b,p);wire=tag&7
        if wire==0:v,p=varint(b,p)
        elif wire==2:
            size,p=varint(b,p);v=b[p:p+size];p+=size
        elif wire in (1,5):
            size=8 if wire==1 else 4;v=b[p:p+size];p+=size
        else:raise ValueError('unexpected wire type')
        yield tag>>3,wire,v

def decode_tile(b):
    if b[:2]==b'\x1f\x8b':b=gzip.decompress(b)
    for tag,_,raw in fields(b):
        if tag!=3:continue
        fs=list(fields(raw));name=next(v.decode() for t,_,v in fs if t==1)
        keys=[v.decode() for t,_,v in fs if t==3];values=[]
        for t,_,v in fs:
            if t!=4:continue
            vv=list(fields(v));k,w,x=vv[0]
            values.append(x.decode(errors='replace') if k==1 else struct.unpack('<f' if w==5 else '<d',x)[0] if w in (1,5) else x)
        feats=[]
        for t,_,v in fs:
            if t!=2:continue
            tags=next((x for k,_,x in fields(v) if k==2),b'');nums=[];p=0
            while p<len(tags):n,p=varint(tags,p);nums.append(n)
            feats.append({keys[nums[i]]:values[nums[i+1]] for i in range(0,len(nums),2)})
        yield name,feats

def styles(out):
    for dark in (False,True):
        water='#172d42' if dark else '#a8c5ed';land='#292f35' if dark else '#f7f3eb'
        ink='#e5e9ed' if dark else '#263b45';halo='#252d35' if dark else '#fffdf8'
        layers=[dict(id='background',type='background',paint={'background-color':land})]
        def add(id,typ,source_layer,paint,**kw):
            layers.append(dict(id=id,type=typ,source='base',**{'source-layer':source_layer},paint=paint,**kw))
        add('ocean','fill','ocean',{'fill-color':water})
        add('landcover','fill','land',{'fill-color':'#334936' if dark else '#dce9cf','fill-opacity':.65})
        add('water','fill','water_polygons',{'fill-color':water})
        add('rivers','line','water_lines',{'line-color':water,'line-width':1.5})
        add('buildings','fill','buildings',{'fill-color':'#4b555e' if dark else '#ddd6cc'},minzoom=13)
        for id,sl,color,width in [('streets','streets','#a2a09a' if dark else '#ffffff',1.5),('piers','pier_lines','#d6caaa' if dark else '#858680',2),('pier-areas','pier_polygons','#d6caaa' if dark else '#b4b4a7',0)]:
            add(id,'fill' if width==0 else 'line',sl,{'fill-color':color} if width==0 else {'line-color':color,'line-width':['interpolate',['linear'],['zoom'],6,.5,14,width,18,width*3]})
        add('ferries','line','ferries',{'line-color':'#7aa6c9','line-dasharray':[2,2],'line-width':1},minzoom=7)
        text={'text-color':ink,'text-halo-color':halo,'text-halo-width':1.2}
        label=['coalesce',['get','name_en'],['get','name']]
        add('street-names','symbol','street_labels',text,minzoom=12,layout={'symbol-placement':'line','text-field':label,'text-font':['noto_sans_regular'],'text-size':11})
        add('water-names','symbol','water_polygons_labels',{'text-color':'#9fbdcf' if dark else '#526d7e','text-halo-color':halo,'text-halo-width':1},minzoom=9,layout={'text-field':label,'text-font':['noto_sans_regular_italic'],'text-size':12})
        add('ports','symbol','public_transport',text,minzoom=12,filter=['==',['get','kind'],'ferry_terminal'],layout={'icon-image':'ferry','icon-size':.8,'text-field':label,'text-font':['noto_sans_regular'],'text-size':11,'text-offset':[0,1.7],'text-anchor':'top'})
        add('places','symbol','place_labels',text,layout={'text-field':label,'text-font':['noto_sans_bold'],'text-size':['interpolate',['linear'],['zoom'],5,11,10,14,15,16],'text-padding':4,'symbol-sort-key':['*',-1,['to-number',['coalesce',['get','population'],0]]]})
        add('regions','symbol','boundary_labels',text,maxzoom=8,layout={'text-field':label,'text-font':['noto_sans_regular'],'text-size':14})
        style=dict(version=8,name='XennMap local sample '+('Dark' if dark else 'Light'),glyphs='asset://glyphs/{fontstack}/{range}.pbf',sprite='asset://sprites/map',sources={'base':dict(type='vector',url='__LOCAL_MBTILES__')},layers=layers)
        (out/('dark.json' if dark else 'light.json')).write_text(json.dumps(style,ensure_ascii=False,indent=2)+'\n')
    # Own tiny ferry-marker sprite: demonstration only, attached to actual source features.
    def png(size):
        rows=[]
        for y in range(size):
            row=bytearray([0])
            for x in range(size):
                # Blue disc, white boat hull and mast. No external icon license.
                c=(35,111,148,255) if (x-size/2)**2+(y-size/2)**2<(size*.45)**2 else (0,0,0,0)
                if (size*.28<x<size*.72 and size*.52<y<size*.66) or (size*.46<x<size*.54 and size*.22<y<size*.55):c=(255,255,255,255)
                row.extend(c)
            rows.append(row)
        def chunk(k,b):return struct.pack('>I',len(b))+k+b+struct.pack('>I',zlib.crc32(k+b)&0xffffffff)
        return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',size,size,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(rows)))+chunk(b'IEND',b'')
    (out/'sprites').mkdir(exist_ok=True)
    for scale,suffix in [(1,''),(2,'@2x')]:
        (out/f'sprites/map{suffix}.png').write_bytes(png(32*scale))
        (out/f'sprites/map{suffix}.json').write_text(json.dumps({'ferry':dict(x=0,y=0,width=32*scale,height=32*scale,pixelRatio=scale)}))

def digest(path):
    h=hashlib.sha256()
    with path.open('rb') as stream:
        while block:=stream.read(1048576):h.update(block)
    return h.hexdigest()

def main():
    parser=argparse.ArgumentParser();parser.add_argument('--mbtiles',type=pathlib.Path,required=True);parser.add_argument('--fonts',type=pathlib.Path,required=True);parser.add_argument('--output',type=pathlib.Path,required=True)
    args=parser.parse_args();started=time.monotonic();out=args.output;out.mkdir(parents=True,exist_ok=True)
    # These URLs are mutable. Refuse a different snapshot rather than silently changing the experiment.
    assert digest(args.mbtiles)=='1675bfd52b123754c218fd6ab93f63ac9f4e96a8a4b2d19844810959e7279e5b', 'Unexpected map snapshot; retain the audited input or review a new one.'
    assert digest(args.fonts)=='f58be6be2eb3d127b6ff1c90d828b69ff4807d1d88cd13a43930943fda0e334e', 'Unexpected fonts archive'
    db=sqlite3.connect(args.mbtiles.resolve().as_uri()+'?mode=ro', uri=True);assert db.execute('PRAGMA quick_check').fetchone()[0]=='ok'
    meta=dict(db.execute('SELECT name,value FROM metadata'));print('METADATA',json.dumps(meta),flush=True)
    zooms=list(db.execute('SELECT zoom_level,count(*),sum(length(tile_data)) FROM tiles GROUP BY zoom_level'))
    target=out/'sample.mbtiles';assert not target.exists(),'Use a new output directory; no overwrite of existing maps.'
    dest=sqlite3.connect(target);dest.executescript('CREATE TABLE metadata(name TEXT,value TEXT); CREATE TABLE tiles(zoom_level INTEGER,tile_column INTEGER,tile_row INTEGER,tile_data BLOB);CREATE UNIQUE INDEX tile_index ON tiles(zoom_level,tile_column,tile_row);')
    dest.executemany('INSERT INTO metadata VALUES (?,?)',meta.items())
    included=set();rows=[]
    # Small overview plus tile-aligned 7x7 neighborhoods at every detail zoom.
    for z,x,y,b in db.execute('SELECT zoom_level,tile_column,tile_row,tile_data FROM tiles WHERE zoom_level<=8'):
        included.add((z,x,y));rows.append((z,x,y,b))
    cells=[];layers=collections.Counter();kinds=collections.Counter();name_examples=[]
    for name,lat,lon in LOCATIONS:
        for z in range(9,15):
            x,y=tile(lat,lon,z);tms=2**z-1-y
            for zz,xx,yy,b in db.execute('SELECT zoom_level,tile_column,tile_row,tile_data FROM tiles WHERE zoom_level=? AND tile_column BETWEEN ? AND ? AND tile_row BETWEEN ? AND ?',(z,x-3,x+3,tms-3,tms+3)):
                if (zz,xx,yy) not in included:included.add((zz,xx,yy));rows.append((zz,xx,yy,b))
            if z==14:
                b=db.execute('SELECT tile_data FROM tiles WHERE zoom_level=? AND tile_column=? AND tile_row=?',(z,x,tms)).fetchone()
                decoded=dict(decode_tile(b[0])) if b else {}
                cells.append(dict(name=name,latitude=lat,longitude=lon,z=z,x=x,y=y,layers={k:len(v) for k,v in decoded.items()},places=[f for f in decoded.get('place_labels',[])]))
        print('Copied neighborhood',name,flush=True)
    for _,_,_,b in rows:
        for sl,features in decode_tile(b):
            layers[sl]+=len(features)
            if sl in ('public_transport','pois','water_polygons','pier_lines','pier_polygons'):
                for f in features:kinds[sl+':'+str(f.get('kind'))]+=1
            if sl=='place_labels':name_examples.extend(str(f.get('name_en') or f.get('name')) for f in features)
    dest.executemany('INSERT INTO tiles VALUES (?,?,?,?)',rows);dest.commit();dest.close();db.close()
    with tarfile.open(args.fonts) as fonts:
        for member in fonts.getmembers():
            bits=pathlib.PurePosixPath(member.name).parts
            if len(bits)!=2 or bits[0] not in ('noto_sans_regular','noto_sans_bold','noto_sans_regular_italic') or not bits[1].endswith('.pbf'):continue
            # tarfile resolves upstream's duplicate-range hardlinks; do not follow filesystem links.
            stream=fonts.extractfile(member)
            if stream:
                p=out/'glyphs'/bits[0]/bits[1];p.parent.mkdir(exist_ok=True,parents=True);p.write_bytes(stream.read())
    styles(out)
    (out/'licenses').mkdir(exist_ok=True)
    shutil.copyfile(pathlib.Path(__file__).parent/'licenses/NotoSans-OFL.txt',out/'licenses/NotoSans-OFL.txt')
    (out/'licenses/NOTICE.txt').write_text('Map data © OpenStreetMap contributors, ODbL 1.0; extract by Geofabrik. https://www.openstreetmap.org/copyright https://opendatacommons.org/licenses/odbl/1-0/\nShortbread schema CC0. Font data: Noto Sans under SIL OFL 1.1, packaged by VersaTiles fonts v3.0.0. Own demonstration styles and ferry sprite. This is a limited feasibility sample, not XennMap release data.\n')
    report=dict(sourceFile=str(args.mbtiles.resolve()),sourceBytes=args.mbtiles.stat().st_size,sourceSha256=digest(args.mbtiles),metadata=meta,zoomCountsBytes=zooms,sampleTiles=len(rows),sampleBytes=target.stat().st_size,glyphFiles=len(list((out/'glyphs').rglob('*.pbf'))),glyphBytes=sum(p.stat().st_size for p in (out/'glyphs').rglob('*.pbf')),sampleLayerFeatures=layers,sampleKinds=kinds,places=sorted(set(name_examples)),cells=cells,locations=LOCATIONS,elapsedSeconds=time.monotonic()-started)
    (out.parent/'sample-analysis.json').write_text(json.dumps(report,indent=2,ensure_ascii=False)+'\n');print(json.dumps({k:v for k,v in report.items() if k not in ('metadata','places','cells')},indent=2),flush=True)
if __name__=='__main__':main()
