#!/usr/bin/env python3
"""Equipment group art for Create Legacy+ (backtanks, diving gear, extendo grip, potato cannon, toolboxes, wand of
symmetry, clipboard, crafting blueprint) - drawn from scratch in the palette of the port's own items (Create's textures
and models are All Rights Reserved; only the shapes' ideas are Create's). Also writes the matching block/item model and
blockstate JSON. GUI sheets live in gen_create_gui.py.
Run from the repo root: python3 tools/gen_equipment_art.py"""
import json, os, sys
from PIL import Image

ROOT = os.path.join(sys.argv[1] if len(sys.argv) > 1 else '.', 'src/main/resources/assets/create')
TEX = os.path.join(ROOT, 'textures')
CLEAR = (0, 0, 0, 0)

# dark -> light ramps (copper from our ingot_copper.png, brass/andesite from gen_create_items.py)
COPPER = [(92, 40, 18, 255), (140, 60, 24, 255), (182, 79, 28, 255), (232, 129, 78, 255), (255, 175, 124, 255)]
NETH = [(24, 20, 24, 255), (44, 38, 44, 255), (66, 58, 64, 255), (94, 84, 90, 255), (128, 118, 124, 255)]
BRASS = [(127, 73, 51, 255), (173, 98, 69, 255), (204, 118, 81, 255), (251, 204, 104, 255), (255, 235, 148, 255)]
ANDESITE = [(44, 54, 53, 255), (74, 85, 81, 255), (94, 105, 99, 255), (169, 175, 161, 255), (201, 202, 186, 255)]
GLASS = [(40, 70, 90, 255), (90, 150, 180, 255), (170, 220, 240, 255), (230, 250, 255, 255)]
LEATHER = [(60, 36, 20, 255), (92, 58, 32, 255), (120, 78, 44, 255)]
OUT = (30, 18, 10, 255)


def img(w=16, h=16): return Image.new('RGBA', (w, h), CLEAR)


def put(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height: im.putpixel((x, y), c)


def fill(im, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1): put(im, x, y, c)


def save(im, *path):
    p = os.path.join(TEX, *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p)


def cylinder(im, x0, y0, x1, y1, ramp):
    """vertical cylinder shaded left-dark, right-light, outlined"""
    w = x1 - x0
    for x in range(x0, x1 + 1):
        t = (x - x0) / max(1, w)
        c = ramp[1] if t < .2 else ramp[2] if t < .5 else ramp[3] if t < .8 else ramp[2]
        fill(im, x, y0, x, y1, c)
    fill(im, x0, y0, x1, y0, ramp[4]); fill(im, x0, y1, x1, y1, ramp[0])
    for y in range(y0, y1 + 1): put(im, x0 - 1, y, OUT); put(im, x1 + 1, y, OUT)
    fill(im, x0, y0 - 1, x1, y0 - 1, OUT); fill(im, x0, y1 + 1, x1, y1 + 1, OUT)


# ---------------- items ----------------

def backtank_item(name, ramp):
    im = img()
    cylinder(im, 3, 4, 6, 13, ramp)
    cylinder(im, 9, 4, 12, 13, ramp)
    fill(im, 5, 2, 10, 3, ANDESITE[2]); fill(im, 6, 1, 9, 1, ANDESITE[3])       # top cog housing
    for x in (5, 7, 9): put(im, x, 1, ANDESITE[4])
    fill(im, 7, 5, 8, 12, LEATHER[1]); fill(im, 7, 5, 7, 12, LEATHER[0])        # strap between the tanks
    fill(im, 2, 8, 13, 8, LEATHER[2])                                            # belt
    put(im, 4, 6, ramp[4]); put(im, 10, 6, ramp[4])
    save(im, 'item', name + '.png')


def helmet_item(name, ramp):
    im = img()
    for y in range(2, 14):
        for x in range(2, 14):
            dx, dy = x - 7.5, y - 7.5
            if dx * dx + dy * dy <= 36:
                put(im, x, y, ramp[2] if dx < 2 else ramp[3])
    for y in range(2, 14):
        for x in range(2, 14):
            dx, dy = x - 7.5, y - 7.5
            if 30 < dx * dx + dy * dy <= 42: put(im, x, y, OUT)
    for y in range(5, 10):                                                       # round window
        for x in range(5, 11):
            dx, dy = x - 7.5, y - 7
            if dx * dx + dy * dy <= 7: put(im, x, y, GLASS[1] if dy > 0 else GLASS[2])
    put(im, 6, 5, GLASS[3])
    for x in range(4, 12): put(im, x, 12, ramp[1]); put(im, x, 13, ramp[0])     # neck ring
    for (x, y) in ((4, 4), (11, 4), (3, 8), (12, 8)): put(im, x, y, ramp[4])    # rivets
    save(im, 'item', name + '.png')


def boots_item(name, ramp):
    im = img()
    for bx in (1, 8):
        fill(im, bx + 1, 3, bx + 4, 10, ramp[2]); fill(im, bx + 1, 3, bx + 1, 10, ramp[1])
        fill(im, bx + 1, 11, bx + 6, 12, ramp[1]); fill(im, bx + 1, 13, bx + 6, 13, ANDESITE[1])   # heavy sole
        fill(im, bx + 1, 6, bx + 4, 6, ramp[3]); put(im, bx + 4, 3, ramp[4])
        for y in range(2, 14): put(im, bx, y, OUT)
        fill(im, bx + 1, 2, bx + 4, 2, OUT); fill(im, bx + 5, 10, bx + 6, 10, OUT); put(im, bx + 7, 11, OUT); put(im, bx + 7, 12, OUT)
        fill(im, bx, 14, bx + 6, 14, OUT)
    save(im, 'item', name + '.png')


def extendo_grip():
    im = img()
    for i in range(10):                                                          # diagonal rod, handle bottom-left
        x, y = 2 + i, 13 - i
        put(im, x, y, ANDESITE[3]); put(im, x + 1, y, ANDESITE[2]); put(im, x, y + 1, ANDESITE[1])
        if i % 3 == 0: put(im, x, y, BRASS[3])
    fill(im, 1, 12, 3, 14, BRASS[1]); put(im, 2, 13, BRASS[3])                   # handle
    fill(im, 11, 1, 14, 4, BRASS[3]); fill(im, 12, 2, 13, 3, BRASS[2])           # grabber hand
    put(im, 14, 1, BRASS[4]); put(im, 11, 1, BRASS[4]); put(im, 15, 3, BRASS[2]); put(im, 13, 0, BRASS[2])
    save(im, 'item', 'extendo_grip.png')


def potato_cannon():
    im = img()
    for i in range(9):                                                           # copper barrel, muzzle top-right
        x, y = 5 + i, 10 - i
        fill(im, x, y, x + 1, y + 1, COPPER[2]); put(im, x + 1, y, COPPER[3]); put(im, x, y + 2, COPPER[1])
    fill(im, 12, 1, 15, 3, COPPER[0]); fill(im, 13, 1, 14, 2, OUT)               # muzzle
    fill(im, 3, 9, 7, 13, ANDESITE[2]); fill(im, 3, 9, 7, 9, ANDESITE[3])        # air chamber
    fill(im, 1, 12, 3, 15, BRASS[1]); put(im, 2, 13, BRASS[3])                   # grip
    put(im, 6, 11, BRASS[3]); put(im, 9, 7, COPPER[4])
    save(im, 'item', 'potato_cannon.png')


def wand_of_symmetry():
    im = img()
    for i in range(10):
        x, y = 2 + i, 13 - i
        put(im, x, y, NETH[2]); put(im, x + 1, y, NETH[3])
    for i in (2, 5): put(im, 2 + i, 13 - i, BRASS[3])
    for (x, y, c) in ((12, 1, GLASS[3]), (11, 2, GLASS[2]), (12, 2, GLASS[2]), (13, 2, GLASS[1]), (12, 3, GLASS[1]),
                      (11, 3, GLASS[2]), (13, 1, GLASS[2]), (14, 2, GLASS[1]), (12, 4, GLASS[0]), (10, 3, GLASS[1])):
        put(im, x, y, c)
    fill(im, 9, 5, 11, 5, BRASS[2]); fill(im, 13, 4, 14, 4, BRASS[2])
    save(im, 'item', 'wand_of_symmetry.png')


def clipboard_item():
    im = img()
    fill(im, 2, 2, 13, 15, LEATHER[2]); fill(im, 2, 2, 2, 15, LEATHER[1]); fill(im, 2, 15, 13, 15, LEATHER[0])
    fill(im, 4, 4, 11, 13, (240, 232, 210, 255))
    for y in (6, 8, 10, 12): fill(im, 5, y, 10, y, (180, 170, 150, 255))
    put(im, 5, 6, (60, 140, 70, 255)); put(im, 5, 8, (60, 140, 70, 255))
    fill(im, 5, 1, 10, 3, ANDESITE[3]); fill(im, 6, 1, 9, 1, ANDESITE[4]); fill(im, 7, 2, 8, 2, ANDESITE[0])
    save(im, 'item', 'clipboard.png')


BP = [(30, 56, 104, 255), (46, 86, 150, 255), (88, 130, 196, 255), (190, 214, 240, 255)]


def blueprint_paper(im, ox=0, oy=0):
    fill(im, ox + 1, oy + 1, ox + 14, oy + 14, BP[1])
    for k in range(1, 15):
        put(im, ox + k, oy + 1, BP[2]); put(im, ox + k, oy + 14, BP[0]); put(im, ox + 1, oy + k, BP[2]); put(im, ox + 14, oy + k, BP[0])
    for g in (5, 10):
        for k in range(2, 14): put(im, ox + g, oy + k, BP[2]); put(im, ox + k, oy + g, BP[2])


def crafting_blueprint():
    im = img()
    blueprint_paper(im)
    fill(im, 3, 3, 4, 4, BP[3]); fill(im, 11, 6, 12, 8, BP[3]); fill(im, 7, 11, 8, 12, BP[3])
    fill(im, 0, 1, 0, 14, OUT); fill(im, 15, 1, 15, 14, OUT); fill(im, 1, 0, 14, 0, OUT); fill(im, 1, 15, 14, 15, OUT)
    save(im, 'item', 'crafting_blueprint.png')
    ent = img()
    blueprint_paper(ent)
    fill(ent, 0, 0, 15, 0, (190, 140, 90, 255)); fill(ent, 0, 15, 15, 15, (150, 104, 62, 255))   # wooden frame
    fill(ent, 0, 0, 0, 15, (170, 120, 76, 255)); fill(ent, 15, 0, 15, 15, (150, 104, 62, 255))
    save(ent, 'entity', 'crafting_blueprint.png')


# ---------------- blocks ----------------

def backtank_block(name, ramp):
    """16x16: left half = tank side (u 0-8), right top = top (u 8-16, v 0-8), right bottom = strap/front plate"""
    im = img()
    for x in range(0, 8):
        c = ramp[1] if x < 2 else ramp[2] if x < 4 else ramp[3] if x < 6 else ramp[2]
        fill(im, x, 0, x, 15, c)
    fill(im, 0, 0, 7, 0, ramp[4]); fill(im, 0, 15, 7, 15, ramp[0])
    for y in (4, 11): fill(im, 0, y, 7, y, ramp[1])                             # hoops
    fill(im, 8, 0, 15, 7, ramp[2]); fill(im, 9, 1, 14, 6, ramp[3])
    fill(im, 10, 2, 13, 5, ANDESITE[2]); fill(im, 11, 3, 12, 4, ANDESITE[0])     # shaft hole
    fill(im, 8, 8, 15, 15, LEATHER[1]); fill(im, 8, 8, 15, 8, LEATHER[2]); fill(im, 11, 10, 12, 13, BRASS[3])
    save(im, 'block', name + '.png')


DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'silver', 'cyan', 'purple',
        'blue', 'brown', 'green', 'red', 'black']
DYE_RGB = {'white': (233, 236, 236), 'orange': (240, 118, 19), 'magenta': (189, 68, 179), 'light_blue': (58, 175, 217),
           'yellow': (248, 197, 39), 'lime': (112, 185, 25), 'pink': (237, 141, 172), 'gray': (62, 68, 71),
           'silver': (142, 142, 134), 'cyan': (21, 137, 145), 'purple': (121, 42, 172), 'blue': (53, 57, 157),
           'brown': (114, 71, 40), 'green': (84, 109, 27), 'red': (161, 39, 34), 'black': (30, 30, 34)}


def shade(rgb, f): return tuple(max(0, min(255, int(c * f))) for c in rgb) + (255,)


def toolbox_texture(color):
    """16x16: rows 0-7 body side with plank seam + brass corner, rows 8-11 lid, 12-15 metal (handle / latch / drawer)"""
    rgb = DYE_RGB[color]
    im = img()
    for y in range(0, 8):
        for x in range(16):
            f = 1.0 if (x + y * 3) % 7 else .92
            if y == 0: f = 1.18
            if y == 7: f = .7
            put(im, x, y, shade(rgb, f))
    fill(im, 0, 3, 15, 3, shade(rgb, .8))
    for (x, y) in ((0, 0), (15, 0), (0, 7), (15, 7)): put(im, x, y, BRASS[3])
    for y in range(8, 12):
        for x in range(16): put(im, x, y, shade(rgb, 1.25 if y == 8 else 1.05 if y < 11 else .75))
    for x in range(16):                                                         # metal strip
        fill(im, x, 12, x, 15, ANDESITE[3] if x % 4 else ANDESITE[2])
    fill(im, 0, 12, 15, 12, ANDESITE[4]); fill(im, 0, 15, 15, 15, ANDESITE[1])
    fill(im, 6, 13, 9, 14, BRASS[3])                                             # latch
    save(im, 'block', 'toolbox', color + '.png')


def clipboard_block():
    im = img()
    fill(im, 0, 0, 15, 15, LEATHER[2]); fill(im, 0, 0, 15, 0, LEATHER[1]); fill(im, 0, 15, 15, 15, LEATHER[0])
    fill(im, 2, 3, 13, 14, (240, 232, 210, 255))
    for y in (5, 7, 9, 11, 13): fill(im, 3, y, 12, y, (190, 180, 160, 255))
    fill(im, 5, 0, 10, 2, ANDESITE[3]); fill(im, 6, 1, 9, 1, ANDESITE[0])
    save(im, 'block', 'clipboard.png')


# ---------------- armor (64x32 biped layer) ----------------

def armor_diving(name, ramp):
    im = img(64, 32)
    # helmet: head box UV (0,0) 8x8x8, overlay helmet on the same spot
    fill(im, 8, 0, 23, 7, ramp[2])
    fill(im, 0, 8, 31, 15, ramp[2])
    for x in range(0, 32, 8): fill(im, x, 8, x, 15, ramp[1])
    fill(im, 0, 15, 31, 15, ramp[0]); fill(im, 0, 8, 31, 8, ramp[3])
    for y in range(10, 14):                                                     # front window (u 8-16)
        for x in range(10, 14): put(im, x, y, GLASS[1] if y > 11 else GLASS[2])
    fill(im, 9, 9, 14, 9, ramp[4]); fill(im, 9, 14, 14, 14, ramp[1])
    for (x, y) in ((1, 10), (6, 10), (17, 10), (22, 10), (25, 12), (30, 12)): put(im, x, y, ramp[4])   # side ports / rivets
    fill(im, 18, 11, 21, 13, GLASS[1])                                          # left port
    fill(im, 2, 11, 5, 13, GLASS[1])                                            # right port
    # boots: leg box UV (0,16), lower 6 rows of every side + the sole
    for x0 in (0,):
        fill(im, x0, 25, x0 + 15, 31, ramp[2])
        fill(im, x0, 25, x0 + 15, 25, ramp[3]); fill(im, x0, 30, x0 + 15, 31, ANDESITE[1])
        fill(im, 8, 16, 11, 19, ANDESITE[1])
        for x in range(0, 16, 4): fill(im, x, 25, x, 29, ramp[1])
    im.save(os.path.join(TEX, 'armor', name + '_diving.png'))


def armor_backtank(name, ramp):
    """ModelBacktank: straps on the body (UV 16,16, inflated) + the tank box 8x10x4 at UV (32,0) on the back"""
    im = img(64, 32)
    # straps over the shoulders: body front (20..27, 20..31) and back (32..39)
    for x0 in (20, 32):
        fill(im, x0 + 1, 20, x0 + 2, 31, LEATHER[1]); fill(im, x0 + 5, 20, x0 + 6, 31, LEATHER[1])
        fill(im, x0, 27, x0 + 7, 28, LEATHER[2])
        put(im, x0 + 3, 27, BRASS[3]); put(im, x0 + 4, 27, BRASS[3])
    fill(im, 21, 16, 22, 19, LEATHER[1]); fill(im, 25, 16, 26, 19, LEATHER[1])  # top of shoulders
    # tank box: UV origin (32,0), size 8 wide x 10 tall x 4 deep -> top (36..43, 0..3), bottom (44..51, 0..3),
    # sides (32..35 / 44..47, 4..13), front (36..43, 4..13), back (48..55, 4..13)
    fill(im, 36, 0, 51, 3, ramp[3]); fill(im, 38, 1, 41, 2, ANDESITE[2])
    for x in range(32, 56):
        t = ((x - 32) % 12) / 12
        c = ramp[1] if t < .2 else ramp[2] if t < .5 else ramp[3] if t < .8 else ramp[2]
        fill(im, x, 4, x, 13, c)
    fill(im, 32, 4, 55, 4, ramp[4]); fill(im, 32, 13, 55, 13, ramp[0])
    fill(im, 32, 7, 55, 7, ramp[1]); fill(im, 32, 11, 55, 11, ramp[1])
    fill(im, 51, 5, 52, 12, ramp[0])                                            # seam between the two cylinders (back)
    fill(im, 39, 5, 40, 12, LEATHER[1])                                         # strap visible on the front face
    im.save(os.path.join(TEX, 'armor', name + '_backtank.png'))


# ---------------- models / blockstates ----------------

def write_json(rel, data):
    p = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def full_faces(tex, uv=None, cull=None):
    return {f: {'texture': tex, 'uv': uv or [0, 0, 16, 16]} for f in ('north', 'east', 'south', 'west', 'up', 'down')}


def models():
    for name, kind in (('copper_backtank', 'generated'), ('netherite_backtank', 'generated'),
                       ('copper_diving_helmet', 'generated'), ('netherite_diving_helmet', 'generated'),
                       ('copper_diving_boots', 'generated'), ('netherite_diving_boots', 'generated'),
                       ('extendo_grip', 'handheld'), ('potato_cannon', 'handheld'), ('wand_of_symmetry', 'handheld'),
                       ('clipboard', 'generated'), ('crafting_blueprint', 'generated')):
        write_json('models/item/%s.json' % name, {'parent': 'item/' + kind, 'textures': {'layer0': 'create:item/' + name}})
    # extendo grip: held far out in first person (Create renders a long arm; we stretch the grip forward)
    write_json('models/item/extendo_grip.json', {
        'parent': 'item/handheld', 'textures': {'layer0': 'create:item/extendo_grip'},
        'display': {'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 4.2, -2.6], 'scale': [1.36, 1.36, 1.36]},
                    'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 4.2, -2.6], 'scale': [1.36, 1.36, 1.36]},
                    'thirdperson_righthand': {'rotation': [0, -90, 55], 'translation': [0, 6, 1.5], 'scale': [1.1, 1.1, 1.1]},
                    'thirdperson_lefthand': {'rotation': [0, 90, -55], 'translation': [0, 6, 1.5], 'scale': [1.1, 1.1, 1.1]}}})
    # backtank block: two tanks + strap plate, shaft opening on top (the half shaft is the TESR's)
    for mat in ('copper', 'netherite'):
        t = 'create:block/%s_backtank' % mat
        side = {'texture': '#tank', 'uv': [0, 0, 8, 16]}
        top = {'texture': '#tank', 'uv': [8, 0, 16, 8]}
        els = []
        for (x0, x1) in ((3, 8), (8, 13)):
            els.append({'from': [x0, 0, 5], 'to': [x1, 13, 11], 'faces': {
                'north': side, 'south': side, 'east': side, 'west': side, 'up': top, 'down': side}})
        els.append({'from': [5, 13, 6], 'to': [11, 14, 10], 'faces': {f: {'texture': '#tank', 'uv': [9, 1, 15, 3]} for f in
                                                                      ('north', 'south', 'east', 'west', 'up')}})
        els.append({'from': [4, 3, 11], 'to': [12, 11, 12], 'faces': {f: {'texture': '#tank', 'uv': [8, 8, 16, 16]} for f in
                                                                      ('north', 'south', 'east', 'west', 'up', 'down')}})
        write_json('models/block/%s_backtank.json' % mat, {'parent': 'block/block', 'textures': {'particle': t, 'tank': t}, 'elements': els})
        write_json('blockstates/%s_backtank.json' % mat, {'variants': {
            'facing=%s' % f: {'model': 'create:%s_backtank' % mat, 'y': r} for f, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    # toolbox: case with lid, handle and latch facing north
    case = {'from': [1, 0, 3], 'to': [15, 7, 13]}
    lid = {'from': [0.5, 7, 2.5], 'to': [15.5, 9, 13.5]}
    handle_posts = [{'from': [4, 9, 7], 'to': [5, 12, 9]}, {'from': [11, 9, 7], 'to': [12, 12, 9]}]
    handle = {'from': [4, 11, 7], 'to': [12, 12, 9]}
    latch = {'from': [6, 5, 2.5], 'to': [10, 8, 3]}

    def faces(uv): return {f: {'texture': '#body', 'uv': uv} for f in ('north', 'east', 'south', 'west', 'up', 'down')}
    els = [dict(case, faces=faces([0, 0, 16, 8])), dict(lid, faces=faces([0, 8, 16, 12]))]
    els += [dict(p, faces=faces([0, 12, 2, 15])) for p in handle_posts]
    els += [dict(handle, faces=faces([4, 12, 12, 13])), dict(latch, faces=faces([6, 13, 10, 15]))]
    write_json('models/block/toolbox.json', {'parent': 'block/block', 'textures': {'particle': '#body'}, 'elements': els,
                                             'display': {'gui': {'rotation': [30, 225, 0], 'translation': [0, 1.5, 0], 'scale': [0.8, 0.8, 0.8]}}})
    for c in DYES:
        write_json('models/block/toolbox_%s.json' % c, {'parent': 'create:block/toolbox', 'textures': {'body': 'create:block/toolbox/' + c}})
        write_json('models/item/%s_toolbox.json' % c, {'parent': 'create:block/toolbox_' + c})
        write_json('blockstates/%s_toolbox.json' % c, {'variants': {
            'facing=%s' % f: {'model': 'create:toolbox_' + c, 'y': r} for f, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    # clipboard: floor (lying, clip toward north) and wall (against the south side, facing north)
    cb = 'create:block/clipboard'
    write_json('models/block/clipboard_floor.json', {'parent': 'block/block', 'textures': {'particle': cb, 'board': cb}, 'elements': [
        {'from': [2, 0, 1], 'to': [14, 1, 15], 'faces': {'up': {'texture': '#board', 'uv': [2, 0, 14, 15]},
                                                        'down': {'texture': '#board', 'uv': [2, 0, 14, 15]},
                                                        'north': {'texture': '#board', 'uv': [2, 15, 14, 16]},
                                                        'south': {'texture': '#board', 'uv': [2, 15, 14, 16]},
                                                        'east': {'texture': '#board', 'uv': [0, 15, 15, 16]},
                                                        'west': {'texture': '#board', 'uv': [0, 15, 15, 16]}}}]})
    write_json('models/block/clipboard_wall.json', {'parent': 'block/block', 'textures': {'particle': cb, 'board': cb}, 'elements': [
        {'from': [2, 0, 15], 'to': [14, 15, 16], 'faces': {'north': {'texture': '#board', 'uv': [2, 0, 14, 15]},
                                                          'south': {'texture': '#board', 'uv': [2, 0, 14, 15]},
                                                          'up': {'texture': '#board', 'uv': [2, 15, 14, 16]},
                                                          'down': {'texture': '#board', 'uv': [2, 15, 14, 16]},
                                                          'east': {'texture': '#board', 'uv': [0, 15, 1, 16]},
                                                          'west': {'texture': '#board', 'uv': [0, 15, 1, 16]}}}]})
    v = {}
    for f, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        v['attach=floor,facing=%s' % f] = {'model': 'create:clipboard_floor', 'y': r}
        v['attach=wall,facing=%s' % f] = {'model': 'create:clipboard_wall', 'y': r}
        v['attach=ceiling,facing=%s' % f] = {'model': 'create:clipboard_floor', 'x': 180, 'y': (r + 180) % 360}
    write_json('blockstates/clipboard.json', {'variants': v})


backtank_item('copper_backtank', COPPER); backtank_item('netherite_backtank', NETH)
helmet_item('copper_diving_helmet', COPPER); helmet_item('netherite_diving_helmet', NETH)
boots_item('copper_diving_boots', COPPER); boots_item('netherite_diving_boots', NETH)
extendo_grip(); potato_cannon(); wand_of_symmetry(); clipboard_item(); crafting_blueprint()
backtank_block('copper_backtank', COPPER); backtank_block('netherite_backtank', NETH)
for c in DYES: toolbox_texture(c)
clipboard_block()
os.makedirs(os.path.join(TEX, 'armor'), exist_ok=True)
armor_diving('copper', COPPER); armor_diving('netherite', NETH)
armor_backtank('copper', COPPER); armor_backtank('netherite', NETH)
models()
print('equipment art + models written under', ROOT)
