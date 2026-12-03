#!/usr/bin/env python3
"""Create Legacy+ completion group: textures, models, blockstates, item models and recipes for the last modern-Create
blocks/items (nl.melonstudios.create.legacyplus).

Our own art: textures are drawn here with PIL or derived from this port's own casing / item textures (same rule as
gen_tunnels_encased.py); nothing is copied or traced from Create's All-Rights-Reserved assets. Model geometry is ours.

Run from the repo root:  python3 tools/gen_legacyplus.py
"""
from fit_out_of_block_uvs import fix_element  # out-of-block faces: explicit uv, no atlas bleed
import colorsys
import json
import os

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'create')
TEX = os.path.join(ROOT, 'textures')
MODELS = os.path.join(ROOT, 'models')
STATES = os.path.join(ROOT, 'blockstates')
RECIPES = os.path.join(ROOT, 'recipes', 'legacyplus')

DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'silver', 'cyan', 'purple',
        'blue', 'brown', 'green', 'red', 'black']
DYE_RGB = {'white': (233, 236, 236), 'orange': (240, 118, 19), 'magenta': (189, 68, 179), 'light_blue': (58, 175, 217),
           'yellow': (248, 197, 39), 'lime': (112, 185, 25), 'pink': (237, 141, 172), 'gray': (62, 68, 71),
           'silver': (142, 142, 134), 'cyan': (21, 137, 145), 'purple': (121, 42, 172), 'blue': (53, 57, 157),
           'brown': (114, 71, 40), 'green': (84, 109, 27), 'red': (161, 39, 34), 'black': (20, 21, 25)}
DYE_ORE = {'white': 'dyeWhite', 'orange': 'dyeOrange', 'magenta': 'dyeMagenta', 'light_blue': 'dyeLightBlue',
           'yellow': 'dyeYellow', 'lime': 'dyeLime', 'pink': 'dyePink', 'gray': 'dyeGray', 'silver': 'dyeLightGray',
           'cyan': 'dyeCyan', 'purple': 'dyePurple', 'blue': 'dyeBlue', 'brown': 'dyeBrown', 'green': 'dyeGreen',
           'red': 'dyeRed', 'black': 'dyeBlack'}
FACINGS6 = {'up': (0, 0), 'down': (180, 0), 'north': (90, 0), 'east': (90, 90), 'south': (90, 180), 'west': (90, 270)}
HFACING = {'north': 0, 'east': 90, 'south': 180, 'west': 270}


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
        obj = dict({'parent': 'block/block'}, **obj)     # vanilla display transforms for the block item
    save_json(obj, os.path.join(MODELS, 'block', name + '.json'))


def item_model(name, obj):
    save_json(obj, os.path.join(MODELS, 'item', name + '.json'))


def blockstate(name, variants):
    save_json({'variants': variants}, os.path.join(STATES, name + '.json'))


def recipe(name, obj):
    save_json(obj, os.path.join(RECIPES, name + '.json'))


def load(rel):
    return Image.open(os.path.join(TEX, rel + '.png')).convert('RGBA')


def tint(img, rgb, keep=0.35):
    """recolour by luminance onto rgb (keeps the pixel shading)"""
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            l = (0.3 * r + 0.59 * g + 0.11 * b) / 255.0
            f = keep + (1 - keep) * l * 1.6
            px[x, y] = (min(255, int(rgb[0] * f)), min(255, int(rgb[1] * f)), min(255, int(rgb[2] * f)), a)
    return out


def hue(img, shift, sat=1.0, val=1.0):
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            r2, g2, b2 = colorsys.hsv_to_rgb((h + shift) % 1, min(1, s * sat), min(1, v * val))
            px[x, y] = (int(r2 * 255), int(g2 * 255), int(b2 * 255), a)
    return out


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def box(fr, to, tex, faces=None, uv=None, rot=None):
    e = {'from': fr, 'to': to, 'faces': {}}
    for f in (faces or ['north', 'east', 'south', 'west', 'up', 'down']):
        face = {'texture': tex if isinstance(tex, str) else tex[f]}
        if uv:
            face['uv'] = uv
        e['faces'][f] = face
    if rot:
        e['rotation'] = rot
    fix_element(e)
    return e


ANDESITE = 'block/andesite_casing'
BRASS = 'block/brass_casing'


# ----------------------------------------------------------------------------------------------------- textures
def casing_with(base, draw, rel):
    img = load(base)
    d = ImageDraw.Draw(img)
    draw(img, d)
    save_png(img, rel)


def textures():
    # elevator pulley: brass casing, dark coil slot on the sides, rope hole below
    def slot(img, d):
        d.rectangle((3, 4, 12, 11), fill=(30, 20, 12, 255))
        d.rectangle((4, 5, 11, 10), fill=(56, 40, 24, 255))
        for x in range(4, 12, 2):
            d.line((x, 5, x, 10), fill=(122, 96, 62, 255))
    casing_with(BRASS, slot, 'block/lp/elevator_pulley_side')

    def hole(img, d):
        d.ellipse((5, 5, 10, 10), fill=(20, 14, 8, 255))
        d.point((7, 7), fill=(200, 180, 140, 255))
    casing_with(BRASS, hole, 'block/lp/elevator_pulley_bottom')

    # elevator contact: grey stone body with a brass frame; lamp off / calling (amber) / here (lit)
    for state, lamp in (('off', (70, 40, 30)), ('calling', (255, 190, 60)), ('powering', (255, 90, 60))):
        img = Image.new('RGBA', (16, 16), (110, 112, 112, 255))
        d = ImageDraw.Draw(img)
        d.rectangle((0, 0, 15, 15), outline=(64, 64, 66, 255))
        d.rectangle((2, 2, 13, 13), outline=(222, 176, 92, 255))
        d.rectangle((5, 5, 10, 10), fill=lamp + (255,))
        d.rectangle((6, 6, 7, 7), fill=shade(lamp, 1.3))
        save_png(img, 'block/lp/elevator_contact_' + state)

    # contraption controls: andesite panel with a red / green button pair
    def controls(img, d):
        d.rectangle((2, 3, 13, 12), fill=(40, 42, 40, 255))
        d.rectangle((3, 5, 6, 10), fill=(200, 50, 40, 255))
        d.rectangle((9, 5, 12, 10), fill=(70, 180, 60, 255))
        d.line((3, 5, 6, 5), fill=(255, 120, 100, 255))
        d.line((9, 5, 12, 5), fill=(150, 240, 130, 255))
    casing_with(ANDESITE, controls, 'block/lp/contraption_controls_top')

    # roller drum: dark grooved metal
    img = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(img)
    for y in range(16):
        c = (96, 99, 96) if y % 4 else (60, 62, 60)
        d.line((0, y, 15, y), fill=c + (255,))
    for x in (0, 15):
        d.line((x, 0, x, 15), fill=(130, 135, 132, 255))
    save_png(img, 'block/lp/roller_drum')

    # sticker: slime pad on andesite (retracted: small, extended: full face)
    def pad(img, d):
        d.rectangle((3, 3, 12, 12), fill=(98, 170, 82, 255))
        d.rectangle((4, 4, 11, 11), fill=(130, 205, 110, 255))
        d.point((5, 5), fill=(220, 255, 210, 255))
        d.point((6, 5), fill=(190, 240, 175, 255))
    casing_with(ANDESITE, pad, 'block/lp/sticker_face')

    # nozzle: copper-ish ring with holes
    img = Image.new('RGBA', (16, 16), (110, 112, 108, 255))
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, 15, 15), outline=(70, 72, 70, 255))
    for (x, y) in ((4, 4), (9, 4), (4, 9), (9, 9), (6, 6)):
        d.rectangle((x, y, x + 2, y + 2), fill=(28, 28, 30, 255))
    save_png(img, 'block/lp/nozzle')

    # smart chute: brass casing with a filter window
    def chute(img, d):
        d.rectangle((4, 4, 11, 11), fill=(40, 30, 20, 255))
        d.rectangle((5, 5, 10, 10), fill=(185, 204, 210, 255))
        d.line((5, 7, 10, 7), fill=(150, 170, 176, 255))
    casing_with(BRASS, chute, 'block/lp/smart_chute_side')
    casing_with(BRASS, lambda i, d: d.rectangle((3, 3, 12, 12), fill=(22, 16, 10, 255)), 'block/lp/smart_chute_top')

    # valve handles: copper + 16 dyed (handle wheel texture)
    for name, rgb in [('copper', (204, 110, 60))] + [(c, DYE_RGB[c]) for c in DYES]:
        img = Image.new('RGBA', (16, 16), rgb + (255,))
        d = ImageDraw.Draw(img)
        for y in range(16):
            d.line((0, y, 15, y), fill=shade(rgb, 1.15 if y < 3 else 0.85 if y > 12 else 1.0))
        d.rectangle((0, 0, 15, 15), outline=shade(rgb, 0.6))
        save_png(img, 'block/lp/valve_handle_' + name)

    # repackager: brass casing with a cardboard band
    def band(img, d):
        d.rectangle((0, 6, 15, 9), fill=(184, 144, 99, 255))
        d.line((0, 6, 15, 6), fill=(239, 199, 155, 255))
        d.line((0, 9, 15, 9), fill=(132, 98, 59, 255))
    casing_with(BRASS, band, 'block/lp/repackager_side')

    # redstone requester: andesite with a redstone lamp + cardboard slot
    def req(img, d):
        d.rectangle((3, 3, 12, 6), fill=(132, 98, 59, 255))
        d.rectangle((6, 9, 9, 12), fill=(160, 20, 20, 255))
        d.point((7, 10), fill=(255, 90, 80, 255))
    casing_with(ANDESITE, req, 'block/lp/redstone_requester')

    # factory gauge (Create 6 factory panel, drawn by FactoryPanelsClient): one 16x16 sheet -
    # (1,1)-(7,7) brass ring with an open middle, (9,1)-(15,7) cream dial face, (0,8)-(8,16) dark backing tile,
    # (8,8)/(10,8)/(12,8) 2x2 bulb off / lit / red, (8,10)-(16,12) brass side strip
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    BR_HI, BR, BR_LO, BR_DK = (252, 226, 150, 255), (226, 180, 92, 255), (184, 132, 60, 255), (112, 72, 34, 255)
    for i in range(1, 7):
        for (x, y) in ((i, 1), (i, 6), (1, i), (6, i)):
            c = BR_HI if (y == 1 or x == 1) and not (x == 6 or y == 6) else BR_LO if (x == 6 or y == 6) and not (x == 1 or y == 1) else BR
            d.point((x, y), fill=c)
    for (x, y) in ((1, 1), (6, 1), (1, 6), (6, 6)):
        d.point((x, y), fill=BR_DK)
    d.rectangle((9, 1, 14, 6), fill=(236, 228, 206, 255))
    d.line((9, 1, 14, 1), fill=(204, 194, 170, 255)); d.line((9, 1, 9, 6), fill=(214, 204, 180, 255))
    d.point((14, 6), fill=(248, 244, 232, 255))
    d.rectangle((0, 8, 7, 15), fill=(48, 48, 54, 255))
    d.rectangle((1, 9, 6, 14), fill=(58, 58, 66, 255))
    for (x, y) in ((2, 10), (5, 12), (3, 13), (4, 9)):
        d.point((x, y), fill=(66, 66, 74, 255))
    d.line((0, 15, 7, 15), fill=(36, 36, 40, 255)); d.line((7, 8, 7, 15), fill=(36, 36, 40, 255))
    d.rectangle((8, 8, 9, 9), fill=(74, 62, 50, 255)); d.point((8, 8), fill=(110, 96, 80, 255))
    d.rectangle((10, 8, 11, 9), fill=(255, 226, 120, 255)); d.point((10, 8), fill=(255, 250, 210, 255))
    d.rectangle((12, 8, 13, 9), fill=(236, 70, 52, 255)); d.point((12, 8), fill=(255, 170, 150, 255))
    d.rectangle((8, 10, 15, 11), fill=BR); d.line((8, 10, 15, 10), fill=BR_HI); d.line((8, 11, 15, 11), fill=BR_LO)
    save_png(img, 'block/lp/factory_panel')

    # connection paths (tinted per status): rows of 4 px - line, arrow (tip at x=4, pointing to x=0), dotted line
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    L1, L2 = (244, 244, 244, 255), (196, 196, 196, 255)
    d.line((0, 1, 15, 1), fill=L1); d.line((0, 2, 15, 2), fill=L2)
    d.line((6, 5, 15, 5), fill=L1); d.line((6, 6, 15, 6), fill=L2)               # arrowhead just outside the gauge plate
    d.line((4, 5, 4, 6), fill=L1); d.line((5, 4, 5, 7), fill=L1); d.line((6, 4, 6, 7), fill=L2); d.line((7, 4, 7, 7), fill=L2)
    for x in range(0, 16, 2):
        d.point((x, 9), fill=L1); d.point((x, 10), fill=L2)
    save_png(img, 'block/lp/factory_panel_connections')
    # moving dashes (tiled along the path while a gauge is working)
    img = Image.new('RGBA', (8, 4), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.line((0, 1, 5, 1), fill=L1); d.line((0, 2, 5, 2), fill=L2)
    save_png(img, 'block/lp/factory_panel_connections_animated')

    # table cloths: checker/weave in each dye, metal covers from the casings
    for c in DYES:
        rgb = DYE_RGB[c]
        img = Image.new('RGBA', (16, 16))
        d = ImageDraw.Draw(img)
        for y in range(16):
            for x in range(16):
                f = 1.0 if (x // 2 + y // 2) % 2 else 0.88
                if x in (0, 15) or y in (0, 15):
                    f = 0.75
                d.point((x, y), fill=shade(rgb, f))
        save_png(img, 'block/lp/table_cloth_' + c)
    for metal, base in (('andesite', ANDESITE), ('brass', BRASS), ('copper', 'block/copper_casing_short')):
        save_png(load(base), 'block/lp/table_cloth_' + metal)

    # cardboard blocks: derived from our cardboard item colours
    card = [(210, 170, 128), (184, 144, 99), (239, 199, 155), (132, 98, 59)]
    for bound in (False, True):
        for face in ('side', 'top'):
            img = Image.new('RGBA', (16, 16), card[0] + (255,))
            d = ImageDraw.Draw(img)
            for y in range(16):
                for x in range(16):
                    if (x * 3 + y * 7) % 11 == 0:
                        d.point((x, y), fill=card[1] + (255,))
            d.rectangle((0, 0, 15, 15), outline=card[3] + (255,))
            if face == 'side':
                d.line((0, 7, 15, 7), fill=card[3] + (255,))
                d.line((0, 8, 15, 8), fill=card[2] + (255,))
            else:
                d.line((7, 0, 7, 15), fill=card[1] + (255,))
            if bound:
                d.line((0, 3, 15, 3), fill=(240, 240, 230, 255))
                d.line((0, 12, 15, 12), fill=(240, 240, 230, 255))
                d.line((11, 0, 11, 15), fill=(240, 240, 230, 255))
            save_png(img, 'block/lp/%scardboard_block_%s' % ('bound_' if bound else '', face))

    # creative crate / tank: magenta-purple versions of the casings
    save_png(hue(load(ANDESITE), 0.78, 1.8, 1.1), 'block/lp/creative_casing')
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, 15, 15), outline=(120, 40, 140, 255))
    d.rectangle((1, 1, 14, 14), outline=(200, 110, 220, 255))
    d.line((3, 3, 6, 3), fill=(255, 255, 255, 160))
    save_png(img, 'block/lp/creative_fluid_tank')

    # ---- items
    save_png(tint(load('item/sandpaper'), (190, 102, 33), 0.45), 'item/lp/red_sand_paper')
    save_png(hue(load('item/filter'), 0.08, 2.5), 'item/lp/package_filter')
    save_png(hue(load('item/blazecake'), 0.75, 1.0), 'item/lp/creative_blaze_cake')

    def item(name, draw):
        img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        draw(ImageDraw.Draw(img))
        save_png(img, 'item/lp/' + name)

    def tea(d):
        d.rectangle((6, 1, 9, 3), fill=(150, 110, 70, 255))
        d.rectangle((5, 4, 10, 5), fill=(200, 220, 230, 200))
        d.ellipse((3, 6, 12, 15), fill=(200, 220, 230, 220))
        d.ellipse((4, 8, 11, 14), fill=(160, 98, 48, 255))
        d.point((6, 9), fill=(230, 180, 120, 255))
    item('builders_tea', tea)

    def roll(d):
        d.ellipse((2, 4, 13, 13), fill=(214, 160, 90, 255), outline=(140, 90, 40, 255))
        d.arc((4, 6, 11, 11), 0, 300, fill=(250, 240, 220, 255))
        d.point((7, 8), fill=(250, 240, 220, 255))
    item('sweet_roll', roll)

    def apple(d):
        d.ellipse((3, 4, 12, 14), fill=(196, 40, 30, 255))
        d.ellipse((3, 4, 12, 9), fill=(236, 160, 40, 230))
        d.line((7, 1, 8, 4), fill=(90, 60, 30, 255))
        d.point((5, 6), fill=(255, 230, 150, 255))
    item('honeyed_apple', apple)

    def berries(d):
        for (x, y) in ((3, 6), (8, 4), (7, 9), (2, 10)):
            d.ellipse((x, y, x + 5, y + 5), fill=(92, 52, 30, 255), outline=(58, 30, 16, 255))
            d.point((x + 1, y + 1), fill=(190, 40, 50, 255))
        d.line((10, 2, 12, 0), fill=(60, 120, 40, 255))
    item('chocolate_glazed_berries', berries)

    def bar(d):
        d.rectangle((2, 4, 13, 12), fill=(92, 52, 30, 255), outline=(58, 30, 16, 255))
        for x in (5, 8, 11):
            d.line((x, 5, x, 11), fill=(70, 38, 20, 255))
        d.line((3, 8, 12, 8), fill=(70, 38, 20, 255))
        d.rectangle((2, 9, 13, 12), fill=(230, 220, 200, 255))
    item('bar_of_chocolate', bar)

    def chroma(d):
        cols = [(250, 80, 80), (250, 200, 60), (90, 220, 90), (70, 160, 250), (190, 90, 240)]
        d.ellipse((3, 3, 12, 12), fill=(40, 30, 50, 255))
        for i, c in enumerate(cols):
            d.point((5 + i, 5 + (i * 3) % 5), fill=c + (255,))
            d.point((10 - i, 7 + (i * 2) % 4), fill=c + (255,))
    item('chromatic_compound', chroma)

    def shopping(d):
        d.rectangle((3, 1, 12, 14), fill=(236, 228, 206, 255), outline=(120, 100, 70, 255))
        for y in (4, 7, 10):
            d.line((5, y, 10, y), fill=(120, 120, 140, 255))
        d.rectangle((9, 11, 13, 15), fill=(184, 144, 99, 255))
    item('shopping_list', shopping)

    def shaper(d):
        d.rectangle((2, 9, 6, 15), fill=(70, 60, 80, 255))
        d.polygon([(4, 9), (12, 1), (15, 4), (7, 12)], fill=(200, 110, 220, 255), outline=(90, 40, 110, 255))
        d.point((12, 3), fill=(255, 240, 255, 255))
        d.rectangle((3, 12, 5, 13), fill=(230, 200, 90, 255))
    item('handheld_worldshaper', shaper)


# ----------------------------------------------------------------------------------------------------- models
def tx(rel):
    return 'create:' + rel


def models():
    # elevator pulley (rope pulley shape, brass): casing block with coil sides
    model('lp/elevator_pulley', {'parent': 'block/cube', 'textures': {
        'particle': tx(BRASS), 'north': tx('block/lp/elevator_pulley_side'), 'south': tx('block/lp/elevator_pulley_side'),
        'east': tx(BRASS), 'west': tx(BRASS), 'up': tx(BRASS), 'down': tx('block/lp/elevator_pulley_bottom')}})
    blockstate('elevator_pulley', {'facing=%s' % f: {'model': 'create:lp/elevator_pulley', 'y': r} for f, r in HFACING.items()})

    # elevator contact: like the redstone contact, lamp on the front
    for st in ('off', 'calling', 'powering'):
        model('lp/elevator_contact_' + st, {'parent': 'block/cube', 'textures': {
            'particle': tx('block/redstone_contact_side'), 'up': tx('block/lp/elevator_contact_' + st),
            'down': tx('block/redstone_contact_back'), 'north': tx('block/redstone_contact_side'),
            'south': tx('block/redstone_contact_side'), 'east': tx('block/redstone_contact_side'), 'west': tx('block/redstone_contact_side')}})
    v = {}
    for f, (x, y) in FACINGS6.items():
        for pw in ('false', 'true'):
            for ca in ('false', 'true'):
                st = 'powering' if pw == 'true' else 'calling' if ca == 'true' else 'off'
                e = {'model': 'create:lp/elevator_contact_' + st}
                if x: e['x'] = x
                if y: e['y'] = y
                v['calling=%s,facing=%s,powering=%s' % (ca, f, pw)] = e
    blockstate('elevator_contact', v)

    # contraption controls: 10 px slab, button panel on top (slanted face towards the front)
    model('lp/contraption_controls', {'textures': {'particle': tx(ANDESITE), 'c': tx(ANDESITE), 'top': tx('block/lp/contraption_controls_top')},
        'elements': [box([0, 0, 0], [16, 6, 16], '#c'),
                     box([1, 6, 1], [15, 10, 15], {'north': '#c', 'south': '#c', 'east': '#c', 'west': '#c', 'up': '#top', 'down': '#c'})]})
    blockstate('contraption_controls', {'facing=%s' % f: {'model': 'create:lp/contraption_controls', 'y': (r + 180) % 360} for f, r in HFACING.items()})

    # mechanical roller: casing body + drum in front (model faces north = up-rotated like the drill)
    model('lp/mechanical_roller', {'textures': {'particle': tx(ANDESITE), 'c': tx(ANDESITE), 'd': tx('block/lp/roller_drum')},
        'elements': [box([0, 4, 0], [16, 16, 16], '#c'),
                     box([1, 0, 1], [15, 6, 15], '#d')]})
    blockstate('mechanical_roller', {'facing=%s' % f: {'model': 'create:lp/mechanical_roller', 'y': r} for f, r in
                                     dict(HFACING, up=0, down=0).items()})

    # sticker: retracted 12 px, extended full with the pad pushed out
    for ext in (False, True):
        depth = 16 if ext else 12
        model('lp/sticker' + ('_extended' if ext else ''), {'textures': {'particle': tx(ANDESITE), 'c': tx(ANDESITE), 'f': tx('block/lp/sticker_face')},
            'elements': [box([0, 0, 0], [16, depth, 16], {'north': '#c', 'south': '#c', 'east': '#c', 'west': '#c', 'up': '#f', 'down': '#c'},
                             )]})
    v = {}
    for f, (x, y) in FACINGS6.items():
        for ext in ('false', 'true'):
            e = {'model': 'create:lp/sticker' + ('_extended' if ext == 'true' else '')}
            if x: e['x'] = x
            if y: e['y'] = y
            v['extended=%s,facing=%s' % (ext, f)] = e
    blockstate('sticker', v)

    # nozzle: plate + spout pointing along facing (model points up)
    model('lp/nozzle', {'textures': {'particle': tx('block/lp/nozzle'), 'n': tx('block/lp/nozzle'), 'c': tx(ANDESITE)},
        'elements': [box([2, 0, 2], [14, 4, 14], '#c'), box([4, 4, 4], [12, 14, 12], '#n')]})
    v = {}
    for f, (x, y) in FACINGS6.items():
        e = {'model': 'create:lp/nozzle'}
        if x: e['x'] = x
        if y: e['y'] = y
        v['facing=%s' % f] = e
    blockstate('nozzle', v)

    # smart chute: full brass block with filter windows
    model('lp/smart_chute', {'parent': 'block/cube', 'textures': {'particle': tx(BRASS), 'north': tx('block/lp/smart_chute_side'),
        'south': tx('block/lp/smart_chute_side'), 'east': tx('block/lp/smart_chute_side'), 'west': tx('block/lp/smart_chute_side'),
        'up': tx('block/lp/smart_chute_top'), 'down': tx('block/lp/smart_chute_top')}})
    blockstate('smart_chute', {'variant=%s' % v: {'model': 'create:lp/smart_chute'} for v in ('normal', 'window', 'fat')})

    # valve handles: hub + shaft stub + 4 spokes + rim (handle faces up)
    for name in ['copper'] + DYES:
        t = '#h'
        els = [box([6, 0, 6], [10, 6, 10], '#s'),
               box([5.5, 6, 5.5], [10.5, 9, 10.5], t),
               box([1, 7, 7], [15, 8, 9], t), box([7, 7, 1], [9, 8, 15], t),
               box([1, 6.5, 1], [15, 8.5, 2.5], t), box([1, 6.5, 13.5], [15, 8.5, 15], t),
               box([1, 6.5, 2.5], [2.5, 8.5, 13.5], t), box([13.5, 6.5, 2.5], [15, 8.5, 13.5], t)]
        model('lp/valve_handle_' + name, {'textures': {'particle': tx('block/lp/valve_handle_' + name), 'h': tx('block/lp/valve_handle_' + name),
                                                       's': tx('block/axis')}, 'elements': els})
        v = {}
        for f, (x, y) in FACINGS6.items():
            e = {'model': 'create:lp/valve_handle_' + name}
            if x: e['x'] = x
            if y: e['y'] = y
            v['facing=%s' % f] = e
        blockstate(name + '_valve_handle', v)
        item_model(name + '_valve_handle', {'parent': 'create:block/lp/valve_handle_' + name})

    # mysterious cuckoo clock + large bogey: same look as their plain versions (Create shows no difference)
    with open(os.path.join(STATES, 'cuckoo_clock.json')) as fh:
        save_json(json.load(fh), os.path.join(STATES, 'mysterious_cuckoo_clock.json'))
    with open(os.path.join(STATES, 'small_bogey.json')) as fh:
        save_json(json.load(fh), os.path.join(STATES, 'large_bogey.json'))

    # repackager: packager shape on its own band texture
    model('lp/repackager', {'parent': 'block/cube', 'textures': {'particle': tx(BRASS), 'north': tx('block/lp/repackager_side'),
        'south': tx('block/lp/repackager_side'), 'east': tx('block/lp/repackager_side'), 'west': tx('block/lp/repackager_side'),
        'up': tx(BRASS), 'down': tx(BRASS)}})
    v = {}
    for f, (x, y) in FACINGS6.items():
        for pw in ('false', 'true'):
            v['facing=%s,powered=%s' % (f, pw)] = {'model': 'create:lp/repackager'}
    blockstate('repackager', v)

    model('lp/redstone_requester', {'parent': 'block/cube_all', 'textures': {'all': tx('block/lp/redstone_requester')}})
    blockstate('redstone_requester', {'normal': {'model': 'create:lp/redstone_requester'}})

    # factory gauge: drawn by FactoryPanelsClient (up to 4 gauges per block); the block model is only a particle
    model('lp/factory_gauge', {'textures': {'particle': tx('block/lp/factory_panel')}, 'elements': []})
    v = {}
    for f in FACINGS6:
        for pw in ('false', 'true'):
            v['facing=%s,powered=%s' % (f, pw)] = {'model': 'create:lp/factory_gauge'}
    blockstate('factory_gauge', v)
    P = '#p'
    item_model('factory_gauge', {'parent': 'block/block', 'textures': {'particle': tx('block/lp/factory_panel'), 'p': tx('block/lp/factory_panel')},
        'elements': [
            {'from': [2, 0, 2], 'to': [14, 0.5, 14], 'faces': {'up': {'uv': [0, 8, 8, 16], 'texture': P}, 'down': {'uv': [0, 8, 8, 16], 'texture': P},
                'north': {'uv': [0, 8, 8, 9], 'texture': P}, 'south': {'uv': [0, 8, 8, 9], 'texture': P}, 'east': {'uv': [0, 8, 8, 9], 'texture': P}, 'west': {'uv': [0, 8, 8, 9], 'texture': P}}},
            {'from': [3.5, 0.5, 3.5], 'to': [12.5, 2.5, 12.5], 'faces': {'up': {'uv': [9, 1, 15, 7], 'texture': P},
                'north': {'uv': [8, 10, 16, 12], 'texture': P}, 'south': {'uv': [8, 10, 16, 12], 'texture': P}, 'east': {'uv': [8, 10, 16, 12], 'texture': P}, 'west': {'uv': [8, 10, 16, 12], 'texture': P}}},
            {'from': [3.5, 2.6, 3.5], 'to': [12.5, 2.6, 12.5], 'faces': {'up': {'uv': [1, 1, 7, 7], 'texture': P}}},
            {'from': [2, 1, 11], 'to': [4, 3, 13], 'faces': {f: {'uv': [10, 8, 12, 10], 'texture': P} for f in ('north', 'east', 'south', 'west', 'up')}},
        ]})

    # table cloths: 1 px cover with a drape on every side
    for c in DYES + ['andesite', 'brass', 'copper']:
        t = '#t'
        els = [box([0, 0, 0], [16, 1, 16], t),
               box([0, -6, -0.5], [16, 1, 0], t, ['north', 'south', 'east', 'west', 'down']),
               box([0, -6, 16], [16, 1, 16.5], t, ['north', 'south', 'east', 'west', 'down']),
               box([-0.5, -6, 0], [0, 1, 16], t, ['north', 'south', 'east', 'west', 'down']),
               box([16, -6, 0], [16.5, 1, 16], t, ['north', 'south', 'east', 'west', 'down'])]
        model('lp/table_cloth_' + c, {'textures': {'particle': tx('block/lp/table_cloth_' + c), 't': tx('block/lp/table_cloth_' + c)}, 'elements': els})
        blockstate(c + '_table_cloth', {'normal': {'model': 'create:lp/table_cloth_' + c}})

    for b in ('cardboard_block', 'bound_cardboard_block'):
        model('lp/' + b, {'parent': 'block/cube', 'textures': {'particle': tx('block/lp/%s_side' % b),
            'north': tx('block/lp/%s_side' % b), 'south': tx('block/lp/%s_side' % b), 'east': tx('block/lp/%s_top' % b),
            'west': tx('block/lp/%s_top' % b), 'up': tx('block/lp/%s_top' % b), 'down': tx('block/lp/%s_top' % b)}})
        blockstate(b, {'axis=x': {'model': 'create:lp/' + b}, 'axis=z': {'model': 'create:lp/' + b, 'y': 90}})

    model('lp/creative_crate', {'parent': 'block/cube_all', 'textures': {'all': tx('block/lp/creative_casing')}})
    blockstate('creative_crate', {'normal': {'model': 'create:lp/creative_crate'}})
    model('lp/creative_fluid_tank', {'textures': {'particle': tx('block/lp/creative_casing'), 'g': tx('block/lp/creative_fluid_tank'), 'c': tx('block/lp/creative_casing')},
        'elements': [box([0, 0, 0], [16, 16, 16], '#g'), box([0, 0, 0], [16, 2, 16], '#c'), box([0, 14, 0], [16, 16, 16], '#c')]})
    blockstate('creative_fluid_tank', {'normal': {'model': 'create:lp/creative_fluid_tank'}})

    # sail frame: our sail model without the cloth, rotated like the sails
    with open(os.path.join(MODELS, 'block', 'sail_white.json')) as fh:
        sail = json.load(fh)
    frame = {'textures': {'particle': 'blocks/planks_oak', 'frame': 'blocks/planks_oak'},
             'elements': [e for e in sail['elements'] if e.get('name') != 'sail']}
    model('lp/sail_frame', frame)
    for f in FACINGS6:
        with open(os.path.join(STATES, 'sail_%s.json' % f)) as fh:
            white = json.load(fh)['variants']['color=white']
        e = dict(white)
        e['model'] = 'create:lp/sail_frame'
        blockstate('sail_frame_' + f, {'normal': e})
    with open(os.path.join(MODELS, 'item', 'sail.json')) as fh:
        sitem = json.load(fh)
    sitem['textures'] = frame['textures']
    sitem['elements'] = frame['elements']
    item_model('sail_frame', sitem)

    # block item models
    for name, m in (('elevator_pulley', 'lp/elevator_pulley'), ('elevator_contact', 'lp/elevator_contact_off'),
                    ('contraption_controls', 'lp/contraption_controls'), ('mechanical_roller', 'lp/mechanical_roller'),
                    ('sticker', 'lp/sticker'), ('nozzle', 'lp/nozzle'), ('smart_chute', 'lp/smart_chute'),
                    ('mysterious_cuckoo_clock', 'cuckoo_clock/block'), ('large_bogey', 'track/bogey/top'),
                    ('repackager', 'lp/repackager'), ('redstone_requester', 'lp/redstone_requester'),
                    ('cardboard_block', 'lp/cardboard_block'),
                    ('bound_cardboard_block', 'lp/bound_cardboard_block'), ('creative_crate', 'lp/creative_crate'),
                    ('creative_fluid_tank', 'lp/creative_fluid_tank')):
        item_model(name, {'parent': 'create:block/' + m})
    for c in DYES + ['andesite', 'brass', 'copper']:
        item_model(c + '_table_cloth', {'parent': 'create:block/lp/table_cloth_' + c})
    for name in ('builders_tea', 'sweet_roll', 'honeyed_apple', 'chocolate_glazed_berries', 'bar_of_chocolate', 'chromatic_compound',
                 'shopping_list', 'handheld_worldshaper', 'red_sand_paper', 'package_filter', 'creative_blaze_cake'):
        item_model(name, {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'create:item/lp/' + name}})
    item_model('cardboard_sword', {'parent': 'minecraft:item/handheld', 'textures': {'layer0': 'create:item/sword_cardboard'}})


# ----------------------------------------------------------------------------------------------------- recipes
def I(item, data=None):
    d = {'item': item}
    if data is not None:
        d['data'] = data
    return d


def O(ore):
    return {'type': 'forge:ore_dict', 'ore': ore}


def shaped(name, pattern, key, result, count=1):
    recipe(name, {'type': 'minecraft:crafting_shaped', 'pattern': pattern, 'key': key,
                  'result': dict({'item': result}, **({'count': count} if count > 1 else {}))})


def shapeless(name, ings, result, count=1):
    recipe(name, {'type': 'minecraft:crafting_shapeless', 'ingredients': ings,
                  'result': dict({'item': result}, **({'count': count} if count > 1 else {}))})


ALLOY = I('create:ingredient', 15)
TUBE = I('create:ingredient', 10)


def recipes():
    # Create's CreateStandardRecipeGen, 1.12 ingredients (ore dict where Create uses tags)
    shaped('elevator_pulley', ['B', 'C', 'I'], {'B': I('create:casing', 2), 'C': I('minecraft:wool', 32767), 'I': O('plateIron')},
           'create:elevator_pulley')   # Create: dried kelp block (not in 1.12) -> wool
    shaped('elevator_contact', [' S ', 'CWC', 'CCC'], {'S': O('plateBrass'), 'C': O('cobblestone'), 'W': O('dustRedstone')},
           'create:elevator_contact', 2)
    shaped('contraption_controls', ['B', 'C', 'I'], {'B': I('minecraft:stone_button'), 'C': I('create:casing', 0), 'I': TUBE},
           'create:contraption_controls')
    shaped('mechanical_roller', ['A', 'C', 'I'], {'A': TUBE, 'C': I('create:casing', 0), 'I': I('create:crushing_wheel')},
           'create:mechanical_roller')
    shaped('sticker', ['ISI', 'CRC'], {'I': ALLOY, 'S': O('slimeball'), 'C': O('cobblestone'), 'R': O('dustRedstone')}, 'create:sticker')
    shaped('nozzle', [' S ', ' C ', 'SSS'], {'S': ALLOY, 'C': I('minecraft:wool', 32767)}, 'create:nozzle')
    shaped('smart_chute', ['I', 'S', 'P'], {'I': O('plateBrass'), 'S': I('create:chute'), 'P': TUBE}, 'create:smart_chute')
    shaped('copper_valve_handle', ['CCC', ' S '], {'C': O('plateCopper'), 'S': ALLOY}, 'create:copper_valve_handle')
    for c in DYES:
        shapeless('%s_valve_handle' % c, [O(DYE_ORE[c]), I('create:copper_valve_handle')], 'create:%s_valve_handle' % c)
    shaped('mysterious_cuckoo_clock', [' C ', 'CBC', ' C '], {'C': O('gunpowder'), 'B': I('create:cuckoo_clock')}, 'create:mysterious_cuckoo_clock')
    shapeless('sail_frame', [I('create:sail')], 'create:sail_frame')      # Create's sail <-> frame conversion cycle
    shapeless('sail_from_frame', [I('create:sail_frame')], 'create:sail')
    shapeless('large_bogey', [I('create:small_bogey')], 'create:large_bogey')   # Create cycles bogey sizes with a wrench
    shapeless('small_bogey_from_large', [I('create:large_bogey')], 'create:small_bogey')
    shapeless('repackager', [I('create:packager'), O('plateBrass')], 'create:repackager')
    shaped('redstone_requester', ['C', 'A', 'B'], {'C': O('dustRedstone'), 'A': I('create:stock_link'), 'B': O('ingotIron')}, 'create:redstone_requester')
    shapeless('factory_gauge', [I('create:stock_link'), I('create:ingredient', 14)], 'create:factory_gauge', 2)
    shaped('package_filter', ['ASA'], {'S': I('minecraft:wool', 32767), 'A': O('nuggetZinc')}, 'create:package_filter')
    for k, c in enumerate(DYES):
        shapeless('%s_table_cloth' % c, [I('minecraft:wool', k), ALLOY], 'create:%s_table_cloth' % c, 2)
    # Create stonecuts the metal covers (2 per ingot); no stonecutter in 1.12 -> two ingots side by side make four
    shaped('andesite_table_cloth', ['AA'], {'A': ALLOY}, 'create:andesite_table_cloth', 4)
    shaped('brass_table_cloth', ['AA'], {'A': O('ingotBrass')}, 'create:brass_table_cloth', 4)
    shaped('copper_table_cloth', ['AA'], {'A': O('ingotCopper')}, 'create:copper_table_cloth', 4)
    shaped('cardboard_block', ['CC', 'CC'], {'C': O('cardboard')}, 'create:cardboard_block')
    shapeless('bound_cardboard_block', [I('create:cardboard_block'), O('string')], 'create:bound_cardboard_block')
    shapeless('cardboard_from_block', [I('create:cardboard_block')], 'create:ingredient', 4)
    shaped('cardboard_sword', ['P', 'P', 'S'], {'P': O('cardboard'), 'S': O('stickWood')}, 'create:cardboard_sword')
    shapeless('red_sand_paper', [I('minecraft:paper'), I('minecraft:sand', 1)], 'create:red_sand_paper')
    # the result of cardboard_from_block is ingredient meta 13
    p = os.path.join(RECIPES, 'cardboard_from_block.json')
    with open(p) as fh:
        r = json.load(fh)
    r['result']['data'] = 13
    save_json(r, p)


if __name__ == '__main__':
    textures()
    models()
    recipes()
    print('legacyplus assets written')
