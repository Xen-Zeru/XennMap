#!/usr/bin/env python3
"""Validate this spike's local resource closure, not national geographic completeness."""
import argparse, json, pathlib, zipfile
from prepare import fields
p=argparse.ArgumentParser();p.add_argument('assets',type=pathlib.Path);p.add_argument('--analysis',type=pathlib.Path,required=True);p.add_argument('--apk',type=pathlib.Path,required=True);a=p.parse_args()
report=json.loads(a.analysis.read_text());source_layers={v['id'] for v in json.loads(report['metadata']['json'])['vector_layers']}
characters=set(map(ord,''.join(report['places'])));fonts=set()
for theme in ['light','dark']:
 s=json.loads((a.assets/(theme+'.json')).read_text());assert s['glyphs']=='asset://glyphs/{fontstack}/{range}.pbf';assert s['sprite']=='asset://sprites/map'
 assert s['sources']=={'base':{'type':'vector','url':'__LOCAL_MBTILES__'}}
 for layer in s['layers']:
  if 'source-layer' in layer:assert layer['source-layer'] in source_layers
  fonts.update(layer.get('layout',{}).get('text-font',[]))
  icon=layer.get('layout',{}).get('icon-image')
  if icon:assert icon in json.loads((a.assets/'sprites/map.json').read_text())
for face in fonts:
 files=list((a.assets/'glyphs'/face).glob('*.pbf'));assert len(files)==256
 glyphs=set()
 for path in files:
  for t,_,stack in fields(path.read_bytes()):
   if t!=1:continue
   for k,_,message in fields(stack):
    if k==3:
     glyphs.update(v for f,_,v in fields(message) if f==1)
 assert characters<=glyphs,(face,characters-glyphs)
with zipfile.ZipFile(a.apk) as apk:
 for path in a.assets.rglob('*'):
  if path.is_file():assert apk.read('assets/'+path.relative_to(a.assets).as_posix())==path.read_bytes(),path
print('PASS: both local style graphs, all source layers/icons, 768 glyph ranges, all '+str(len(characters))+' sample place-name characters and every packaged asset byte. Not a national coverage/accuracy test.')
