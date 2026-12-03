#!/usr/bin/env python3
"""Create: Loconautics group, part 1 (nl.melonstudios.create.loconautics): textures, models, blockstates, item models,
recipes and lang lines. "Based on Create: Loconautics by Lycoris (MIT)" - the CODE and recipe data are MIT; the ART is
All Rights Reserved, so every texture here is drawn with PIL or derived from this port's own textures, and the model
geometry is our own (only overall proportions / palette follow the original). Nothing is copied or traced.

Run from the repo root:  python3 tools/gen_loconautics.py --part2   (physics-train assets only; a full run without
--part2 also rewrites part 1 files that were fixed by hand later - check git diff after it)
Also writes ~/mc-mods/research/loconautics-compare.png (their textures left, ours right; look-only reference).
"""
import json
import os
import random

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'create')
TEX = os.path.join(ROOT, 'textures')
MODELS = os.path.join(ROOT, 'models')
STATES = os.path.join(ROOT, 'blockstates')
RECIPES = os.path.join(ROOT, 'recipes', 'loconautics')
LANG = os.path.join(ROOT, 'lang', 'en_us.lang')

DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'silver', 'cyan', 'purple',
        'blue', 'brown', 'green', 'red', 'black']
DYE_RGB = {'white': (226, 230, 230), 'orange': (226, 112, 26), 'magenta': (178, 70, 170), 'light_blue': (64, 160, 206),
           'yellow': (232, 186, 44), 'lime': (106, 172, 34), 'pink': (222, 132, 162), 'gray': (74, 79, 84),
           'silver': (142, 144, 138), 'cyan': (28, 128, 136), 'purple': (114, 48, 160), 'blue': (52, 62, 150),
           'brown': (110, 72, 44), 'green': (78, 102, 32), 'red': (150, 38, 36), 'black': (34, 34, 40)}
DYE_ORE = {'white': 'dyeWhite', 'orange': 'dyeOrange', 'magenta': 'dyeMagenta', 'light_blue': 'dyeLightBlue',
           'yellow': 'dyeYellow', 'lime': 'dyeLime', 'pink': 'dyePink', 'gray': 'dyeGray', 'silver': 'dyeLightGray',
           'cyan': 'dyeCyan', 'purple': 'dyePurple', 'blue': 'dyeBlue', 'brown': 'dyeBrown', 'green': 'dyeGreen',
           'red': 'dyeRed', 'black': 'dyeBlack'}
LABEL = {d: ('Light Gray' if d == 'silver' else d.replace('_', ' ').title()) for d in DYES}
HFACING = {'north': 0, 'east': 90, 'south': 180, 'west': 270}

# our palette (industrial iron greys from this port's industrial_iron.png, brass from brass_casing.png)
IRON = [(40, 42, 46), (58, 61, 66), (78, 82, 88), (100, 104, 110), (128, 132, 138), (160, 164, 170)]
BRASS = [(96, 60, 24), (150, 100, 40), (204, 150, 62), (240, 200, 110)]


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
    if 'elements' in obj and 'parent' not in obj:
        obj = dict({'parent': 'block/block'}, **obj)
    save_json(obj, os.path.join(MODELS, 'block', 'loconautics', name + '.json'))


def item_model(name, obj):
    save_json(obj, os.path.join(MODELS, 'item', name + '.json'))


def blockstate(name, variants):
    save_json({'variants': variants}, os.path.join(STATES, name + '.json'))


def recipe(name, obj):
    save_json(obj, os.path.join(RECIPES, name + '.json'))


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3]) + (255,)


def new(w=16, h=16, fill=(0, 0, 0, 0)):
    img = Image.new('RGBA', (w, h), fill)
    return img, ImageDraw.Draw(img)


def noise(img, amount=6, seed=1, box=None):
    rnd = random.Random(seed)
    px = img.load()
    x0, y0, x1, y1 = box or (0, 0, img.width, img.height)
    for y in range(y0, y1):
        for x in range(x0, x1):
            r, g, b, a = px[x, y]
            if a:
                n = rnd.randint(-amount, amount)
                px[x, y] = (max(0, min(255, r + n)), max(0, min(255, g + n)), max(0, min(255, b + n)), a)


def bevel(d, x0, y0, x1, y1, base):
    """flat panel with a light top-left and dark bottom-right edge"""
    d.rectangle((x0, y0, x1, y1), fill=shade(base, 1.0))
    d.line((x0, y0, x1, y0), fill=shade(base, 1.25))
    d.line((x0, y0, x0, y1), fill=shade(base, 1.15))
    d.line((x0, y1, x1, y1), fill=shade(base, 0.62))
    d.line((x1, y0, x1, y1), fill=shade(base, 0.7))


def bolt(d, x, y):
    d.point((x, y), fill=IRON[5] + (255,))
    d.point((x + 1, y + 1), fill=IRON[1] + (255,))
    d.point((x + 1, y), fill=IRON[3] + (255,))
    d.point((x, y + 1), fill=IRON[2] + (255,))


def dial(d, cx, cy, r, face=(232, 226, 204), ring=None):
    """round instrument face: brass bezel, cream face, tick marks over 270 degrees, red zone at the top end"""
    import math
    ring = ring or BRASS
    d.ellipse((cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1), fill=ring[1] + (255,))
    d.ellipse((cx - r - 1, cy - r - 1, cx + r, cy + r), fill=ring[2] + (255,))
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=face + (255,))
    for i in range(7):
        a = math.radians(-135 + 270 * i / 6)
        x, y = cx + math.sin(a) * (r - 0.6), cy - math.cos(a) * (r - 0.6)
        col = (190, 40, 30, 255) if i == 6 else (40, 40, 44, 255)
        d.point((round(x), round(y)), fill=col)


# ------------------------------------------------------------------ textures
def tex_casing(color, rel, industrial=False):
    """bolted casing: our own layout - a riveted frame (corner + mid-side bolts) round a plate split by a seam"""
    base = IRON[3] if industrial else DYE_RGB[color]
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=shade(base, 0.55))
    bevel(d, 1, 1, 14, 14, shade(base, 0.82))
    bevel(d, 3, 3, 12, 7, base)
    bevel(d, 3, 8, 12, 12, base)
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13), (1, 7), (13, 7)):
        bolt(d, x, y)
    noise(img, 5, seed=hash(rel) & 0xFFFF)
    save_png(img, rel)
    return img


def tex_controller(color):
    c = DYE_RGB[color]
    side, d = new()
    d.rectangle((0, 0, 15, 15), fill=IRON[1] + (255,))
    bevel(d, 0, 0, 15, 5, c)                          # painted upper band
    d.line((0, 6, 15, 6), fill=IRON[0] + (255,))
    bevel(d, 1, 7, 14, 14, IRON[2])                   # iron cabinet
    for x in (3, 7, 11):
        d.line((x, 9, x + 1, 9), fill=IRON[0] + (255,))   # vents
        d.line((x, 11, x + 1, 11), fill=IRON[0] + (255,))
    bolt(d, 1, 1); bolt(d, 13, 1)
    noise(side, 4, seed=3)
    save_png(side, 'block/loconautics/analog_controller_side_' + color)
    top, d = new()
    d.rectangle((0, 0, 15, 15), fill=shade(c, 0.6))
    bevel(d, 1, 1, 14, 14, IRON[1])
    d.rectangle((7, 3, 8, 13), fill=IRON[0] + (255,))   # lever slot
    for i, y in enumerate(range(3, 14, 2)):             # notch scale, brass, the middle one longer
        d.line((4 if y == 9 else 5, y, 6, y), fill=BRASS[2 if y != 9 else 3] + (255,))
        d.line((9, y, 11 if y == 9 else 10, y), fill=BRASS[2 if y != 9 else 3] + (255,))
    d.point((12, 3), fill=(90, 200, 90, 255))           # ahead lamp
    d.point((12, 13), fill=(220, 70, 50, 255))          # back lamp
    noise(top, 3, seed=4)
    save_png(top, 'block/loconautics/analog_controller_top_' + color)
    return side, top


def tex_lever():
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=IRON[2] + (255,))
    d.line((0, 0, 15, 0), fill=IRON[4] + (255,))
    d.rectangle((0, 8, 15, 15), fill=(30, 30, 34, 255))     # rubber grip
    for y in (9, 11, 13):
        d.line((0, y, 15, y), fill=(52, 52, 58, 255))
    d.rectangle((0, 0, 15, 3), fill=BRASS[2] + (255,))      # brass cap
    d.line((0, 0, 15, 0), fill=BRASS[3] + (255,))
    save_png(img, 'block/loconautics/analog_controller_lever')
    return img


def tex_dashboard(color):
    c = DYE_RGB[color]
    side, d = new()
    bevel(d, 0, 0, 15, 15, c)
    d.rectangle((1, 6, 14, 14), fill=shade(c, 0.85))
    d.line((1, 6, 14, 6), fill=shade(c, 0.6))
    bolt(d, 1, 1); bolt(d, 13, 1); bolt(d, 1, 13); bolt(d, 13, 13)
    noise(side, 4, seed=5)
    save_png(side, 'block/loconautics/dashboard_side_' + color)
    top, d = new()
    bevel(d, 0, 0, 15, 15, IRON[1])
    d.rectangle((0, 0, 15, 1), fill=shade(c, 0.9))
    for x in range(1, 15, 3):
        d.line((x, 4, x + 1, 4), fill=IRON[3] + (255,))
    noise(top, 3, seed=6)
    save_png(top, 'block/loconautics/dashboard_top_' + color)
    dials, d = new()
    d.rectangle((0, 0, 15, 15), fill=IRON[0] + (255,))
    d.rectangle((0, 0, 15, 5), fill=IRON[1] + (255,))
    d.line((0, 5, 15, 5), fill=shade(c, 1.0))
    dial(d, 4, 3, 2)
    dial(d, 11, 3, 2)
    d.rectangle((0, 6, 15, 15), fill=shade(c, 0.85))
    save_png(dials, 'block/loconautics/dashboard_dials_' + color)
    return side, top, dials


def tex_gauge():
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=IRON[1] + (255,))
    bevel(d, 1, 1, 14, 14, IRON[2])
    dial(d, 8, 8, 5)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        bolt(d, x, y)
    save_png(img, 'block/loconautics/locomotive_gauge')
    frame, d = new()
    bevel(d, 0, 0, 15, 15, IRON[2])
    noise(frame, 4, seed=7)
    save_png(frame, 'block/loconautics/locomotive_gauge_frame')
    return img


def tex_handbrake():
    """our own design: this port's brass casing round an iron plate with a round brake lamp and a lever slot"""
    brass = Image.open(os.path.join(TEX, 'block', 'brass_casing.png')).convert('RGBA').crop((0, 0, 16, 16))
    out = []
    for on in (False, True):
        img = brass.copy()
        d = ImageDraw.Draw(img)
        bevel(d, 3, 3, 12, 12, IRON[1])
        lamp = (230, 40, 30) if on else (88, 24, 20)
        d.ellipse((4, 4, 11, 11), fill=shade(lamp, 0.6))
        d.ellipse((5, 5, 10, 10), fill=shade(lamp, 1.0))
        d.point((6, 6), fill=(255, 190, 170, 255) if on else shade(lamp, 1.4))
        d.line((7, 12, 8, 12), fill=IRON[0] + (255,))
        save_png(img, 'block/loconautics/handbrake_' + ('on' if on else 'off'))
        out.append(img)
    save_png(brass, 'block/loconautics/handbrake_side')
    out.append(brass)
    return out


def tex_buffer(color):
    c = DYE_RGB[color]
    img, d = new()
    bevel(d, 0, 0, 15, 15, c)
    d.rectangle((0, 7, 15, 8), fill=shade(c, 0.7))
    bolt(d, 1, 1); bolt(d, 13, 1); bolt(d, 1, 13); bolt(d, 13, 13)
    noise(img, 4, seed=8)
    save_png(img, 'block/loconautics/buffer_' + color)
    return img


def tex_steel(rel, seed):
    img, d = new()
    bevel(d, 0, 0, 15, 15, IRON[3])
    d.rectangle((2, 2, 13, 13), fill=IRON[2] + (255,))
    d.line((2, 2, 13, 2), fill=IRON[1] + (255,))
    noise(img, 6, seed=seed)
    save_png(img, rel)
    return img


def tex_buffer_head():
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=IRON[4] + (255,))
    d.ellipse((1, 1, 14, 14), fill=IRON[5] + (255,))
    d.ellipse((4, 4, 11, 11), fill=IRON[4] + (255,))
    noise(img, 4, seed=9)
    save_png(img, 'block/loconautics/buffer_head')
    return img


def tex_smokestack():
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=(36, 36, 40, 255))
    for y in (0, 15):
        d.line((0, y, 15, y), fill=(58, 58, 64, 255))
    d.rectangle((0, 3, 15, 4), fill=(64, 64, 70, 255))
    d.rectangle((0, 11, 15, 12), fill=(64, 64, 70, 255))
    for x in range(1, 16, 4):
        d.point((x, 3), fill=(110, 110, 118, 255))
        d.point((x, 11), fill=(110, 110, 118, 255))
    noise(img, 5, seed=10)
    save_png(img, 'block/loconautics/smokestack')
    top, d = new()
    d.rectangle((0, 0, 15, 15), fill=(58, 58, 64, 255))
    d.rectangle((2, 2, 13, 13), fill=(12, 12, 12, 255))
    d.rectangle((4, 4, 11, 11), fill=(22, 18, 16, 255))
    save_png(top, 'block/loconautics/smokestack_top')
    return img


def tex_items():
    base = Image.open(os.path.join(TEX, 'item', 'plate_iron.png')).convert('RGBA')
    sheet = base.copy()
    px = sheet.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a:
                l = (r + g + b) / 3
                v = int(l * 0.62 + 10)
                px[x, y] = (v, v + 2, v + 6, a)
    d = ImageDraw.Draw(sheet)
    for x, y in ((4, 6), (9, 6), (6, 9), (11, 9)):     # rivets
        if px[x, y][3]:
            d.point((x, y), fill=IRON[5] + (255,))
    save_png(sheet, 'item/industrial_iron_sheet')
    hot = base.copy()
    px = hot.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a:
                l = (r + g + b) / 3 / 255
                px[x, y] = (int(120 + 130 * l), int(50 + 90 * l), int(30 + 40 * l), a)
    save_png(hot, 'item/unprocessed_reinforced_iron_sheet')
    hats, gogs = {}, {}
    for c in DYES:
        col = DYE_RGB[c]
        img, d = new()
        d.rectangle((4, 3, 11, 9), fill=shade(col, 1.0))             # crown
        d.line((4, 3, 11, 3), fill=shade(col, 1.25))
        d.line((4, 4, 4, 9), fill=shade(col, 1.1))
        d.line((11, 4, 11, 9), fill=shade(col, 0.7))
        d.rectangle((4, 8, 11, 9), fill=(30, 30, 34, 255))           # band
        d.point((7, 8), fill=BRASS[3] + (255,)); d.point((8, 8), fill=BRASS[2] + (255,))   # badge
        d.rectangle((2, 10, 13, 11), fill=(26, 26, 30, 255))         # visor
        d.line((3, 12, 12, 12), fill=(16, 16, 18, 255))
        d.point((7, 5), fill=BRASS[2] + (255,)); d.point((8, 5), fill=BRASS[3] + (255,))
        save_png(img, 'item/conductors_hat_' + c)
        hats[c] = img
        g = img.copy()
        d = ImageDraw.Draw(g)
        for cx in (5, 10):                                           # goggles on the crown
            d.ellipse((cx - 2, 4, cx + 1, 7), fill=BRASS[1] + (255,))
            d.rectangle((cx - 1, 5, cx, 6), fill=(140, 210, 230, 255))
        d.line((7, 5, 8, 5), fill=(70, 46, 24, 255))
        save_png(g, 'item/conductors_goggles_' + c)
        gogs[c] = g
        # armour layer (64x32): the helmet box uses the head's texture area
        arm = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
        ad = ImageDraw.Draw(arm)
        ad.rectangle((8, 0, 15, 7), fill=shade(col, 1.0))               # top
        ad.rectangle((9, 1, 14, 6), fill=shade(col, 1.12))
        for x0 in (0, 8, 16, 24):                                       # right, front, left, back: upper half
            ad.rectangle((x0, 8, x0 + 7, 11), fill=shade(col, 0.95))
            ad.line((x0, 11, x0 + 7, 11), fill=(30, 30, 34, 255))
        ad.rectangle((8, 12, 15, 12), fill=(24, 24, 28, 255))           # visor shadow over the face
        ad.point((11, 10), fill=BRASS[3] + (255,)); ad.point((12, 10), fill=BRASS[2] + (255,))
        os.makedirs(os.path.join(TEX, 'armor'), exist_ok=True)
        arm.save(os.path.join(TEX, 'armor', 'conductors_hat_' + c + '.png'))
        ag = arm.copy()
        gd = ImageDraw.Draw(ag)
        gd.line((8, 12, 15, 12), fill=(70, 46, 24, 255))                # strap
        gd.line((0, 12, 7, 12), fill=(70, 46, 24, 255)); gd.line((16, 12, 31, 12), fill=(70, 46, 24, 255))
        for x in (9, 13):
            gd.rectangle((x, 12, x + 1, 13), fill=BRASS[1] + (255,))
            gd.point((x, 13), fill=(150, 220, 236, 255)); gd.point((x + 1, 13), fill=(120, 190, 210, 255))
        ag.save(os.path.join(TEX, 'armor', 'conductors_goggles_' + c + '.png'))
    return sheet, hot, hats, gogs


# ------------------------------------------------------------------ models
def faces(tex, **over):
    f = {k: {'texture': tex} for k in ('north', 'east', 'south', 'west', 'up', 'down')}
    for k, v in over.items():
        f[k] = v if isinstance(v, dict) else {'texture': v}
    return f


def el(fr, to, fc, rot=None):
    e = {'from': fr, 'to': to, 'faces': fc}
    if rot:
        e['rotation'] = rot
    return e


def facing_states(name, mdl, extra=None):
    v = {}
    for f, y in HFACING.items():
        if extra:
            for key, m in extra.items():
                v['facing=%s,%s' % (f, key)] = dict({'model': m}, **({'y': y} if y else {}))
        else:
            v['facing=' + f] = dict({'model': mdl}, **({'y': y} if y else {}))
    blockstate(name, v)


def gen_models():
    # analog controller: plinth, cabinet, desk top with the lever slot, driver's hand rest at the back (south)
    model('analog_controller', {'textures': {'particle': '#side'}, 'elements': [
        el([1, 0, 2], [15, 2, 15], faces('#side', up='#top')),
        el([2, 2, 3], [14, 10, 14], faces('#side', up='#top')),
        el([1, 9, 2], [15, 10, 15], faces('#side', up='#top')),
        el([2, 10, 12], [14, 12, 15], faces('#side', up='#side')),
    ]})
    model('analog_controller_lever', {'textures': {'particle': '#lever', 'lever': 'create:block/loconautics/analog_controller_lever'}, 'elements': [
        el([7.5, 9, 8.5], [8.5, 16, 9.5], faces('#lever')),
        el([6.5, 15, 8], [9.5, 17, 10], faces('#lever')),
    ]})
    blockstate('analog_controller_lever', {'normal': {'model': 'create:loconautics/analog_controller_lever'}})
    for c in DYES:
        model(c + '_analog_controller', {'parent': 'create:block/loconautics/analog_controller', 'textures': {
            'side': 'create:block/loconautics/analog_controller_side_' + c, 'top': 'create:block/loconautics/analog_controller_top_' + c}})
        facing_states(c + '_analog_controller', 'create:loconautics/' + c + '_analog_controller')
        item_model(c + '_analog_controller', {'parent': 'create:block/loconautics/' + c + '_analog_controller'})
        # dashboard: desk + instrument housing at the back, dials on its north face (z 9)
        model(c + '_dashboard', {'textures': {'particle': '#side', 'side': 'create:block/loconautics/dashboard_side_' + c,
                                                'top': 'create:block/loconautics/dashboard_top_' + c, 'dials': 'create:block/loconautics/dashboard_dials_' + c},
                                 'elements': [
                                     el([0, 0, 0], [16, 10, 16], faces('#side', up='#top')),
                                     el([0, 10, 9], [16, 16, 16], faces('#side', up='#top', north={'texture': '#dials', 'uv': [0, 0, 16, 6]})),
                                 ]})
        facing_states(c + '_dashboard', 'create:loconautics/' + c + '_dashboard')
        item_model(c + '_dashboard', {'parent': 'create:block/loconautics/' + c + '_dashboard'})
        # buffer: back plate, spring housing, plunger, round head
        model(c + '_buffer', {'textures': {'particle': '#body', 'body': 'create:block/loconautics/buffer_' + c,
                                             'head': 'create:block/loconautics/buffer_head', 'steel': 'create:block/loconautics/knuckle'},
                              'elements': [
                                  el([0, 4, 13], [16, 16, 16], faces('#body')),
                                  el([4.5, 6.5, 7], [11.5, 13.5, 13], faces('#body')),
                                  el([6, 8, 2], [10, 12, 7], faces('#steel')),
                                  el([3, 5, 0], [13, 15, 2], faces('#head')),
                              ]})
        facing_states(c + '_buffer', 'create:loconautics/' + c + '_buffer')
        item_model(c + '_buffer', {'parent': 'create:block/loconautics/' + c + '_buffer'})
        # bolted casing
        model(c + '_bolted_casing', {'parent': 'block/cube_all', 'textures': {'all': 'create:block/loconautics/bolted_casing_' + c}})
        item_model(c + '_bolted_casing', {'parent': 'create:block/loconautics/' + c + '_bolted_casing'})
        item_model(c + '_conductors_hat', {'parent': 'item/generated', 'textures': {'layer0': 'create:item/conductors_hat_' + c}})
        item_model(c + '_conductors_goggles', {'parent': 'item/generated', 'textures': {'layer0': 'create:item/conductors_goggles_' + c}})
    blockstate('bolted_casing', {'color=' + c: {'model': 'create:loconautics/' + c + '_bolted_casing'} for c in DYES})
    model('industrial_bolted_casing', {'parent': 'block/cube_all', 'textures': {'all': 'create:block/loconautics/industrial_bolted_casing'}})
    blockstate('industrial_bolted_casing', {'normal': {'model': 'create:loconautics/industrial_bolted_casing'}})
    item_model('industrial_bolted_casing', {'parent': 'create:block/loconautics/industrial_bolted_casing'})

    model('locomotive_gauge', {'textures': {'particle': '#frame', 'frame': 'create:block/loconautics/locomotive_gauge_frame',
                                            'dial': 'create:block/loconautics/locomotive_gauge'}, 'elements': [
        el([2, 2, 12], [14, 14, 16], faces('#frame', north={'texture': '#dial', 'uv': [2, 2, 14, 14]})),
        el([6, 0, 13], [10, 2, 16], faces('#frame')),
    ]})
    facing_states('locomotive_gauge', 'create:loconautics/locomotive_gauge')
    item_model('locomotive_gauge', {'parent': 'create:block/loconautics/locomotive_gauge'})

    for on in ('off', 'on'):
        model('handbrake_' + on, {'parent': 'block/orientable', 'textures': {
            'front': 'create:block/loconautics/handbrake_' + on, 'side': 'create:block/loconautics/handbrake_side',
            'top': 'create:block/loconautics/handbrake_side'}})
    facing_states('handbrake', None, {'powered=false': 'create:loconautics/handbrake_off', 'powered=true': 'create:loconautics/handbrake_on'})
    item_model('handbrake', {'parent': 'create:block/loconautics/handbrake_off'})

    model('knuckle', {'textures': {'particle': '#s', 's': 'create:block/loconautics/knuckle'}, 'elements': [
        el([6, 7, 6], [10, 11, 16], faces('#s')),
        el([4, 5, 1], [12, 13, 6], faces('#s')),
        el([9, 6, 0], [12, 12, 1], faces('#s')),
        el([3, 4, 14], [13, 14, 16], faces('#s')),
    ]})
    model('screw_link', {'textures': {'particle': '#s', 's': 'create:block/loconautics/screw_link'}, 'elements': [
        el([7, 8, 5], [9, 10, 16], faces('#s')),
        el([7, 5, 3], [9, 10, 5], faces('#s')),
        el([5, 9, 0], [11, 10, 4], faces('#s')),
        el([5, 6, 0], [6, 9, 4], faces('#s')),
        el([10, 6, 0], [11, 9, 4], faces('#s')),
        el([3, 4, 14], [13, 14, 16], faces('#s')),
    ]})
    for n in ('knuckle', 'screw_link'):
        facing_states(n, 'create:loconautics/' + n)
        item_model(n, {'parent': 'create:block/loconautics/' + n})

    model('smokestack', {'textures': {'particle': '#s', 's': 'create:block/loconautics/smokestack', 't': 'create:block/loconautics/smokestack_top'}, 'elements': [
        el([4, 0, 4], [12, 12, 12], faces('#s', up='#t')),
        el([3, 12, 3], [13, 16, 13], faces('#s', up='#t')),
    ]})
    blockstate('smokestack', {'normal': {'model': 'create:loconautics/smokestack'}})
    item_model('smokestack', {'parent': 'create:block/loconautics/smokestack'})

    for n in ('industrial_iron_sheet', 'unprocessed_reinforced_iron_sheet'):
        item_model(n, {'parent': 'item/generated', 'textures': {'layer0': 'create:item/' + n}})


# ------------------------------------------------------------------ recipes (Loconautics' MIT recipe data, 1.12 JSON)
def it(name, data=None):
    o = {'item': name}
    if data is not None:
        o['data'] = data
    return o


def ore(name):
    return {'type': 'forge:ore_dict', 'ore': name}


SHEET = it('create:industrial_iron_sheet')


def gen_recipes():
    recipe('red_analog_controller', {'type': 'minecraft:crafting_shaped', 'pattern': [' L ', 'SCS', 'TPT'], 'key': {
        'L': it('create:analog_lever'), 'S': SHEET, 'C': it('create:casing', 3), 'T': it('create:ingredient', 11),
        'P': it('create:ingredient', 14)}, 'result': it('create:red_analog_controller')})
    recipe('red_dashboard', {'type': 'minecraft:crafting_shaped', 'pattern': [' A ', 'BCB'], 'key': {
        'A': it('create:display_board'), 'B': SHEET, 'C': it('create:industrial_iron_block')}, 'result': it('create:red_dashboard')})
    recipe('red_buffer', {'type': 'minecraft:crafting_shaped', 'pattern': ['ABA', 'ACA'], 'key': {
        'A': it('create:copycat_panel'), 'B': it('create:ingredient', 15), 'C': it('create:industrial_iron_block')},
        'result': dict(it('create:red_buffer'), count=2)})
    recipe('locomotive_gauge', {'type': 'minecraft:crafting_shaped', 'pattern': ['AB'], 'key': {
        'A': it('create:ingredient', 14), 'B': SHEET}, 'result': dict(it('create:locomotive_gauge'), count=8)})
    recipe('handbrake', {'type': 'minecraft:crafting_shaped', 'pattern': [' A ', 'BCB', ' A '], 'key': {
        'A': it('minecraft:redstone_lamp'), 'B': it('minecraft:obsidian'), 'C': it('minecraft:redstone_block')},
        'result': it('create:handbrake')})
    # their couplers take copycat headstocks (stonecut from zinc ingots); we have no headstock, so zinc ingots
    recipe('knuckle', {'type': 'minecraft:crafting_shaped', 'pattern': ['AAA', 'BCB'], 'key': {
        'A': ore('ingotZinc'), 'B': SHEET, 'C': it('create:industrial_iron_block')}, 'result': dict(it('create:knuckle'), count=2)})
    recipe('screw_link', {'type': 'minecraft:crafting_shaped', 'pattern': ['AAA', 'ABA'], 'key': {
        'A': ore('ingotZinc'), 'B': SHEET}, 'result': dict(it('create:screw_link'), count=2)})
    recipe('smokestack', {'type': 'minecraft:crafting_shaped', 'pattern': ['ABA', 'ABA', 'AAA'], 'key': {
        'A': ore('ingotIron'), 'B': it('create:fluid_pipe')}, 'result': it('create:smokestack')})
    recipe('red_conductors_hat', {'type': 'minecraft:crafting_shaped', 'pattern': ['AAB'], 'key': {
        'A': it('minecraft:wool', 0), 'B': ore('nuggetBrass')}, 'result': it('create:conductors_hat', 14)})
    # industrial bolted casing: Loconautics applies the sheet to a stripped log; 1.12 has no stripped logs
    recipe('industrial_bolted_casing', {'type': 'minecraft:crafting_shapeless', 'ingredients': [ore('logWood'), SHEET],
                                        'result': it('create:industrial_bolted_casing')})
    for meta, c in enumerate(DYES):
        recipe(c + '_analog_controller_with_dye', {'type': 'minecraft:crafting_shapeless', 'ingredients': [
            ore('createAnalogController'), ore(DYE_ORE[c])], 'result': it('create:' + c + '_analog_controller')})
        recipe(c + '_dashboard_with_dye', {'type': 'minecraft:crafting_shapeless', 'ingredients': [
            ore('createDashboard'), ore(DYE_ORE[c])], 'result': it('create:' + c + '_dashboard')})
        recipe(c + '_buffer_with_dye', {'type': 'minecraft:crafting_shapeless', 'ingredients': [
            ore('createBuffer'), ore(DYE_ORE[c])], 'result': it('create:' + c + '_buffer')})
        recipe(c + '_bolted_casing_with_dye', {'type': 'minecraft:crafting_shapeless', 'ingredients': [
            ore('boltedCasing'), ore(DYE_ORE[c])], 'result': it('create:bolted_casing', meta)})
        recipe(c + '_conductors_hat_with_dye', {'type': 'minecraft:crafting_shapeless', 'ingredients': [
            it('create:conductors_hat', 32767), ore(DYE_ORE[c])], 'result': it('create:conductors_hat', meta)})
        recipe(c + '_conductors_goggles', {'type': 'minecraft:crafting_shapeless', 'ingredients': [
            it('create:conductors_hat', meta), it('create:goggles')], 'result': it('create:conductors_goggles', meta)})


# ------------------------------------------------------------------ lang
def gen_lang():
    lines = ['', '# Create: Loconautics group (based on Create: Loconautics by Lycoris, MIT; our own names / text)']
    for c in DYES:
        lines += ['tile.create.%s_analog_controller.name=%s Analog Controller' % (c, LABEL[c]),
                  'tile.create.%s_dashboard.name=%s Dashboard' % (c, LABEL[c]),
                  'tile.create.%s_buffer.name=%s Buffer' % (c, LABEL[c]),
                  'tile.create.%s_bolted_casing.name=%s Bolted Casing' % (c, LABEL[c]),
                  "item.create.%s_conductors_hat.name=%s Conductor's Hat" % (c, LABEL[c]),
                  "item.create.%s_conductors_goggles.name=%s Conductor's Goggles" % (c, LABEL[c])]
    lines += ['tile.create.locomotive_gauge.name=Locomotive Gauge', 'tile.create.handbrake.name=Handbrake',
              'tile.create.knuckle.name=Knuckle Coupler', 'tile.create.screw_link.name=Screw Link Coupler',
              'tile.create.smokestack.name=Smokestack', 'tile.create.industrial_bolted_casing.name=Industrial Bolted Casing',
              'tile.create.analog_controller_lever.name=Analog Controller Lever',
              'item.create.industrial_iron_sheet.name=Industrial Iron Sheet',
              'item.create.unprocessed_reinforced_iron_sheet.name=Unprocessed Reinforced Iron Sheet']
    lines += part2_lang()
    with open(LANG) as f:
        cur = f.read()
    block = '\n'.join(lines[1:]) + '\n'
    head = '\n# Create: Loconautics group'
    if head in cur:
        # replace only our own section: up to the next "# " section header (other groups follow it)
        a = cur.index(head) + 1
        nxt = cur.find('\n# ', a)
        b = len(cur) if nxt < 0 else nxt + 1
        cur = cur[:a] + block + ('\n' if nxt >= 0 else '') + cur[b:]
    else:
        cur = cur.rstrip('\n') + '\n\n' + block
    with open(LANG, 'w') as f:
        f.write(cur)


# ------------------------------------------------------------------ part 2: physics trains (our own art, no upstream counterpart)
def tex_part2():
    import math
    out = {}
    # physics bogey top: industrial iron deck, yellow / black hazard rim, brass gyro ring in the middle
    img, d = new()
    bevel(d, 0, 0, 15, 15, IRON[2])
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            d.point((x, y), fill=(232, 186, 44, 255) if ((x + y) // 2) % 2 == 0 else (30, 30, 34, 255))
    d.ellipse((4, 4, 11, 11), fill=BRASS[1] + (255,))
    d.ellipse((5, 5, 10, 10), fill=BRASS[2] + (255,))
    d.ellipse((6, 6, 9, 9), fill=IRON[1] + (255,))
    d.point((7, 7), fill=(120, 200, 255, 255))
    d.point((8, 8), fill=(70, 150, 230, 255))
    for (x, y) in ((2, 2), (12, 2), (2, 12), (12, 12)):
        bolt(d, x, y)
    noise(img, 4, seed=21)
    save_png(img, 'block/loconautics/physics_bogey_top')
    out['pb_top'] = img
    # side: iron frame with a brass stripe and a spring
    img, d = new()
    bevel(d, 0, 0, 15, 15, IRON[3])
    d.rectangle((0, 3, 15, 4), fill=BRASS[2] + (255,))
    for x in range(2, 14, 3):
        d.line((x, 7, x + 1, 13), fill=IRON[1] + (255,))
    noise(img, 4, seed=22)
    save_png(img, 'block/loconautics/physics_bogey_side')
    out['pb_side'] = img
    # motor bogey: oxide-red motor housing with cooling fins and copper windings showing at the ends
    img, d = new()
    bevel(d, 0, 0, 15, 15, (120, 40, 30))
    for y in range(2, 14, 2):
        d.line((1, y, 14, y), fill=(84, 26, 20, 255))
        d.line((1, y + 1, 14, y + 1), fill=(150, 58, 42, 255))
    d.rectangle((0, 6, 2, 9), fill=(196, 110, 52, 255))
    d.rectangle((13, 6, 15, 9), fill=(196, 110, 52, 255))
    noise(img, 4, seed=23)
    save_png(img, 'block/loconautics/motor_bogey_side')
    out['mb_side'] = img
    img, d = new()
    bevel(d, 0, 0, 15, 15, (120, 40, 30))
    d.ellipse((3, 3, 12, 12), fill=IRON[1] + (255,))
    d.ellipse((5, 5, 10, 10), fill=(196, 110, 52, 255))
    d.ellipse((6, 6, 9, 9), fill=IRON[4] + (255,))
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13)):
        bolt(d, x, y)
    noise(img, 4, seed=24)
    save_png(img, 'block/loconautics/motor_bogey_top')
    out['mb_top'] = img
    # brake lever: red valve body with a white position plate; steel handle with a red grip
    img, d = new()
    bevel(d, 0, 0, 15, 15, (170, 40, 34))
    d.rectangle((3, 2, 12, 5), fill=(226, 222, 206, 255))
    for i, x in enumerate((4, 6, 9, 11)):
        d.point((x, 3), fill=((40, 150, 50, 255), (220, 160, 30, 255), (220, 100, 30, 255), (150, 20, 20, 255))[i])
    d.line((3, 9, 12, 9), fill=(110, 26, 22, 255))
    bolt(d, 2, 12)
    bolt(d, 12, 12)
    noise(img, 4, seed=25)
    save_png(img, 'block/loconautics/brake_lever_body')
    out['bl_body'] = img
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=IRON[4] + (255,))
    d.rectangle((0, 0, 15, 5), fill=(190, 36, 30, 255))
    d.line((0, 6, 15, 6), fill=IRON[2] + (255,))
    noise(img, 3, seed=26)
    save_png(img, 'block/loconautics/brake_lever_handle')
    out['bl_handle'] = img
    # creative train relocator: brass crank-wand with a blue grabbing claw and a rail under it
    img, d = new()
    for i in range(9):   # handle, bottom-left to the middle
        d.point((2 + i, 13 - i), fill=BRASS[2] + (255,))
        d.point((3 + i, 13 - i), fill=BRASS[1] + (255,))
    d.rectangle((1, 12, 3, 14), fill=IRON[1] + (255,))
    d.line((10, 2, 14, 2), fill=IRON[4] + (255,))
    d.line((10, 2, 10, 6), fill=IRON[4] + (255,))
    d.line((14, 2, 14, 6), fill=IRON[4] + (255,))
    d.point((10, 6), fill=(90, 190, 255, 255))
    d.point((14, 6), fill=(90, 190, 255, 255))
    d.point((12, 4), fill=(170, 230, 255, 255))
    d.line((9, 9, 15, 9), fill=IRON[3] + (255,))
    d.point((10, 10), fill=(110, 70, 40, 255))
    d.point((14, 10), fill=(110, 70, 40, 255))
    save_png(img, 'item/creative_train_relocator')
    out['reloc'] = img
    return out


def gen_part2():
    for name, side, top in (('physics_bogey', 'physics_bogey_side', 'physics_bogey_top'), ('motor_bogey', 'motor_bogey_side', 'motor_bogey_top')):
        model(name, {'textures': {'particle': '#side', 'side': 'create:block/loconautics/' + side, 'top': 'create:block/loconautics/' + top,
                                  'under': 'create:block/loconautics/knuckle'}, 'elements': [
            el([0, 9, 0], [16, 16, 16], faces('#side', up='#top', down='#under')),
            el([2, 6, 2], [14, 9, 14], faces('#under')),
        ]})
        v = {}
        for ax, y in (('x', 90), ('z', 0)):
            for ud in ('false', 'true'):
                e = {'model': 'create:loconautics/' + name}
                if y:
                    e['y'] = y
                if ud == 'true':
                    e['x'] = 180
                v['axis=%s,upside_down=%s' % (ax, ud)] = e
        blockstate(name, v)
        item_model(name, {'parent': 'create:block/loconautics/' + name})
    # brake lever: valve body + a handle in four notches (-45 .. 45 degrees about x)
    for pos, ang in enumerate((-45, -22.5, 22.5, 45)):
        rot = {'angle': ang, 'axis': 'x', 'origin': [8, 6, 8]}
        model('brake_lever_%d' % pos, {'textures': {'particle': '#body', 'body': 'create:block/loconautics/brake_lever_body',
                                                     'handle': 'create:block/loconautics/brake_lever_handle'}, 'elements': [
            el([3, 0, 3], [13, 6, 13], faces('#body')),
            el([5, 6, 5], [11, 7, 11], faces('#handle')),
            el([7, 6, 7.5], [9, 14, 8.5], faces('#handle'), rot),
            el([6.5, 13, 7], [9.5, 15.5, 9], faces('#handle'), rot),
        ]})
    facing_states('brake_lever', None, {'position=%d' % i: 'create:loconautics/brake_lever_%d' % i for i in range(4)})
    item_model('brake_lever', {'parent': 'create:block/loconautics/brake_lever_0'})
    item_model('creative_train_relocator', {'parent': 'item/handheld', 'textures': {'layer0': 'create:item/creative_train_relocator'}})
    vs = [{'type': 'forge:mod_loaded', 'modid': 'valkyrienskies'}]
    recipe('physics_bogey', {'type': 'minecraft:crafting_shaped', 'conditions': vs, 'pattern': ['SPS', ' B '], 'key': {
        'S': SHEET, 'P': it('create:ingredient', 14), 'B': it('create:small_bogey')}, 'result': it('create:physics_bogey')})
    recipe('motor_bogey', {'type': 'minecraft:crafting_shaped', 'conditions': vs, 'pattern': ['ETE', ' B '], 'key': {
        'E': it('create:ingredient', 10), 'T': it('create:shaft'), 'B': it('create:physics_bogey')}, 'result': it('create:motor_bogey')})
    recipe('brake_lever', {'type': 'minecraft:crafting_shaped', 'pattern': [' L ', 'SIS'], 'key': {
        'L': it('minecraft:lever'), 'S': SHEET, 'I': ore('ingotIron')}, 'result': it('create:brake_lever')})


def tex_part3():
    out = {}
    # bogey drive: industrial iron gearbox side with a brass gear ring around the shaft hole
    img, d = new()
    bevel(d, 0, 0, 15, 15, IRON[2])
    d.ellipse((2, 2, 13, 13), fill=BRASS[1] + (255,))
    for k in range(12):
        import math
        a = k * math.pi / 6
        x, y = 7.5 + 6 * math.cos(a), 7.5 + 6 * math.sin(a)
        d.point((round(x), round(y)), fill=BRASS[3] + (255,))
    d.ellipse((4, 4, 11, 11), fill=BRASS[2] + (255,))
    d.ellipse((5, 5, 10, 10), fill=IRON[0] + (255,))
    for (x, y) in ((1, 1), (14, 1), (1, 14), (14, 14)):
        d.point((x, y), fill=IRON[5] + (255,))
    noise(img, 4, seed=31)
    save_png(img, 'block/loconautics/bogey_drive_side')
    out['drive'] = img
    # turntable: dark pit ring, iron deck plates with a hazard rim, brass king pin
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=(52, 50, 48, 255))
    d.ellipse((0, 0, 15, 15), fill=IRON[1] + (255,))
    d.ellipse((1, 1, 14, 14), fill=IRON[3] + (255,))
    for y in range(2, 14, 3):
        d.line((2, y, 13, y), fill=IRON[2] + (255,))
    d.ellipse((5, 5, 10, 10), fill=BRASS[1] + (255,))
    d.ellipse((6, 6, 9, 9), fill=BRASS[2] + (255,))
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            d.point((x, y), fill=(232, 186, 44, 255) if ((x + y) // 2) % 2 == 0 else (30, 30, 34, 255))
    noise(img, 4, seed=32)
    save_png(img, 'block/loconautics/turntable_top')
    out['turntable'] = img
    return out


def gen_part3():
    for ax, rot in (('x', None), ('y', None), ('z', None)):
        model('bogey_drive_' + ax, {'parent': 'create:block/encased_shaft_' + ax, 'textures': {
            'casing': 'create:block/loconautics/industrial_bolted_casing', 'gearbox': 'create:block/loconautics/bogey_drive_side',
            'particle': 'create:block/loconautics/industrial_bolted_casing'}})
    blockstate('bogey_drive', {'axis=' + a: {'model': 'create:loconautics/bogey_drive_' + a} for a in ('x', 'y', 'z')})
    item_model('bogey_drive', {'parent': 'create:block/loconautics/bogey_drive_x'})
    model('train_turntable', {'parent': 'block/cube_bottom_top', 'textures': {'top': 'create:block/loconautics/turntable_top',
        'side': 'create:block/loconautics/industrial_bolted_casing', 'bottom': 'create:block/loconautics/industrial_bolted_casing'}})
    blockstate('train_turntable', {'powered=false': {'model': 'create:loconautics/train_turntable'}, 'powered=true': {'model': 'create:loconautics/train_turntable'}})
    item_model('train_turntable', {'parent': 'create:block/loconautics/train_turntable'})
    vs = [{'type': 'forge:mod_loaded', 'modid': 'valkyrienskies'}]
    recipe('bogey_drive', {'type': 'minecraft:crafting_shaped', 'conditions': vs, 'pattern': ['SCS', 'GTG'], 'key': {
        'S': SHEET, 'C': it('create:industrial_bolted_casing'), 'G': it('create:cogwheel_small'), 'T': it('create:shaft')},
        'result': it('create:bogey_drive')})
    recipe('train_turntable', {'type': 'minecraft:crafting_shaped', 'conditions': vs, 'pattern': ['SSS', 'CPC', 'III'], 'key': {
        'S': SHEET, 'C': it('create:cogwheel_large'), 'P': it('create:ingredient', 14), 'I': ore('ingotIron')},
        'result': it('create:train_turntable')})


def part2_lang():
    return ['tile.create.brake_lever.name=Brake Lever',
            'tile.create.physics_bogey.name=Physics Bogey',
            'tile.create.motor_bogey.name=Motor Bogey',
            'item.create.creative_train_relocator.name=Creative Train Relocator',
            'tile.create.bogey_drive.name=Bogey Drive',
            'tile.create.train_turntable.name=Train Turntable']


# ------------------------------------------------------------------ side-by-side compare (look-only)
def gen_compare(ours):
    theirs_root = os.path.expanduser('~/mc-mods/research/ext/Create-Loconautics/src/main/resources/assets/loconautics/textures')
    pairs = [('analog controller', 'block/analogcontroller/red/body.png', ours['ctl_side']),
             ('controller top', None, ours['ctl_top']),
             ('lever', 'block/analogcontroller/levers.png', ours['lever']),
             ('dashboard', 'block/dashboard/red.png', ours['dash_dials']),
             ('gauge', 'block/controls/gauge_atlas.png', ours['gauge']),
             ('handbrake off', 'block/brakes/off.png', ours['hb'][0]),
             ('handbrake on', 'block/brakes/on.png', ours['hb'][1]),
             ('handbrake side', 'block/brakes/sides.png', ours['hb'][2]),
             ('buffer', 'block/buffer/red/buffer.png', ours['buffer']),
             ('knuckle', 'block/knuckle/hand.png', ours['knuckle']),
             ('screw link', 'block/screwlink/hook.png', ours['screw']),
             ('smokestack', 'block/smokestack/smokestack.png', ours['smoke']),
             ('bolted casing', 'block/block/boltedcasing/red/casing.png', ours['casing_red']),
             ('industrial casing', 'block/block/boltedcasing/industrial/casing.png', ours['casing_ind']),
             ('industrial sheet', 'item/industrial_iron_sheet.png', ours['sheet']),
             ("conductor's hat", 'item/conductors_hat/red.png', ours['hat']),
             ("conductor's goggles", 'item/conductors_goggles.png', ours['gog'])]
    S = 128
    W, H = 2 * S + 260, len(pairs) * (S + 8) + 40
    img = Image.new('RGBA', (W, H), (46, 48, 56, 255))
    d = ImageDraw.Draw(img)
    d.text((8, 8), 'Create: Loconautics (theirs, ARR - look-only)       ours (drawn by gen_loconautics.py)', fill=(255, 255, 255, 255))
    for i, (label, theirs, mine) in enumerate(pairs):
        y = 32 + i * (S + 8)
        d.text((2 * S + 30, y + S // 2 - 6), label, fill=(230, 230, 230, 255))
        p = os.path.join(theirs_root, theirs) if theirs else None
        if p and os.path.exists(p):
            t = Image.open(p).convert('RGBA')
            k = S / max(t.size)
            t = t.resize((max(1, int(t.width * k)), max(1, int(t.height * k))), Image.NEAREST)
            img.paste(t, (8, y), t)
        else:
            d.text((20, y + S // 2), '(no separate texture)', fill=(150, 150, 150, 255))
        m = mine.resize((S, S), Image.NEAREST)
        img.paste(m, (S + 20, y), m)
    out = os.path.expanduser('~/mc-mods/research/loconautics-compare.png')
    img.save(out)
    print('compare ->', out)


def main():
    import sys
    if '--part2' in sys.argv:
        # only the physics-train assets + our lang section: later commits hand-fixed part 1 files (model uvs 3d58970,
        # CTM casings 077e084) that a full run would overwrite
        tex_part2()
        gen_part2()
        tex_part3()
        gen_part3()
        gen_lang()
        return
    ours = {}
    for c in DYES:
        s, t = tex_controller(c)
        ds, dt, dd = tex_dashboard(c)
        b = tex_buffer(c)
        cs = tex_casing(c, 'block/loconautics/bolted_casing_' + c)
        if c == 'red':
            ours.update(ctl_side=s, ctl_top=t, dash_dials=dd, buffer=b, casing_red=cs)
    ours['casing_ind'] = tex_casing(None, 'block/loconautics/industrial_bolted_casing', industrial=True)
    ours['lever'] = tex_lever()
    ours['gauge'] = tex_gauge()
    ours['hb'] = tex_handbrake()
    tex_buffer_head()
    ours['knuckle'] = tex_steel('block/loconautics/knuckle', 11)
    ours['screw'] = tex_steel('block/loconautics/screw_link', 12)
    ours['smoke'] = tex_smokestack()
    sheet, hot, hats, gogs = tex_items()
    ours.update(sheet=sheet, hat=hats['red'], gog=gogs['red'])
    ours.update(tex_part2())
    gen_models()
    gen_part2()
    gen_recipes()
    gen_lang()
    gen_compare(ours)


if __name__ == '__main__':
    main()
