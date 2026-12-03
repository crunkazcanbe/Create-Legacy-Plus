#!/usr/bin/env python3
"""Create: Bits 'n' Bobs group (nl.melonstudios.create.bitsnbobs): textures, models, blockstates, item models and
recipes for the flanged cogwheels, chain drives (chain / belt / rope), chain pulley and the chain item.

Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT) - only the code logic is ported. All art here is
ours: textures are drawn with PIL or derived from this port's own textures (chain_link, rope_pulley, pulley_magnet,
pulley_rope, belt); nothing is copied or traced from Bits 'n' Bobs or Create. Model geometry follows the original's
proportions (flange rings, groove, hub) but is written fresh here. Vanilla 1.12 textures are only referenced by name.

Run from the repo root:  python3 tools/gen_bitsnbobs.py
"""
import json
import math
import os
import random

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'create')
TEX = os.path.join(ROOT, 'textures')
MODELS = os.path.join(ROOT, 'models')
STATES = os.path.join(ROOT, 'blockstates')
RECIPES = os.path.join(ROOT, 'recipes', 'bitsnbobs')

# dark chain steel (our own pick, close to the cool blue-grey of modern vanilla chain)
CHAIN = [(28, 31, 42), (44, 49, 63), (60, 66, 83), (78, 85, 104), (98, 106, 127)]
# stripped spruce
SPRUCE = [(88, 64, 37), (104, 77, 45), (119, 90, 54), (133, 102, 63), (146, 114, 72)]
# leather-ish drive belt
BELT = [(46, 41, 34), (60, 54, 45), (76, 69, 58), (92, 84, 70), (112, 103, 87)]


def save_png(img, rel):
    p = os.path.join(TEX, rel + '.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def save_json(obj, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def model(name, obj):
    save_json(obj, os.path.join(MODELS, 'block', 'bitsnbobs', name + '.json'))


def item_model(name, obj):
    save_json(obj, os.path.join(MODELS, 'item', name + '.json'))


def blockstate(name, variants):
    save_json({'variants': variants}, os.path.join(STATES, name + '.json'))


def recipe(name, obj):
    save_json(obj, os.path.join(RECIPES, name + '.json'))


def load(rel):
    return Image.open(os.path.join(TEX, rel + '.png')).convert('RGBA')


def lum(c):
    return (c[0] * 299 + c[1] * 587 + c[2] * 114) / 1000.0


def remap(img, palette, mask=None, lo=None, hi=None):
    """recolour by brightness into a palette (keeps our own shading, swaps the colours)"""
    px = img.load()
    vals = [lum(px[x, y]) for y in range(img.height) for x in range(img.width)
            if px[x, y][3] > 0 and (mask is None or mask(px[x, y]))]
    if not vals:
        return img
    lo = min(vals) if lo is None else lo
    hi = max(vals) if hi is None else hi
    out = img.copy()
    po = out.load()
    for y in range(img.height):
        for x in range(img.width):
            c = px[x, y]
            if c[3] == 0 or (mask is not None and not mask(c)):
                continue
            t = 0 if hi <= lo else (lum(c) - lo) / (hi - lo)
            i = max(0, min(len(palette) - 1, int(round(t * (len(palette) - 1)))))
            po[x, y] = palette[i] + (c[3],)
    return out


# ---------------------------------------------------------------------------------------------------------- textures
def tex_chain_drive():
    """chain for chain drives + the chain rope (drawn here): two 3 px columns for the two crossed planes; a link that
    is face-on in one column is edge-on in the other, links 5 px tall overlapping by one, so the pattern repeats every
    8 px and tiles along the chain"""
    H, M, D = (CHAIN[3] + (255,), CHAIN[2] + (255,), CHAIN[1] + (255,))
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    p = img.load()
    for col, shift in ((0, 0), (3, 4)):
        for base in range(-8, 16, 8):
            r = base + shift
            ring = [(0, 0, H), (1, 0, M), (2, 0, D), (0, 1, H), (2, 1, D), (0, 2, M), (2, 2, D), (0, 3, M), (2, 3, D),
                    (0, 4, D), (1, 4, D), (2, 4, D)]
            edge = [(1, 5, M), (1, 6, H), (1, 7, M)]
            for (x, y, c) in ring + edge:
                if 0 <= r + y < 16:
                    p[col + x, r + y] = c
    save_png(img, 'block/chain_drive_chain')
    return img


def tex_belt():
    """flat drive belt, UV strips (2 side | 3 outside | 2 side | 3 inside) from our belt's grain, warm leather tint"""
    src = remap(load('block/belt'), BELT)
    s = src.load()
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    p = img.load()
    for y in range(16):
        tread = y % 4 == 1
        for x in range(10):
            col = [0, 1, 2, 3, 4, 1, 0, 5, 6, 7][x]                          # sample our belt's own columns
            c = s[3 + col, y]
            if x in (0, 6):
                c = BELT[0]                                                    # belt edges
            elif x in (1, 5):
                c = BELT[2]
            elif x == 3 and tread:
                c = BELT[4]                                                    # outside: a raised rib every 4 px
            elif x == 8 and tread:
                c = BELT[3]                                                    # inside: a groove line
            p[x, y] = c[:3] + (255,)
    save_png(img, 'block/chain_drive_belt')


def tex_rope():
    """rope drive: our pulley rope's twist, rebuilt on a 3-px repeat so it wraps a 3x3 rope cleanly"""
    src = load('block/pulley_rope').load()
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    p = img.load()
    for y in range(16):
        for x in range(16):
            p[x, y] = src[1 + (x % 3), (y + 1) % 16][:3] + (255,)
    save_png(img, 'block/chain_drive_rope')


def tex_chain_item(chain):
    """create:chain item: two face-on links with an edge-on link between, from the chain-drive palette"""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for top in (1, 9):                                   # face-on links: hollow ovals
        d.rectangle((5, top, 10, top + 5), outline=CHAIN[1] + (255,))
        d.rectangle((6, top + 1, 9, top + 4), outline=CHAIN[3] + (255,))
        d.rectangle((7, top + 2, 8, top + 3), fill=(0, 0, 0, 0))
        d.point([(6, top + 1), (9, top + 1)], fill=CHAIN[4] + (255,))
        for c in ((5, top), (10, top), (5, top + 5), (10, top + 5)):
            d.point(c, fill=(0, 0, 0, 0))
    d.rectangle((7, 5, 8, 11), fill=CHAIN[2] + (255,))   # edge-on link through both
    d.line((7, 5, 7, 11), fill=CHAIN[4] + (255,))
    d.point([(7, 8), (8, 8)], fill=CHAIN[0] + (255,))
    save_png(img, 'item/chain')


def tex_flanged_top():
    """end grain of the flanged cogwheel hub: stripped-spruce rings (drawn here)"""
    rnd = random.Random(7)
    img = Image.new('RGBA', (16, 16))
    p = img.load()
    for y in range(16):
        for x in range(16):
            r = max(abs(x - 7.5), abs(y - 7.5))
            ring = int(r)
            if ring >= 7:
                c = SPRUCE[0]
            else:
                c = SPRUCE[[3, 4, 3, 2, 3, 2, 1][ring]]
                if rnd.random() < 0.12:
                    c = SPRUCE[max(0, SPRUCE.index(c) - 1)]
            p[x, y] = c + (255,)
    save_png(img, 'block/flanged_cogwheel_top')


def tex_chain_pulley():
    """our rope pulley, with a smaller chain hole + a chain guide beside it on the shaft faces"""
    img = load('block/rope_pulley')
    p = img.load()
    for qy in (0, 16):                       # both side faces in the 32x32 sheet (upper right and its twin below)
        if qy == 16:
            break
        ox, oy = 16, qy
        frame = p[ox + 3, oy + 3]
        rim = p[ox + 4, oy + 4]
        # refill the old hole with the frame, then cut the new one
        for y in range(4, 12):
            for x in range(3, 13):
                p[ox + x, oy + y] = frame
        hole = [(4, 5, 8, 10)]
        for (x0, y0, x1, y1) in hole:
            for y in range(y0, y1 + 1):
                for x in range(x0, x1 + 1):
                    p[ox + x, oy + y] = rim
            for y in range(y0 + 1, y1):
                for x in range(x0 + 1, x1):
                    p[ox + x, oy + y] = (0, 0, 0, 255)
            for (x, y) in ((x0, y0), (x1, y0), (x0, y1), (x1, y1)):
                p[ox + x, oy + y] = frame
        # chain guide: a little grey block right of the hole
        for y in range(6, 10):
            for x in range(9, 12):
                p[ox + x, oy + y] = (118, 118, 112, 255) if (x == 9 or y == 6) else (92, 92, 88, 255)
        for x in range(3, 13):
            p[ox + x, oy + 13] = (184, 184, 176, 255)   # light slit along the bottom
    save_png(img, 'block/chain_pulley')


def tex_chain_coil(chain):
    """chain wound on the pulley drum: dark, staggered rows of links with a little grain"""
    rnd = random.Random(11)
    img = Image.new('RGBA', (16, 16))
    p = img.load()
    for y in range(16):
        for x in range(16):
            p[x, y] = (CHAIN[0] if rnd.random() < 0.7 else CHAIN[1]) + (255,)
    for row in range(4):
        y = row * 4
        off = 0 if row % 2 == 0 else 2
        for x0 in range(-4 + off, 16, 4):
            for (dx, dy, c) in ((0, 0, CHAIN[2]), (1, 0, CHAIN[3]), (2, 0, CHAIN[2]), (0, 1, CHAIN[2]), (2, 1, CHAIN[1]),
                                (0, 2, CHAIN[1]), (1, 2, CHAIN[1]), (2, 2, CHAIN[1])):
                if 0 <= x0 + dx < 16:
                    p[x0 + dx, y + dy] = c + (255,)
    save_png(img, 'block/chain_pulley_coil')


def tex_chain_magnet():
    """our pulley magnet with its rope strip turned to chain"""
    img = load('block/pulley_magnet')
    ropeish = lambda c: c[0] > c[2] + 30 and c[0] > 70
    img = remap(img, CHAIN[1:], mask=ropeish)
    save_png(img, 'block/chain_pulley_magnet')


# ---------------------------------------------------------------------------------------------------------- models
CURSOR = {}


def face(tex, uv, rot=None, cull=None):
    f = {'texture': tex, 'uv': [round(v, 3) for v in uv]}
    if rot:
        f['rotation'] = rot
    if cull:
        f['cullface'] = cull
    return f


def el(fr, to, faces, angle=0, origin=(8, 8, 8), name=None):
    e = {'from': [round(v, 4) for v in fr], 'to': [round(v, 4) for v in to], 'faces': faces}
    if angle:
        e['rotation'] = {'angle': angle, 'axis': 'y', 'origin': list(origin)}
    if name:
        e['name'] = name
    return e


AXIS = el((6, 0, 6), (10, 16, 10), {
    'north': face('#axis', (6, 0, 10, 16)), 'east': face('#axis', (6, 0, 10, 16)),
    'south': face('#axis', (6, 0, 10, 16)), 'west': face('#axis', (6, 0, 10, 16)),
    'up': face('#axis_top', (6, 6, 10, 10)), 'down': face('#axis_top', (6, 6, 10, 10))}, name='Axis')

DISPLAY = {
    'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
    'thirdperson_lefthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
    'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.4, 0.4, 0.4]},
    'firstperson_lefthand': {'rotation': [0, -135, 0], 'scale': [0.4, 0.4, 0.4]},
    'ground': {'translation': [0, 3, 0], 'scale': [0.25, 0.25, 0.25]},
    'gui': {'rotation': [30, -135, 0], 'scale': [0.625, 0.625, 0.625]},
    'fixed': {'scale': [0.5, 0.5, 0.5]}}

COG_TEXTURES = {'axis': 'create:block/shaft', 'axis_top': 'create:block/shaft_top', 'planks': 'minecraft:blocks/planks_spruce',
                'end': 'create:block/flanged_cogwheel_top', 'particle': 'create:block/flanged_cogwheel_top'}


def rotate_box_north(apothem_out, apothem_in, half_w, y0, y1):
    """a ring segment on the north side (-z) of the centre, as from/to"""
    return (8 - half_w, y0, 8 - apothem_out), (8 + half_w, y1, 8 - apothem_in)


def octagon_ring(apothem_out, apothem_in, y0, y1, tex, faces_wanted, eps=0.02):
    """8 boxes, one per octagon side: 4 straight + 4 turned 45 deg (those 0.02 thinner so the overlaps never z-fight)"""
    half = apothem_out * math.tan(math.radians(22.5))
    els = []
    for i, (fx, fz) in enumerate(((0, -1), (1, 0), (0, 1), (-1, 0))):
        for turned in (False, True):
            d = eps if turned else 0
            if fx == 0:
                zs = sorted((8 + fz * apothem_out, 8 + fz * apothem_in))
                fr, to = (8 - half, y0 + d, zs[0]), (8 + half, y1 - d, zs[1])
                out = 'north' if fz < 0 else 'south'
            else:
                xs = sorted((8 + fx * apothem_out, 8 + fx * apothem_in))
                fr, to = (xs[0], y0 + d, 8 - half), (xs[1], y1 - d, 8 + half)
                out = 'west' if fx < 0 else 'east'
            w = 2 * half
            depth = apothem_out - apothem_in
            faces = {}
            if 'out' in faces_wanted:
                faces[out] = face(tex, (8 - w / 2, 8 - (y1 - y0) / 2, 8 + w / 2, 8 + (y1 - y0) / 2))
            if 'top' in faces_wanted:
                rot = {'north': None, 'south': 180, 'west': 270, 'east': 90}[out]
                faces['up'] = face(tex, (8 - w / 2, 16 - depth, 8 + w / 2, 16), rot)
                faces['down'] = face(tex, (8 - w / 2, 16 - depth, 8 + w / 2, 16), rot)
            els.append(el(fr, to, faces, angle=45 if turned else 0))
    return els


def model_flanged_small():
    """small flanged cogwheel: 8x8x8 hub, two rings of 8 teeth (the flanges), a plank disc in the groove between"""
    els = [AXIS]
    tooth_h = [(4.5, 6.5), (9.5, 11.5)]
    for (y0, y1) in tooth_h:
        for (fx, fz) in ((0, -1), (1, 0), (0, 1), (-1, 0)):
            # straight teeth: 6 wide, 4 deep at the block edge
            if fx == 0:
                fr, to = (5, y0, 0 if fz < 0 else 12), (11, y1, 4 if fz < 0 else 16)
                out = 'north' if fz < 0 else 'south'
                sides = ('east', 'west')
            else:
                fr, to = (0 if fx < 0 else 12, y0, 5), (4 if fx < 0 else 16, y1, 11)
                out = 'west' if fx < 0 else 'east'
                sides = ('north', 'south')
            faces = {out: face('#planks', (5, 6, 11, 8)), 'up': face('#planks', (5, 1, 11, 5)), 'down': face('#planks', (5, 11, 11, 15))}
            for s in sides:
                faces[s] = face('#planks', (2, 6, 6, 8))
            els.append(el(fr, to, faces))
            # diagonal teeth: same tooth turned 45 deg, pulled in so its tip stays inside the block
            if fx == 0:
                fr2, to2 = (4.5, y0 + 0.1, 0.2 if fz < 0 else 12.2), (11.5, y1 - 0.1, 3.8 if fz < 0 else 15.8)
            else:
                fr2, to2 = (0.2 if fx < 0 else 12.2, y0 + 0.1, 4.5), (3.8 if fx < 0 else 15.8, y1 - 0.1, 11.5)
            els.append(el(fr2, to2, {out: face('#planks', (4.5, 6, 11.5, 8)), 'up': face('#planks', (4.5, 1, 11.5, 4.6)),
                                     'down': face('#planks', (4.5, 11, 11.5, 14.6))}, angle=45))
    # groove disc: four plank bars across the middle, only their ends show between the flanges
    for angle in (0, 45, -45):
        els.append(el((1, 6.4, 5.2), (15, 9.6, 10.8), {'east': face('#planks', (5, 6.4, 11, 9.6)), 'west': face('#planks', (5, 6.4, 11, 9.6))}, angle=angle))
    els.append(el((5.2, 6.4, 1), (10.8, 9.6, 15), {'north': face('#planks', (5, 6.4, 11, 9.6)), 'south': face('#planks', (5, 6.4, 11, 9.6))}))
    els.append(el((4, 4, 4), (12, 12, 12), {f: face('#end', (4, 4, 12, 12)) for f in ('north', 'east', 'south', 'west', 'up', 'down')}, name='Hub'))
    model('small_flanged_cogwheel', {'parent': 'block/block', 'textures': COG_TEXTURES, 'display': DISPLAY, 'elements': els})


def model_flanged_large():
    """large flanged cogwheel: octagonal flanges (34 across), octagonal groove (30 across), 18 wide hub with a plank rim"""
    els = [AXIS]
    els += octagon_ring(17, 8.9, 4.5, 6.5, '#planks', ('out', 'top'))
    els += octagon_ring(17, 8.9, 9.5, 11.5, '#planks', ('out', 'top'))
    els += octagon_ring(15, 0.5, 6.5, 9.5, '#planks', ('out',))
    y0, y1 = 3.97, 12.03
    els.append(el((1, y0, 1), (15, y1, 15), {'up': face('#end', (1, 1, 15, 15)), 'down': face('#end', (1, 1, 15, 15))}, name='Hub'))
    for (fr, to, out) in (((0, y0, 1), (1, y1, 15), 'west'), ((15, y0, 1), (16, y1, 15), 'east'),
                          ((1, y0, 0), (15, y1, 1), 'north'), ((1, y0, 15), (15, y1, 16), 'south')):
        els.append(el(fr, to, {'up': face('#end', (0, 0, 16, 1) if out in ('north', 'south') else (0, 0, 1, 16)),
                               'down': face('#end', (0, 0, 16, 1) if out in ('north', 'south') else (0, 0, 1, 16))}))
    for (fr, to, out) in (((-1, y0, 1), (0, y1, 15), 'west'), ((16, y0, 1), (17, y1, 15), 'east'),
                          ((1, y0, -1), (15, y1, 0), 'north'), ((1, y0, 16), (15, y1, 17), 'south')):
        els.append(el(fr, to, {out: face('#planks', (1, 4, 15, 12)), 'up': face('#planks', (1, 0, 15, 1)), 'down': face('#planks', (1, 15, 15, 16))}, name='Rim'))
    model('large_flanged_cogwheel', {'parent': 'block/block', 'textures': COG_TEXTURES, 'display': DISPLAY, 'elements': els})


def chain_planes(y0, y1, tex='#chain'):
    """two crossed 3 px planes, turned 45 deg - a hanging chain"""
    v = (0, 16 - (y1 - y0), 3, 16)
    w = (3, 16 - (y1 - y0), 6, 16)
    return [el((6.5, y0, 8), (9.5, y1, 8), {'north': face(tex, v), 'south': face(tex, v)}, angle=45, origin=(8, 8, 8)),
            el((8, y0, 6.5), (8, y1, 9.5), {'east': face(tex, w), 'west': face(tex, w)}, angle=45, origin=(8, 8, 8))]


def models_pulley():
    model('chain_pulley', {'parent': 'create:block/rope_pulley/block', 'textures': {'1': 'create:block/chain_pulley'}})
    model('chain_pulley_item', {'parent': 'create:block/rope_pulley/item', 'textures': {
        '1': 'create:block/chain_pulley', '2': 'create:block/chain_pulley_coil', '6': 'create:block/chain_pulley_magnet',
        'particle': 'create:block/chain_pulley_magnet'}})
    model('chain_coil', {'parent': 'create:block/rope_pulley/rope_coil', 'textures': {'2': 'create:block/chain_pulley_coil'}})
    t = {'chain': 'create:block/chain_drive_chain', 'particle': 'create:block/chain_drive_chain'}
    model('chain_rope', {'parent': 'block/block', 'textures': t, 'elements': chain_planes(0, 16)})
    model('chain_rope_half', {'parent': 'block/block', 'textures': t, 'elements': chain_planes(0, 8)})
    with open(os.path.join(MODELS, 'block', 'rope_pulley', 'pulley_magnet.json')) as f:
        magnet = json.load(f)
    base = [e for e in magnet['elements'] if not (e['to'][1] >= 16 and e['from'][1] >= 2 and e['to'][0] - e['from'][0] < 5)]
    mt = {'1': 'create:block/chute_large', '6': 'create:block/chain_pulley_magnet', 'chain': 'create:block/chain_drive_chain',
          'particle': 'create:block/chain_pulley_magnet'}
    model('chain_pulley_magnet', {'parent': 'block/block', 'textures': mt, 'elements': base + chain_planes(4, 16)})
    model('chain_pulley_magnet_half', {'parent': 'block/block', 'textures': mt, 'elements': base + chain_planes(4, 8)})


def states_and_items():
    for n in ('small_flanged_cogwheel', 'large_flanged_cogwheel'):
        m = 'create:bitsnbobs/' + n
        blockstate(n, {'axis=y': {'model': m}, 'axis=x': {'model': m, 'x': 90, 'y': 90}, 'axis=z': {'model': m, 'x': 90}})
        item_model(n, {'parent': 'create:block/bitsnbobs/' + n})
    blockstate('chain_pulley', {'facing=north': {'model': 'create:bitsnbobs/chain_pulley', 'y': 90},
                                'facing=south': {'model': 'create:bitsnbobs/chain_pulley', 'y': 90},
                                'facing=east': {'model': 'create:bitsnbobs/chain_pulley'},
                                'facing=west': {'model': 'create:bitsnbobs/chain_pulley'}})
    item_model('chain_pulley', {'parent': 'create:block/bitsnbobs/chain_pulley_item'})
    blockstate('chain_rope', {'part=full': {'model': 'create:bitsnbobs/chain_rope'},
                              'part=half': {'model': 'create:bitsnbobs/chain_rope_half'},
                              'part=coil': {'model': 'create:bitsnbobs/chain_coil'}})
    blockstate('chain_pulley_magnet', {'part=full': {'model': 'create:bitsnbobs/chain_pulley_magnet'},
                                       'part=half': {'model': 'create:bitsnbobs/chain_pulley_magnet_half'},
                                       'part=coil': {'model': 'create:bitsnbobs/chain_pulley_magnet'}})
    item_model('chain', {'parent': 'item/generated', 'textures': {'layer0': 'create:item/chain'}})


def recipes():
    ore = lambda o: {'type': 'forge:ore_dict', 'ore': o}
    recipe('small_flanged_cogwheel', {'type': 'minecraft:crafting_shapeless', 'ingredients': [{'item': 'create:cogwheel_small'}, ore('nuggetIron')],
                                      'result': {'item': 'create:small_flanged_cogwheel'}})
    recipe('large_flanged_cogwheel', {'type': 'minecraft:crafting_shapeless', 'ingredients': [{'item': 'create:cogwheel_large'}, ore('nuggetIron')],
                                      'result': {'item': 'create:large_flanged_cogwheel'}})
    # vanilla 1.16+'s chain recipe - 1.12 has no chain, Bits 'n' Bobs pays its drives in chains
    recipe('chain', {'type': 'minecraft:crafting_shaped', 'pattern': ['N', 'I', 'N'], 'key': {'N': ore('nuggetIron'), 'I': ore('ingotIron')},
                     'result': {'item': 'create:chain'}})
    # Bits 'n' Bobs makes it by applying a chain to a rope pulley (that works here too, keeping the chain); this is the
    # recipe-book way
    recipe('chain_pulley', {'type': 'minecraft:crafting_shapeless', 'ingredients': [{'item': 'create:rope_pulley'}, ore('chain')],
                            'result': {'item': 'create:chain_pulley'}})


def main():
    chain = tex_chain_drive()
    tex_belt()
    tex_rope()
    tex_chain_item(chain)
    tex_flanged_top()
    tex_chain_pulley()
    tex_chain_coil(chain)
    tex_chain_magnet()
    model_flanged_small()
    model_flanged_large()
    models_pulley()
    states_and_items()
    recipes()
    import gen_bitsnbobs_wave2
    gen_bitsnbobs_wave2.main()


if __name__ == '__main__':
    main()
