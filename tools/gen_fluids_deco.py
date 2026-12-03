#!/usr/bin/env python3
"""Create Legacy+: textures, models and blockstates for the fluid extras (valve, smart / encased / glass pipe, honey)
and the decoration group (metal bars / ladders / scaffolding, girders, brackets, copycats, casings, iron / rose quartz /
experience blocks, glass panes, framed glass door).

Our own art: every texture is drawn here with PIL, coloured from this port's existing metal block textures
(block_brass.png, block_copper.png, block_andesite_alloy.png, block_zinc.png) or recoloured from the port's own casing
and glass textures. Nothing is copied or traced from Create's (All Rights Reserved) assets; model geometry is our own,
the bars / ladder / pane models only parent vanilla Minecraft's templates.

Run from the repo root:  python3 tools/gen_fluids_deco.py
"""
import json
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'create')
TEX = os.path.join(ROOT, 'textures')
MODELS = os.path.join(ROOT, 'models')
STATES = os.path.join(ROOT, 'blockstates')
rng = random.Random(1130)

T = (0, 0, 0, 0)


def save_png(img, rel):
    path = os.path.join(TEX, rel + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def save_json(obj, rel, base=MODELS):
    path = os.path.join(base, rel + '.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=1)
        f.write('\n')


def state(rel, obj):
    save_json(obj, rel, STATES)


def model(rel, obj):
    save_json(obj, 'block/' + rel)


def item(rel, obj):
    save_json(obj, 'item/' + rel)


def item_parent(name, parent):
    item(name, {'parent': parent})


def item_flat(name, tex):
    item(name, {'parent': 'item/generated', 'textures': {'layer0': tex}})


def palette(file, n=5):
    im = Image.open(os.path.join(TEX, 'block', file)).convert('RGBA')
    cs = sorted(set(p[:3] for p in im.getdata() if p[3] > 0), key=sum)
    return [cs[round(i * (len(cs) - 1) / (n - 1))] + (255,) for i in range(n)]


def hexpal(*hs):
    return [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for h in hs]


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (c[3],)


METALS = {
    'andesite': palette('block_andesite_alloy.png'),
    'brass': palette('block_brass.png'),
    'copper': palette('block_copper.png'),
    'zinc': palette('block_zinc.png'),
}
IRON = hexpal('2a2c30', '45484e', '62666c', '868a8f', 'b6b9bc')
RUST = hexpal('3b2620', '5f3a28', '8a5432', 'a8734a', 'c4a07a')


def new(w=16, h=16, fill=T):
    return Image.new('RGBA', (w, h), fill)


def rect(img, x0, y0, x1, y1, c):
    """fill inclusive rect"""
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            if 0 <= x < img.width and 0 <= y < img.height:
                img.putpixel((x, y), c)


def noise_fill(img, x0, y0, x1, y1, pal, weights=None):
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            img.putpixel((x, y), rng.choices(pal, weights)[0])


# ================================================================ textures: metal bars / ladders / scaffolding
def bars_tex(p):
    d, m, b, l, hl = p
    img = new()
    for x0 in (1, 7, 13):                      # three vertical bars, 2px each (the post model shows columns 7-8)
        for y in range(16):
            img.putpixel((x0, y), l)
            img.putpixel((x0 + 1, y), m)
    for y0 in (2, 12):                          # two crossbars
        for x in range(16):
            img.putpixel((x, y0), b if img.getpixel((x, y0))[3] == 0 else hl)
            img.putpixel((x, y0 + 1), d if img.getpixel((x, y0 + 1))[3] == 0 else m)
    return img


def ladder_tex(p):
    d, m, b, l, hl = p
    img = new()
    for y in range(16):
        for x, c in ((1, l), (2, m), (3, d), (12, l), (13, m), (14, d)):
            img.putpixel((x, y), c)
    for y0 in (1, 5, 9, 13):
        for x in range(4, 12):
            img.putpixel((x, y0), b)
            img.putpixel((x, y0 + 1), d)
        img.putpixel((2, y0), hl)
        img.putpixel((13, y0), hl)
    return img


def scaffold_side_tex(p):
    d, m, b, l, hl = p
    img = new()
    rect(img, 0, 0, 15, 0, l)                   # rows 0-1: edge of the top plate
    rect(img, 0, 1, 15, 1, m)
    for y in range(2, 16):                      # corner posts
        img.putpixel((0, y), l); img.putpixel((1, y), m)
        img.putpixel((14, y), b); img.putpixel((15, y), d)
    rect(img, 2, 8, 13, 8, b)                   # middle rail
    rect(img, 2, 9, 13, 9, d)
    rect(img, 2, 15, 13, 15, m)                 # bottom rail
    for i in range(6):                          # a diagonal brace in each half
        img.putpixel((2 + i * 2, 7 - i), m); img.putpixel((3 + i * 2, 7 - i), b)
    return img


def scaffold_top_tex(p):
    d, m, b, l, hl = p
    img = new()
    rect(img, 0, 0, 15, 15, d)
    rect(img, 1, 1, 14, 14, m)
    for y in range(2, 14):                      # grate: holes every other pixel pair
        for x in range(2, 14):
            if (x // 2 + y // 2) % 2 == 0 and x % 2 == 0 and y % 2 == 0:
                img.putpixel((x, y), T)
            elif (x + y) % 4 == 0:
                img.putpixel((x, y), b)
    for x in range(16):
        img.putpixel((x, 0), l); img.putpixel((0, x), l)
    for c in ((0, 0), (15, 0), (0, 15), (15, 15)):
        img.putpixel(c, hl)
    return img


# ================================================================ textures: girder
def girder_side_tex():
    d, m, b, l, hl = IRON
    img = new()
    noise_fill(img, 0, 0, 15, 15, [d, m, m], None)
    rect(img, 0, 2, 15, 2, l); rect(img, 0, 3, 15, 3, b)          # top flange
    rect(img, 0, 12, 15, 12, b); rect(img, 0, 13, 15, 13, d)      # bottom flange
    for x in (2, 7, 13):
        img.putpixel((x, 5), hl); img.putpixel((x, 10), hl)
        img.putpixel((x + 1, 5), d); img.putpixel((x + 1, 10), d)
    rect(img, 0, 0, 15, 1, m); rect(img, 0, 14, 15, 15, m)
    return img


def girder_top_tex():
    d, m, b, l, hl = IRON
    img = new()
    noise_fill(img, 0, 0, 15, 15, [m, b, b])
    for y in range(16):
        img.putpixel((4, y), l); img.putpixel((11, y), d)
    for y in (2, 7, 12):
        img.putpixel((7, y), hl); img.putpixel((8, y + 1), d)
    return img


def girder_pole_tex():
    d, m, b, l, hl = IRON
    img = new()
    noise_fill(img, 0, 0, 15, 15, [d, m])
    for y in range(16):
        img.putpixel((4, y), l); img.putpixel((5, y), b)
        img.putpixel((10, y), b); img.putpixel((11, y), d)
    for y in (3, 11):
        img.putpixel((7, y), hl); img.putpixel((8, y), d)
    return img


def girder_end_tex():
    """I-beam cross section for the open beam ends (cutout)"""
    d, m, b, l, hl = IRON
    img = new()
    rect(img, 4, 2, 11, 3, l); rect(img, 4, 3, 11, 3, b)
    rect(img, 4, 12, 11, 13, b); rect(img, 4, 13, 11, 13, d)
    rect(img, 7, 4, 8, 11, m); rect(img, 7, 4, 7, 11, b)
    return img


def girder_pole_top_tex():
    d, m, b, l, hl = IRON
    img = new()
    rect(img, 4, 4, 5, 11, l); rect(img, 10, 4, 11, 11, b)
    rect(img, 6, 7, 9, 8, m)
    return img


# ================================================================ textures: fluids
def valve_tex():
    d, m, b, l, hl = IRON
    cu = METALS['copper']
    img = new()
    noise_fill(img, 0, 0, 15, 15, [m, b])
    rect(img, 0, 0, 15, 0, l); rect(img, 0, 15, 15, 15, d)
    rect(img, 0, 0, 0, 15, l); rect(img, 15, 0, 15, 15, d)
    rect(img, 0, 6, 15, 9, cu[2]); rect(img, 0, 6, 15, 6, cu[3]); rect(img, 0, 9, 15, 9, cu[1])
    for c in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel(c, hl); img.putpixel((c[0] + 1, c[1] + 1), d)
    return img


def valve_handle_tex():
    red = hexpal('4a1010', '7a1c1c', 'a52a24', 'cf4a3a', 'ee8a6a')
    img = new()
    noise_fill(img, 0, 0, 15, 15, red[1:4], [1, 3, 2])
    rect(img, 0, 0, 15, 0, red[4]); rect(img, 0, 15, 15, 15, red[0])
    return img


def smart_pipe_tex():
    br = METALS['brass']
    img = new()
    noise_fill(img, 0, 0, 15, 15, [br[2], br[3]])
    rect(img, 0, 0, 15, 0, br[4]); rect(img, 0, 15, 15, 15, br[0])
    rect(img, 0, 0, 0, 15, br[4]); rect(img, 15, 0, 15, 15, br[1])
    rect(img, 4, 4, 11, 11, br[0]); rect(img, 5, 5, 10, 10, (0x22, 0x1a, 0x14, 255))   # filter slot window
    rect(img, 5, 5, 10, 5, (0x10, 0x0c, 0x0a, 255))
    return img


def encased_open_tex():
    img = Image.open(os.path.join(TEX, 'block', 'casing', 'casing_copper.png')).convert('RGBA')
    cu = palette('pipes.png')
    for x in range(16):
        for y in range(16):
            r = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if r < 3.2:
                img.putpixel((x, y), (0x22, 0x10, 0x10, 255))
            elif r < 4.6:
                img.putpixel((x, y), cu[3] if x + y < 15 else cu[1])
            elif r < 5.4:
                img.putpixel((x, y), cu[0])
    return img


def glass_tube_tex():
    cu = palette('pipes.png')
    glass = (0xd8, 0xf0, 0xf4, 255)
    glass2 = (0xa8, 0xd4, 0xdc, 255)
    img = new()
    for y in range(16):
        img.putpixel((4, y), glass); img.putpixel((11, y), glass2)
    for i in range(3):                       # streaks
        img.putpixel((6 + i, 9 - i), glass); img.putpixel((7 + i, 5 - i), glass)
    for y, c in ((0, cu[3]), (1, cu[1]), (14, cu[3]), (15, cu[1])):
        rect(img, 4, y, 11, y, c)
    return img


def honey_frames(w, frames, base, flow):
    out = new(w, w * frames)
    for f in range(frames):
        for y in range(w):
            for x in range(w):
                if flow:
                    t = (x * 3 + (y - f * 2) * 5) % 17
                else:
                    t = (x * 5 + y * 3 + f * 2 + ((x * y) % 7)) % 19
                c = base[min(len(base) - 1, t * len(base) // 19)]
                out.putpixel((x, f * w + y), c)
    return out


# ================================================================ textures: palettes / blocks
def recolor_casing(interior, frame):
    """the port's copper casing with its frame and its centre recoloured (frame by brightness rank)"""
    src = Image.open(os.path.join(TEX, 'block', 'casing', 'casing_copper.png')).convert('RGBA')
    ctm = Image.open(os.path.join(TEX, 'block', 'casing', 'casing_copper_ctm.png')).convert('RGBA')
    inner = set(src.getpixel((x, y))[:3] for x in range(4, 12) for y in range(4, 12))
    framecols = sorted(set(p[:3] for p in list(src.getdata()) + list(ctm.getdata())) - inner, key=sum)

    def remap(img, tile):
        out = new(img.width, img.height)
        for x in range(img.width):
            for y in range(img.height):
                p = img.getpixel((x, y))[:3]
                if p in inner:
                    out.putpixel((x, y), tile.getpixel((x % 16, y % 16)))
                else:
                    i = framecols.index(p)
                    out.putpixel((x, y), frame[round(i * (len(frame) - 1) / max(1, len(framecols) - 1))])
        return out

    tile = new()
    noise_fill(tile, 0, 0, 15, 15, interior, [2, 3, 3, 1][:len(interior)])
    return remap(src, tile), remap(ctm, tile)


def iron_block_tex(p, rusty):
    d, m, b, l, hl = p
    side = new()
    noise_fill(side, 0, 0, 15, 15, [m, b, b])
    for y in (0, 8):
        rect(side, 0, y, 15, y, l)
        rect(side, 0, y + 7, 15, y + 7, d)
    for y in (2, 13):
        for x in (2, 13):
            side.putpixel((x, y), hl); side.putpixel((x + 1, y + 1 if y < 15 else y), d)
    top = new()
    noise_fill(top, 0, 0, 15, 15, [m, b])
    rect(top, 0, 0, 15, 0, l); rect(top, 0, 0, 0, 15, l)
    rect(top, 0, 15, 15, 15, d); rect(top, 15, 0, 15, 15, d)
    rect(top, 3, 3, 12, 3, d); rect(top, 3, 12, 12, 12, l); rect(top, 3, 3, 3, 12, d); rect(top, 12, 3, 12, 12, l)
    if rusty:
        for img in (side, top):
            for _ in range(30):
                x, y = rng.randrange(16), rng.randrange(16)
                img.putpixel((x, y), rng.choice(RUST[1:4]))
    return side, top


ROSE = hexpal('5a1a2c', '8c2a40', 'b8405a', 'e06a82', 'f8a8b8')


def rose_block_tex():
    d, m, b, l, hl = ROSE
    side = new()
    for x in range(16):
        col = [m, b, l, b, m][(x // 3) % 5]
        for y in range(16):
            side.putpixel((x, y), col if (y + x // 3) % 7 else hl)
        if x % 3 == 0:
            for y in range(16):
                side.putpixel((x, y), d)
    top = new()
    for x in range(16):
        for y in range(16):
            r = max(abs(x - 7.5), abs(y - 7.5))
            top.putpixel((x, y), [hl, l, b, m, b, m, d, d][int(r)])
    return side, top


def tiles_tex(n):
    d, m, b, l, hl = ROSE
    img = new()
    s = 16 // n
    for x in range(16):
        for y in range(16):
            lx, ly = x % s, y % s
            if lx == s - 1 or ly == s - 1:
                c = d
            elif lx == 0 or ly == 0:
                c = l if (lx == 0 and ly == 0) else b
            else:
                c = rng.choice([m, b, b])
            img.putpixel((x, y), c)
        if s > 4:
            pass
    for tx in range(n):
        for ty in range(n):
            img.putpixel((tx * s + 1, ty * s + 1), hl)
    return img


XP = hexpal('2e5a10', '4f8c1a', '7cc22a', 'b4ec4a', 'f0ffb0')


def xp_block_tex():
    d, m, b, l, hl = XP
    img = new()
    for x in range(16):
        for y in range(16):
            r = abs(x - 7.5) + abs(y - 7.5)
            img.putpixel((x, y), [hl, l, l, b, b, m, m, b, m, d, m, d, d, d, d, d][min(15, int(r))])
    rect(img, 0, 0, 15, 0, m); rect(img, 0, 0, 0, 15, m)
    return img


def xp_nugget_tex():
    d, m, b, l, hl = XP
    img = new()
    pts = {(6, 6): l, (7, 6): hl, (8, 6): l, (5, 7): b, (6, 7): l, (7, 7): l, (8, 7): b, (9, 7): m,
           (5, 8): m, (6, 8): b, (7, 8): b, (8, 8): m, (9, 8): d, (6, 9): d, (7, 9): m, (8, 9): d,
           (4, 9): b, (10, 6): l, (3, 10): m}
    for c, v in pts.items():
        img.putpixel(c, v)
    return img


def copycat_tex():
    z = METALS['zinc']
    img = new()
    noise_fill(img, 0, 0, 15, 15, [z[1], z[2]])
    for i in range(-16, 16, 4):                 # diagonal hatching
        for t in range(16):
            x, y = t, t + i
            if 0 <= y < 16:
                img.putpixel((x, y), z[3])
    rect(img, 0, 0, 15, 0, z[4]); rect(img, 0, 0, 0, 15, z[4])
    rect(img, 0, 15, 15, 15, z[0]); rect(img, 15, 0, 15, 15, z[0])
    return img


def bracket_tex(kind):
    if kind == 'wooden':
        p = hexpal('3a2614', '5a3c20', '7a5430', '9a6c40', 'c09060')
        bolt = IRON[3]
    else:
        p = IRON
        bolt = METALS['andesite'][4]
    img = new()
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), p[1 + ((x * 7 + y * 3) // 5 + (y // 4)) % 3])
    rect(img, 0, 0, 15, 0, p[4]); rect(img, 0, 15, 15, 15, p[0])
    for c in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel(c, bolt)
    return img


def industrial_window_tex(rusty):
    glass = Image.open(os.path.join(TEX, 'block', 'glass', 'framed_glass.png')).convert('RGBA')
    p = IRON
    img = new()
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), glass.getpixel((x, y)))
    for i in range(16):
        for a, c in ((0, p[3]), (1, p[2]), (15, p[0]), (14, p[1]), (7, p[2]), (8, p[1])):
            img.putpixel((a, i), c)
            img.putpixel((i, a), c)
    for c in ((1, 1), (14, 1), (1, 14), (14, 14), (6, 6), (9, 9)):
        img.putpixel(c, p[4])
    top = new()
    noise_fill(top, 0, 0, 15, 15, p[1:4])
    rect(top, 0, 0, 15, 0, p[4]); rect(top, 0, 15, 15, 15, p[0])
    if rusty:
        for im in (img, top):
            for _ in range(24):
                x, y = rng.randrange(16), rng.randrange(16)
                if im.getpixel((x, y))[3] == 255 and im.getpixel((x, y)) in p:
                    im.putpixel((x, y), rng.choice(RUST[1:4]))
    return img, top


def pane_edge_tex(c):
    img = new()
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), shade(c, 1.15 if x < 8 else 0.85))
    return img


def door_tex(top):
    """framed glass sliding door panel: metal frame + the port's framed glass in the middle"""
    glass = Image.open(os.path.join(TEX, 'block', 'glass', 'framed_glass.png')).convert('RGBA')
    d, m, b, l, hl = IRON
    img = new()
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), glass.getpixel((x, y)))
    rect(img, 0, 0, 1, 15, b); rect(img, 14, 0, 15, 15, m)
    rect(img, 0, 0, 0, 15, l); rect(img, 15, 0, 15, 15, d)
    if top:
        rect(img, 0, 0, 15, 1, b); rect(img, 0, 0, 15, 0, l)
    else:
        rect(img, 0, 13, 15, 15, m); rect(img, 0, 15, 15, 15, d)
        rect(img, 12, 1, 12, 4, hl)            # handle (top of the bottom half)
    return img


# ================================================================ model helpers
def el(frm, to, tex, faces='nsewud', cull=None):
    names = {'n': 'north', 's': 'south', 'e': 'east', 'w': 'west', 'u': 'up', 'd': 'down'}
    f = {}
    for k in faces:
        t = tex[k] if isinstance(tex, dict) else tex
        f[names[k]] = {'texture': t}
        if cull and k in cull:
            f[names[k]]['cullface'] = names[k]
    return {'from': list(frm), 'to': list(to), 'faces': f}


def swap_xz(e):
    """copy of an element with x and z swapped (rotates the part 90 degrees about Y)"""
    sw = {'north': 'west', 'south': 'east', 'east': 'south', 'west': 'north', 'up': 'up', 'down': 'down'}
    return {'from': [e['from'][2], e['from'][1], e['from'][0]], 'to': [e['to'][2], e['to'][1], e['to'][0]],
            'faces': {sw[k]: v for k, v in e['faces'].items()}}


def run():
    # ------------------------------------------------------------ metal bars / ladders / scaffolding
    for mat, p in (('andesite', METALS['andesite']), ('brass', METALS['brass']), ('copper', METALS['copper'])):
        save_png(bars_tex(p), 'block/deco/%s_bars' % mat)
        t = 'create:block/deco/%s_bars' % mat
        for part in ('post_ends', 'post', 'cap', 'cap_alt', 'side', 'side_alt'):
            model('bars/%s_%s' % (mat, part), {'parent': 'block/iron_bars_' + part,
                                               'textures': {'particle': t, 'bars': t, 'edge': t}})
        m = lambda part: 'create:bars/%s_%s' % (mat, part)
        state('%s_bars' % mat, {'multipart': [
            {'apply': {'model': m('post_ends')}},
            {'when': {'north': 'false', 'east': 'false', 'south': 'false', 'west': 'false'}, 'apply': {'model': m('post')}},
            {'when': {'north': 'true', 'east': 'false', 'south': 'false', 'west': 'false'}, 'apply': {'model': m('cap')}},
            {'when': {'north': 'false', 'east': 'true', 'south': 'false', 'west': 'false'}, 'apply': {'model': m('cap'), 'y': 90}},
            {'when': {'north': 'false', 'east': 'false', 'south': 'true', 'west': 'false'}, 'apply': {'model': m('cap_alt')}},
            {'when': {'north': 'false', 'east': 'false', 'south': 'false', 'west': 'true'}, 'apply': {'model': m('cap_alt'), 'y': 90}},
            {'when': {'north': 'true'}, 'apply': {'model': m('side')}},
            {'when': {'east': 'true'}, 'apply': {'model': m('side'), 'y': 90}},
            {'when': {'south': 'true'}, 'apply': {'model': m('side_alt')}},
            {'when': {'west': 'true'}, 'apply': {'model': m('side_alt'), 'y': 90}},
        ]})
        item_flat('%s_bars' % mat, t)

        save_png(ladder_tex(p), 'block/deco/%s_ladder' % mat)
        t = 'create:block/deco/%s_ladder' % mat
        model('ladder/%s' % mat, {'parent': 'block/ladder', 'textures': {'particle': t, 'texture': t}})
        state('%s_ladder' % mat, {'variants': {
            'facing=north': {'model': 'create:ladder/%s' % mat},
            'facing=east': {'model': 'create:ladder/%s' % mat, 'y': 90},
            'facing=south': {'model': 'create:ladder/%s' % mat, 'y': 180},
            'facing=west': {'model': 'create:ladder/%s' % mat, 'y': 270}}})
        item_flat('%s_ladder' % mat, t)

        save_png(scaffold_side_tex(p), 'block/deco/%s_scaffolding_side' % mat)
        save_png(scaffold_top_tex(p), 'block/deco/%s_scaffolding_top' % mat)
        side, top = 'create:block/deco/%s_scaffolding_side' % mat, 'create:block/deco/%s_scaffolding_top' % mat
        elems = [el((0, 14, 0), (16, 16, 16), {'u': '#top', 'd': '#top', 'n': '#side', 's': '#side', 'e': '#side', 'w': '#side'},
                    cull='nsewu')]
        for e in elems[0]['faces'].values():
            if e['texture'] == '#side':
                e['uv'] = [0, 0, 16, 2]
        # the four sides: zero-thickness frames visible from both sides
        for (frm, to, a, b) in (((0, 0, 0), (16, 14, 0), 'n', 's'), ((0, 0, 16), (16, 14, 16), 's', 'n'),
                                ((0, 0, 0), (0, 14, 16), 'w', 'e'), ((16, 0, 0), (16, 14, 16), 'e', 'w')):
            e = el(frm, to, '#side', faces=a + b, cull=a)
            for f in e['faces'].values():
                f['uv'] = [0, 2, 16, 16]
            elems.append(e)
        model('scaffolding/%s' % mat, {'parent': 'block/block', 'ambientocclusion': False,
                                       'textures': {'particle': top, 'top': top, 'side': side}, 'elements': elems})
        state('%s_scaffolding' % mat, {'variants': {'normal': {'model': 'create:scaffolding/%s' % mat}}})
        item_parent('%s_scaffolding' % mat, 'create:block/scaffolding/%s' % mat)

    # ------------------------------------------------------------ girder
    save_png(girder_side_tex(), 'block/deco/girder_side')
    save_png(girder_top_tex(), 'block/deco/girder_top')
    save_png(girder_pole_tex(), 'block/deco/girder_pole')
    save_png(girder_end_tex(), 'block/deco/girder_end')
    save_png(girder_pole_top_tex(), 'block/deco/girder_pole_top')
    gt = {'particle': 'create:block/deco/girder_side', 'side': 'create:block/deco/girder_side',
          'top': 'create:block/deco/girder_top', 'pole': 'create:block/deco/girder_pole',
          'end': 'create:block/deco/girder_end', 'cap': 'create:block/deco/girder_pole_top'}
    pole = el((4, 0, 4), (12, 16, 12), {'n': '#pole', 's': '#pole', 'e': '#pole', 'w': '#pole', 'u': '#cap', 'd': '#cap'}, cull='ud')
    beam_x = el((0, 2, 4), (16, 14, 12), {'n': '#side', 's': '#side', 'u': '#top', 'd': '#top', 'e': '#end', 'w': '#end'}, cull='ew')
    for f in ('east', 'west'):
        beam_x['faces'][f]['uv'] = [4, 2, 12, 14]
    model('girder/pole', {'parent': 'block/block', 'textures': gt, 'elements': [pole]})
    model('girder/beam_x', {'parent': 'block/block', 'textures': gt, 'elements': [beam_x]})
    model('girder/top', {'parent': 'block/block', 'textures': gt,
                         'elements': [el((4, 14, 4), (12, 16, 12), {'n': '#pole', 's': '#pole', 'e': '#pole', 'w': '#pole', 'u': '#cap'}, faces='nsewu', cull='u')]})
    model('girder/bottom', {'parent': 'block/block', 'textures': gt,
                            'elements': [el((4, 0, 4), (12, 2, 12), {'n': '#pole', 's': '#pole', 'e': '#pole', 'w': '#pole', 'd': '#cap'}, faces='nsewd', cull='d')]})
    # shaft collar of the girder encased shaft (shaft along Z, beam along X); the shaft itself is the spinning TESR
    collar = el((5, 5, 2), (11, 11, 14), {'n': '#cap', 's': '#cap', 'e': '#pole', 'w': '#pole', 'u': '#pole', 'd': '#pole'})
    model('girder/encased_shaft_z', {'parent': 'block/block', 'textures': gt, 'elements': [beam_x, collar]})
    state('metal_girder', {'multipart': [
        {'when': {'axis': 'y'}, 'apply': {'model': 'create:girder/pole'}},
        {'when': {'x': 'true'}, 'apply': {'model': 'create:girder/beam_x'}},
        {'when': {'z': 'true'}, 'apply': {'model': 'create:girder/beam_x', 'y': 90}},
        {'when': {'top': 'true', 'axis': 'x|z'}, 'apply': {'model': 'create:girder/top'}},
        {'when': {'bottom': 'true', 'axis': 'x|z'}, 'apply': {'model': 'create:girder/bottom'}},
    ]})
    state('metal_girder_encased_shaft', {'multipart': [
        {'when': {'axis': 'z'}, 'apply': {'model': 'create:girder/encased_shaft_z'}},
        {'when': {'axis': 'x'}, 'apply': {'model': 'create:girder/encased_shaft_z', 'y': 90}},
        {'when': {'top': 'true'}, 'apply': {'model': 'create:girder/top'}},
        {'when': {'bottom': 'true'}, 'apply': {'model': 'create:girder/bottom'}},
    ]})
    item('metal_girder', {'parent': 'block/block', 'textures': gt, 'elements': [pole, beam_x]})

    # ------------------------------------------------------------ brackets (rendered on shafts / pipes)
    bracket_parts = {
        # mount plate on the bottom, clamp around a 4px shaft / 8px pipe that runs along Z
        'shaft': [((4, 0, 4), (12, 2, 12)), ((5, 2, 6), (6, 11, 10)), ((10, 2, 6), (11, 11, 10)), ((5, 10, 6), (11, 11, 10))],
        'pipe': [((2, 0, 4), (14, 2, 12)), ((3, 2, 6), (4, 13, 10)), ((12, 2, 6), (13, 13, 10)), ((3, 12, 6), (13, 13, 10))],
    }
    for kind in ('wooden', 'metal'):
        save_png(bracket_tex(kind), 'block/deco/%s_bracket' % kind)
        t = {'particle': 'create:block/deco/%s_bracket' % kind, '0': 'create:block/deco/%s_bracket' % kind}
        for part, boxes in bracket_parts.items():
            els = [el(a, b, '#0') for a, b in boxes]
            model('bracket/%s_%s_z' % (kind, part), {'parent': 'block/block', 'textures': t, 'elements': els})
            model('bracket/%s_%s_x' % (kind, part), {'parent': 'block/block', 'textures': t, 'elements': [swap_xz(e) for e in els]})
        # the bracket block exists only to give the TESR / pipe multipart a model: facing (clicked face) x target axis x kind
        variants = {}
        for facing in ('down', 'up', 'north', 'south', 'west', 'east'):
            for axis in ('x', 'y', 'z'):
                for part in ('shaft', 'pipe'):
                    variants['axis=%s,facing=%s,kind=%s' % (axis, facing, part)] = bracket_variant(kind, part, facing, axis)
        state('%s_bracket' % kind, {'variants': variants})
        item_parent('%s_bracket' % kind, 'create:block/bracket/%s_shaft_z' % kind)

    # ------------------------------------------------------------ copycats
    save_png(copycat_tex(), 'block/deco/copycat_base')
    ct = {'particle': 'create:block/deco/copycat_base', '0': 'create:block/deco/copycat_base'}
    model('copycat/panel', {'parent': 'block/block', 'textures': ct, 'elements': [el((0, 0, 0), (16, 3, 16), '#0', cull='nsewd')]})
    model('copycat/step_bottom', {'parent': 'block/block', 'textures': ct, 'elements': [el((0, 0, 8), (16, 8, 16), '#0', cull='sewd')]})
    model('copycat/step_top', {'parent': 'block/block', 'textures': ct, 'elements': [el((0, 8, 8), (16, 16, 16), '#0', cull='sewu')]})
    rot = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'east': {'x': 90, 'y': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}}
    state('copycat_panel', {'variants': {'facing=%s' % f: dict({'model': 'create:copycat/panel'}, **r) for f, r in rot.items()}})
    hy = {'south': 0, 'west': 90, 'north': 180, 'east': 270}
    sv = {}
    for f, y in hy.items():
        for half in ('bottom', 'top'):
            v = {'model': 'create:copycat/step_' + half}
            if y:
                v['y'] = y
            sv['facing=%s,half=%s' % (f, half)] = v
    state('copycat_step', {'variants': sv})
    item_parent('copycat_panel', 'create:block/copycat/panel')
    item_parent('copycat_step', 'create:block/copycat/step_bottom')

    # ------------------------------------------------------------ casings (CTM like the port's other casings)
    for name, interior, frame in (
            ('refined_radiance_casing', hexpal('e8e4d0', 'f4f0de', 'fffbe8', 'ffffff'), hexpal('8a6a20', 'b08c34', 'd4b050', 'ecd07c', 'fff2b0')),
            ('shadow_steel_casing', hexpal('16121c', '1e1826', '261e30', '2e2438'), hexpal('0c0a10', '2a2036', '4a3a5e', '6a5486', '9a84c0'))):
        base, ctm = recolor_casing(interior, frame)
        save_png(base, 'block/casing/' + name)
        save_png(ctm, 'block/casing/%s_ctm' % name)
        with open(os.path.join(TEX, 'block', 'casing', name + '.png.mcmeta'), 'w') as f:
            json.dump({'ctm': {'ctm_version': 1, 'type': 'CTM', 'layer': 'SOLID',
                               'textures': ['create:block/casing/%s_ctm' % name]}}, f, indent=2)
        model(name, {'parent': 'block/cube_all', 'textures': {'all': 'create:block/casing/' + name}})
        state(name, {'variants': {'normal': {'model': 'create:' + name}}})
        item_parent(name, 'create:block/' + name)

    # ------------------------------------------------------------ iron blocks, rose quartz, experience
    for name, p, rusty in (('industrial_iron_block', IRON, False), ('weathered_iron_block', [shade(c, 0.95) for c in IRON], True)):
        s, t = iron_block_tex(p, rusty)
        save_png(s, 'block/palettes/' + name)
        save_png(t, 'block/palettes/%s_top' % name)
        model('palettes/' + name, {'parent': 'block/cube_column', 'textures': {'side': 'create:block/palettes/' + name, 'end': 'create:block/palettes/%s_top' % name}})
        state(name, {'variants': {'normal': {'model': 'create:palettes/' + name}}})
        item_parent(name, 'create:block/palettes/' + name)
    s, t = rose_block_tex()
    save_png(s, 'block/palettes/rose_quartz_side')
    save_png(t, 'block/palettes/rose_quartz_top')
    model('palettes/rose_quartz_block', {'parent': 'block/cube_column', 'textures': {'side': 'create:block/palettes/rose_quartz_side', 'end': 'create:block/palettes/rose_quartz_top'}})
    state('rose_quartz_block', {'variants': {'axis=y': {'model': 'create:palettes/rose_quartz_block'},
                                             'axis=z': {'model': 'create:palettes/rose_quartz_block', 'x': 90},
                                             'axis=x': {'model': 'create:palettes/rose_quartz_block', 'x': 90, 'y': 90}}})
    item_parent('rose_quartz_block', 'create:block/palettes/rose_quartz_block')
    for name, n in (('rose_quartz_tiles', 2), ('small_rose_quartz_tiles', 4)):
        save_png(tiles_tex(n), 'block/palettes/' + name)
        model('palettes/' + name, {'parent': 'block/cube_all', 'textures': {'all': 'create:block/palettes/' + name}})
        state(name, {'variants': {'normal': {'model': 'create:palettes/' + name}}})
        item_parent(name, 'create:block/palettes/' + name)
    save_png(xp_block_tex(), 'block/palettes/experience_block')
    model('palettes/experience_block', {'parent': 'block/cube_all', 'textures': {'all': 'create:block/palettes/experience_block'}})
    state('experience_block', {'variants': {'normal': {'model': 'create:palettes/experience_block'}}})
    item_parent('experience_block', 'create:block/palettes/experience_block')
    save_png(xp_nugget_tex(), 'item/experience_nugget')
    item_flat('experience_nugget', 'create:item/experience_nugget')

    # ------------------------------------------------------------ glass panes (framed glass + windows)
    panes = [('framed_glass_pane', 'create:block/glass/framed_glass', IRON[3]),
             ('horizontal_framed_glass_pane', 'create:block/glass/framed_glass_horizontal', IRON[3]),
             ('vertical_framed_glass_pane', 'create:block/glass/framed_glass_vertical', IRON[3]),
             ('tiled_glass_pane', 'create:block/framed_glass_tiles_pane', IRON[3])]
    tiles_src = os.path.join(TEX, 'block', 'glass', 'framed_glass_tiles.png')
    if os.path.exists(tiles_src):
        panes[3] = ('tiled_glass_pane', 'create:block/glass/framed_glass_tiles', IRON[3])
    for wood in ('oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'iron'):
        img = Image.open(os.path.join(TEX, 'block', 'glass', 'window_%s.png' % wood)).convert('RGBA')
        name = 'ornate_iron_window_pane' if wood == 'iron' else '%s_window_pane' % wood
        panes.append((name, 'create:block/glass/window_' + wood, img.getpixel((0, 8))))
    for name, pane, edge_col in panes:
        save_png(pane_edge_tex(edge_col), 'block/glass/%s_edge' % name)
        tx = {'particle': pane, 'pane': pane, 'edge': 'create:block/glass/%s_edge' % name}
        for part in ('post', 'side', 'side_alt', 'noside', 'noside_alt'):
            model('pane/%s_%s' % (name, part), {'parent': 'block/pane_' + part, 'textures': tx})
        m = lambda part: 'create:pane/%s_%s' % (name, part)
        state(name, {'multipart': [
            {'apply': {'model': m('post')}},
            {'when': {'north': 'true'}, 'apply': {'model': m('side')}},
            {'when': {'east': 'true'}, 'apply': {'model': m('side'), 'y': 90}},
            {'when': {'south': 'true'}, 'apply': {'model': m('side_alt')}},
            {'when': {'west': 'true'}, 'apply': {'model': m('side_alt'), 'y': 90}},
            {'when': {'north': 'false'}, 'apply': {'model': m('noside')}},
            {'when': {'east': 'false'}, 'apply': {'model': m('noside_alt')}},
            {'when': {'south': 'false'}, 'apply': {'model': m('noside_alt'), 'y': 90}},
            {'when': {'west': 'false'}, 'apply': {'model': m('noside'), 'y': 270}},
        ]})
        item_flat(name, pane)
    # industrial / weathered iron window panes (the port's window_iron block has these two as variants)
    for name, src in (('industrial_iron_window_pane', 'window_industrial'), ('weathered_iron_window_pane', 'window_industrial_rusty')):
        mj = json.load(open(os.path.join(MODELS, 'block', src + '.json')))
        tex = mj['textures']['side']
        if not os.path.exists(os.path.join(TEX, 'block', 'glass', src + '.png')):
            # the port's window_iron block had no art for these two variants: draw it (side + top)
            w, top = industrial_window_tex(src.endswith('rusty'))
            save_png(w, 'block/glass/' + src)
            save_png(top, 'block/glass/%s_top' % src)
        save_png(pane_edge_tex(IRON[2]), 'block/glass/%s_edge' % name)
        tx = {'particle': tex, 'pane': tex, 'edge': 'create:block/glass/%s_edge' % name}
        for part in ('post', 'side', 'side_alt', 'noside', 'noside_alt'):
            model('pane/%s_%s' % (name, part), {'parent': 'block/pane_' + part, 'textures': tx})
        m = lambda part, name=name: 'create:pane/%s_%s' % (name, part)
        state(name, json.load(open(os.path.join(STATES, 'oak_window_pane.json'))))
        with open(os.path.join(STATES, name + '.json')) as f:
            s = f.read().replace('create:pane/oak_window_pane_', 'create:pane/%s_' % name)
        with open(os.path.join(STATES, name + '.json'), 'w') as f:
            f.write(s)
        item_flat(name, tex)

    # ------------------------------------------------------------ framed glass door (sliding door like the port's others)
    save_png(door_tex(False), 'block/framed_glass_door_bottom')
    save_png(door_tex(True), 'block/framed_glass_door_top')
    side = new()
    noise_fill(side, 0, 0, 15, 15, IRON[2:4])
    save_png(side, 'block/framed_glass_door_side')
    for part in ('bottom', 'bottom_open_left', 'bottom_open_right', 'top', 'top_open_left', 'top_open_right'):
        mj = json.load(open(os.path.join(MODELS, 'block', 'copper_door', part + '.json')))
        for k, v in mj['textures'].items():
            mj['textures'][k] = v.replace('copper_door', 'framed_glass_door').replace('create:block/copper_casing', 'create:block/framed_glass_door_side')
        model('framed_glass_door/' + part, mj)
    with open(os.path.join(STATES, 'copper_sliding_door.json')) as f:
        s = f.read().replace('create:copper_door/', 'create:framed_glass_door/')
    with open(os.path.join(STATES, 'framed_glass_door.json'), 'w') as f:
        f.write(s)
    icon = new()
    d = door_tex(False)
    for x in range(4, 12):
        for y in range(1, 15):
            icon.putpixel((x, y), d.getpixel((x * 2 - 8 if x * 2 - 8 < 16 else 15, y)))
    rect(icon, 4, 1, 4, 14, IRON[4]); rect(icon, 11, 1, 11, 14, IRON[1]); rect(icon, 4, 1, 11, 1, IRON[4]); rect(icon, 4, 14, 11, 14, IRON[1])
    save_png(icon, 'item/framed_glass_door')
    item_flat('framed_glass_door', 'create:item/framed_glass_door')

    # ------------------------------------------------------------ fluid valve / smart pipe / encased / glass pipe
    save_png(valve_tex(), 'block/fluid/fluid_valve')
    save_png(valve_handle_tex(), 'block/fluid/fluid_valve_handle')
    save_png(smart_pipe_tex(), 'block/fluid/smart_fluid_pipe')
    save_png(encased_open_tex(), 'block/fluid/encased_fluid_pipe_open')
    save_png(glass_tube_tex(), 'block/fluid/glass_fluid_pipe')
    vt = {'particle': 'create:block/fluid/fluid_valve', '0': 'create:block/fluid/fluid_valve'}
    housing = el((3, 4, 3), (13, 12, 13), '#0')
    collar = el((5, 5, 1), (11, 11, 3), '#0', faces='nsewud')
    model('fluid_valve/housing', {'parent': 'block/block', 'textures': vt, 'elements': [housing, collar]})
    ht = {'particle': 'create:block/fluid/fluid_valve_handle', '0': 'create:block/fluid/fluid_valve_handle'}
    handle = [el((6, 6, 13), (10, 10, 15), '#0'), el((2, 7, 14), (14, 9, 16), '#0'), el((7, 2, 14), (9, 14, 16), '#0')]
    model('fluid_valve/handle', {'parent': 'block/block', 'textures': ht, 'elements': handle})
    st = {'particle': 'create:block/fluid/smart_fluid_pipe', '0': 'create:block/fluid/smart_fluid_pipe'}
    model('smart_fluid_pipe/housing', {'parent': 'block/block', 'textures': st, 'elements': [el((3, 4, 3), (13, 12, 13), '#0')]})
    gt2 = {'particle': 'create:block/fluid/glass_fluid_pipe', '0': 'create:block/fluid/glass_fluid_pipe'}
    model('glass_fluid_pipe/tube', {'parent': 'block/block', 'textures': gt2, 'elements': [el((4, 0, 4), (12, 16, 12), '#0', faces='nsew')]})

    # axis rotations: canonical pipe along Y
    arot = {'y': {}, 'z': {'x': 90}, 'x': {'x': 90, 'y': 90}}
    ends = {'y': ('up', 'down'), 'z': ('north', 'south'), 'x': ('east', 'west')}

    def pipe_parts(axis, extra):
        a, b = ends[axis]
        return [{'when': {'axis': axis}, 'apply': {'model': 'create:fluid_pipe/connection/' + a}},
                {'when': {'axis': axis}, 'apply': {'model': 'create:fluid_pipe/connection/' + b}},
                {'when': {'axis': axis}, 'apply': dict({'model': extra}, **arot[axis])}]

    valve = []
    smart = []
    glass = []
    for axis in ('x', 'y', 'z'):
        valve += pipe_parts(axis, 'create:fluid_valve/housing')
        smart += pipe_parts(axis, 'create:smart_fluid_pipe/housing')
        glass += pipe_parts(axis, 'create:glass_fluid_pipe/tube')[2:]
    state('fluid_valve', {'multipart': valve})
    state('smart_fluid_pipe', {'multipart': smart})
    state('glass_fluid_pipe', {'multipart': glass})
    state('fluid_valve_handle', {'variants': {'axis=z': {'model': 'create:fluid_valve/handle'},
                                              'axis=y': {'model': 'create:fluid_valve/handle', 'x': 90},
                                              'axis=x': {'model': 'create:fluid_valve/handle', 'y': 90}}})
    item('fluid_valve', {'parent': 'block/block', 'textures': dict(vt, h='create:block/fluid/fluid_valve_handle'),
                         'elements': [housing, collar] + [dict(e, faces={k: {'texture': '#h'} for k in e['faces']}) for e in handle]})
    item('smart_fluid_pipe', {'parent': 'block/block', 'textures': st, 'elements': [el((3, 4, 3), (13, 12, 13), '#0'), el((6, 0, 6), (10, 16, 10), '#0')]})

    ot = 'create:block/fluid/encased_fluid_pipe_open'
    ct2 = 'create:block/casing/casing_copper'
    cube_face = {'north': ('n',), 'south': ('s',), 'east': ('e',), 'west': ('w',), 'up': ('u',), 'down': ('d',)}
    parts = []
    for d, (k,) in cube_face.items():
        model('encased_fluid_pipe/open_' + d, {'parent': 'block/block', 'textures': {'particle': ct2, '0': ot},
                                               'elements': [el((0, 0, 0), (16, 16, 16), '#0', faces=k, cull=k)]})
        model('encased_fluid_pipe/closed_' + d, {'parent': 'block/block', 'textures': {'particle': ct2, '0': ct2},
                                                 'elements': [el((0, 0, 0), (16, 16, 16), '#0', faces=k, cull=k)]})
        parts.append({'when': {d: 'true'}, 'apply': {'model': 'create:encased_fluid_pipe/open_' + d}})
        parts.append({'when': {d: 'false'}, 'apply': {'model': 'create:encased_fluid_pipe/closed_' + d}})
    state('encased_fluid_pipe', {'multipart': parts})

    # pipe brackets: extra multipart entries appended to fluid_pipe.json (bracket = type_facing from the pipe's meta)
    fp = json.load(open(os.path.join(STATES, 'fluid_pipe.json')))
    fp['multipart'] = [p for p in fp['multipart'] if 'bracket' not in p.get('when', {})]
    axis_sides = {'x': 'east', 'y': 'up', 'z': 'north'}
    for kind in ('wooden', 'metal'):
        for facing in ('down', 'up', 'north', 'south', 'west', 'east'):
            for axis in ('x', 'y', 'z'):
                if axis == {'down': 'y', 'up': 'y', 'north': 'z', 'south': 'z', 'west': 'x', 'east': 'x'}[facing]:
                    continue
                v = bracket_variant(kind, 'pipe', facing, axis)
                fp['multipart'].append({'when': {'bracket': '%s_%s' % (kind, facing), axis_sides[axis]: 'pipe|rim'}, 'apply': v})
    state('fluid_pipe', fp)

    # ------------------------------------------------------------ honey fluid
    honey = hexpal('a8600c', 'c87a14', 'e09a22', 'f0b838', 'fcd25a')
    save_png(honey_frames(16, 16, honey, False), 'fluid/honey_still')
    save_png(honey_frames(32, 16, honey, True), 'fluid/honey_flowing')
    for n in ('honey_still', 'honey_flowing'):
        with open(os.path.join(TEX, 'fluid', n + '.png.mcmeta'), 'w') as f:
            json.dump({'animation': {'frametime': 2}}, f, indent=2)


def bracket_variant(kind, part, facing, axis):
    """blockstate entry for a bracket clicked onto 'facing' of a shaft / pipe running along 'axis'.
    Canonical model: mount plate at the bottom (facing=up), target along Z (or X for the _x copy)."""
    if facing in ('up', 'down'):
        v = {'model': 'create:bracket/%s_%s_%s' % (kind, part, 'x' if axis == 'x' else 'z')}
        if facing == 'down':
            v['x'] = 180
        return v
    mount = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}[facing]
    v = {'model': 'create:bracket/%s_%s_%s' % (kind, part, 'z' if axis == 'y' else 'x'), 'x': 90}
    y = {'south': 0, 'west': 90, 'north': 180, 'east': 270}[mount]
    if y:
        v['y'] = y
    return v


if __name__ == '__main__':
    run()
    print('ok')
