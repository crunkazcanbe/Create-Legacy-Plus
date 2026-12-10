#!/usr/bin/env python3
"""Create look fixes (12-02): base Create blocks whose art came out too plain or off-model next to Create.

Our own art only: every texture here is drawn with PIL in this port's palette (andesite / brass taken from our own
andesite_casing.png / brass_casing.png colours, creative purple-magenta); model geometry is ours, laid out after what the
blocks look like in public screenshots (nothing copied or traced from Create's All-Rights-Reserved assets).

  creative_motor : andesite mounting plate (bolts, creative core window) + ribbed purple-magenta motor housing + collar
                   (the shaft is the TESR half shaft)
  fluid_pipe     : round-shaded copper pipe runs, a bolted coupling at every block centre, bolted flanges with an
                   open bore at the ends (a lone pipe reads as a pipe, not a pot); encased pipe opening gets the flange
  steam_engine   : bolted copper base, riveted copper cylinder with brass bands, valve chest + pressure gauge, brass
                   head with a gland; slim steel piston rod + brass crosshead, brass-eyed connecting rod, and two big
                   spoked crank wheels on the shaft that the TESR turns with the shaft
  crank wheels   : (12-02 wave 2) round flywheels built from geometry: a 16-sided light-steel rim (4 boxes at each of
                   0 / 22.5 / 45 / -22.5 degrees about the shaft), a 4-spoke cross, octagonal brass hub bosses, crank
                   pin with brass collars; steam_engine_wheel.png is a 32px radial face drawing (every rim segment
                   samples ring whatever angle it is turned to), steam_engine_wheel_rim.png the tread
  item_vault     : blue-grey iron plates with seams + rivet rows, brass riveted bands and iron corner trims inside the
                   CTM frame (joined vaults lose them where they meet), end face = brass-banded frame with corner
                   brackets and a lock wheel; the *_ctm.png sheets are rebuilt here with tools/gen_ctm.py's sheet()
  hose_pulley    : riveted copper casing (side plates with bearing boss, inset east plate for the shaft, top/bottom
                   plates, tie rods, open front/back); hose_coil = copper octagon flanges + a wound rubber hose drum
                   centred on the shaft; hose.png = ribbed rubber hose + copper nozzle (same layout rope/magnet read)
  chute          : grey iron tube with a riveted top collar, lower band, plate seam and dark shaded inner walls (window
                   variant: framed slot cut through both walls); chute_fat = wide riveted hopper + stepped taper + throat
  depot          : andesite casing base (recessed panel with a brass strip, rivets), raised rim and a rubber grip plate
  basin          : iron rim lip, andesite walls with trims, seam and rivets, base band, corner feet, shaded floor + drain
  (32x32 sheets here are 4 16x16 "blueprint" views - side / alt side / top / inner - that box uvs index by block
   coordinates, see quad() / remap())

Run from the repo root:  python3 tools/gen_create_look.py
"""
import json
import os
import random

from PIL import Image, ImageDraw
import sys as _sys
_sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from create_ported import is_ported as _ported   # skip files that now come from Create

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'create')
TEX = os.path.join(ROOT, 'textures')
MODELS = os.path.join(ROOT, 'models')

ANDESITE = [(53, 59, 57), (80, 83, 81), (104, 108, 104), (138, 144, 138), (176, 184, 176)]
BRASS = [(114, 71, 49), (158, 105, 71), (206, 160, 90), (247, 203, 108), (255, 235, 140)]
PURPLE = [(34, 18, 48), (58, 30, 82), (88, 46, 118), (124, 66, 160), (160, 98, 196)]
MAGENTA = [(150, 40, 140), (200, 70, 186), (236, 120, 226), (255, 186, 250)]


def c4(c, a=255):
    return (c[0], c[1], c[2], a)


def new(fill):
    img = Image.new('RGBA', (16, 16), c4(fill))
    return img, ImageDraw.Draw(img)


def noise(img, amount, seed):
    r = random.Random(seed)
    px = img.load()
    for y in range(16):
        for x in range(16):
            p = px[x, y]
            if p[3] == 0:
                continue
            k = r.randint(-amount, amount)
            px[x, y] = (max(0, min(255, p[0] + k)), max(0, min(255, p[1] + k)), max(0, min(255, p[2] + k)), p[3])


def bevel(d, x0, y0, x1, y1, light, dark):
    """1px raised edge: light top/left, dark bottom/right"""
    d.line((x0, y0, x1, y0), fill=c4(light))
    d.line((x0, y0, x0, y1), fill=c4(light))
    d.line((x0, y1, x1, y1), fill=c4(dark))
    d.line((x1, y0, x1, y1), fill=c4(dark))


def bolt(d, x, y):
    d.point((x, y), fill=c4(ANDESITE[4]))
    d.point((x + 1, y + 1), fill=c4(ANDESITE[0]))
    d.point((x + 1, y), fill=c4(ANDESITE[2]))
    d.point((x, y + 1), fill=c4(ANDESITE[2]))


# our old art that Create's ports replaced and nothing references any more
_OBSOLETE = {'block/vault/vault_wheel_1', 'block/vault/vault_wheel_2', 'block/vault/vault_wheel_3', 'block/vault/vault_front_item'}


def save(img, rel):
    if _ported(os.path.join(TEX, rel + '.png')) or rel in _OBSOLETE: return   # now Create's own art (tools/create_ported.py)
    path = os.path.join(TEX, rel + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def model(rel, obj):
    if _ported(os.path.join(MODELS, rel + '.json')): return
    path = os.path.join(MODELS, rel + '.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=1)
        f.write('\n')


# ------------------------------------------------------------------ creative motor
def tex_creative_motor():
    # mounting plate (back + rim seen around the housing): andesite casing frame, purple inset, magenta core window
    back, d = new(ANDESITE[2])
    bevel(d, 0, 0, 15, 15, ANDESITE[3], ANDESITE[0])
    bevel(d, 1, 1, 14, 14, ANDESITE[4], ANDESITE[1])
    d.rectangle((3, 3, 12, 12), fill=c4(PURPLE[1]))
    bevel(d, 3, 3, 12, 12, PURPLE[0], PURPLE[3])
    d.rectangle((6, 6, 9, 9), fill=c4(MAGENTA[1]))
    d.rectangle((7, 7, 8, 8), fill=c4(MAGENTA[3]))
    d.point((6, 6), fill=c4(MAGENTA[2])); d.point((9, 9), fill=c4(MAGENTA[0]))
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        bolt(d, x, y)
    noise(back, 3, 501)
    save(back, 'block/creative_motor_back')
    # housing side: purple plates, a lit magenta slot down the middle, rivet rows at both ends
    side, d = new(PURPLE[2])
    bevel(d, 0, 0, 15, 15, PURPLE[3], PURPLE[0])
    for y in (2, 13):
        d.line((1, y, 14, y), fill=c4(PURPLE[1]))
    d.rectangle((6, 3, 9, 12), fill=c4(PURPLE[0]))
    d.rectangle((7, 4, 8, 11), fill=c4(MAGENTA[1]))
    d.line((7, 4, 7, 11), fill=c4(MAGENTA[2]))
    d.point((7, 7), fill=c4(MAGENTA[3])); d.point((8, 8), fill=c4(MAGENTA[3]))
    for x in (2, 4, 11, 13):
        d.point((x, 1), fill=c4(PURPLE[4])); d.point((x, 14), fill=c4(PURPLE[4]))
    for y in range(4, 12, 2):
        d.point((3, y), fill=c4(PURPLE[3])); d.point((12, y), fill=c4(PURPLE[1]))
    noise(side, 3, 502)
    save(side, 'block/creative_motor_side')
    # front face: purple with a brass collar ring around the shaft hole
    front, d = new(PURPLE[2])
    bevel(d, 0, 0, 15, 15, PURPLE[3], PURPLE[0])
    d.ellipse((3, 3, 12, 12), fill=c4(BRASS[2]), outline=c4(BRASS[0]))
    d.ellipse((5, 5, 10, 10), fill=c4(ANDESITE[0]), outline=c4(BRASS[1]))
    d.point((4, 5), fill=c4(BRASS[4])); d.point((5, 4), fill=c4(BRASS[3]))
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        d.rectangle((x, y, x + 1, y + 1), fill=c4(MAGENTA[1]))
        d.point((x, y), fill=c4(MAGENTA[3]))
    noise(front, 3, 503)
    save(front, 'block/creative_motor_front')
    # cooling rib: andesite band with grooves
    rib, d = new(ANDESITE[2])
    for x in range(0, 16, 2):
        d.line((x, 0, x, 15), fill=c4(ANDESITE[1]))
    d.line((0, 0, 15, 0), fill=c4(ANDESITE[4]))
    d.line((0, 15, 15, 15), fill=c4(ANDESITE[0]))
    noise(rib, 3, 504)
    save(rib, 'block/creative_motor_rib')


def box(fr, to, tex, side=None, front=None, back=None):
    """cube with uvs taken from its own extents (front = north, back = south)"""
    x0, y0, z0 = fr
    x1, y1, z1 = to
    f = {
        'north': {'uv': [16 - x1, 16 - y1, 16 - x0, 16 - y0], 'texture': front or tex},
        'south': {'uv': [x0, 16 - y1, x1, 16 - y0], 'texture': back or tex},
        'east': {'uv': [16 - z1, 16 - y1, 16 - z0, 16 - y0], 'texture': side or tex},
        'west': {'uv': [z0, 16 - y1, z1, 16 - y0], 'texture': side or tex},
        'up': {'uv': [x0, z0, x1, z1], 'texture': side or tex},
        'down': {'uv': [x0, 16 - z1, x1, 16 - z0], 'texture': side or tex},
    }
    return {'from': list(fr), 'to': list(to), 'faces': f}


def gen_creative_motor():
    t = {'particle': 'create:block/creative_motor_side', 'back': 'create:block/creative_motor_back',
         'side': 'create:block/creative_motor_side', 'front': 'create:block/creative_motor_front',
         'rib': 'create:block/creative_motor_rib', 'casing': 'create:block/andesite_casing'}
    housing = box([2, 2, 4], [14, 14, 12], '#side', front='#front')
    # the housing side texture runs along the shaft: rotate the up/down/east/west faces so the lit slot runs lengthwise
    for k in ('east', 'west'):
        housing['faces'][k] = {'uv': [4, 2, 12, 14], 'rotation': 90, 'texture': '#side'}
    for k in ('up', 'down'):
        housing['faces'][k] = {'uv': [2, 4, 14, 12], 'texture': '#side'}
    els = [
        box([0, 0, 12], [16, 16, 16], '#casing', back='#back', front='#back'),       # mounting plate
        housing,                                                                       # motor housing
        box([1.5, 1.5, 5], [14.5, 14.5, 6.5], '#rib'),                                # cooling ribs
        box([1.5, 1.5, 8.5], [14.5, 14.5, 10], '#rib'),
        box([4, 4, 3], [12, 12, 4], '#front'),                                        # front collar (the shaft shows in front of it)
    ]
    for x, y in ((0.5, 0.5), (13.5, 0.5), (0.5, 13.5), (13.5, 13.5)):                 # corner bolts on the plate
        els.append(box([x, y, 11], [x + 2, y + 2, 12], '#rib'))
    for e in els:
        if 'faces' in e:
            for fc in e['faces'].values():
                fc['uv'] = [max(0, min(16, v)) for v in fc['uv']]
    model('block/creative_motor', {'parent': 'block/block', 'textures': t, 'elements': els, 'display': {
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
        'thirdperson_lefthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
        'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.4, 0.4, 0.4]},
        'firstperson_lefthand': {'rotation': [0, -135, 0], 'scale': [0.4, 0.4, 0.4]},
        'ground': {'translation': [0, 3, 0], 'scale': [0.25, 0.25, 0.25]},
        'gui': {'rotation': [30, -135, 0], 'scale': [0.625, 0.625, 0.625]},
        'fixed': {'scale': [0.5, 0.5, 0.5]}}})


COPPER = [(61, 22, 30), (91, 41, 36), (144, 73, 49), (167, 90, 64), (194, 107, 76), (214, 123, 91), (227, 130, 108),
          (246, 172, 140)]
STEEL = [(30, 32, 36), (52, 55, 60), (78, 82, 88), (112, 117, 124), (156, 162, 170)]


def box2(fr, to, faces, skip=()):
    """cube whose faces take uvs from its own extents; faces = {'side': tex, 'up': tex, ...} (missing -> 'side')"""
    x0, y0, z0 = fr
    x1, y1, z1 = to
    uv = {'north': [16 - x1, 16 - y1, 16 - x0, 16 - y0], 'south': [x0, 16 - y1, x1, 16 - y0],
          'east': [16 - z1, 16 - y1, 16 - z0, 16 - y0], 'west': [z0, 16 - y1, z1, 16 - y0],
          'up': [x0, z0, x1, z1], 'down': [x0, 16 - z1, x1, 16 - z0]}
    f = {}
    for k, u in uv.items():
        if k in skip:
            continue
        # keep uvs inside the 0..16 texture (parts that stick out of the block wrap their pattern)
        u = [v % 16 if (v < 0 or v > 16) else v for v in u]
        if u[0] > u[2]: u[0], u[2] = u[2], u[0]
        if u[1] > u[3]: u[1], u[3] = u[3], u[1]
        if u[2] - u[0] <= 0: u[2] = u[0] + 1
        if u[3] - u[1] <= 0: u[3] = u[1] + 1
        f[k] = {'uv': [round(v, 3) for v in u], 'texture': faces.get(k, faces.get('side'))}
    return {'from': list(fr), 'to': list(to), 'faces': f}


# ------------------------------------------------------------------ fluid pipe
def tex_fluid_pipe():
    # pipe wall, axis along u: rows 4..11 are the round shading of the 8px pipe (light top, dark underside)
    shade = [COPPER[2], COPPER[6], COPPER[7], COPPER[6], COPPER[5], COPPER[4], COPPER[3], COPPER[2]]
    body, d = new(COPPER[4])
    for y in range(16):
        d.line((0, y, 15, y), fill=c4(shade[(y - 4) % 8]))
    for x in (0, 15):                        # a faint weld seam where two pipe blocks meet
        d.line((x, 0, x, 15), fill=c4(COPPER[3]))
    noise(body, 4, 601)
    save(body, 'block/fluid_pipe_body_u')
    save(body.transpose(Image.Transpose.TRANSPOSE), 'block/fluid_pipe_body_v')
    # coupling at the block centre: a raised band with a bolt on every face
    joint, d = new(COPPER[4])
    d.rectangle((3, 3, 12, 12), fill=c4(COPPER[5]))
    bevel(d, 3, 3, 12, 12, COPPER[7], COPPER[2])
    bevel(d, 4, 4, 11, 11, COPPER[6], COPPER[3])
    d.rectangle((7, 7, 8, 8), fill=c4(COPPER[2]))
    d.point((7, 7), fill=c4(COPPER[7]))
    noise(joint, 3, 602)
    save(joint, 'block/fluid_pipe_joint')
    # flange face: square plate, a bolt in each corner, the pipe's lip and the open bore
    fl, d = new(COPPER[4])
    d.rectangle((2, 2, 13, 13), fill=c4(COPPER[5]))
    bevel(d, 2, 2, 13, 13, COPPER[7], COPPER[2])
    d.ellipse((4, 4, 11, 11), fill=c4(COPPER[6]), outline=c4(COPPER[3]))
    d.ellipse((5, 5, 10, 10), fill=c4(COPPER[1]))
    d.rectangle((6, 6, 9, 9), fill=c4(COPPER[0]))
    d.point((6, 6), fill=c4(COPPER[1]))
    for x, y in ((3, 3), (11, 3), (3, 11), (11, 11)):
        d.point((x, y), fill=c4(COPPER[7])); d.point((x + 1, y + 1), fill=c4(COPPER[1]))
        d.point((x + 1, y), fill=c4(COPPER[3])); d.point((x, y + 1), fill=c4(COPPER[3]))
    noise(fl, 3, 603)
    save(fl, 'block/fluid_pipe_flange')
    edge, d = new(COPPER[3])
    for x in range(16):
        d.point((x, 0), fill=c4(COPPER[6]))
    for y in range(1, 16, 3):
        d.line((0, y, 15, y), fill=c4(COPPER[4]))
    noise(edge, 3, 604)
    save(edge, 'block/fluid_pipe_flange_edge')
    # encased pipe opening: our copper casing frame around a bolted flange with the open bore
    try:
        base = Image.open(os.path.join(TEX, 'block', 'casing', 'casing_copper.png')).convert('RGBA')
    except OSError:
        base = Image.new('RGBA', (16, 16), c4(COPPER[4]))
    base.paste(fl.crop((2, 2, 14, 14)), (2, 2))
    save(base, 'block/fluid/encased_fluid_pipe_open')


DIRS = {   # model -> block frame for a part built pointing north (towards z = 0)
    'north': lambda x, y, z: (x, y, z), 'south': lambda x, y, z: (16 - x, y, 16 - z),
    'east': lambda x, y, z: (16 - z, y, x), 'west': lambda x, y, z: (z, y, 16 - x),
    'up': lambda x, y, z: (x, 16 - z, y), 'down': lambda x, y, z: (x, z, 16 - y),
}
AXIS = {'north': 'z', 'south': 'z', 'east': 'x', 'west': 'x', 'up': 'y', 'down': 'y'}
FACE_U = {'north': 'x', 'south': 'x', 'east': 'z', 'west': 'z', 'up': 'x', 'down': 'x'}
FACE_N = {'north': 'z', 'south': 'z', 'east': 'x', 'west': 'x', 'up': 'y', 'down': 'y'}


def rot_box(d, fr, to):
    a, b = DIRS[d](*fr), DIRS[d](*to)
    return [min(a[i], b[i]) for i in range(3)], [max(a[i], b[i]) for i in range(3)]


def pipe_part(d, fr, to, end_tex, side_tex_u='#u', side_tex_v='#v', skip_ends=True):
    """a box along the pipe axis of direction d: side faces get the wall texture running along the axis"""
    lo, hi = rot_box(d, fr, to)
    ax = AXIS[d]
    faces, skip = {}, []
    for k in ('north', 'south', 'east', 'west', 'up', 'down'):
        if FACE_N[k] == ax:
            if end_tex is None: skip.append(k)
            else: faces[k] = end_tex
        else:
            faces[k] = side_tex_u if FACE_U[k] == ax else side_tex_v
    return box2(lo, hi, faces, skip)


def gen_fluid_pipe():
    t = {'u': 'create:block/fluid_pipe_body_u', 'v': 'create:block/fluid_pipe_body_v',
         'j': 'create:block/fluid_pipe_joint', 'f': 'create:block/fluid_pipe_flange',
         'e': 'create:block/fluid_pipe_flange_edge', 'particle': 'create:block/fluid_pipe_body_u'}
    model('block/fluid_pipe/centre', {'textures': t, 'elements': [box2([3.5, 3.5, 3.5], [12.5, 12.5, 12.5], {'side': '#j'})]})
    for d in DIRS:
        # half pipe to the block centre: two of them make one clean straight run (the centre coupling only shows at bends/tees)
        model('block/fluid_pipe/connection/' + d, {'textures': t, 'elements': [pipe_part(d, [4, 4, 0], [12, 12, 8], None)]})
        model('block/fluid_pipe/rim/' + d, {'textures': t, 'elements': [
            pipe_part(d, [2.5, 2.5, 0], [13.5, 13.5, 1.5], '#f', '#e', '#e'),
            pipe_part(d, [3.5, 3.5, 1.5], [12.5, 12.5, 2], None, '#j', '#j')]})       # weld collar behind the flange
    # item: a short straight run with both flanges
    els = [pipe_part('north', [4, 4, 2], [12, 12, 14], None)]
    for d in ('north', 'south'):
        els.append(pipe_part(d, [2.5, 2.5, 0], [13.5, 13.5, 1.5], '#f', '#e', '#e'))
        els.append(pipe_part(d, [3.5, 3.5, 1.5], [12.5, 12.5, 2], None, '#j', '#j'))
    model('block/fluid_pipe/item', {'parent': 'block/block', 'textures': t, 'elements': els,
                                    'display': {'fixed': {'rotation': [0, 90, 0], 'scale': [0.5, 0.5, 0.5]}}})


# ------------------------------------------------------------------ steam engine
def tex_steam_engine():
    side, d = new(COPPER[4])                                   # riveted cylinder plates
    for x in (0, 8):
        d.line((x, 0, x, 15), fill=c4(COPPER[2]))
        d.line((x + 1, 0, x + 1, 15), fill=c4(COPPER[6]))
    for x in (3, 4, 11, 12):
        d.line((x, 0, x, 15), fill=c4(COPPER[5]))
    for y in (2, 6, 10, 14):
        d.point((2, y), fill=c4(COPPER[7])); d.point((10, y), fill=c4(COPPER[7]))
        d.point((2, y + 1), fill=c4(COPPER[2])); d.point((10, y + 1), fill=c4(COPPER[2]))
    noise(side, 4, 701)
    save(side, 'block/steam_engine_cylinder')
    top, d = new(COPPER[4])
    bevel(d, 0, 0, 15, 15, COPPER[6], COPPER[2])
    d.ellipse((3, 3, 12, 12), outline=c4(COPPER[3]))
    noise(top, 3, 702)
    save(top, 'block/steam_engine_cylinder_top')
    base, d = new(COPPER[3])                                    # bolted base plate
    bevel(d, 1, 1, 14, 14, COPPER[6], COPPER[1])
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12), (7, 2), (7, 12), (2, 7), (12, 7)):
        bolt(d, x, y)
    noise(base, 3, 703)
    save(base, 'block/steam_engine_base')
    br, d = new(BRASS[2])                                       # brass bands / head / valve chest
    for y in range(16):
        d.point((0, y), fill=c4(BRASS[3]))
    d.line((0, 0, 15, 0), fill=c4(BRASS[4]))
    d.line((0, 15, 15, 15), fill=c4(BRASS[1]))
    for x in range(2, 16, 4):
        d.point((x, 7), fill=c4(BRASS[4])); d.point((x, 8), fill=c4(BRASS[0]))
    noise(br, 4, 704)
    save(br, 'block/steam_engine_brass')
    st, d = new(STEEL[3])                                       # polished steel rod
    for x in range(16):
        d.line((x, 0, x, 15), fill=c4(STEEL[[2, 4, 4, 3, 3, 2, 1, 1][x % 8]]))
    noise(st, 3, 705)
    save(st, 'block/steam_engine_steel')
    g, d = new(BRASS[1])                                        # pressure gauge
    d.ellipse((3, 3, 12, 12), fill=c4((236, 230, 210)), outline=c4(BRASS[3]))
    d.line((7, 8, 10, 5), fill=c4((150, 30, 30)))
    for x, y in ((5, 6), (7, 4), (10, 6)):
        d.point((x, y), fill=c4(STEEL[1]))
    save(g, 'block/steam_engine_gauge')
    # (crank wheel textures: tex_crank_wheel)


def gen_steam_engine():
    t = {'side': 'create:block/steam_engine_cylinder', 'top': 'create:block/steam_engine_cylinder_top',
         'base': 'create:block/steam_engine_base', 'brass': 'create:block/steam_engine_brass',
         'steel': 'create:block/steam_engine_steel', 'gauge': 'create:block/steam_engine_gauge',
         'particle': 'create:block/steam_engine_cylinder'}
    body = [
        box2([1, 0, 1], [15, 2, 15], {'side': '#brass', 'up': '#base', 'down': '#base'}),
        box2([3, 2, 3], [13, 14, 13], {'side': '#side', 'up': '#top', 'down': '#top'}),
        box2([2.5, 4, 2.5], [13.5, 5, 13.5], {'side': '#brass'}),
        box2([2.5, 11, 2.5], [13.5, 12, 13.5], {'side': '#brass'}),
        box2([4, 14, 4], [12, 15.5, 12], {'side': '#brass'}),                        # cylinder head
        box2([6, 15.5, 6], [10, 16, 10], {'side': '#steel'}),                         # gland the rod comes out of
        box2([13, 5.5, 5], [15, 10.5, 11], {'side': '#brass'}),                       # valve chest
        box2([13.5, 2, 7], [14.5, 5.5, 9], {'side': '#steel'}),                       # steam feed pipe
        box2([2, 6.5, 6], [3, 10.5, 10], {'side': '#brass', 'west': '#gauge'}),       # pressure gauge
    ]
    model('block/steam_engine/block', {'parent': 'block/block', 'textures': t, 'elements': body})
    rod = [box2([6.5, 3, 6.5], [9.5, 15, 9.5], {'side': '#steel'}),
           box2([5, 15, 5], [11, 18, 11], {'side': '#brass'}),                        # crosshead
           box2([5, 18, 6], [6, 22, 10], {'side': '#brass'}),                         # fork cheeks round the rod eye
           box2([10, 18, 6], [11, 22, 10], {'side': '#brass'})]
    model('block/steam_engine/piston', {'textures': t, 'elements': rod})
    model('block/steam_engine/linkage', {'textures': t, 'elements': [
        box2([6, 2, 6], [10, 6, 10], {'side': '#brass'}),                             # small end eye (on the crosshead pin)
        box2([6.75, 6, 6.75], [9.25, 16, 9.25], {'side': '#steel'}),                  # connecting rod
        box2([6, 16, 5.5], [10, 20, 10.5], {'side': '#brass'})]})                     # big end on the crank pin
    # (crank wheels on the shaft: gen_crank_wheels)
    item = body + rod
    model('block/steam_engine/item', {'parent': 'block/block', 'textures': t, 'elements': item, 'display': {
        'gui': {'rotation': [30, 225, 0], 'translation': [0, -2, 0], 'scale': [0.5, 0.5, 0.5]},
        'ground': {'translation': [0, 3, 0], 'scale': [0.25, 0.25, 0.25]},
        'fixed': {'scale': [0.5, 0.5, 0.5]},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.3, 0.3, 0.3]},
        'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.3, 0.3, 0.3]},
        'firstperson_lefthand': {'rotation': [0, 225, 0], 'scale': [0.3, 0.3, 0.3]}}})


# ================================================================== 12-02 wave 2: crank wheels, vault, hose pulley,
# chute (+ fat chute), depot, basin
IRON = [(34, 38, 50), (52, 58, 74), (72, 80, 100), (96, 106, 130), (132, 142, 166), (182, 190, 208)]
GREY = [(44, 46, 52), (70, 73, 80), (100, 104, 112), (136, 141, 150), (176, 181, 190), (214, 218, 224)]
RUBBER = [(26, 26, 30), (38, 38, 44), (52, 52, 58), (70, 70, 78), (92, 92, 100)]
WHEEL = [(64, 69, 77), (92, 98, 108), (124, 131, 142), (158, 165, 175), (196, 202, 210), (228, 232, 238)]
BLOCK_DISPLAY = {
    'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
    'thirdperson_lefthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
    'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.4, 0.4, 0.4]},
    'firstperson_lefthand': {'rotation': [0, -135, 0], 'scale': [0.4, 0.4, 0.4]},
    'ground': {'translation': [0, 3, 0], 'scale': [0.25, 0.25, 0.25]},
    'gui': {'rotation': [30, -135, 0], 'scale': [0.625, 0.625, 0.625]},
    'fixed': {'scale': [0.5, 0.5, 0.5]}}


def rivet(d, x, y, pal):
    """1px rivet head with a highlight above-left and a shadow below-right"""
    d.point((x, y), fill=c4(pal[-1]))
    d.point((x + 1, y + 1), fill=c4(pal[1]))
    d.point((x + 1, y), fill=c4(pal[2])); d.point((x, y + 1), fill=c4(pal[2]))


def atlas(quads):
    """4 16x16 views -> one 32x32 sheet (quadrant k at (k % 2, k // 2))"""
    out = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    for k, q in enumerate(quads):
        out.paste(q, ((k % 2) * 16, (k // 2) * 16))
    return out


def quad(el, faces):
    """map the faces of a box2 element into atlas quadrants: faces = {face: quadrant}; uvs keep their block-space
    layout (the 16x16 view drawn in that quadrant is a 'blueprint' of the whole block side / top)"""
    for k, f in list(el['faces'].items()):
        q = faces.get(k, faces.get('side'))
        if q is None:
            continue
        ox, oy = (q % 2) * 8, (q // 2) * 8
        u = f['uv']
        f['uv'] = [round(ox + u[0] / 2, 3), round(oy + u[1] / 2, 3), round(ox + u[2] / 2, 3), round(oy + u[3] / 2, 3)]
    return el


def ring(lo, hi, ilo, ihi, y0, y1, out, inn, up=None, down=None, skip=()):
    """square tube: 4 boxes, outer faces `out`, faces looking into the hole `inn`"""
    up = up or out
    down = down or out
    n = box2([lo, y0, lo], [hi, y1, ilo], {'side': out, 'south': inn, 'up': up, 'down': down}, skip)
    s = box2([lo, y0, ihi], [hi, y1, hi], {'side': out, 'north': inn, 'up': up, 'down': down}, skip)
    w = box2([lo, y0, ilo], [ilo, y1, ihi], {'side': out, 'east': inn, 'up': up, 'down': down},
             tuple(skip) + ('north', 'south'))
    e = box2([ihi, y0, ilo], [hi, y1, ihi], {'side': out, 'west': inn, 'up': up, 'down': down},
             tuple(skip) + ('north', 'south'))
    return [n, s, w, e]


def rot(el, angle, axis, origin):
    if angle:
        el['rotation'] = {'angle': angle, 'axis': axis, 'origin': list(origin)}
    return el


def octagon_x(x0, x1, r, faces, skip=()):
    """regular octagon prism along x (centre y 8 z 8, corner radius r): 2 crossed boxes + the same pair turned 45"""
    a, b = round(r * 0.9239, 3), round(r * 0.3827, 3)
    els = []
    for ang in (0, 45):
        els.append(rot(box2([x0, 8 - b, 8 - a], [x1, 8 + b, 8 + a], faces, skip), ang, 'x', [x0, 8, 8]))
        els.append(rot(box2([x0, 8 - a, 8 - b], [x1, 8 + a, 8 + b], faces, skip), ang, 'x', [x0, 8, 8]))
    return els


# ------------------------------------------------------------------ steam engine crank wheels
def tex_crank_wheel():
    """32x32 face view of the wheel (drawn radially, so every rim segment - whatever angle the model turns it to -
    samples ring): light steel rim with an outer highlight and inner shadow, 4 spokes with a lit ridge, hub ring"""
    w = Image.new('RGBA', (32, 32), c4(WHEEL[1]))
    px = w.load()
    r = random.Random(711)
    for y in range(32):
        for x in range(32):
            dx, dy = (x + 0.5) / 2 - 8, (y + 0.5) / 2 - 8
            rr = (dx * dx + dy * dy) ** 0.5
            if rr >= 7.3: c = WHEEL[5] if dy < 0 else WHEEL[4]          # outer bevel (lit from above)
            elif rr >= 6.9: c = WHEEL[4]
            elif rr >= 6.6: c = WHEEL[3]
            elif rr >= 6.25: c = WHEEL[1]                                 # inner shadow line
            else: c = WHEEL[0]
            # spokes along the centre lines: lit ridge down the middle
            if rr < 6.6 and (abs(dx) < 1 or abs(dy) < 1):
                a = abs(dx) if abs(dx) < 1 else abs(dy)
                c = WHEEL[4] if a < 0.5 else WHEEL[2]
            if rr < 2.6:
                c = WHEEL[3] if rr > 2.1 else WHEEL[2]
            k = r.randint(-4, 4)
            px[x, y] = (max(0, min(255, c[0] + k)), max(0, min(255, c[1] + k)), max(0, min(255, c[2] + k)), 255)
    save(w, 'block/steam_engine_wheel')
    rim, d = new(WHEEL[3])                                                 # tread / spoke edges
    for y in range(0, 16, 4):
        d.line((0, y, 15, y), fill=c4(WHEEL[4]))
    for x in range(0, 16, 4):
        d.point((x, 2), fill=c4(WHEEL[2]))
    noise(rim, 4, 712)
    save(rim, 'block/steam_engine_wheel_rim')


def crank_wheel(x0, x1):
    """16-sided rim (4 boxes per allowed angle 0/22.5/45/-22.5), a 4-spoke cross and a brass hub boss"""
    els = []
    ri, ro, half = 6.25, 7.75, 1.55          # inner / outer radius, half chord length (2 * 7.75 * tan 11.25)
    faces = {'side': '#rim', 'east': '#wheel', 'west': '#wheel'}
    for a in (0, 22.5, 45, -22.5):
        for b in ([[x0, 8 + ri, 8 - half], [x1, 8 + ro, 8 + half]], [[x0, 8 - ro, 8 - half], [x1, 8 - ri, 8 + half]],
                  [[x0, 8 - half, 8 + ri], [x1, 8 + half, 8 + ro]], [[x0, 8 - half, 8 - ro], [x1, 8 + half, 8 - ri]]):
            els.append(rot(box2(b[0], b[1], faces), a, 'x', [x0, 8, 8]))
    sx0, sx1 = x0 + 0.25, x1 - 0.25                                       # spokes sit just inside the rim faces
    els.append(box2([sx0, 8 - ri - 0.2, 7], [sx1, 8 + ri + 0.2, 9], faces))
    els.append(box2([sx0, 7, 8 - ri - 0.2], [sx1, 9, 8 + ri + 0.2], faces))
    els += octagon_x(x0 - 0.5, x1 + 0.5, 2.8, {'side': '#brass'})        # brass hub boss
    return els


def gen_crank_wheels():
    t = {'brass': 'create:block/steam_engine_brass', 'steel': 'create:block/steam_engine_steel',
         'wheel': 'create:block/steam_engine_wheel', 'rim': 'create:block/steam_engine_wheel_rim',
         'particle': 'create:block/steam_engine_steel'}
    els = crank_wheel(2.5, 4) + crank_wheel(12, 13.5)
    els.append(box2([4, 1, 7], [12, 3, 9], {'side': '#steel'}))                        # crank pin
    for x0 in (4, 11):                                                                  # pin collars against the webs
        els.append(box2([x0, 0.5, 6.5], [x0 + 1, 3.5, 9.5], {'side': '#brass'}))
    els.append(box2([1.5, 6.5, 6.5], [14.5, 9.5, 9.5], {'side': '#brass'}))           # hub sleeve round the shaft
    model('block/steam_engine/shaft_connector', {'textures': t, 'elements': els})


# ------------------------------------------------------------------ item vault
def tex_vault():
    # side: blue-grey iron plates (seams + rivet rows inside), brass riveted bands in the 2px CTM frame rows
    # (top/bottom) and dark corner trims in the frame columns, so joined vaults lose them where they meet
    side, d = new(IRON[2])
    for x in (5, 10):
        d.line((x, 2, x, 13), fill=c4(IRON[0]))
        d.line((x + 1, 2, x + 1, 13), fill=c4(IRON[3]))
    for x in (3, 8, 12):
        rivet(d, x, 3, IRON); rivet(d, x, 11, IRON)
    for y in (0, 14):
        d.line((2, y, 13, y), fill=c4(BRASS[3] if y == 0 else BRASS[2]))
        d.line((2, y + 1, 13, y + 1), fill=c4(BRASS[1] if y == 0 else BRASS[0]))
        for x in (3, 7, 11):
            d.point((x, y), fill=c4(BRASS[4])); d.point((x + 1, y + 1), fill=c4(BRASS[0]))
    # corner trims run the full height (corners included, so a joined seam shows a riveted joint, not a brass stub)
    for x in (0, 1, 14, 15):
        for y in range(16):
            d.point((x, y), fill=c4(IRON[1] if x in (0, 15) else IRON[3] if x == 1 else IRON[0]))
    for x, y in ((0, 0), (14, 0), (0, 14), (14, 14)):
        rivet(d, x, y, IRON)
    noise(side, 3, 801)
    save(side, 'block/vault/vault_side_small')
    # front: 3px brass band frame with rivets + iron corner brackets; a lock wheel (steel ring, 4 handles, brass hub)
    fr, d = new(IRON[2])
    d.rectangle((0, 0, 15, 15), fill=c4(BRASS[2]))
    d.rectangle((3, 3, 12, 12), fill=c4(IRON[2]))
    bevel(d, 0, 0, 15, 15, BRASS[4], BRASS[0])
    bevel(d, 2, 2, 13, 13, BRASS[1], BRASS[3])
    for k in (4, 7, 11):
        d.point((k, 1), fill=c4(BRASS[4])); d.point((k, 14), fill=c4(BRASS[3]))
        d.point((1, k), fill=c4(BRASS[4])); d.point((14, k), fill=c4(BRASS[3]))
    for cx, cy in ((0, 0), (13, 0), (0, 13), (13, 13)):
        d.rectangle((cx, cy, cx + 2, cy + 2), fill=c4(IRON[1]))
        d.point((cx + 1, cy + 1), fill=c4(IRON[5]))
    noise(fr, 3, 802)
    save(fr, 'block/vault/vault_front_small')           # plain frame: the CTM end face of every vault block
    item = fr.copy()
    item.alpha_composite(vault_wheel(1))
    save(item, 'block/vault/vault_front_item')          # inventory icon keeps the wheel
    for n in (1, 2, 3):                                 # TESRItemVault: one wheel per end, sized to the vault
        save(vault_wheel(n), 'block/vault/vault_wheel_%d' % n)
    # connected-texture sheets from the new base art, same settings as tools/gen_ctm.py (clamp 2 / clamp 3)
    import gen_ctm
    for name, w in (('vault/vault_side_small', 2), ('vault/vault_front_small', 3)):
        base = Image.open(os.path.join(TEX, 'block', name + '.png')).convert('RGBA')
        if not _ported(os.path.join(TEX, 'block', name + '_ctm.png')):
            gen_ctm.sheet(base, w, 'clamp').save(os.path.join(TEX, 'block', name + '_ctm.png'))


def vault_wheel(n):
    """lock wheel overlay for an n x n vault end (16n px, transparent outside): dark disc, steel rim lit top-left,
    4 steel spokes, brass hub and brass handle knobs on the rim; n = 1 is the old 16px wheel"""
    S = 16 * n
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    px = img.load()
    c = S / 2 - 0.5
    R = S / 2 - (4, 5, 6)[n - 1]                 # outer rim radius
    t = (1.2, 2.0, 2.8)[n - 1]                   # rim thickness
    sw = n                                       # half spoke width (px)
    hub = (1.0, 2.6, 3.6)[n - 1]
    import math
    for y in range(S):
        for x in range(S):
            dx, dy = x - c, y - c
            r = math.hypot(dx, dy)
            if r > R + 0.35:
                continue
            col = IRON[1]                                            # inner disc
            if r > R - t:                                            # rim, lit from the top-left
                a = math.atan2(dy, dx)
                lit = -math.cos(a + math.pi / 4)
                col = GREY[5] if lit > 0.45 else GREY[2] if lit < -0.45 else GREY[4]
            elif abs(dx) < sw or abs(dy) < sw:                       # spokes
                col = GREY[4] if (dx < 0 or dy < 0) and not (dx > 0 or dy > 0) else GREY[3] if (dx <= 0 and dy <= 0) else GREY[2]
                if abs(dx) < sw and abs(dy) < sw:
                    col = GREY[4]
            if max(abs(dx), abs(dy)) < hub:                          # brass hub
                col = BRASS[4] if dx + dy < -hub * 0.6 else BRASS[0] if dx + dy > hub * 0.6 else BRASS[2]
            px[x, y] = c4(col)
    k = max(1, n)                                                    # handle knobs where the spokes meet the rim
    for ex, ey in ((c, c - R + t / 2), (c, c + R - t / 2), (c - R + t / 2, c), (c + R - t / 2, c)):
        for yy in range(int(round(ey - k / 2)), int(round(ey - k / 2)) + k):
            for xx in range(int(round(ex - k / 2)), int(round(ex - k / 2)) + k):
                if 0 <= xx < S and 0 <= yy < S:
                    px[xx, yy] = c4(BRASS[3] if (xx + yy) % 2 == 0 or n == 1 else BRASS[2])
    return img


# ------------------------------------------------------------------ hose pulley
def tex_hose_pulley():
    cp = COPPER
    # Q0 side plate (west / east face): bolted copper casing plate with a bearing boss in the middle
    sp, d = new(cp[4])
    bevel(d, 0, 0, 15, 15, cp[6], cp[1])
    bevel(d, 1, 1, 14, 14, cp[5], cp[2])
    d.ellipse((3, 3, 12, 12), fill=c4(cp[3]), outline=c4(cp[2]))
    d.ellipse((5, 5, 10, 10), fill=c4(cp[5]), outline=c4(cp[6]))
    d.rectangle((6, 6, 9, 9), fill=c4(STEEL[2]))
    d.point((6, 6), fill=c4(STEEL[4])); d.point((9, 9), fill=c4(STEEL[0]))
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        rivet(d, x, y, cp)
    noise(sp, 3, 901)
    # Q1 front / back elevation: frame edges (the middle is open: the drum shows through)
    fe, d = new(cp[4])
    d.rectangle((0, 0, 15, 1), fill=c4(cp[5])); d.line((0, 0, 15, 0), fill=c4(cp[7]))
    d.rectangle((0, 14, 15, 15), fill=c4(cp[3])); d.line((0, 15, 15, 15), fill=c4(cp[1]))
    d.rectangle((2, 2, 13, 13), fill=c4(cp[2]))
    for x in (3, 7, 12):
        d.point((x, 1), fill=c4(cp[7])); d.point((x, 14), fill=c4(cp[6]))
    for y in range(2, 14):
        d.point((0, y), fill=c4(cp[6])); d.point((15, y), fill=c4(cp[2]))
    noise(fe, 3, 902)
    # Q2 top view: riveted top plate with a seam across the middle
    tp, d = new(cp[4])
    bevel(d, 0, 0, 15, 15, cp[6], cp[2])
    d.line((2, 7, 13, 7), fill=c4(cp[2])); d.line((2, 8, 13, 8), fill=c4(cp[6]))
    for x in (3, 7, 11):
        rivet(d, x, 3, cp); rivet(d, x, 11, cp)
    for x, y in ((0, 0), (14, 0), (0, 14), (14, 14)):
        d.rectangle((x, y, x + 1, y + 1), fill=c4(cp[3]))
    noise(tp, 3, 903)
    # Q3 bottom view: plate with the hose outlet (flanged hole)
    bt, d = new(cp[3])
    bevel(d, 0, 0, 15, 15, cp[5], cp[1])
    d.ellipse((4, 4, 11, 11), fill=c4(cp[5]), outline=c4(cp[6]))
    d.ellipse((6, 6, 9, 9), fill=c4(cp[0]))
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        rivet(d, x, y, cp)
    noise(bt, 3, 904)
    save(atlas([sp, fe, tp, bt]), 'block/hose_pulley')
    # coil: Q0 wound rubber hose (one 2px turn per ring, lit top edge), Q1 drum flange face, Q2 flange edge
    hw, d = new(RUBBER[2])
    for x in range(16):                                                # 3px turns: lit crown, body, groove
        c = [RUBBER[4], RUBBER[3], RUBBER[1]][x % 3]
        d.line((x, 0, x, 15), fill=c4(c))
    for x in range(0, 16, 3):                                          # copper stripe printed along the hose
        d.point((x, 7), fill=c4(cp[5])); d.point((x + 1, 7), fill=c4(cp[3]))
    noise(hw, 3, 905)
    fl, d = new(cp[4])
    d.ellipse((0, 0, 15, 15), fill=c4(cp[4]), outline=c4(cp[6]))
    d.ellipse((2, 2, 13, 13), fill=c4(cp[3]), outline=c4(cp[5]))
    d.ellipse((5, 5, 10, 10), fill=c4(cp[5]), outline=c4(cp[2]))
    d.rectangle((7, 7, 8, 8), fill=c4(STEEL[2]))
    for x, y in ((7, 2), (2, 7), (12, 8), (8, 12), (4, 4), (11, 4), (4, 11), (11, 11)):
        d.point((x, y), fill=c4(cp[7]))
    noise(fl, 3, 906)
    fe2, d = new(cp[5])
    for y in range(0, 16, 3):
        d.line((0, y, 15, y), fill=c4(cp[6]))
    noise(fe2, 3, 907)
    save(atlas([hw, fl, fe2, fe2]), 'block/hose_pulley_coil')
    # hose (rope strip cols 12..15) + the copper nozzle on its end, laid out where rope.json / pulley_magnet.json read
    h = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(h)
    for x, c in zip(range(12, 16), (RUBBER[1], RUBBER[4], RUBBER[3], RUBBER[0])):
        d.line((x, 0, x, 15), fill=c4(c))
    for y in range(1, 16, 3):                                          # ribs
        d.line((12, y, 15, y), fill=c4(RUBBER[0]))
        d.point((13, y - 1), fill=c4((120, 120, 128)))
    d.rectangle((0, 2, 6, 8), fill=c4(cp[3])); bevel(d, 0, 2, 6, 8, cp[6], cp[1])     # nozzle underside
    d.rectangle((2, 4, 4, 6), fill=c4(cp[1])); d.point((3, 5), fill=c4(cp[0]))
    d.rectangle((0, 9, 6, 15), fill=c4(cp[4])); bevel(d, 0, 9, 6, 15, cp[6], cp[2])   # nozzle top
    d.rectangle((2, 11, 4, 13), fill=c4(RUBBER[1]))
    d.rectangle((7, 9, 9, 15), fill=c4(cp[4]))                                          # nozzle sides (rotated 90)
    d.line((7, 9, 7, 15), fill=c4(cp[6])); d.line((9, 9, 9, 15), fill=c4(cp[2]))
    for y in (10, 12, 14):
        d.point((8, y), fill=c4(cp[7]))
    d.rectangle((7, 2, 8, 6), fill=c4(BRASS[2])); d.line((7, 2, 7, 6), fill=c4(BRASS[4]))  # brass collar
    noise(h, 3, 908)
    save(h, 'block/hose')


def gen_hose_pulley():
    t = {'1': 'create:block/hose_pulley', 'particle': 'create:block/hose_pulley'}
    S, F, T, B = 0, 1, 2, 3                                                   # atlas quadrants
    els = [
        quad(box2([0, 0, 0], [2, 16, 16], {'side': '#1'}), {'west': S, 'east': S, 'north': F, 'south': F, 'up': T, 'down': B}),
        quad(box2([-1, 3, 3], [0, 13, 13], {'side': '#1'}, ('east',)), {'side': S}),   # bolted bearing cap
        quad(box2([14, 2, 2], [15, 14, 14], {'side': '#1'}, ('north', 'south', 'up', 'down')), {'side': S}),
        # east frame round the inset plate (the half shaft comes out through it)
        quad(box2([14, 0, 0], [16, 16, 2], {'side': '#1'}), {'side': F, 'up': T, 'down': B}),
        quad(box2([14, 0, 14], [16, 16, 16], {'side': '#1'}), {'side': F, 'up': T, 'down': B}),
        quad(box2([14, 14, 2], [16, 16, 14], {'side': '#1'}, ('north', 'south')), {'side': F, 'up': T, 'down': B}),
        quad(box2([14, 0, 2], [16, 2, 14], {'side': '#1'}, ('north', 'south')), {'side': F, 'up': T, 'down': B}),
        # top + bottom plates; front / back stay open so the hose drum shows
        quad(box2([2, 14, 0.5], [14, 16, 15.5], {'side': '#1'}, ('east', 'west')), {'side': F, 'up': T, 'down': B}),
        quad(box2([2, 0, 0.5], [14, 2, 15.5], {'side': '#1'}, ('east', 'west')), {'side': F, 'up': T, 'down': B}),
        # corner tie rods on the open sides
        quad(box2([2, 2, 0.5], [14, 3, 1.5], {'side': '#1'}, ('east', 'west')), {'side': S}),
        quad(box2([2, 13, 0.5], [14, 14, 1.5], {'side': '#1'}, ('east', 'west')), {'side': S}),
        quad(box2([2, 2, 14.5], [14, 3, 15.5], {'side': '#1'}, ('east', 'west')), {'side': S}),
        quad(box2([2, 13, 14.5], [14, 14, 15.5], {'side': '#1'}, ('east', 'west')), {'side': S}),
    ]
    model('block/hose_pulley/block', {'textures': t, 'elements': els})
    # drum: copper flanges (12-sided: cross + 45 degree square) and a wound hose core between them, centre y 8 z 8
    tc = {'2': 'create:block/hose_pulley_coil', 'particle': 'create:block/hose_pulley_coil'}
    HW, FL, FE = 0, 1, 2
    coil = []
    for x0 in (2.5, 12.5):                                                    # copper flanges
        coil += [quad(e, {'east': FL, 'west': FL, 'side': FE}) for e in octagon_x(x0, x0 + 1, 6.2, {'side': '#2'})]
    coil += [quad(e, {'side': HW}) for e in octagon_x(3.5, 12.5, 5.2, {'side': '#2'}, ('east', 'west'))]   # wound hose
    model('block/hose_pulley/hose_coil', {'textures': tc, 'elements': coil})
    shaft = {'from': [8, 6, 6], 'to': [16, 10, 10], 'faces': {
        'north': {'uv': [6, 0, 10, 8], 'rotation': 270, 'texture': '#4'}, 'east': {'uv': [6, 6, 10, 10], 'texture': '#5'},
        'south': {'uv': [6, 0, 10, 8], 'rotation': 90, 'texture': '#4'}, 'west': {'uv': [0, 0, 4, 4], 'texture': '#4'},
        'up': {'uv': [6, 0, 10, 8], 'rotation': 90, 'texture': '#4'},
        'down': {'uv': [6, 0, 10, 8], 'rotation': 90, 'texture': '#4'}}}
    ti = dict(t)
    ti.update({'2': 'create:block/hose_pulley_coil', '4': 'create:block/axis', '5': 'create:block/axis_top'})
    model('block/hose_pulley/item', {'parent': 'block/block', 'textures': ti, 'elements': els + coil + [shaft],
                                     'display': {'gui': {'rotation': [30, 135, 0], 'scale': [0.625, 0.625, 0.625]}}})


# ------------------------------------------------------------------ chute (+ window, fat)
def chute_views(pal, fat):
    """side elevation, window elevation, top view, inner wall - all drawn in block coordinates"""
    g = pal
    sd, d = new(g[2])
    if fat:
        d.rectangle((0, 0, 15, 5), fill=c4(g[3]))                           # hopper band y 10..16
        d.line((0, 0, 15, 0), fill=c4(g[5])); d.line((0, 5, 15, 5), fill=c4(g[0]))
        d.line((0, 1, 15, 1), fill=c4(g[4]))
        for x in (1, 4, 7, 10, 13):
            rivet(d, x, 2, g)
        d.rectangle((1, 6, 14, 10), fill=c4(g[2]))                          # taper y 5..10
        d.line((1, 6, 14, 6), fill=c4(g[3])); d.line((1, 10, 14, 10), fill=c4(g[1]))
        top_body = 11
    else:
        d.rectangle((0, 0, 15, 3), fill=c4(g[3]))                           # collar y 12..16
        d.line((0, 0, 15, 0), fill=c4(g[5])); d.line((0, 3, 15, 3), fill=c4(g[0]))
        for x in (2, 6, 9, 13):
            rivet(d, x, 1, g)
        d.line((2, 4, 13, 4), fill=c4(g[1]))                                # shadow under the collar
        top_body = 5
    for y in range(top_body, 16):                                           # rounded-looking plate edges
        d.point((2, y), fill=c4(g[4])); d.point((3, y), fill=c4(g[3]))
        d.point((13, y), fill=c4(g[1])); d.point((12, y), fill=c4(g[2]))
    d.line((7, top_body, 7, 12), fill=c4(g[1])); d.line((8, top_body, 8, 12), fill=c4(g[3]))   # plate seam
    d.rectangle((1, 13, 14, 14), fill=c4(g[3]))                             # lower band y 1..3
    d.line((1, 13, 14, 13), fill=c4(g[4])); d.line((1, 14, 14, 14), fill=c4(g[1]))
    for x in (3, 7, 11):
        d.point((x, 13), fill=c4(g[5]))
    d.line((2, 15, 13, 15), fill=c4(g[1]))
    noise(sd, 3, 1001 + fat)
    wn = sd.copy()                                                          # window: framed open slot
    if not fat:
        d = ImageDraw.Draw(wn)
        d.rectangle((4, top_body + 1, 11, 11), fill=c4(g[0]))
        bevel(d, 4, top_body + 1, 11, 11, g[1], g[4])
        d.rectangle((5, top_body + 2, 10, 10), fill=(0, 0, 0, 0))
    tp, d = new(g[3])                                                       # top view: rim + rivets, dark mouth
    bevel(d, 0, 0, 15, 15, g[5], g[1])
    bevel(d, 1, 1, 14, 14, g[4], g[2])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(d, x, y, g)
    d.rectangle((3, 3, 12, 12), fill=c4(g[0]))
    if fat:
        d.rectangle((2, 2, 13, 13), fill=c4(g[2])); bevel(d, 2, 2, 13, 13, g[1], g[3])
        d.rectangle((3, 3, 12, 12), fill=c4(g[0]))
    noise(tp, 3, 1003 + fat)
    inn, d = new(g[1])                                                      # inner wall: darker going down
    for y in range(16):
        k = y / 15
        c = tuple(int(g[2][i] * (1 - k) + g[0][i] * k) for i in range(3))
        d.line((0, y, 15, y), fill=c4(c))
    for x in (4, 11):
        d.line((x, 0, x, 15), fill=c4(g[0]))
    for y in (2, 9):
        d.point((4, y), fill=c4(g[3])); d.point((11, y), fill=c4(g[3]))
    noise(inn, 3, 1005 + fat)
    return sd, wn, tp, inn


def tex_chute():
    save(atlas(chute_views(GREY, 0)), 'block/chute')
    save(atlas(chute_views(GREY, 1)), 'block/chute_large')


def remap(els, tex, qmap):
    """placeholder face textures -> atlas quadrant uvs on `tex` (see quad())"""
    for e in els:
        for f in e['faces'].values():
            q = qmap[f['texture']]
            f['texture'] = tex
            ox, oy = (q % 2) * 8, (q // 2) * 8
            u = f['uv']
            f['uv'] = [round(ox + u[0] / 2, 3), round(oy + u[1] / 2, 3), round(ox + u[2] / 2, 3), round(oy + u[3] / 2, 3)]
    return els


def gen_chute():
    SD, WN, TP, IN = 0, 1, 2, 3

    def build(side_q, in_q):
        els = ring(2, 14, 3, 13, 0, 12, 'o', 'i', up='u', down='i', skip=('up',))      # walls
        els += ring(1, 15, 3, 13, 12, 16, 'o', 'i', up='u', down='o')                   # riveted top collar
        els += ring(1.5, 14.5, 2, 14, 1, 3, 'o', 'i', up='u', down='o')                 # lower band
        return remap(els, '#texture', {'o': side_q, 'i': in_q, 'u': TP})

    t = {'particle': 'create:block/chute', 'texture': 'create:block/chute'}
    model('block/chute', {'textures': t, 'elements': build(SD, IN), 'display': BLOCK_DISPLAY})
    # window: the slot is cut in the inner faces too, so you see through both walls
    model('block/chute_window', {'textures': t, 'elements': build(WN, WN), 'display': BLOCK_DISPLAY})
    # mid: a chute sits on top - no collar, the walls run to the top so a stack reads as one continuous tube
    def build_mid(side_q, in_q):
        els = ring(2, 14, 3, 13, 0, 12, 'o', 'i', skip=('up', 'down'))
        top = ring(2, 14, 3, 13, 12, 16, 'o', 'i', skip=('up', 'down'))
        for e in top:                                    # sample plain wall rows, not the painted collar band
            for k, f in e['faces'].items():
                if k in ('north', 'south', 'east', 'west') and f['texture'] == 'o':
                    f['uv'] = [f['uv'][0], f['uv'][1] + 6, f['uv'][2], f['uv'][3] + 6]
        els += top
        els += ring(1.5, 14.5, 2, 14, 1, 3, 'o', 'i', up='u', down='o')
        return remap(els, '#texture', {'o': side_q, 'i': in_q, 'u': TP})
    model('block/chute_mid', {'textures': t, 'elements': build_mid(SD, IN), 'display': BLOCK_DISPLAY})
    model('block/chute_window_mid', {'textures': t, 'elements': build_mid(WN, WN), 'display': BLOCK_DISPLAY})
    # fat chute (full-block box): wide riveted hopper on top, a stepped taper, then the normal throat
    els = ring(0, 16, 2, 14, 10, 16, 'o', 'i', up='u', down='o')
    els += ring(1, 15, 3, 13, 5, 10, 'o', 'i', up='u', down='o')
    els += ring(2, 14, 3, 13, 0, 5, 'o', 'i', up='u', down='i')
    els += ring(1.5, 14.5, 2, 14, 1, 3, 'o', 'i', up='u', down='o')
    tf = {'particle': 'create:block/chute_large', 'texture': 'create:block/chute_large'}
    model('block/chute_fat', {'textures': tf, 'elements': remap(els, '#texture', {'o': SD, 'i': IN, 'u': TP}),
                              'display': BLOCK_DISPLAY})


# ------------------------------------------------------------------ depot
def tex_depot():
    a = ANDESITE
    sd, d = new(a[2])                                                       # side elevation (base is y 0..10)
    d.rectangle((0, 0, 15, 5), fill=c4(a[1]))                               # above the base: rim band only
    d.rectangle((1, 3, 14, 5), fill=c4(a[3]))                               # rim band y 10..12.5 (rows 3.5..6)
    d.line((1, 3, 14, 3), fill=c4(a[4])); d.line((1, 5, 14, 5), fill=c4(a[1]))
    d.line((0, 6, 15, 6), fill=c4(a[4]))                                    # base top edge
    bevel(d, 0, 6, 15, 15, a[4], a[0])
    bevel(d, 1, 7, 14, 14, a[3], a[1])
    d.rectangle((3, 9, 12, 12), fill=c4(a[1]))                              # recessed panel with a brass strip
    bevel(d, 3, 9, 12, 12, a[0], a[3])
    d.line((4, 10, 11, 10), fill=c4(BRASS[2])); d.line((4, 11, 11, 11), fill=c4(BRASS[1]))
    d.point((4, 10), fill=c4(BRASS[4]))
    for x in (1, 13):
        rivet(d, x, 8, a); rivet(d, x, 12, a)
    noise(sd, 3, 1101)
    save(sd, 'block/depot_side')
    tp, d = new(a[2])                                                       # top view
    d.rectangle((1, 1, 14, 14), fill=c4(a[3]))                              # rim
    bevel(d, 1, 1, 14, 14, a[4], a[1])
    d.rectangle((2, 2, 13, 13), fill=c4(RUBBER[2]))                         # rubber plate with grip studs
    for y in range(3, 13, 2):
        for x in range(3 + (y // 2) % 2, 13, 2):
            d.point((x, y), fill=c4(RUBBER[3]))
    d.line((2, 2, 13, 2), fill=c4(RUBBER[0])); d.line((2, 2, 2, 13), fill=c4(RUBBER[0]))   # rim shadow
    d.line((3, 13, 13, 13), fill=c4(RUBBER[4])); d.line((13, 3, 13, 13), fill=c4(RUBBER[4]))
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        d.point((x, y), fill=c4(a[4]))
    noise(tp, 2, 1102)
    save(tp, 'block/depot_top')


def gen_depot():
    t = {'particle': 'create:block/andesite_casing_very_short', 'side': 'create:block/depot_side',
         'top': 'create:block/depot_top', 'casing': 'create:block/casing/casing_andesite_single'}
    els = [box2([0, 0, 0], [16, 10, 16], {'side': '#side', 'up': '#top', 'down': '#casing'})]
    els[0]['name'] = 'base'
    for e in ring(1, 15, 2, 14, 10, 12.5, '#side', '#side', up='#top'):
        e['faces'].pop('down', None)
        els.append(e)
    plate = box2([2, 10, 2], [14, 12, 14], {'side': '#top', 'up': '#top'}, ('down', 'north', 'south', 'east', 'west'))
    plate['name'] = 'plateau'
    els.append(plate)
    model('block/depot', {'textures': t, 'elements': els, 'display': BLOCK_DISPLAY})


# ------------------------------------------------------------------ basin
def tex_basin():
    a = ANDESITE
    sd, d = new(a[2])                                                       # side elevation
    d.rectangle((0, 0, 15, 2), fill=c4(STEEL[3]))                           # iron rim lip y 13..16
    d.line((0, 0, 15, 0), fill=c4(STEEL[4])); d.line((0, 2, 15, 2), fill=c4(STEEL[1]))
    for x in (1, 5, 10, 14):
        d.point((x, 1), fill=c4((200, 206, 214)))
    d.line((0, 3, 15, 3), fill=c4(a[1]))                                    # shadow under the lip
    for y in range(4, 12):                                                  # corner trims
        d.point((1, y), fill=c4(a[4])); d.point((14, y), fill=c4(a[1]))
    d.line((7, 4, 7, 11), fill=c4(a[1])); d.line((8, 4, 8, 11), fill=c4(a[3]))   # plate seam
    for x in (3, 11):
        rivet(d, x, 5, a); rivet(d, x, 9, a)
    d.rectangle((0, 12, 15, 13), fill=c4(a[3]))                             # base band y 2..4
    d.line((0, 12, 15, 12), fill=c4(a[4])); d.line((0, 13, 15, 13), fill=c4(a[1]))
    d.rectangle((0, 14, 15, 15), fill=c4(a[0]))                             # feet / plinth y 0..2
    d.line((0, 14, 15, 14), fill=c4(a[1]))
    noise(sd, 3, 1201)
    tp, d = new(STEEL[3])                                                   # top view: rim lip, floor with drain
    bevel(d, 0, 0, 15, 15, STEEL[4], STEEL[1])
    d.line((1, 1, 14, 1), fill=c4(STEEL[4]))
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        d.point((x, y), fill=c4((200, 206, 214)))
    d.rectangle((2, 2, 13, 13), fill=c4(a[1]))
    for y in range(2, 14):                                                  # floor shading: lit far side
        for x in range(2, 14):
            k = (x + y - 4) / 22
            c = tuple(int(a[2][i] * (1 - k) + a[0][i] * k) for i in range(3))
            d.point((x, y), fill=c4(c))
    d.rectangle((6, 6, 9, 9), fill=c4(STEEL[1]))                            # drain grate
    d.line((6, 7, 9, 7), fill=c4(a[0])); d.line((6, 8, 9, 8), fill=c4(STEEL[2]))
    bevel(d, 6, 6, 9, 9, STEEL[3], STEEL[0])
    noise(tp, 2, 1202)
    inn, d = new(a[2])                                                      # inner wall
    d.rectangle((0, 0, 15, 2), fill=c4(STEEL[2]))
    d.line((0, 0, 15, 0), fill=c4(STEEL[4]))
    for y in range(3, 16):
        k = (y - 3) / 12
        c = tuple(int(a[2][i] * (1 - k) + a[0][i] * k) for i in range(3))
        d.line((0, y, 15, y), fill=c4(c))
    d.line((0, 3, 15, 3), fill=c4(a[3]))
    noise(inn, 3, 1203)
    bt, d = new(a[1])                                                       # underside
    bevel(d, 0, 0, 15, 15, a[2], a[0])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(d, x, y, a)
    noise(bt, 3, 1204)
    save(atlas([sd, tp, inn, bt]), 'block/basin')


def gen_basin():
    SD, TP, IN, BT = 0, 1, 2, 3
    t = {'particle': 'create:block/basin', 'texture': 'create:block/basin'}
    parts = []
    parts += ring(0, 16, 2, 14, 13, 16, 'o', 'i', up='u', down='o')         # iron rim lip
    parts += ring(0.5, 15.5, 2, 14, 4, 13, 'o', 'i', up='u', down='o')      # walls
    parts += ring(0, 16, 2, 14, 2, 4, 'o', 'i', up='u', down='b')           # base band
    parts.append(box2([1.5, 0, 1.5], [14.5, 2, 14.5], {'side': 'o', 'up': 'u', 'down': 'b'}))   # plinth (floor on top)
    for x, z in ((0.5, 0.5), (12.5, 0.5), (0.5, 12.5), (12.5, 12.5)):                            # feet
        parts.append(box2([x, 0, z], [x + 3, 2, z + 3], {'side': 'o', 'up': 'u', 'down': 'b'}, ('up',)))
    remap(parts, '#texture', {'o': SD, 'i': IN, 'u': TP, 'b': BT})
    model('block/basin', {'textures': t, 'elements': parts, 'display': BLOCK_DISPLAY})


def tex_soul_flame():
    """soul flame for the soul-lit blaze burner: two 16-frame animated layers of our own procedural flame tongues
    (cyan / blue soul-fire palette), drawn per column from moving sine heights - nothing traced from vanilla fire"""
    import math
    pal = [(18, 60, 92), (24, 110, 150), (40, 170, 200), (96, 220, 236), (190, 248, 252)]
    for layer in (0, 1):
        frames = 16
        img = Image.new('RGBA', (16, 16 * frames), (0, 0, 0, 0))
        px = img.load()
        rnd = random.Random(900 + layer)
        ph = [rnd.uniform(0, 6.3) for _ in range(4)]
        for f in range(frames):
            t = f / frames * 2 * math.pi
            for x in range(16):
                h = 9 + 3.2 * math.sin(x * 0.9 + t + ph[0]) + 2.0 * math.sin(x * 2.3 - 2 * t + ph[1]) \
                    + 1.3 * math.sin(x * 4.1 + 3 * t + ph[2] + layer)
                h = max(3, min(15, h - abs(x - 7.5) * 0.35))
                for y in range(16):
                    up = 15 - y                                  # 0 at the bottom row
                    if up > h:
                        continue
                    k = 1 - up / max(1.0, h)                     # 1 at the base, 0 at the tip
                    k += 0.12 * math.sin(x * 3.7 + up * 1.9 + t * 2 + ph[3])
                    i = max(0, min(4, int(k * 5)))
                    if up > h - 1.2:
                        i = min(i, 1)
                    px[x, f * 16 + y] = c4(pal[i], 230 if i > 0 else 170)
        save(img, 'block/soul_flame_%d' % layer)
        with open(os.path.join(TEX, 'block', 'soul_flame_%d.png.mcmeta' % layer), 'w') as fh:
            json.dump({'animation': {'frametime': 2}}, fh)


DYES = [('white', 0xF9FFFE), ('orange', 0xF9801D), ('magenta', 0xC74EBD), ('light_blue', 0x3AB3DA), ('yellow', 0xFED83D),
        ('lime', 0x80C71F), ('pink', 0xF38BAA), ('gray', 0x474F52), ('silver', 0x9D9D97), ('cyan', 0x169C9C), ('purple', 0x8932B8),
        ('blue', 0x3C44AA), ('brown', 0x835432), ('green', 0x5E7C16), ('red', 0xB02E26), ('black', 0x1D1D21)]


def gen_postbox():
    """Create 6 postbox (our own model): dyed riveted mailbox body on an andesite post, brass lid, letter slot,
    red flag; per colour: texture lp/postbox_<c>, model, blockstate (4 facings), item model, recipe, lang"""
    def shade(rgb, k):
        return tuple(max(0, min(255, int(v * k))) for v in rgb)
    parts, d = new(ANDESITE[2])                                  # shared parts sheet
    d.rectangle((0, 0, 3, 7), fill=c4(ANDESITE[2])); d.line((0, 0, 0, 7), fill=c4(ANDESITE[3])); d.line((3, 0, 3, 7), fill=c4(ANDESITE[1]))
    d.rectangle((8, 0, 15, 1), fill=c4(BRASS[3])); d.line((8, 1, 15, 1), fill=c4(BRASS[1]))       # lid / pole brass
    d.rectangle((8, 2, 15, 3), fill=c4(BRASS[2]))
    d.rectangle((8, 4, 15, 5), fill=c4((24, 22, 26))); d.line((8, 4, 15, 4), fill=c4((54, 50, 56)))  # slot
    d.rectangle((12, 8, 15, 11), fill=c4((196, 40, 36))); d.line((12, 8, 15, 8), fill=c4((236, 90, 80)))  # flag
    d.rectangle((0, 8, 7, 15), fill=c4(ANDESITE[1])); bevel(d, 0, 8, 7, 15, ANDESITE[3], ANDESITE[0])   # foot plate
    noise(parts, 3, 931)
    save(parts, 'block/lp/postbox_parts')
    with open(os.path.join(ROOT, 'lang', 'en_us.lang'), encoding='utf-8') as f:
        lang = f.read()
    add = []
    for name, col in DYES:
        rgb = ((col >> 16) & 255, (col >> 8) & 255, col & 255)
        img, d = new(rgb)
        for y in range(16):
            for x in range(16):
                k = 1.0 + (0.12 if y < 3 else -0.1 if y > 12 else 0) + (0.06 if x < 2 else -0.08 if x > 13 else 0)
                img.putpixel((x, y), c4(shade(rgb, k)))
        d.line((0, 0, 15, 0), fill=c4(shade(rgb, 1.25))); d.line((0, 15, 15, 15), fill=c4(shade(rgb, 0.6)))
        d.line((0, 7, 15, 7), fill=c4(shade(rgb, 0.78))); d.line((0, 8, 15, 8), fill=c4(shade(rgb, 1.12)))   # panel seam
        for x in (1, 14):
            for y in (2, 5, 10, 13):
                d.point((x, y), fill=c4(BRASS[3])); d.point((x, y + 1), fill=c4(BRASS[0]))
        noise(img, 4, 940 + len(name))
        save(img, 'block/lp/postbox_' + name)
        el = [
            {'from': [4, 0, 4], 'to': [12, 1, 12], 'faces': {f: {'texture': '#parts', 'uv': [0, 8, 8, 9] if f not in ('up', 'down') else [0, 8, 8, 16]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
            {'from': [6, 1, 6], 'to': [10, 6, 10], 'faces': {f: {'texture': '#parts', 'uv': [0, 0, 4, 5]} for f in ('north', 'south', 'east', 'west')}},
            {'from': [2, 6, 3], 'to': [14, 15, 13], 'faces': {f: {'texture': '#body', 'uv': [0, 3, 16, 12] if f in ('north', 'south') else [3, 3, 13, 12] if f in ('east', 'west') else [2, 3, 14, 13]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
            {'from': [1.5, 15, 2.5], 'to': [14.5, 16, 13.5], 'faces': {f: {'texture': '#parts', 'uv': [8, 0, 16, 1] if f not in ('up', 'down') else [8, 0, 16, 2]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
            {'from': [4, 12, 2.9], 'to': [12, 13, 3], 'faces': {'north': {'texture': '#parts', 'uv': [8, 4, 16, 5]}}},
            {'from': [14, 8, 9], 'to': [15, 14, 10], 'faces': {f: {'texture': '#parts', 'uv': [8, 0, 9, 6]} for f in ('north', 'south', 'east', 'west', 'up')}},
            {'from': [14.2, 11, 10], 'to': [14.8, 14, 13], 'faces': {f: {'texture': '#parts', 'uv': [12, 8, 15, 11]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
        ]
        model('block/lp/postbox_' + name, {'parent': 'block/block', 'textures': {'particle': 'create:block/lp/postbox_' + name,
              'body': 'create:block/lp/postbox_' + name, 'parts': 'create:block/lp/postbox_parts'}, 'elements': el})
        reg = name + '_postbox'
        bs = {'variants': {'facing=%s' % f: {'model': 'create:lp/postbox_' + name, 'y': y} for f, y in
                           (('north', 0), ('east', 90), ('south', 180), ('west', 270))}}
        with open(os.path.join(ROOT, 'blockstates', reg + '.json'), 'w') as f:
            json.dump(bs, f, indent=2)
        model('item/' + reg, {'parent': 'create:block/lp/postbox_' + name})
        dye = 'dye' + ''.join(w.capitalize() for w in ('lightGray' if name == 'silver' else name).split('_')).replace('LightGray', 'LightGray')
        dye = {'silver': 'dyeLightGray', 'light_blue': 'dyeLightBlue'}.get(name, 'dye' + name.capitalize())
        rec = {'type': 'minecraft:crafting_shaped', 'pattern': ['D', 'B', 'A'], 'key': {'D': {'type': 'forge:ore_dict', 'ore': dye},
               'B': {'type': 'forge:ore_dict', 'ore': 'chestWood'}, 'A': {'item': 'create:ingredient', 'data': 15}},
               'result': {'item': 'create:' + reg}}
        with open(os.path.join(ROOT, 'recipes', 'legacyplus', reg + '.json'), 'w') as f:
            json.dump(rec, f, indent=2)
        title = {'silver': 'Light Gray'}.get(name, name.replace('_', ' ').title())
        key = 'tile.create.%s.name=' % reg
        if key not in lang:
            add.append(key + title + ' Postbox')
    if add:
        add += ['create.postbox.status=Postbox "%s": %s package(s) waiting', 'create.postbox.no_address=Postbox without an address (put a sign on it): %s package(s)']
        with open(os.path.join(ROOT, 'lang', 'en_us.lang'), 'a', encoding='utf-8') as f:
            f.write('\n'.join(add) + '\n')


COPPER_ROOF = [(92, 44, 30), (140, 70, 44), (188, 104, 64), (224, 140, 92), (246, 186, 140)]


def gen_copper_roof():
    """Create 6 copper shingles + copper tiles (our own pixels): textures, block / slab / stairs models, blockstates,
    item models, crafting recipes, lang"""
    sh, d = new(COPPER_ROOF[2])                         # shingles: 4 staggered rows of rounded scales, lit from the top
    for row in range(4):
        y0 = row * 4
        off = 0 if row % 2 == 0 else 2
        for i in range(-1, 5):
            x0 = i * 4 + off
            for x in range(x0, x0 + 4):
                if not 0 <= x < 16:
                    continue
                for y in range(y0, y0 + 4):
                    k = y - y0
                    edge = x == x0 + 3
                    c = COPPER_ROOF[3] if k == 0 else COPPER_ROOF[2] if k < 2 else COPPER_ROOF[1]
                    if k == 3 and (x == x0 or x == x0 + 3):
                        c = COPPER_ROOF[0]
                    if edge and k < 3:
                        c = COPPER_ROOF[1]
                    d.point((x, y), fill=c4(c))
            d.point((max(0, min(15, x0 + 1)), y0), fill=c4(COPPER_ROOF[4]))
    noise(sh, 4, 960)
    save(sh, 'block/copper_shingles')
    tl, d = new(COPPER_ROOF[2])                         # tiles: 4x4 grid of bevelled square tiles
    for ty in range(4):
        for tx in range(4):
            x0, y0 = tx * 4, ty * 4
            bevel(d, x0, y0, x0 + 3, y0 + 3, COPPER_ROOF[3], COPPER_ROOF[0])
            d.point((x0, y0), fill=c4(COPPER_ROOF[4]))
            if (tx + ty) % 3 == 0:
                d.point((x0 + 1, y0 + 2), fill=c4(COPPER_ROOF[1]))
    noise(tl, 4, 961)
    save(tl, 'block/copper_tiles')
    with open(os.path.join(ROOT, 'blockstates', 'andesite_tile_stairs.json')) as f:
        stairs_bs = f.read()
    with open(os.path.join(ROOT, 'lang', 'en_us.lang'), encoding='utf-8') as f:
        lang = f.read()
    add = []
    for tex, pre, title in (('copper_shingles', 'copper_shingle', 'Copper Shingle'), ('copper_tiles', 'copper_tile', 'Copper Tile')):
        t = 'create:block/' + tex
        tx = {'bottom': t, 'top': t, 'side': t}
        model('block/roof/' + tex, {'parent': 'block/cube_all', 'textures': {'all': t}})
        model('block/roof/' + pre + '_slab', {'parent': 'block/half_slab', 'textures': tx})
        model('block/roof/' + pre + '_slab_top', {'parent': 'block/upper_slab', 'textures': tx})
        for k in ('stairs', 'inner_stairs', 'outer_stairs'):
            model('block/roof/%s_%s' % (pre, k), {'parent': 'block/' + k, 'textures': tx})
        bs = {tex: {'variants': {'normal': {'model': 'create:roof/' + tex}}},
              pre + '_slab': {'variants': {'type=bottom': {'model': 'create:roof/%s_slab' % pre}, 'type=top': {'model': 'create:roof/%s_slab_top' % pre},
                                           'type=double': {'model': 'create:roof/' + tex}}}}
        for name, obj in bs.items():
            with open(os.path.join(ROOT, 'blockstates', name + '.json'), 'w') as f:
                json.dump(obj, f, indent=2)
        with open(os.path.join(ROOT, 'blockstates', pre + '_stairs.json'), 'w') as f:
            f.write(stairs_bs.replace('create:bitsnbobs/tiles/andesite_', 'create:roof/%s_' % pre))
        model('item/' + tex, {'parent': 'create:block/roof/' + tex})
        model('item/' + pre + '_slab', {'parent': 'create:block/roof/%s_slab' % pre})
        model('item/' + pre + '_stairs', {'parent': 'create:block/roof/%s_stairs' % pre})
        rdir = os.path.join(ROOT, 'recipes', 'bitsnbobs')
        recs = {
            pre + '_slab': {'type': 'minecraft:crafting_shaped', 'pattern': ['###'], 'key': {'#': {'item': 'create:' + tex}}, 'result': {'item': 'create:' + pre + '_slab', 'count': 6}},
            pre + '_stairs': {'type': 'minecraft:crafting_shaped', 'pattern': ['#  ', '## ', '###'], 'key': {'#': {'item': 'create:' + tex}}, 'result': {'item': 'create:' + pre + '_stairs', 'count': 4}},
        }
        recs[tex] = ({'type': 'minecraft:crafting_shaped', 'pattern': ['##', '##'], 'key': {'#': {'type': 'forge:ore_dict', 'ore': 'ingotCopper'}},
                      'result': {'item': 'create:copper_shingles', 'count': 4}} if tex == 'copper_shingles' else
                     {'type': 'minecraft:crafting_shaped', 'pattern': ['##', '##'], 'key': {'#': {'item': 'create:copper_shingles'}},
                      'result': {'item': 'create:copper_tiles', 'count': 4}})
        for name, r in recs.items():
            with open(os.path.join(rdir, name + '.json'), 'w') as f:
                json.dump(r, f, indent=2)
        for reg, nm in ((tex, title + 's'), (pre + '_slab', title + ' Slab'), (pre + '_stairs', title + ' Stairs')):
            if 'tile.create.%s.name=' % reg not in lang:
                add.append('tile.create.%s.name=%s' % (reg, nm))
    if add:
        with open(os.path.join(ROOT, 'lang', 'en_us.lang'), 'a', encoding='utf-8') as f:
            f.write('\n'.join(add) + '\n')


def main():
    gen_copper_roof()
    gen_postbox()
    tex_soul_flame()
    tex_creative_motor()
    gen_creative_motor()
    tex_fluid_pipe()
    gen_fluid_pipe()
    tex_steam_engine()
    gen_steam_engine()
    tex_crank_wheel()
    gen_crank_wheels()
    tex_vault()
    tex_hose_pulley()
    gen_hose_pulley()
    tex_chute()
    gen_chute()
    tex_depot()
    gen_depot()
    tex_basin()
    gen_basin()


if __name__ == '__main__':
    main()
