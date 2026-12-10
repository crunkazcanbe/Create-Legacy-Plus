#!/usr/bin/env python3
"""Create: Aeronautics group, finishing pass (12-04): Torsion Spring, Linked Typewriter, Directional / Modulating
Linked Receiver. Own art in the look of Create Simulated (their art is All Rights Reserved: used only as a visual
reference - same palette families and proportions, every pixel and every model element is ours).

Only writes the files of these blocks (never re-run gen_aeronautics.py's main: its lang step cuts every line after
the Aeronautics block, and its envelope noise changes per run).   Run:  python3 tools/gen_aeronautics_finish.py
"""
import os
import random

from PIL import Image, ImageDraw

import gen_aeronautics as g
from gen_aeronautics import c4, el, faces, model, item_model, blockstate, recipe, save_png, new, noise, ANDESITE, BRASS

STEEL = [(70, 72, 74), (104, 106, 108), (146, 148, 150), (188, 190, 190), (226, 228, 226)]
WALNUT = [(38, 22, 14), (58, 36, 22), (80, 52, 32), (104, 70, 44), (128, 90, 58)]
PAPER = [(196, 180, 140), (222, 208, 170), (240, 230, 198)]
WOOD = g.WOOD
UPR = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'east': {'x': 90, 'y': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}}
DIR4 = g.DIR4
T = 'create:block/aeronautics/'


def casing(d, pal, x0, y0, x1, y1):
    d.rectangle((x0, y0, x1, y1), fill=c4(pal[2]))
    d.rectangle((x0, y0, x1, y1), outline=c4(pal[0]))
    d.line((x0 + 1, y0 + 1, x1 - 1, y0 + 1), fill=c4(pal[4]))
    d.line((x0 + 1, y0 + 1, x0 + 1, y1 - 1), fill=c4(pal[3]))
    d.line((x0 + 1, y1 - 1, x1 - 1, y1 - 1), fill=c4(pal[1]))
    d.line((x1 - 1, y0 + 1, x1 - 1, y1 - 1), fill=c4(pal[1]))


# ------------------------------------------------------------------ textures
def tex_torsion():
    out = {}
    # coil: tight steel windings, a diagonal lay like a wound clock spring, darker between the turns
    img, d = new()
    for y in range(16):
        for x in range(16):
            k = (y + x // 3) % 4
            col = STEEL[4] if k == 0 else STEEL[3] if k == 1 else STEEL[2] if k == 2 else STEEL[0]
            d.point((x, y), fill=c4(col))
    for x in (0, 15):
        d.line((x, 0, x, 15), fill=c4(STEEL[1]))
    noise(img, 5, seed=41)
    save_png(img, 'block/aeronautics/torsion_spring_coil')
    out['coil'] = img
    # base side (6 high strip at the bottom of the texture): andesite frame, two wooden panels, a steel shaft collar
    img, d = new()
    casing(d, ANDESITE, 0, 10, 15, 15)
    d.rectangle((2, 12, 5, 13), fill=c4(WOOD[2]))
    d.rectangle((10, 12, 13, 13), fill=c4(WOOD[2]))
    d.line((2, 12, 5, 12), fill=c4(WOOD[3]))
    d.line((10, 12, 13, 12), fill=c4(WOOD[3]))
    d.rectangle((6, 11, 9, 14), fill=c4(STEEL[1]))
    d.rectangle((7, 12, 8, 13), fill=c4(STEEL[0]))
    for y in range(10):                       # rows above = the coil ends (only for the particle / item)
        for x in range(16):
            d.point((x, y), fill=c4(STEEL[3] if (x + y) % 3 else STEEL[1]))
    noise(img, 4, seed=42)
    save_png(img, 'block/aeronautics/torsion_spring_base')
    out['base'] = img
    # inside: the face of the base (andesite frame, wooden corners, dark shaft hole) and the cap ring on top
    img, d = new()
    casing(d, ANDESITE, 0, 0, 15, 15)
    for (x, y) in ((1, 1), (11, 1), (1, 11), (11, 11)):
        d.rectangle((x, y, x + 3, y + 3), fill=c4(WOOD[2]))
        d.point((x, y), fill=c4(WOOD[3]))
    d.ellipse((3, 3, 12, 12), fill=c4(STEEL[2]))
    d.ellipse((4, 4, 11, 11), fill=c4(STEEL[0]))
    d.ellipse((5, 5, 10, 10), fill=(16, 16, 18, 255))
    noise(img, 3, seed=43)
    save_png(img, 'block/aeronautics/torsion_spring_inside')
    out['inside'] = img
    return out


def tex_typewriter():
    out = {}
    # walnut body with a brass trim line
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=c4(WALNUT[1]))
    rnd = random.Random(51)
    for y in range(0, 16, 3):
        d.line((0, y, 15, y), fill=c4(WALNUT[0]))
    for _ in range(14):
        d.point((rnd.randint(0, 15), rnd.randint(0, 15)), fill=c4(WALNUT[3]))
    d.line((0, 0, 15, 0), fill=c4(BRASS[3]))
    d.line((0, 1, 15, 1), fill=c4(BRASS[1]))
    d.line((0, 15, 15, 15), fill=c4(BRASS[1]))
    noise(img, 3, seed=52)
    save_png(img, 'block/aeronautics/typewriter_body')
    out['body'] = img
    # key bed: dark well with brass rails
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=c4(WALNUT[0]))
    for y in (0, 15):
        d.line((0, y, 15, y), fill=c4(BRASS[2]))
    for y in (5, 10):
        d.line((0, y, 15, y), fill=c4(WALNUT[2]))
    save_png(img, 'block/aeronautics/typewriter_bed')
    out['bed'] = img
    # key cap: round brass rim, cream face
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=c4(BRASS[1]))
    d.rectangle((1, 1, 14, 14), fill=c4(BRASS[2]))
    d.rectangle((3, 3, 12, 12), fill=c4(PAPER[2]))
    d.line((3, 3, 12, 3), fill=c4(PAPER[1]))
    d.line((5, 7, 10, 7), fill=c4((60, 46, 36)))
    save_png(img, 'block/aeronautics/typewriter_key')
    out['key'] = img
    # roller / carriage: black platen with brass knobs
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=(30, 28, 30, 255))
    for x in range(0, 16, 2):
        d.point((x, 7), fill=(56, 54, 58, 255))
    d.line((0, 2, 15, 2), fill=(62, 60, 64, 255))
    d.rectangle((0, 0, 1, 15), fill=c4(BRASS[2]))
    d.rectangle((14, 0, 15, 15), fill=c4(BRASS[2]))
    save_png(img, 'block/aeronautics/typewriter_roller')
    out['roller'] = img
    # paper with a few typed lines
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=c4(PAPER[2]))
    rnd = random.Random(53)
    for y in range(3, 14, 2):
        x = 2
        while x < 13:
            w = rnd.randint(1, 3)
            d.line((x, y, min(13, x + w), y), fill=(70, 62, 58, 255))
            x += w + 2
    d.line((0, 15, 15, 15), fill=c4(PAPER[0]))
    save_png(img, 'block/aeronautics/typewriter_paper')
    out['paper'] = img
    # antenna: brass rod with a red tip (like a Redstone Link's)
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=c4(BRASS[2]))
    d.line((0, 0, 0, 15), fill=c4(BRASS[3]))
    d.rectangle((0, 0, 15, 3), fill=(190, 30, 24, 255))
    d.point((1, 1), fill=(250, 90, 70, 255))
    save_png(img, 'block/aeronautics/typewriter_antenna')
    out['antenna'] = img
    return out


def tex_receivers():
    out = {}
    # side: brass casing strip over walnut (like the brass link family)
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=c4(WALNUT[2]))
    casing(d, BRASS, 0, 10, 15, 15)
    d.rectangle((3, 12, 12, 13), fill=c4(WALNUT[1]))
    noise(img, 3, seed=61)
    save_png(img, 'block/aeronautics/linked_receiver_side')
    out['side'] = img
    for kind, jewel in (('directional', ((190, 40, 40), (70, 110, 200))), ('modulating', ((190, 40, 40), (230, 190, 60)))):
        img, d = new()
        casing(d, BRASS, 0, 0, 15, 15)
        d.rectangle((2, 2, 13, 13), fill=c4(WALNUT[1]))
        d.rectangle((2, 2, 13, 13), outline=c4(BRASS[1]))
        # two frequency slot pads (first = back half, second = front half)
        d.rectangle((4, 3, 11, 6), fill=c4(WALNUT[0]))
        d.rectangle((4, 9, 11, 12), fill=c4(WALNUT[0]))
        d.point((3, 4), fill=c4(jewel[0])); d.point((12, 4), fill=c4(jewel[0]))
        d.point((3, 10), fill=c4(jewel[1])); d.point((12, 10), fill=c4(jewel[1]))
        if kind == 'directional':
            d.polygon([(7, 7), (8, 7), (10, 8), (5, 8)], fill=c4(BRASS[4]))
        else:
            d.ellipse((5, 6, 10, 9), outline=c4(BRASS[4]))
        noise(img, 2, seed=62 if kind == 'directional' else 63)
        save_png(img, 'block/aeronautics/%s_receiver_top' % kind)
        out[kind] = img
    # the dish / eye on top
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=c4(BRASS[2]))
    d.ellipse((2, 2, 13, 13), fill=c4(BRASS[3]))
    d.ellipse((5, 5, 10, 10), fill=(150, 20, 20, 255))
    d.point((6, 6), fill=(250, 110, 90, 255))
    save_png(img, 'block/aeronautics/directional_receiver_eye')
    out['eye'] = img
    img, d = new()
    d.rectangle((0, 0, 15, 15), fill=c4(BRASS[3]))
    for r in (2, 5):
        d.ellipse((r, r, 15 - r, 15 - r), outline=c4(BRASS[1]))
    d.point((7, 7), fill=c4(BRASS[4]))
    save_png(img, 'block/aeronautics/modulating_receiver_plate')
    out['plate'] = img
    return out


# ------------------------------------------------------------------ models
def key_pos(row, i):
    """typewriter key centre (x, cap bottom y, z) in model pixels, facing north; row 0 = digits (back) .. 3 = ZXCV, 4 = space"""
    if row == 4:
        return 8.0, 3.85, 1.3
    # the typist stands at z < 0 facing +z, so their left is +x: key 0 ('1', 'Q'...) sits at the high-x end and lower
    # rows step to the typist's right (-x), like a real keyboard
    return 8 - (i - 4.5) * 1.42 - (-0.45, 0, 0.3, 0.6)[row], 5.2 - row * 0.35, 6.4 - row * 1.3


def gen_models():
    # torsion spring, drawn facing up (output on top): andesite base (input side), steel coil, cap ring
    ts = {'particle': T + 'torsion_spring_base', 'base': T + 'torsion_spring_base', 'inside': T + 'torsion_spring_inside',
          'coil': T + 'torsion_spring_coil'}
    base = el([0, 0, 0], [16, 6, 16], {k: {'texture': '#base', 'uv': [0, 10, 16, 16]} for k in ('north', 'east', 'south', 'west')})
    base['faces']['up'] = {'texture': '#inside'}
    base['faces']['down'] = {'texture': '#inside'}
    coil = [el([2, 6, 2], [14, 14, 14], {k: {'texture': '#coil'} for k in ('north', 'east', 'south', 'west')}),
            el([2, 14, 2], [14, 16, 4], faces('#inside')), el([2, 14, 12], [14, 16, 14], faces('#inside')),
            el([2, 14, 4], [4, 16, 12], faces('#inside')), el([12, 14, 4], [14, 16, 12], faces('#inside'))]
    model('torsion_spring', {'textures': ts, 'elements': [base]})
    model('torsion_spring_coil', {'textures': ts, 'elements': coil})
    model('torsion_spring_item', {'textures': ts, 'elements': [base] + coil})
    blockstate('torsion_spring', {'facing=' + f: dict({'model': 'create:aeronautics/torsion_spring'}, **r) for f, r in UPR.items()})
    blockstate('torsion_spring_coil', {'facing=' + f: dict({'model': 'create:aeronautics/torsion_spring_coil'}, **r) for f, r in UPR.items()})
    item_model('torsion_spring', {'parent': 'create:block/aeronautics/torsion_spring_item'})

    # linked typewriter, front (keys, typist side) at north
    tw = {'particle': T + 'typewriter_body', 'body': T + 'typewriter_body', 'bed': T + 'typewriter_bed', 'key': T + 'typewriter_key',
          'roller': T + 'typewriter_roller', 'paper': T + 'typewriter_paper', 'ant': T + 'typewriter_antenna'}
    els = [el([0, 0, 0], [16, 3, 16], faces('#body')),
           el([1, 3, 1], [15, 3.5, 7.5], faces('#bed')),
           el([0, 3, 7], [16, 7, 16], faces('#body')),
           el([0, 7, 10], [16, 9, 13], faces('#roller')),
           el([2, 9, 11.25], [14, 14.5, 11.75], faces('#paper')),
           el([1, 7, 14], [2, 14, 15], faces('#ant')),
           el([0.5, 14, 13.5], [2.5, 15.5, 15.5], faces('#ant'))]
    els[1] = el([0.5, 3, 0.5], [15.5, 3.5, 7.5], faces('#bed'))                    # key bed under the levers
    # the keys are their own models (TESR: they go down when typed, like upstream's), a real typewriter's four
    # stepped QWERTY rows + space bar; KEY_ROWS must match AeroFinishClient.TypewriterRenderer
    cap = faces('#key', up={'texture': '#key', 'uv': [0, 0, 16, 16]})
    key = [el([-0.575, 0, -0.575], [0.575, 0.45, 0.575], cap), el([-0.2, -2.2, -0.2], [0.2, 0, 0.2], faces('#roller'))]
    space = [el([-3.2, 0, -0.45], [3.2, 0.4, 0.45], faces('#key')),
             el([-2.7, -2, -0.2], [-2.3, 0, 0.2], faces('#roller')), el([2.3, -2, -0.2], [2.7, 0, 0.2], faces('#roller'))]
    model('linked_typewriter', {'textures': tw, 'elements': els})
    model('linked_typewriter_key', {'textures': tw, 'elements': key})
    model('linked_typewriter_space', {'textures': tw, 'elements': space})
    for part in ('linked_typewriter_key', 'linked_typewriter_space'):
        blockstate(part, {'facing=' + f: {'model': 'create:aeronautics/' + part} for f in UPR})
    def moved(parts, dx, dy, dz):
        return [dict(e, **{'from': [e['from'][0] + dx, e['from'][1] + dy, e['from'][2] + dz],
                           'to': [e['to'][0] + dx, e['to'][1] + dy, e['to'][2] + dz]}) for e in parts]
    item = list(els)
    for r in range(4):
        for i in range(10):
            item += moved(key, *key_pos(r, i))
    item += moved(space, *key_pos(4, 0))
    model('linked_typewriter_item', {'textures': tw, 'elements': item})
    blockstate('linked_typewriter', {'facing=' + f: dict({'model': 'create:aeronautics/linked_typewriter'}, **r) for f, r in DIR4.items()})
    item_model('linked_typewriter', {'parent': 'create:block/aeronautics/linked_typewriter_item'})

    # receivers, drawn facing up (plate on the block below)
    for kind in ('directional', 'modulating'):
        rx = {'particle': T + 'linked_receiver_side', 'side': T + 'linked_receiver_side', 'top': T + '%s_receiver_top' % kind,
              'eye': T + ('directional_receiver_eye' if kind == 'directional' else 'modulating_receiver_plate')}
        plate = el([0, 0, 0], [16, 4, 16], {'north': {'texture': '#side', 'uv': [0, 12, 16, 16]}, 'east': {'texture': '#side', 'uv': [0, 12, 16, 16]},
                                            'south': {'texture': '#side', 'uv': [0, 12, 16, 16]}, 'west': {'texture': '#side', 'uv': [0, 12, 16, 16]},
                                            'up': {'texture': '#top'}, 'down': {'texture': '#side'}})
        if kind == 'directional':
            top = [el([6, 4, 6], [10, 6, 10], faces('#eye')), el([7, 6, 7], [9, 7, 9], faces('#eye'))]
        else:
            top = [el([5, 4, 5], [11, 4.5, 11], faces('#eye')), el([7.5, 4.5, 7.5], [8.5, 6, 8.5], faces('#eye'))]
        reg = '%s_linked_receiver' % kind
        model(reg, {'textures': rx, 'elements': [plate] + top})
        blockstate(reg, {'facing=' + f: dict({'model': 'create:aeronautics/' + reg}, **r) for f, r in UPR.items()})
        item_model(reg, {'parent': 'create:block/aeronautics/' + reg})


def gen_sails():
    """dyed Symmetric Sails: our white sail cloth, dyed (Simulated has all 16; white stays its own block)"""
    base = Image.open(os.path.join(g.TEX, 'block', 'aeronautics', 'white_symmetric_sail.png')).convert('RGBA')
    variants = {}
    for c in g.DYES:
        r, gg, b = g.DYE_RGB[c]
        img = base.copy()
        px = img.load()
        for y in range(16):
            for x in range(16):
                pr, pg, pb, pa = px[x, y]
                lum = (pr + pg + pb) / 3 / 232.0
                if pr > 150 and abs(pr - pb) < 40:                  # the cloth (light, grey-ish): dye it; frame stays
                    px[x, y] = (min(255, int(r * lum)), min(255, int(gg * lum)), min(255, int(b * lum)), pa)
        if c != 'white':                                    # white = the existing White Symmetric Sail's own texture
            save_png(img, 'block/aeronautics/%s_symmetric_sail' % c)
        model('%s_symmetric_sail' % c, {'parent': 'block/cube_all', 'textures': {'all': T + '%s_symmetric_sail' % c}})
        item_model('%s_symmetric_sail' % c, {'parent': 'create:block/aeronautics/%s_symmetric_sail' % c})
        variants['color=' + ('silver' if c == 'silver' else c)] = {'model': 'create:aeronautics/%s_symmetric_sail' % c}
        recipe('symmetric_sail_' + c, {'type': 'forge:ore_shapeless', 'ingredients': [{'item': 'create:white_symmetric_sail'}, {'type': 'forge:ore_dict', 'ore': g.DYE_ORE[c]}],
                                       'result': {'item': 'create:dyed_symmetric_sail', 'data': g.DYES.index(c)}})
    blockstate('dyed_symmetric_sail', variants)
    return [base]


def ing(n):
    return {'item': 'create:ingredient', 'data': n}


def gen_recipes():
    recipe('torsion_spring', {'type': 'minecraft:crafting_shaped', 'pattern': ['A', 'S', 'C'],
                              'key': {'A': {'item': 'create:shaft'}, 'S': {'item': 'create:aero_spring'}, 'C': {'item': 'create:casing', 'data': 0}},
                              'result': {'item': 'create:torsion_spring'}})
    recipe('linked_typewriter', {'type': 'minecraft:crafting_shaped', 'pattern': ['BBT', 'BBB', 'GPG'],
                                 'key': {'B': {'item': 'minecraft:stone_button'}, 'T': ing(11), 'G': ing(25), 'P': ing(14)},
                                 'result': {'item': 'create:linked_typewriter'}})
    for kind, sheet in (('directional', 24), ('modulating', 25)):
        recipe('%s_linked_receiver' % kind, {'type': 'minecraft:crafting_shaped', 'pattern': ['A', 'B', 'C'],
                                             'key': {'A': ing(11), 'B': ing(sheet), 'C': {'item': 'create:casing', 'data': 2}},
                                             'result': {'item': 'create:%s_linked_receiver' % kind}})


LANG = ['tile.create.dyed_symmetric_sail.%s.name=%s Symmetric Sail' % (g.DYE_UNLOC.get(c, c), g.LABEL[c]) for c in g.DYES] + [
    'tile.create.torsion_spring.name=Torsion Spring',
    'tile.create.linked_typewriter.name=Linked Typewriter',
    'create.aeronautics.typewriter_key_count=%s keys bound',
    'tile.create.directional_linked_receiver.name=Directional Linked Receiver',
    'tile.create.modulating_linked_receiver.name=Modulating Linked Receiver',
    'create.aeronautics.torsion_tip=Shaft behind it winds the front shaft round by the set angle (wrench-scroll the sides), let go = springs back to 0, redstone = holds',
    'create.aeronautics.torsion_tip2=Flaps / rudders: put a Mechanical Bearing set to "Never Place" on the output; comparators read how far it is wound',
    'create.aeronautics.typewriter_tip=Right-click: type - each bound key sends its Redstone Link frequency while held (Esc leaves)',
    'create.aeronautics.typewriter_tip2=Caps Lock: latch mode - a key press switches its signal on / off and it stays on',
    'create.aeronautics.typewriter_tip3=Sneak-right-click, look at a Redstone Link, press a key: binds it. Linked Controller on it: copies its 6 buttons',
    'create.aeronautics.directional_tip=Redstone Link receiver: full strength when the transmitter is straight out of its face, none behind it',
    'create.aeronautics.modulating_tip=Redstone Link receiver: full strength within its min range, fading to 0 at its max range (click / sneak-click)',
    'create.aeronautics.receiver_tip=Frequency: click its face with an item (one half per slot); directional: sneak with an empty hand clears it',
    'create.aeronautics.torsion_status=Torsion Spring: wound %s of %s deg, output %s RPM, %s',
    'create.aeronautics.torsion_limit=Torsion Spring: turns %s deg',
    'create.aeronautics.typewriter_start=Typing: %s keys bound, Caps Lock latch %s - Esc to leave',
    'create.aeronautics.typewriter_stop=Left the Linked Typewriter',
    'create.aeronautics.typewriter_taken=Someone else is typing at it',
    'create.aeronautics.typewriter_caps_on=Caps Lock: latch mode - a key press switches its signal on / off',
    'create.aeronautics.typewriter_caps_off=Caps Lock off: keys send while held (latched keys stay on)',
    'create.aeronautics.typewriter_copied=Copied %s Linked Controller buttons onto W A S D Space Shift',
    'create.aeronautics.typewriter_bind_pick=Bind: look at a Redstone Link and press the key for it (look at the typewriter = clear that key)',
    'create.aeronautics.typewriter_bound=Key %s bound to that Redstone Link\'s frequency',
    'create.aeronautics.typewriter_unbound=Key %s cleared',
    'create.aeronautics.directional_status=Directional Receiver: %s/15, nearest transmitter %s deg off its face',
    'create.aeronautics.modulating_status=Modulating Receiver: %s/15, full within %s, nothing past %s blocks (now %s) - click: max, sneak: min',
]


def gen_lang():
    marker = '# Create: Aeronautics finishing pass (12-04)'
    with open(g.LANG) as f:
        cur = f.read()
    if marker in cur:                    # replace our block only, keep every line after it
        start = cur.index('\n' + marker)
        end = cur.find('\n# ', start + 1)
        rest = cur[end:] if end >= 0 else '\n'
        cur = cur[:start] + rest
    with open(g.LANG, 'w') as f:
        f.write(cur.rstrip('\n') + '\n\n' + marker + '\n' + '\n'.join(LANG) + '\n')


def main():
    imgs = []
    t = tex_torsion()
    w = tex_typewriter()
    r = tex_receivers()
    gen_models()
    gen_recipes()
    gen_sails()
    gen_lang()
    imgs = [t['coil'], t['base'], t['inside'], w['body'], w['bed'], w['key'], w['roller'], w['paper'], w['antenna'],
            r['side'], r['directional'], r['modulating'], r['eye'], r['plate']]
    sheet = Image.new('RGBA', (len(imgs) * 136 + 8, 144), (30, 30, 34, 255))
    for i, im in enumerate(imgs):
        sheet.paste(im.resize((128, 128), Image.NEAREST), (8 + i * 136, 8))
    sheet.save(os.path.expanduser('~/mc-mods/research/aeronautics-finish-textures.png'))


if __name__ == '__main__':
    main()
