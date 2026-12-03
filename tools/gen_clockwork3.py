#!/usr/bin/env python3
"""Create: Clockwork group, phase 3 gas content (smart duct, gas heater, gas thruster, gas combustor, air intake, gas
nozzle, hose port + extendon hose, gas crafter): textures, models, blockstates, item models, recipes, lang.
Clockwork's code is Apache-2.0; its ART is All Rights Reserved, so everything here is drawn with PIL in this port's
palette and modelled from scratch to read like Clockwork's blocks (iron + copper machinery, brass trim, dark rubber).

Run from the repo root:  python3 tools/gen_clockwork3.py   (after gen_clockwork.py / gen_clockwork2.py)
"""
import math
import os
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_aeronautics as ga  # noqa: E402
import gen_clockwork as gc    # noqa: E402
import gen_clockwork2 as g2   # noqa: E402

c4, new, noise, el = ga.c4, ga.new, ga.noise, ga.el
IRON, COPPER, BRASS = ga.IRON, ga.COPPER, ga.BRASS
CHAR = gc.CHAR
T, save, model, item_model, blockstate, shaped, it, ore, f6 = gc.T, gc.save, gc.model, gc.item_model, gc.blockstate, gc.shaped, gc.it, gc.ore, gc.f6
px, rivets, tube, AXIS_ROT = g2.px, g2.rivets, g2.tube, g2.AXIS_ROT
RUBBER = [(18, 18, 20), (30, 30, 33), (44, 44, 48), (62, 62, 68)]
HOT = [[(40, 40, 44), (56, 56, 60)], [(110, 30, 20), (170, 60, 30)], [(220, 110, 30), (255, 190, 70)], [(70, 150, 255), (190, 235, 255)]]
ROT6_UP = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}


# ================================================================== textures
def tex():
    out = []
    # smart duct: brass collar with a little filter window (gas colour shows through as glass)
    s, d = new(c4(BRASS[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
    d.line((1, 1, 14, 1), fill=c4(BRASS[3]))
    d.rectangle((4, 4, 11, 11), fill=c4(CHAR[1]), outline=c4(BRASS[0]))
    for i in range(5, 11, 2):
        d.line((5, i, 10, i), fill=c4((120, 170, 190)))
    rivets(d, [(2, 2), (12, 2), (2, 12), (12, 12)], BRASS)
    noise(s, 3, 301)
    save(s, 'smart_duct_collar')
    out.append(s)
    # gas heater: iron box with vent slots; top hot plate in four heat colours
    side, d = new(c4(IRON[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    for y in (4, 7, 10):
        d.line((3, y, 12, y), fill=c4(CHAR[0]))
        d.line((3, y + 1, 12, y + 1), fill=c4(IRON[3]))
    d.line((0, 13, 15, 13), fill=c4(COPPER[1]))
    rivets(d, [(1, 1), (13, 1)])
    noise(side, 3, 302)
    save(side, 'gas_heater_side')
    out.append(side)
    for lvl, (dark, light) in enumerate(HOT):
        top, d = new(c4(IRON[1]))
        d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
        d.rectangle((2, 2, 13, 13), fill=c4(CHAR[0]))
        for i, y in enumerate(range(3, 13, 2)):                  # coil
            d.line((3, y, 12, y), fill=c4(light if lvl else dark))
            x = 12 if i % 2 == 0 else 3
            d.line((x, y, x, y + 2), fill=c4(light if lvl else dark))
        save(top, 'gas_heater_top_%d' % lvl)
        out.append(top)
    # gas thruster: dark iron bell, soot-blackened mouth, brass ring
    bell, d = new(c4(IRON[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(CHAR[1]))
    for x in range(0, 16, 3):
        d.line((x, 0, x, 15), fill=c4(IRON[0]))
    d.line((0, 7, 15, 7), fill=c4(BRASS[2]))
    d.line((0, 8, 15, 8), fill=c4(BRASS[0]))
    noise(bell, 4, 303)
    save(bell, 'gas_thruster_bell')
    mouth, d = new(c4(CHAR[0]))
    d.ellipse((0, 0, 15, 15), fill=c4(IRON[1]), outline=c4(CHAR[1]))
    d.ellipse((2, 2, 13, 13), fill=c4(CHAR[0]))
    d.ellipse((5, 5, 10, 10), fill=c4((70, 30, 20)))
    save(mouth, 'gas_thruster_mouth')
    out += [bell, mouth]
    # combustor: copper chamber plates, a sight glass; lit glass glows
    for lit in (False, True):
        c, d = new(c4(COPPER[2]))
        d.rectangle((0, 0, 15, 15), outline=c4(COPPER[0]))
        d.line((1, 1, 14, 1), fill=c4(COPPER[3]))
        d.rectangle((4, 4, 11, 11), fill=c4(IRON[1]), outline=c4(CHAR[0]))
        d.ellipse((5, 5, 10, 10), fill=c4((255, 170, 60) if lit else CHAR[1]), outline=c4(IRON[3]))
        if lit:
            d.ellipse((7, 7, 8, 8), fill=c4((255, 240, 180)))
        rivets(d, [(1, 3), (13, 3), (1, 12), (13, 12)], COPPER)
        noise(c, 3, 304)
        save(c, 'gas_combustor_front' + ('_lit' if lit else ''))
        out.append(c)
    cs, d = new(c4(COPPER[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(COPPER[0]))
    for x in (4, 11):
        d.line((x, 0, x, 15), fill=c4(IRON[1]))
    d.line((0, 8, 15, 8), fill=c4(COPPER[3]))
    noise(cs, 3, 305)
    save(cs, 'gas_combustor_side')
    out.append(cs)
    # air intake: round grille with spokes on copper
    ai, d = new(c4(COPPER[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(COPPER[0]))
    d.ellipse((1, 1, 14, 14), fill=c4(CHAR[0]), outline=c4(IRON[2]))
    for a in range(0, 360, 45):
        r = math.radians(a)
        d.line((7.5, 7.5, 7.5 + 6 * math.cos(r), 7.5 + 6 * math.sin(r)), fill=c4(IRON[2]))
    d.ellipse((6, 6, 9, 9), fill=c4(BRASS[2]))
    save(ai, 'air_intake_grille')
    out.append(ai)
    # gas nozzle: brass cone
    nz, d = new(c4(BRASS[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
    for x in range(1, 15, 3):
        d.line((x, 1, x, 14), fill=c4(BRASS[3]))
    noise(nz, 4, 306)
    save(nz, 'gas_nozzle')
    nt, d = new(c4(BRASS[1]))
    d.ellipse((2, 2, 13, 13), fill=c4(CHAR[0]), outline=c4(BRASS[3]))
    save(nt, 'gas_nozzle_top')
    out += [nz, nt]
    # hose port: iron plate with a brass coupling ring
    hp, d = new(c4(IRON[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.ellipse((3, 3, 12, 12), fill=c4(BRASS[2]), outline=c4(BRASS[0]))
    d.ellipse((5, 5, 10, 10), fill=c4(RUBBER[0]))
    rivets(d, [(1, 1), (13, 1), (1, 13), (13, 13)])
    save(hp, 'hose_port_face')
    out.append(hp)
    # gas crafter: iron casing, a pressure head with a gauge, "kettle" vents
    gcs, d = new(c4(IRON[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.rectangle((2, 2, 13, 6), fill=c4(IRON[1]), outline=c4(CHAR[1]))
    d.ellipse((6, 2, 10, 6), fill=c4((236, 232, 220)), outline=c4(BRASS[0]))
    px(d, 8, 3, (180, 30, 30))
    for x in range(3, 13, 3):
        d.line((x, 9, x, 13), fill=c4(CHAR[0]))
    d.line((0, 15, 15, 15), fill=c4(COPPER[1]))
    noise(gcs, 3, 307)
    save(gcs, 'gas_crafter_side')
    gcb, d = new(c4(IRON[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    for x in range(2, 15, 3):
        for y in range(2, 15, 3):
            px(d, x, y, CHAR[0])
    save(gcb, 'gas_crafter_bottom')
    out += [gcs, gcb]
    # extendon hose item: a coil of dark rubber hose with brass ends
    hi = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    d.ellipse((1, 2, 14, 14), outline=c4(RUBBER[2]), width=2)
    d.ellipse((4, 5, 11, 11), outline=c4(RUBBER[3]), width=2)
    d.rectangle((12, 1, 15, 4), fill=c4(BRASS[2]), outline=c4(BRASS[0]))
    d.rectangle((6, 7, 9, 9), fill=c4(BRASS[2]))
    ga.save_png(hi, 'item/extendon_hose')
    out.append(hi)
    return out


# ================================================================== models
def models():
    dtx = {'particle': T('duct_side'), 'side': T('duct_side'), 'end': T('duct_end')}
    # smart duct (along y): duct + brass collar
    tx = dict(dtx, collar=T('smart_duct_collar'))
    model('smart_duct', {'textures': tx, 'elements': [tube('y'), el([3, 4, 3], [13, 12, 13], f6(n='#collar', s='#collar', e='#collar', w='#collar', u='#side', d='#side'))]})
    blockstate('smart_duct', {'variants': {'axis=' + a: dict({'model': 'create:clockwork/smart_duct'}, **AXIS_ROT[a]) for a in 'xyz'}})
    item_model('smart_duct', {'parent': 'create:block/clockwork/smart_duct'})
    # gas heater
    for lvl in range(4):
        tx = {'particle': T('gas_heater_side'), 'side': T('gas_heater_side'), 'top': T('gas_heater_top_%d' % lvl), 'bottom': T('duct_end')}
        model('gas_heater_%d' % lvl, {'textures': tx, 'elements': [el([0, 0, 0], [16, 16, 16], f6(n='#side', s='#side', e='#side', w='#side', u='#top', d='#bottom'))]})
    blockstate('gas_heater', {'variants': {'heat=%d' % l: {'model': 'create:clockwork/gas_heater_%d' % l} for l in range(4)}})
    item_model('gas_heater', {'parent': 'create:block/clockwork/gas_heater_2'})
    # gas thruster (drawn facing north: mouth at z=0, feed stub at the back)
    tx = {'particle': T('gas_thruster_bell'), 'bell': T('gas_thruster_bell'), 'mouth': T('gas_thruster_mouth'), 'side': T('duct_side'), 'end': T('duct_end'),
          'brass': gc.T('brass_cap')}
    els = [el([1, 1, 0], [15, 15, 6], f6(n='#mouth', s='#bell', e='#bell', w='#bell', u='#bell', d='#bell')),
           el([2.5, 2.5, 6], [13.5, 13.5, 10], f6(all_='#bell', n='#bell')),
           el([4, 4, 10], [12, 12, 13], f6(all_='#brass')),
           el([4.5, 4.5, 13], [11.5, 11.5, 16], f6(n='#side', e='#side', w='#side', u='#side', d='#side', s='#end'))]
    model('gas_thruster', {'textures': tx, 'elements': els})
    blockstate('gas_thruster', gc.dir_states('create:clockwork/gas_thruster'))
    item_model('gas_thruster', {'parent': 'create:block/clockwork/gas_thruster'})
    # gas combustor (drawn facing north = exhaust side)
    for lit in ('false', 'true'):
        tx = {'particle': T('gas_combustor_side'), 'front': T('gas_combustor_front' + ('_lit' if lit == 'true' else '')), 'side': T('gas_combustor_side'),
              'end': T('duct_end')}
        model('gas_combustor_' + lit, {'textures': tx, 'elements': [el([1, 0, 1], [15, 15, 15], f6(n='#front', s='#end', e='#side', w='#side', u='#side', d='#side')),
                                                                   el([4, 4, 0], [12, 12, 1], f6(all_='#end'))]})
    blockstate('gas_combustor', {'variants': {'facing=%s,lit=%s' % (f, l): dict({'model': 'create:clockwork/gas_combustor_' + l}, **r)
                                              for f, r in ga.DIR4.items() for l in ('false', 'true')}})
    item_model('gas_combustor', {'parent': 'create:block/clockwork/gas_combustor_true'})
    # air intake (drawn facing up like the exhaust)
    tx = dict(dtx, grille=T('air_intake_grille'), body=gc.T('brass_cap'))
    model('air_intake', {'textures': tx, 'elements': [el([1, 8, 1], [15, 16, 15], f6(n='#side', s='#side', e='#side', w='#side', u='#grille', d='#side')),
                                                      el([4, 0, 4], [12, 8, 12], f6(n='#side', s='#side', e='#side', w='#side', d='#end'))]})
    blockstate('air_intake', {'variants': {'facing=' + f: dict({'model': 'create:clockwork/air_intake'}, **r) for f, r in ROT6_UP.items()}})
    item_model('air_intake', {'parent': 'create:block/clockwork/air_intake'})
    # gas nozzle: duct stub + brass cone pointing up
    tx = dict(dtx, cone=T('gas_nozzle'), top=T('gas_nozzle_top'))
    model('gas_nozzle', {'textures': tx, 'elements': [el([2, 0, 2], [14, 5, 14], f6(all_='#side', d='#end')),
                                                      el([4, 5, 4], [12, 11, 12], f6(n='#cone', s='#cone', e='#cone', w='#cone', u='#top')),
                                                      el([6, 11, 6], [10, 15, 10], f6(n='#cone', s='#cone', e='#cone', w='#cone', u='#top'))]})
    blockstate('gas_nozzle', {'variants': {'normal': {'model': 'create:clockwork/gas_nozzle'}}})
    item_model('gas_nozzle', {'parent': 'create:block/clockwork/gas_nozzle'})
    # hose port (drawn facing up): duct body + coupling face
    tx = dict(dtx, face=T('hose_port_face'), brass=gc.T('brass_cap'))
    model('hose_port', {'textures': tx, 'elements': [el([2, 0, 2], [14, 10, 14], f6(all_='#side', d='#end', u='#face')),
                                                     el([5, 10, 5], [11, 13, 11], f6(all_='#brass', u='#face'))]})
    blockstate('hose_port', {'variants': {'facing=' + f: dict({'model': 'create:clockwork/hose_port'}, **r) for f, r in ROT6_UP.items()}})
    item_model('hose_port', {'parent': 'create:block/clockwork/hose_port'})
    # gas crafter
    tx = {'particle': T('gas_crafter_side'), 'side': T('gas_crafter_side'), 'top': T('duct_end'), 'bottom': T('gas_crafter_bottom')}
    model('gas_crafter', {'textures': tx, 'elements': [el([0, 2, 0], [16, 16, 16], f6(n='#side', s='#side', e='#side', w='#side', u='#top', d='#bottom')),
                                                       el([3, 0, 3], [13, 2, 13], f6(all_='#bottom'))]})
    blockstate('gas_crafter', {'variants': {'normal': {'model': 'create:clockwork/gas_crafter'}}})
    item_model('gas_crafter', {'parent': 'create:block/clockwork/gas_crafter'})
    item_model('extendon_hose', {'parent': 'item/generated', 'textures': {'layer0': 'create:item/extendon_hose'}})


# ================================================================== recipes (Clockwork's, on this port's items)
def recipes():
    ING = lambda i: it('create:ingredient', i)
    D = it('create:duct')
    IRONB = it('create:industrial_iron_block')
    # Clockwork: smart duct = duct + brass + an electron tube (filter circuit)
    shaped('smart_duct', ['T', 'D', 'B'], {'T': ING(10), 'D': D, 'B': ING(23)}, 'smart_duct')
    shaped('gas_heater', ['DBD', ' C '], {'D': D, 'B': it('create:blaze_burner', 0), 'C': IRONB}, 'gas_heater')
    # Clockwork's mechanical-crafting thruster on a 3x3
    shaped('gas_thruster', ['DBS', 'CPS', 'DBS'], {'D': D, 'B': it('minecraft:iron_bars'), 'S': ING(24), 'C': IRONB, 'P': ING(7)}, 'gas_thruster')
    shaped('gas_combustor', ['ICI', 'PB ', 'ICI'], {'I': ING(24), 'C': IRONB, 'P': D, 'B': it('create:coal_burner')}, 'gas_combustor')
    shaped('air_intake', [' I ', 'CDC', ' I '], {'I': it('minecraft:iron_bars'), 'C': ING(22), 'D': D}, 'air_intake')
    shaped('gas_nozzle', ['P P', 'SCS', ' D '], {'P': ING(24), 'C': IRONB, 'D': D, 'S': it('create:shaft')}, 'gas_nozzle')
    # 1.12 has no dried kelp: leather is the rubber
    shaped('hose_port', [' K ', 'NPN', 'DC '], {'P': ING(24), 'N': ING(20), 'K': it('minecraft:leather'), 'C': IRONB, 'D': D}, 'hose_port')
    shaped('gas_crafter', [' T ', 'DCD', 'KPK'], {'P': ING(7), 'T': ING(10), 'K': it('minecraft:leather'), 'C': IRONB, 'D': D}, 'gas_crafter')
    # Clockwork makes the hose by sequenced assembly / the gas crafter's 50-bar pressure mold (that works here too);
    # a plain crafting fallback so the first hose does not need 50 bar
    shaped('extendon_hose', [' L ', 'LDL', ' S '], {'L': it('minecraft:leather'), 'D': D, 'S': ING(24)}, 'extendon_hose', 2)


LANG_LINES = [
    'tile.create.smart_duct.name=Smart Duct',
    'tile.create.gas_heater.name=Gas Heater',
    'tile.create.gas_thruster.name=Gas Thruster',
    'tile.create.gas_combustor.name=Gas Combustor',
    'tile.create.air_intake.name=Air Intake',
    'tile.create.gas_nozzle.name=Gas Nozzle',
    'tile.create.hose_port.name=Hose Port',
    'tile.create.gas_crafter.name=Gas Crafter',
    'item.create.extendon_hose.name=Extendon Hose',
    'create.clockwork.duct_sealed=Leak sealed.',
    'create.clockwork.smart_duct=Smart Duct: lets through %s, %s (right-click: gas, wrench: direction)',
    'create.clockwork.gas_thruster=Gas Thruster: %s kN, exhaust %s m/s, %s kg/s',
    'create.clockwork.combustor=Gas Combustor: throttle %s%% (redstone), %s K - click to spark',
    'create.clockwork.gas_nozzle=Gas Nozzle: balloon %s blocks, pocket %s, lift %s kN (redstone vents it)',
    'create.clockwork.hose_port_free=This port has no hose. Click it, then another port, with an Extendon Hose.',
    'create.clockwork.hose_port_off=Hose taken off.',
    'create.clockwork.hose_port_taken=That port already has a hose (or is gone).',
    'create.clockwork.hose_first=Hose end set - now click the other Hose Port.',
    'create.clockwork.hose_too_far=Too far for a hose: %s blocks (at most %s).',
    'create.clockwork.hose_joined=Hose joined (%s blocks).',
    'create.clockwork.gas_crafter=Gas Crafter: %s, %s%%',
]


def lang():
    marker = '# Create: Clockwork group, phase 3 gas'
    lines = ['', marker + ' (filters, heater, thruster, combustor, intake, nozzle, hose ports, crafter; our own text)'] + LANG_LINES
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
    imgs = tex()
    models()
    recipes()
    lang()
    out = Image.new('RGBA', (len(imgs) * 72 + 8, 80), (30, 30, 34, 255))
    for i, im in enumerate(imgs):
        out.paste(im.resize((64, 64), Image.NEAREST), (8 + i * 72, 8))
    out.save(os.path.expanduser('~/mc-mods/research/clockwork3-textures.png'))


if __name__ == '__main__':
    main()
