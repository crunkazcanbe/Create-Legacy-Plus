#!/usr/bin/env python3
"""Create: Clockwork group, phase 2 (gas network, delivery, dyed wings, gravitrons): textures, models, blockstates,
item models, recipes, lang. Clockwork's code is Apache-2.0; its ART is All Rights Reserved, so everything here is
drawn with PIL in this port's palette and modelled from scratch, made to read like Clockwork's blocks (iron ducts
with seams and rivets, a valve wheel, a copper pump, brass engine casing, a riveted gas tank, a grilled exhaust, a
firebox burner, a dark-iron delivery cannon and an andesite chute).

Run from the repo root:  python3 tools/gen_clockwork2.py   (after gen_clockwork.py: it appends its own lang block)
"""
import colorsys
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_aeronautics as ga  # noqa: E402
import gen_clockwork as gc    # noqa: E402

c4, shade, new, noise, el = ga.c4, ga.shade, ga.new, ga.noise, ga.el
IRON, COPPER, BRASS, ANDESITE = ga.IRON, ga.COPPER, ga.BRASS, ga.ANDESITE
CHAR, LILAC, CRIMSON = gc.CHAR, gc.LILAC, gc.CRIMSON
T, save, model, item_model, blockstate, recipe, f6, DIR6 = gc.T, gc.save, gc.model, gc.item_model, gc.blockstate, gc.recipe, gc.f6, gc.DIR6
it, ore, shaped = gc.it, gc.ore, gc.shaped
MAGENTA = [(70, 20, 80), (120, 40, 140), (180, 80, 200), (230, 150, 240), (250, 210, 255)]
RED = [(70, 10, 10), (140, 20, 20), (230, 50, 40), (255, 140, 110)]
GREEN = [(20, 60, 20), (40, 120, 40), (90, 190, 70)]
COLORS = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'silver', 'cyan', 'purple', 'blue',
          'brown', 'green', 'red', 'black']
COLOR_NAMES = ['White', 'Orange', 'Magenta', 'Light Blue', 'Yellow', 'Lime', 'Pink', 'Gray', 'Light Gray', 'Cyan', 'Purple',
               'Blue', 'Brown', 'Green', 'Red', 'Black']
TEXROOT = ga.TEX


def px(d, x, y, c):
    d.point((x, y), fill=c4(c))


def rivets(d, pts, pal=IRON):
    for x, y in pts:
        px(d, x, y, pal[4])
        px(d, x + 1, y + 1, pal[0])


# ================================================================== textures
def tex_ducts():
    side, d = new(c4(IRON[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.line((1, 1, 14, 1), fill=c4(IRON[3]))
    d.line((1, 1, 1, 14), fill=c4(IRON[3]))
    for x in (5, 10):                                       # seams round the duct
        d.line((x, 1, x, 14), fill=c4(IRON[1]))
        d.line((x + 1, 1, x + 1, 14), fill=c4(IRON[3]))
    rivets(d, [(2, 3), (2, 11), (12, 3), (12, 11), (7, 3), (7, 11)])
    noise(side, 3, 201)
    save(side, 'duct_side')
    end, d = new(c4(IRON[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.rectangle((3, 3, 12, 12), fill=c4(CHAR[0]), outline=c4(IRON[1]))
    d.rectangle((4, 4, 11, 11), outline=c4(CHAR[2]))
    rivets(d, [(1, 1), (13, 1), (1, 13), (13, 13)])
    save(end, 'duct_end')
    valve = []
    for name, pal in (('valve_open', GREEN), ('valve_closed', RED)):
        w, d = new((0, 0, 0, 0))
        d.ellipse((1, 1, 14, 14), outline=c4(pal[1]))
        d.ellipse((2, 2, 13, 13), outline=c4(pal[2]))
        d.line((7, 2, 7, 13), fill=c4(pal[1])); d.line((8, 2, 8, 13), fill=c4(pal[2]))
        d.line((2, 7, 13, 7), fill=c4(pal[1])); d.line((2, 8, 13, 8), fill=c4(pal[2]))
        d.rectangle((6, 6, 9, 9), fill=c4(IRON[3]), outline=c4(IRON[0]))
        save(w, name)
        valve.append(w)
    pump, d = new(c4(COPPER[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(COPPER[0]))
    d.line((1, 1, 14, 1), fill=c4(COPPER[3]))
    for y in (4, 11):
        d.line((1, y, 14, y), fill=c4(COPPER[1]))
    rivets(d, [(2, 2), (12, 2), (2, 12), (12, 12)], COPPER)
    noise(pump, 3, 202)
    save(pump, 'pump_duct_casing')
    lamps = []
    for name, pal in (('redstone_duct_off', [RED[0], RED[1]]), ('redstone_duct_on', [RED[2], RED[3]])):
        r, d = new(c4(IRON[2]))
        d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
        d.rectangle((1, 5, 14, 10), fill=c4(pal[0]), outline=c4(IRON[1]))
        d.line((2, 6, 13, 6), fill=c4(pal[1]))
        rivets(d, [(2, 2), (12, 2), (2, 12), (12, 12)])
        save(r, name)
        lamps.append(r)
    return [side, end, valve[0], pump, lamps[1]]


def tex_machines():
    out = []
    tank, d = new(c4(IRON[2]))                             # riveted tank wall, copper bands
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    for y in (0, 15):
        d.line((0, y, 15, y), fill=c4(COPPER[1]))
    d.line((0, 1, 15, 1), fill=c4(COPPER[2])); d.line((0, 14, 15, 14), fill=c4(COPPER[1]))
    for x in range(2, 15, 4):
        px(d, x, 3, IRON[4]); px(d, x, 12, IRON[4])
    d.ellipse((5, 5, 10, 10), fill=c4((236, 232, 220)), outline=c4(BRASS[0]))   # pressure gauge
    d.line((7, 7, 9, 6), fill=c4(RED[1]))
    noise(tank, 3, 211)
    save(tank, 'gas_tank_side')
    top, d = new(c4(IRON[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(COPPER[1]))
    d.rectangle((4, 4, 11, 11), fill=c4(CHAR[0]), outline=c4(IRON[1]))
    rivets(d, [(1, 1), (13, 1), (1, 13), (13, 13)])
    save(top, 'gas_tank_top')
    out += [tank, top]
    cre, d = new(c4(MAGENTA[1]))                          # creative: magenta panels, white gas swirl
    d.rectangle((0, 0, 15, 15), outline=c4(MAGENTA[0]))
    d.rectangle((2, 2, 13, 13), outline=c4(MAGENTA[3]))
    for i in range(4, 12):
        px(d, i, 8 + int(2 * __import__('math').sin(i)), (240, 240, 255))
    rivets(d, [(1, 1), (13, 1), (1, 13), (13, 13)], MAGENTA)
    save(cre, 'creative_gas_generator')
    out.append(cre)
    ex, d = new(c4(IRON[1]))                              # exhaust grille
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    for y in range(3, 14, 3):
        d.line((2, y, 13, y), fill=c4(CHAR[0]))
        d.line((2, y - 1, 13, y - 1), fill=c4(IRON[3]))
    save(ex, 'exhaust_grille')
    out.append(ex)
    fan, d = new(c4(IRON[2]))                             # compressor intake grill
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.ellipse((1, 1, 14, 14), fill=c4(CHAR[0]), outline=c4(IRON[1]))
    for a in range(0, 360, 60):
        import math
        x2, y2 = 7.5 + 6 * math.cos(math.radians(a)), 7.5 + 6 * math.sin(math.radians(a))
        d.line((7.5, 7.5, x2, y2), fill=c4(IRON[3]))
    d.ellipse((6, 6, 9, 9), fill=c4(BRASS[2]))
    save(fan, 'air_compressor_top')
    cs, d = new(c4(IRON[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    for y in range(3, 13, 2):
        d.line((3, y, 12, y), fill=c4(IRON[1]))
    d.rectangle((6, 13, 9, 15), fill=c4(CHAR[1]))
    noise(cs, 3, 212)
    save(cs, 'air_compressor_side')
    out += [fan, cs]
    for lit in (False, True):                              # coal burner firebox door
        fb, d = new(c4(IRON[1]))
        d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
        d.rectangle((3, 5, 12, 13), fill=c4(CHAR[0]), outline=c4(IRON[3]))
        for x in range(4, 12, 2):
            d.line((x, 6, x, 12), fill=c4(IRON[0]))
        if lit:
            for x in range(5, 12, 2):
                d.line((x, 9, x, 12), fill=c4((250, 150, 40)))
                px(d, x, 8, (255, 220, 110))
        d.line((3, 3, 12, 3), fill=c4(BRASS[2]))
        save(fb, 'coal_burner_front' + ('_lit' if lit else ''))
        out.append(fb)
    eng, d = new(c4(BRASS[2]))                            # gas engine casing: brass, two cylinders
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
    d.line((1, 1, 14, 1), fill=c4(BRASS[4]))
    for x0 in (2, 9):
        d.rectangle((x0, 3, x0 + 4, 12), fill=c4(IRON[2]), outline=c4(IRON[0]))
        d.line((x0 + 1, 4, x0 + 1, 11), fill=c4(IRON[4]))
        for y in (5, 8, 11):
            d.line((x0, y, x0 + 4, y), fill=c4(IRON[1]))
    noise(eng, 3, 213)
    save(eng, 'gas_engine_side')
    out.append(eng)
    bt, d = new(c4((70, 96, 120)))                        # gas backtank: steel-blue tank, brass valve
    d.rectangle((0, 0, 15, 15), outline=c4((36, 50, 66)))
    for x in range(16):
        k = 0.8 + 0.35 * (1 - abs(x - 7.5) / 7.5)
        d.line((x, 1, x, 14), fill=shade((70, 96, 120), k))
    d.line((0, 3, 15, 3), fill=c4(BRASS[1])); d.line((0, 12, 15, 12), fill=c4(BRASS[1]))
    save(bt, 'gas_backtank')
    out.append(bt)
    base, d = new(c4(IRON[1]))                            # delivery cannon
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.line((1, 1, 14, 1), fill=c4(IRON[3]))
    rivets(d, [(2, 2), (12, 2), (2, 12), (12, 12)])
    save(base, 'delivery_cannon_base')
    barrel, d = new(c4(CHAR[2]))
    for x in range(16):
        k = 0.8 + 0.5 * (1 - abs(x - 7.5) / 7.5)
        d.line((x, 0, x, 15), fill=shade(CHAR[2], k))
    d.line((0, 2, 15, 2), fill=c4(BRASS[2])); d.line((0, 13, 15, 13), fill=c4(BRASS[2]))
    save(barrel, 'delivery_cannon_barrel')
    muzzle, d = new(c4(CHAR[2]))
    d.ellipse((2, 2, 13, 13), fill=c4(CHAR[0]), outline=c4(BRASS[2]))
    save(muzzle, 'delivery_cannon_muzzle')
    chute, d = new(c4(ANDESITE[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(ANDESITE[0]))
    d.line((0, 2, 15, 2), fill=c4(BRASS[2]))
    d.rectangle((6, 6, 9, 9), fill=c4(LILAC[1]), outline=c4(BRASS[0]))   # little antenna lens
    noise(chute, 3, 214)
    save(chute, 'delivery_chute_side')
    ctop, d = new(c4(ANDESITE[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[1]))
    d.rectangle((2, 2, 13, 13), fill=c4(CHAR[0]), outline=c4(ANDESITE[0]))
    save(ctop, 'delivery_chute_top')
    out += [base, barrel, chute]
    return out


def tex_dyed():
    """greyscale canvas: the block colour handler tints it (tintindex 0)"""
    outs = []
    for part in ('top', 'bottom', 'edge'):
        src = Image.open(os.path.join(TEXROOT, 'block/clockwork/wing_%s.png' % part)).convert('RGBA')
        g = Image.new('RGBA', src.size)
        sp, gp = src.load(), g.load()
        for y in range(src.size[1]):
            for x in range(src.size[0]):
                r, gg, b, a = sp[x, y]
                v = int(min(255, (0.3 * r + 0.59 * gg + 0.11 * b) * 1.12))
                gp[x, y] = (v, v, v, a)
        save(g, 'wing_dyed_' + part)
        outs.append(g)
    return outs


def recolor(src_rel, dst_rel, hue, sat=0.35, light=1.0, root=TEXROOT):
    src = Image.open(os.path.join(root, src_rel + '.png')).convert('RGBA')
    out = Image.new('RGBA', src.size)
    sp, op = src.load(), out.load()
    for y in range(src.size[1]):
        for x in range(src.size[0]):
            r, g, b, a = sp[x, y]
            h, l, s = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
            if s > 0.15:                                   # copper parts -> steel blue, the rest stays
                h, s = hue, min(1, s * sat / 0.5)
            rr, gg, bb = colorsys.hls_to_rgb(h, min(1, l * light), s)
            op[x, y] = (int(rr * 255), int(gg * 255), int(bb * 255), a)
    p = os.path.join(root, dst_rel + '.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    out.save(p)
    return out


def tex_items():
    import math
    out = []
    for name, body, gem in (('gravitron', BRASS, LILAC), ('creative_gravitron', MAGENTA, [(240, 240, 255)] * 4)):
        img, d = new((0, 0, 0, 0))
        d.line((2, 13, 6, 9), fill=c4(CRIMSON[1]), width=2)                 # grip
        d.rectangle((5, 6, 12, 10), fill=c4(body[2]), outline=c4(body[0]))  # body
        d.line((6, 7, 11, 7), fill=c4(body[3]))
        d.polygon([(11, 4), (15, 2), (15, 13), (11, 11)], fill=c4(IRON[2]), outline=c4(IRON[0]))   # emitter dish
        d.rectangle((7, 8, 9, 9), fill=c4(gem[1]))
        px(d, 13, 7, gem[2]); px(d, 14, 8, gem[3])
        ga.save_png(img, 'item/' + name)
        out.append(img)
    out.append(recolor('item/copper_backtank', 'item/gas_backtank', 0.58))
    recolor('armor/copper_backtank', 'armor/gas_backtank', 0.58, root=os.path.join(ga.ROOT, 'textures'))
    return out


# ================================================================== models
def tube(axis, lo=4, hi=12, tex='#side', end='#end'):
    """a duct segment along an axis, full block length"""
    if axis == 'y':
        return el([lo, 0, lo], [hi, 16, hi], f6(n=tex, s=tex, e=tex, w=tex, u=end, d=end))
    if axis == 'x':
        return el([0, lo, lo], [16, hi, hi], f6(n=tex, s=tex, u=tex, d=tex, e=end, w=end))
    return el([lo, lo, 0], [hi, hi, 16], f6(e=tex, w=tex, u=tex, d=tex, n=end, s=end))


AXIS_ROT = {'y': {}, 'x': {'x': 90, 'y': 90}, 'z': {'x': 90}}


def gen_models():
    dtx = {'particle': T('duct_side'), 'side': T('duct_side'), 'end': T('duct_end')}
    # ---------------- duct: core + an arm per connected side
    model('duct_core', {'textures': dtx, 'elements': [el([4, 4, 4], [12, 12, 12], f6(all_='#side'))]})
    arms = {'down': ([4, 0, 4], [12, 4, 12]), 'up': ([4, 12, 4], [12, 16, 12]), 'north': ([4, 4, 0], [12, 12, 4]),
            'south': ([4, 4, 12], [12, 12, 16]), 'west': ([0, 4, 4], [4, 12, 12]), 'east': ([12, 4, 4], [16, 12, 12])}
    parts = [{'apply': {'model': 'create:clockwork/duct_core'}}]
    for side, (a, b) in arms.items():
        fc = f6(all_='#side')
        fc[side] = {'texture': '#end'}
        model('duct_arm_' + side, {'textures': dtx, 'elements': [el(a, b, fc)]})
        parts.append({'when': {side: 'true'}, 'apply': {'model': 'create:clockwork/duct_arm_' + side}})
    blockstate('duct', {'multipart': parts})
    item_model('duct', {'parent': 'block/block', 'textures': dtx, 'elements': [tube('x'), el([4, 4, 4], [12, 12, 12], f6(all_='#side'))],
                        'display': gc.ITEM_DISPLAY_FLAT})
    # ---------------- valve duct (drawn along y, wheel on the east side)
    for st in ('open', 'closed'):
        tx = dict(dtx, wheel=T('valve_' + st))
        els = [tube('y', tex='#side'), el([12, 6, 6], [13, 10, 10], f6(all_='#side')),
               el([13, 2, 2], [14, 14, 14], f6(e='#wheel', w='#wheel', n='#side', s='#side', u='#side', d='#side'))]
        model('valve_duct_' + st, {'textures': tx, 'elements': els})
    blockstate('valve_duct', {'variants': {'axis=%s,open=%s' % (a, o): dict({'model': 'create:clockwork/valve_duct_' + ('open' if o == 'true' else 'closed')}, **AXIS_ROT[a])
                                           for a in 'xyz' for o in ('true', 'false')}})
    item_model('valve_duct', {'parent': 'create:block/clockwork/valve_duct_open'})
    # ---------------- redstone duct (lamp band round the middle)
    for on in ('off', 'on'):
        tx = dict(dtx, lamp=T('redstone_duct_' + on))
        model('redstone_duct_' + on, {'textures': tx, 'elements': [tube('y'), el([3, 5, 3], [13, 11, 13], f6(n='#lamp', s='#lamp', e='#lamp', w='#lamp', u='#side', d='#side'))]})
    blockstate('redstone_duct', {'variants': {'axis=%s,powered=%s' % (a, p): dict({'model': 'create:clockwork/redstone_duct_' + ('on' if p == 'true' else 'off')}, **AXIS_ROT[a])
                                              for a in 'xyz' for p in ('true', 'false')}})
    item_model('redstone_duct', {'parent': 'create:block/clockwork/redstone_duct_on'})
    # ---------------- pump duct (drawn facing north: flow along z; the TESR adds the turning cog)
    ptx = dict(dtx, casing=T('pump_duct_casing'))
    model('pump_duct', {'textures': ptx, 'elements': [tube('z'), el([3, 3, 5], [13, 13, 11], f6(all_='#casing')),
                                                      el([6, 6, 0], [10, 10, 1], f6(all_='#end'))]})
    blockstate('pump_duct', gc.dir_states('create:clockwork/pump_duct'))
    item_model('pump_duct', {'parent': 'create:block/clockwork/pump_duct'})
    # ---------------- full-block machines
    def cube(name, side, top=None, bottom=None, front=None):
        tx = {'particle': side, 'side': side, 'top': top or side, 'bottom': bottom or top or side, 'front': front or side}
        model(name, {'textures': tx, 'elements': [el([0, 0, 0], [16, 16, 16], f6(n='#front', s='#side', e='#side', w='#side', u='#top', d='#bottom'))]})
    cube('gas_tank', T('gas_tank_side'), T('gas_tank_top'))
    blockstate('gas_tank', {'variants': {'normal': {'model': 'create:clockwork/gas_tank'}}})
    item_model('gas_tank', {'parent': 'create:block/clockwork/gas_tank'})
    cube('creative_gas_generator', T('creative_gas_generator'))
    blockstate('creative_gas_generator', {'variants': {'normal': {'model': 'create:clockwork/creative_gas_generator'}}})
    item_model('creative_gas_generator', {'parent': 'create:block/clockwork/creative_gas_generator'})
    cube('air_compressor', T('air_compressor_side'), T('air_compressor_top'), T('duct_end'))
    blockstate('air_compressor', {'variants': {'normal': {'model': 'create:clockwork/air_compressor'}}})
    item_model('air_compressor', {'parent': 'create:block/clockwork/air_compressor'})
    for lit in ('false', 'true'):
        f = T('coal_burner_front' + ('_lit' if lit == 'true' else ''))
        tx = {'particle': T('duct_side'), 'front': f, 'top': T('duct_end'), 'bottom': T('gas_tank_top'), 'side': T('duct_side')}
        model('coal_burner_' + lit, {'textures': tx, 'elements': [el([0, 0, 0], [16, 16, 16], f6(n='#front', s='#front', e='#front', w='#front', u='#top', d='#bottom'))]})
    blockstate('coal_burner', {'variants': {'lit=' + l: {'model': 'create:clockwork/coal_burner_' + l} for l in ('false', 'true')}})
    item_model('coal_burner', {'parent': 'create:block/clockwork/coal_burner_true'})
    # gas engine: brass casing, duct ports on the two axis ends (drawn along y)
    tx = {'particle': T('gas_engine_side'), 'side': T('gas_engine_side'), 'end': T('duct_end')}
    model('gas_engine', {'textures': tx, 'elements': [el([0, 0, 0], [16, 16, 16], f6(n='#side', s='#side', e='#side', w='#side', u='#end', d='#end'))]})
    blockstate('gas_engine', {'variants': {'axis=' + a: dict({'model': 'create:clockwork/gas_engine'}, **AXIS_ROT[a]) for a in 'xyz'}})
    item_model('gas_engine', {'parent': 'create:block/clockwork/gas_engine'})
    # exhaust (drawn facing up: grille on top, duct stub below)
    tx = dict(dtx, grille=T('exhaust_grille'))
    model('exhaust', {'textures': tx, 'elements': [el([2, 6, 2], [14, 16, 14], f6(n='#side', s='#side', e='#side', w='#side', u='#grille', d='#side')),
                                                   el([4, 0, 4], [12, 6, 12], f6(n='#side', s='#side', e='#side', w='#side', d='#end'))]})
    rot = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}
    blockstate('exhaust', {'variants': {'facing=' + f: dict({'model': 'create:clockwork/exhaust'}, **r) for f, r in rot.items()}})
    item_model('exhaust', {'parent': 'create:block/clockwork/exhaust'})
    # gas backtank block (drawn facing north)
    tx = {'particle': T('gas_backtank'), 'tank': T('gas_backtank'), 'end': T('duct_end'), 'valve': T('valve_open')}
    els = [el([3, 0, 4], [7, 13, 12], f6(all_='#tank', d='#end')), el([9, 0, 4], [13, 13, 12], f6(all_='#tank', d='#end')),
           el([6, 13, 7], [10, 15, 9], f6(all_='#end')), el([5, 15, 6], [11, 16, 10], f6(all_='#valve'))]
    model('gas_backtank', {'textures': tx, 'elements': els})
    blockstate('gas_backtank', {'variants': {'facing=' + f: dict({'model': 'create:clockwork/gas_backtank'}, **r) for f, r in ga.DIR4.items()}})
    # delivery cannon (drawn facing north: a barrel tilted up 30 degrees over a turntable base)
    tx = {'particle': T('delivery_cannon_base'), 'base': T('delivery_cannon_base'), 'barrel': T('delivery_cannon_barrel'), 'muzzle': T('delivery_cannon_muzzle'),
          'brass': gc.T('brass_cap')}
    els = [el([0, 0, 0], [16, 5, 16], f6(all_='#base')), el([3, 5, 3], [13, 9, 13], f6(all_='#brass')),
           el([5, 7, 2], [11, 13, 15], f6(n='#muzzle', s='#base', e='#barrel', w='#barrel', u='#barrel', d='#barrel'),
              rot={'origin': [8, 10, 8], 'axis': 'x', 'angle': 22.5})]
    model('delivery_cannon', {'textures': tx, 'elements': els})
    blockstate('delivery_cannon', {'variants': {'facing=' + f: dict({'model': 'create:clockwork/delivery_cannon'}, **r) for f, r in ga.DIR4.items()}})
    item_model('delivery_cannon', {'parent': 'create:block/clockwork/delivery_cannon'})
    tx = {'particle': T('delivery_chute_side'), 'side': T('delivery_chute_side'), 'top': T('delivery_chute_top'), 'end': T('duct_end')}
    els = [el([1, 9, 1], [15, 16, 15], f6(n='#side', s='#side', e='#side', w='#side', u='#top', d='#side')),
           el([4, 0, 4], [12, 9, 12], f6(n='#side', s='#side', e='#side', w='#side', d='#end'))]
    model('delivery_chute', {'textures': tx, 'elements': els})
    blockstate('delivery_chute', {'variants': {'facing=' + f: dict({'model': 'create:clockwork/delivery_chute'}, **r) for f, r in ga.DIR4.items()}})
    item_model('delivery_chute', {'parent': 'create:block/clockwork/delivery_chute'})
    # ---------------- items
    for name in ('gravitron', 'creative_gravitron', 'gas_backtank'):
        item_model(name, {'parent': 'item/handheld' if 'gravitron' in name else 'item/generated', 'textures': {'layer0': 'create:item/' + name}})
    # ---------------- dyed wings / flaps: the same panels, canvas faces tinted (tintindex 0), brass caps as before
    for kind in ('wing', 'flap'):
        tx = {'particle': T('wing_dyed_top'), 'top': T('wing_dyed_top'), 'bottom': T('wing_dyed_bottom'), 'edge': T('wing_dyed_edge'), 'cap': T(kind + '_cap')}
        for axis in 'xyz':
            plate = gc.panel_el([0, 6.5, 0], [16, 9.5, 16], axis, plate=True)
            for fc in plate['faces'].values():
                if fc['texture'] in ('#top', '#bottom', '#edge'):
                    fc['tintindex'] = 0
            model('%s_dyed_%s' % (kind, axis), {'textures': tx, 'elements': [plate]})
        for ci, col in enumerate(COLORS):
            parts = []
            for axis in 'xyz':
                parts.append({'when': {'axis': axis}, 'apply': {'model': 'create:clockwork/%s_dyed_%s' % (kind, axis)}})
                for corner in ('nw', 'ne', 'sw', 'se'):
                    parts.append({'when': {'axis': axis, corner[0]: 'false', corner[1]: 'false'},
                                  'apply': {'model': 'create:clockwork/%s_cap_%s_%s' % (kind, axis, corner)}})
            blockstate('%s_%s' % (col, kind), {'multipart': parts})
        # item: the flat y panel + four caps, tinted
        y_plate = gc.panel_el([0, 6.5, 0], [16, 9.5, 16], 'y', plate=True)
        for fc in y_plate['faces'].values():
            fc['tintindex'] = 0
        caps = [gc.panel_el([x0, 5.5, z0], [x0 + 3, 10.5, z0 + 3], 'y', plate=False) for x0, z0 in ((0, 0), (13, 0), (0, 13), (13, 13))]
        for col in COLORS:
            item_model('%s_%s' % (col, kind), {'parent': 'block/block', 'textures': tx, 'elements': [y_plate] + caps, 'display': gc.ITEM_DISPLAY_FLAT})


# ================================================================== recipes (Clockwork's, on this port's items)
def gen_recipes():
    ING = lambda i: it('create:ingredient', i)
    IRON_SHEET, COPPER_SHEET, BRASS_INGOT, TRANSMITTER, BRASS_HAND, MECH = ING(24), ING(22), ING(18), ING(11), ING(9), ING(14)
    IND = it('create:industrial_iron_block')
    DUCT = it('create:duct')
    shaped('duct', ['SCS'], {'S': IRON_SHEET, 'C': IND}, 'duct', 4)
    shaped('duct_vertical', ['S', 'C', 'S'], {'S': IRON_SHEET, 'C': IND}, 'duct', 4)
    shapeless = lambda name, ings, result, count=1: recipe(name, {'type': 'forge:ore_shapeless', 'ingredients': ings,
                                                                    'result': dict({'item': 'create:' + result}, **({'count': count} if count > 1 else {}))})
    shapeless('valve_duct', [IRON_SHEET, DUCT], 'valve_duct')
    shapeless('pump_duct', [it('create:cogwheel_small'), DUCT], 'pump_duct')
    shapeless('redstone_duct', [it('create:content_observer'), DUCT], 'redstone_duct')
    shapeless('exhaust', [it('minecraft:iron_bars'), DUCT], 'exhaust')
    shapeless('gas_engine', [it('create:fluid_tank'), DUCT], 'gas_engine')
    shaped('gas_tank', ['SDS', 'TCT', 'SDS'], {'S': IRON_SHEET, 'D': DUCT, 'T': it('create:fluid_tank'), 'C': IND}, 'gas_tank')
    shaped('air_compressor', ['PGP', 'KCK', 'DSD'], {'P': IRON_SHEET, 'G': it('minecraft:iron_bars'), 'K': it('minecraft:leather'), 'C': IND,
                                                     'D': DUCT, 'S': it('create:shaft')}, 'air_compressor')
    shaped('coal_burner', ['D', 'F', 'C'], {'D': DUCT, 'F': it('minecraft:furnace'), 'C': IND}, 'coal_burner')
    # Clockwork: valve duct + duct tank + kelp; ours: valve duct + a gas tank + kelp
    shaped('gas_backtank', [' V ', 'KTK', ' D '], {'V': it('create:valve_duct'), 'K': it('minecraft:leather'), 'T': it('create:gas_tank'), 'D': DUCT}, 'gas_backtank')
    shaped('delivery_cannon', ['TI ', 'LIL', 'SDS'], {'T': TRANSMITTER, 'I': IND, 'L': ore('logWood'), 'S': it('minecraft:stone_slab', 0),
                                                      'D': it('minecraft:dispenser')}, 'delivery_cannon')
    shaped('delivery_chute', ['TD', ' C'], {'T': TRANSMITTER, 'D': it('create:depot'), 'C': it('create:chute')}, 'delivery_chute')
    # Clockwork's gravitron is a mechanical-crafting recipe with a wanderlite matrix; ours on the crafting grid
    shaped('gravitron', ['I I', 'HRH', 'PMP'], {'I': IRON_SHEET, 'H': BRASS_HAND, 'R': MECH, 'P': it('create:fluid_pipe'), 'M': it('create:mechanical_pump')}, 'gravitron')
    for ci, col in enumerate(COLORS):
        for kind in ('wing', 'flap'):
            shapeless('%s_%s' % (col, kind), [it('create:' + kind), ore(ga.DYE_ORE[col])], '%s_%s' % (col, kind))
            # re-dye: any dyed one + another dye
            shapeless('%s_%s_redye' % (col, kind), [ore('clockwork' + kind.capitalize() + 'Dyed'), ore(ga.DYE_ORE[col])], '%s_%s' % (col, kind))


# ================================================================== lang
LANG_LINES = [
    'tile.create.duct.name=Duct',
    'tile.create.valve_duct.name=Valve Duct',
    'tile.create.pump_duct.name=Pump Duct',
    'tile.create.redstone_duct.name=Redstone Duct',
    'tile.create.gas_tank.name=Gas Tank',
    'tile.create.creative_gas_generator.name=Creative Gas Generator',
    'tile.create.exhaust.name=Exhaust',
    'tile.create.air_compressor.name=Air Compressor',
    'tile.create.coal_burner.name=Coal Burner',
    'tile.create.gas_engine.name=Gas Engine',
    'tile.create.gas_backtank.name=Gas Backtank',
    'item.create.gas_backtank.name=Gas Backtank',
    'tile.create.delivery_cannon.name=Delivery Cannon',
    'tile.create.delivery_chute.name=Delivery Chute',
    'item.create.gravitron.name=Gravitron',
    'item.create.creative_gravitron.name=Creative Gravitron',
] + ['tile.create.%s_wing.name=%s Wing' % (c, n) for c, n in zip(COLORS, COLOR_NAMES)] \
  + ['tile.create.%s_flap.name=%s Flap' % (c, n) for c, n in zip(COLORS, COLOR_NAMES)] + [
    'create.clockwork.gas_status=%s: %s',
    'create.clockwork.redstone_duct=Redstone Duct: on while %s (right-click: what it measures, sneak: the value)',
    'create.clockwork.creative_generator=Creative Gas Generator: %s at %s K, %s bar (right-click: gas, sneak: temperature, wrench: pressure)',
    'create.clockwork.coal_burner=Coal Burner: %s fuel items, %s s of burning left (heats its gas to 850 K)',
    'create.clockwork.gas_engine=Gas Engine: temperature %s/20, through-flow %s kg/s, efficiency %s%%, %s steam engines, level %s',
    'create.clockwork.cannon_status=Delivery Cannon: frequency %s, last shot at %s (wrench: nearest / round robin, gunpowder: faster)',
    'create.clockwork.chute_status=Delivery Chute: frequency %s%s',
    'create.clockwork.delivery_freq=Frequency set: %s',
    'create.clockwork.cannon_round_robin=Delivery Cannon: round robin',
    'create.clockwork.cannon_nearest=Delivery Cannon: nearest chute first',
    'create.clockwork.cannon_gunpowder=Gunpowder loaded: faster shots for 10 s',
    'create.clockwork.gimbal_link=Link slot on the %s side: %s',
    'create.clockwork.gimbal_link_cleared=Link slot on the %s side cleared',
    'create.clockwork.gravitron_tip=Right-click a ship (up to %s t, it needs a Physics Assembler): hold it; again: let go; sneak: throw / shove',
    'create.clockwork.gravitron_tip_creative=Creative: right-click a ship to hold it, again to let go; sneak: throw / shove (no weight limit)',
    'create.aeronautics.staff_too_heavy=Too heavy: %s t (this one lifts %s t)',
    'create.clockwork.wand_tool.select=Wanderwand: SELECT - click two corners: the blocks in the box become a ship',
    'create.clockwork.wand_first.select=First corner - now the opposite corner',
    'create.clockwork.wand_select_ship=Select in the world, not on a ship',
    'create.clockwork.wand_select_empty=Nothing in that box',
    'create.clockwork.wand_selected=Selected %s x %s x %s - assembling it as a ship',
    'create.clockwork.wand_ride=Riding the rope (sneak to let go)',
]


def gen_lang():
    marker = '# Create: Clockwork group, phase 2'
    lines = ['', marker + ' (Kelvin gas port, delivery, dyed wings, gravitrons; our own text)'] + LANG_LINES
    with open(gc.LANG) as f:
        cur = f.read()
    if marker in cur:
        start = cur.index('\n' + marker)
        rest = cur[start + 1:]
        nxt = rest.find('\n# ', 1)
        cur = cur[:start].rstrip('\n') + ('\n' + rest[nxt + 1:] if nxt >= 0 else '\n')
    with open(gc.LANG, 'w') as f:
        f.write(cur.rstrip('\n') + '\n' + '\n'.join(lines) + '\n')


def main():
    imgs = tex_ducts() + tex_machines() + tex_dyed() + tex_items()
    gen_models()
    gen_recipes()
    gen_lang()
    out = Image.new('RGBA', (len(imgs) * 72 + 8, 80), (30, 30, 34, 255))
    for i, im in enumerate(imgs):
        out.paste(im.resize((64, 64), Image.NEAREST), (8 + i * 72, 8))
    out.save(os.path.expanduser('~/mc-mods/research/clockwork2-textures.png'))


if __name__ == '__main__':
    main()
