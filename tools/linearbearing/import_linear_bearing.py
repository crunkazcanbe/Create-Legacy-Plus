#!/usr/bin/env python3
"""Import Create: Linear Bearing 1.3.5 assets (Apache-2.0, per its Modrinth/CurseForge listing) into Create Legacy+
(1.12.2 layout: create:block/linearbearing/*), write 1.12 blockstates for our property names, and draw OUR OWN art for
the Mechanical Cylinder (own build after Create: Linear Motion Simulated's public description - none of its files used).
Usage: import_linear_bearing.py <extracted linearbearing jar dir> <create-legacy repo root>"""
import json, os, re, shutil, sys
from PIL import Image, ImageDraw

src, root = sys.argv[1], sys.argv[2]
A = os.path.join(root, 'src/main/resources/assets/create')
LB = os.path.join(src, 'assets/linearbearing')
TEX = os.path.join(A, 'textures/block/linearbearing'); os.makedirs(TEX, exist_ok=True)
MOD = os.path.join(A, 'models/block/linearbearing'); os.makedirs(MOD, exist_ok=True)
BS = os.path.join(A, 'blockstates'); IM = os.path.join(A, 'models/item')

for f in os.listdir(os.path.join(LB, 'textures/block')):
    shutil.copy(os.path.join(LB, 'textures/block', f), os.path.join(TEX, f))

def fix(o):
    s = json.dumps(o)
    s = s.replace('linearbearing:block/', 'create:block/linearbearing/')
    s = s.replace('simulated:block/torsion_spring_inside', 'create:block/aeronautics/torsion_spring_inside')
    s = s.replace('"minecraft:block/cube_all"', '"block/cube_all"')
    o = json.loads(s)
    o.pop('format_version', None); o.pop('credit', None); o.pop('texture_size', None); o.pop('render_type', None)
    for e in o.get('elements', []):
        e.pop('name', None)
        r = e.get('rotation')
        if r and r.get('angle', 0) == 0: e.pop('rotation')
    return o

KEEP = ['linear_bearing', 'linear_bearing_rotated', 'linear_casing', 'linear_casing_rotated', 'linear_moving', 'linear_moving_rotated',
        'magnetic_port', 'torsional_anchor', 'redstone_converter', 'redstone_converter_powered', 'gyroscopic_gearbox',
        'bubble_gum_block', 'slippery_copycat'] + ['andesite_lamp_%d' % i for i in range(16)]
for n in KEEP:
    o = fix(json.load(open(os.path.join(LB, 'models/block', n + '.json'))))
    json.dump(o, open(os.path.join(MOD, n + '.json'), 'w'), indent=1)

def write(name, variants):
    for v in variants.values(): v['model'] = v['model'].replace('create:block/', 'create:', 1)
    json.dump({'variants': variants}, open(os.path.join(BS, name + '.json'), 'w'), indent=1)

def item(name, parent):
    json.dump({'parent': parent}, open(os.path.join(IM, name + '.json'), 'w'), indent=1)

H = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
for blk in ['linear_bearing', 'linear_casing', 'linear_moving']:
    v = {}
    for face, x in [('floor', 0), ('wall', 90), ('ceiling', 180)]:
        for fac, y in H.items():
            for side in ['front', 'back']:
                m = 'create:block/linearbearing/' + blk + ('_rotated' if face == 'wall' and side == 'back' else '')
                v['face=%s,facing=%s,side=%s' % (face, fac, side)] = {'model': m, 'x': x, 'y': y}
    write(blk, v)
item('linear_bearing', 'create:block/linearbearing/linear_bearing')
item('linear_casing', 'create:block/linearbearing/linear_casing')

DIR6 = {'north': (0, 0), 'south': (0, 180), 'east': (0, 90), 'west': (0, 270), 'up': (270, 0), 'down': (90, 0)}
def dir6(name, model, extra=None):
    v = {}
    for f, (x, y) in DIR6.items():
        for ek, em in (extra or {'': model}).items():
            key = 'facing=' + f + ((',' + ek) if ek else '')
            v[key] = {'model': em, 'x': x, 'y': y}
    write(name, v)
dir6('magnetic_port', 'create:block/linearbearing/magnetic_port'); item('magnetic_port', 'create:block/linearbearing/magnetic_port')
dir6('torsional_anchor', 'create:block/linearbearing/torsional_anchor'); item('torsional_anchor', 'create:block/linearbearing/torsional_anchor')
dir6('redstone_converter', None, {'powered=false': 'create:block/linearbearing/redstone_converter', 'powered=true': 'create:block/linearbearing/redstone_converter_powered'})
item('redstone_converter', 'create:block/linearbearing/redstone_converter')
# gyroscopic gearbox: upstream model axis = facing
dir6('gyroscopic_gearbox', 'create:block/linearbearing/gyroscopic_gearbox'); item('gyroscopic_gearbox', 'create:block/linearbearing/gyroscopic_gearbox')
write('andesite_lamp', {'power=%d' % i: {'model': 'create:block/linearbearing/andesite_lamp_%d' % i} for i in range(16)})
write('andesite_lamp_inverted', {'power=%d' % i: {'model': 'create:block/linearbearing/andesite_lamp_%d' % (15 - i)} for i in range(16)})
item('andesite_lamp', 'create:block/linearbearing/andesite_lamp_0')
write('bubble_gum_block', {'normal': {'model': 'create:block/linearbearing/bubble_gum_block'}}); item('bubble_gum_block', 'create:block/linearbearing/bubble_gum_block')
write('slippery_copycat', {'normal': {'model': 'create:block/linearbearing/slippery_copycat'}}); item('slippery_copycat', 'create:block/linearbearing/slippery_copycat')

# ---------------------------------------------------------------- Mechanical Cylinder: our own art (Create palette)
OWN = os.path.join(A, 'textures/block/aeronautics'); os.makedirs(OWN, exist_ok=True)
CASE = Image.open(os.path.join(A, 'textures/block/andesite_casing.png')).convert('RGBA')
def tex_body():
    im = CASE.copy().resize((16, 16))
    d = ImageDraw.Draw(im)
    d.rectangle([3, 0, 12, 15], fill=(58, 60, 64, 255))           # the barrel seen from the side
    d.rectangle([4, 0, 11, 15], fill=(140, 146, 150, 255))
    d.line([5, 0, 5, 15], fill=(196, 202, 204, 255))
    d.line([10, 0, 10, 15], fill=(96, 100, 104, 255))
    for y in (0, 7, 15): d.line([3, y, 12, y], fill=(176, 120, 64, 255))   # brass rings
    return im
def tex_end():
    im = CASE.copy().resize((16, 16)); d = ImageDraw.Draw(im)
    d.ellipse([2, 2, 13, 13], fill=(58, 60, 64, 255)); d.ellipse([3, 3, 12, 12], fill=(140, 146, 150, 255))
    d.ellipse([6, 6, 9, 9], fill=(70, 72, 76, 255))
    return im
def tex_rod():
    im = Image.new('RGBA', (16, 16), (200, 206, 210, 255)); d = ImageDraw.Draw(im)
    for x in range(16): d.point((x, 0), (232, 236, 238, 255)); d.point((x, 15), (130, 136, 140, 255))
    d.line([0, 5, 15, 5], fill=(226, 230, 232, 255)); d.line([0, 10, 15, 10], fill=(160, 166, 170, 255))
    return im
def tex_head():
    im = Image.new('RGBA', (16, 16), (176, 120, 64, 255)); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(120, 78, 40, 255)); d.rectangle([1, 1, 14, 14], outline=(214, 160, 92, 255))
    for p in [(3, 3), (12, 3), (3, 12), (12, 12)]: d.point(p, (90, 60, 30, 255))
    d.ellipse([5, 5, 10, 10], fill=(140, 146, 150, 255))
    return im
tex_body().save(os.path.join(OWN, 'mechanical_cylinder_side.png'))
tex_end().save(os.path.join(OWN, 'mechanical_cylinder_end.png'))
tex_rod().save(os.path.join(OWN, 'mechanical_cylinder_rod.png'))
tex_head().save(os.path.join(OWN, 'mechanical_cylinder_head.png'))

def box(f, t, tx, faces=None):
    fs = {}
    for k in faces or ['north', 'south', 'east', 'west', 'up', 'down']:
        fs[k] = {'texture': tx}
    return {'from': f, 'to': t, 'faces': fs}
# modelled facing UP (y+ = push side); blockstates turn it
cyl = {'parent': 'block/block', 'textures': {'particle': 'create:block/andesite_casing', 'side': 'create:block/aeronautics/mechanical_cylinder_side',
       'end': 'create:block/aeronautics/mechanical_cylinder_end', 'casing': 'create:block/andesite_casing'},
       'elements': [box([0, 0, 0], [16, 2, 16], '#casing'), box([0, 14, 0], [16, 16, 16], '#casing'),
                    {'from': [2, 2, 2], 'to': [14, 14, 14], 'faces': {k: {'texture': '#side', 'uv': [2, 0, 14, 16]} for k in ['north', 'south', 'east', 'west']}},
                    {'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': {'up': {'texture': '#end'}, 'down': {'texture': '#end'}}},
                    box([0, 2, 0], [2, 14, 2], '#casing'), box([14, 2, 0], [16, 14, 2], '#casing'), box([0, 2, 14], [2, 14, 16], '#casing'), box([14, 2, 14], [16, 14, 16], '#casing')]}
json.dump(cyl, open(os.path.join(A, 'models/block/aeronautics/mechanical_cylinder.json'), 'w'), indent=1)
ext = json.loads(json.dumps(cyl)); ext['elements'] = [e for e in ext['elements'] if e['from'][1] < 12]
ext['elements'][-1:] = ext['elements'][-1:]
for e in ext['elements']:
    e['to'][1] = min(e['to'][1], 12)
ext['elements'].append(box([0, 10, 0], [16, 12, 16], '#casing'))
json.dump(ext, open(os.path.join(A, 'models/block/aeronautics/mechanical_cylinder_extended.json'), 'w'), indent=1)
head = {'parent': 'block/block', 'textures': {'particle': 'create:block/aeronautics/mechanical_cylinder_head', 'head': 'create:block/aeronautics/mechanical_cylinder_head',
        'rod': 'create:block/aeronautics/mechanical_cylinder_rod'},
        'elements': [box([0, 12, 0], [16, 16, 16], '#head'), box([5, 11, 5], [11, 12, 11], '#rod')]}
json.dump(head, open(os.path.join(A, 'models/block/aeronautics/mechanical_cylinder_head.json'), 'w'), indent=1)
rod = {'parent': 'block/block', 'textures': {'particle': 'create:block/aeronautics/mechanical_cylinder_rod', 'rod': 'create:block/aeronautics/mechanical_cylinder_rod'},
       'elements': [box([5, 0, 5], [11, 16, 11], '#rod')]}
json.dump(rod, open(os.path.join(A, 'models/block/aeronautics/mechanical_cylinder_rod.json'), 'w'), indent=1)
dir6('mechanical_cylinder', None, {'extended=false': 'create:block/aeronautics/mechanical_cylinder', 'extended=true': 'create:block/aeronautics/mechanical_cylinder_extended'})
# blockstate turns: our models face UP, DIR6 table is for north-facing models -> own table
UPM = {'up': (0, 0), 'down': (180, 0), 'north': (90, 0), 'south': (90, 180), 'east': (90, 90), 'west': (90, 270)}
v = {}
for f, (x, y) in UPM.items():
    v['extended=false,facing=' + f] = {'model': 'create:block/aeronautics/mechanical_cylinder', 'x': x, 'y': y}
    v['extended=true,facing=' + f] = {'model': 'create:block/aeronautics/mechanical_cylinder_extended', 'x': x, 'y': y}
write('mechanical_cylinder', v)
write('mechanical_cylinder_head', {'facing=' + f: {'model': 'create:block/aeronautics/mechanical_cylinder_head', 'x': x, 'y': y} for f, (x, y) in UPM.items()})
write('mechanical_cylinder_rod', {'facing=' + f: {'model': 'create:block/aeronautics/mechanical_cylinder_rod'} for f in ['north', 'south', 'east', 'west', 'up', 'down']})
item('mechanical_cylinder', 'create:block/aeronautics/mechanical_cylinder')

# licence
META = os.path.join(root, 'src/main/resources/META-INF/linearbearing'); os.makedirs(META, exist_ok=True)
open(os.path.join(META, 'NOTICE.txt'), 'w').write(
    "Create: Linear Bearing 1.3.5 (modrinth.com/mod/linear-bearing, curseforge.com/minecraft/mc-mods/create-linear-bearing)\n"
    "Licensed under the Apache License, Version 2.0 (licence field on both listings, checked 2026-12-16; the jar's\n"
    "neoforge.mods.toml still carries the NeoForge MDK template default 'All Rights Reserved').\n"
    "Ported to Minecraft 1.12.2 / Create Legacy+ / Valkyrien Skies 1 in 2026: code rewritten for 1.12 (sliding joint done as\n"
    "force pairs instead of Sable constraints), textures and block models used as published, namespaces changed.\n"
    "Mechanical Cylinder (create:mechanical_cylinder) is our own work and not part of the above.\n")
print('ok')

# 1.12 atlas: the 256x16 lamp strip is not a valid animation -> 16 frames, models use full UVs
T2 = os.path.join(TEX, 'andesite_lamp.png')
if os.path.exists(T2):
    strip = Image.open(T2)
    for i in range(16): strip.crop((16 * i, 0, 16 * i + 16, 16)).save(os.path.join(TEX, 'andesite_lamp_%d.png' % i))
    os.remove(T2)
for i in range(16):
    mp = os.path.join(MOD, 'andesite_lamp_%d.json' % i); m = json.load(open(mp)); e = m['elements'][0]
    col = int(e['faces']['up']['uv'][0]) if e['faces']['up']['uv'][2] - e['faces']['up']['uv'][0] < 2 else int(m['textures']['lamp'].rsplit('_', 1)[1])
    m['textures']['lamp'] = 'create:block/linearbearing/andesite_lamp_%d' % col
    for f in e['faces'].values(): f['uv'] = [0, 0, 16, 16]
    json.dump(m, open(mp, 'w'), indent=1)
