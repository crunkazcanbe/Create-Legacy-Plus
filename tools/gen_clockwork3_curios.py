#!/usr/bin/env python3
"""Create: Clockwork group, phase 3 (curiosities + small physicalities + hand tools): textures, models, blockstates,
item models, recipes, lang. Clockwork's code is Apache-2.0; its ART is All Rights Reserved, so everything here is
drawn with PIL in this port's palette and modelled from scratch, only made to read like Clockwork's blocks (a brass
altimeter with a balloon dial, andesite sensor boxes with a lens / plunger / gimbal / spiral eye, a brass gyro frame
with a spinning rotor, a copper reaction wheel, red/blue-poled magnets, a copper-coil electromagnet, a black rubber
grip pad, a paper-wrapped sugar rocket, an iron-and-copper extendon ram, a cream clock dial on a dark wood plate).

Run from the repo root:  python3 tools/gen_clockwork3_curios.py   (after gen_clockwork.py / gen_clockwork2.py)
"""
import math
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_aeronautics as ga  # noqa: E402
import gen_clockwork as gc    # noqa: E402

c4, new, noise, el = ga.c4, ga.new, ga.noise, ga.el
IRON, COPPER, BRASS, ANDESITE = ga.IRON, ga.COPPER, ga.BRASS, ga.ANDESITE
CHAR, DARKWOOD, LILAC, CRIMSON = gc.CHAR, gc.DARKWOOD, gc.LILAC, gc.CRIMSON
T, save, model, item_model, blockstate, recipe, f6, DIR6 = gc.T, gc.save, gc.model, gc.item_model, gc.blockstate, gc.recipe, gc.f6, gc.DIR6
it, ore, shaped = gc.it, gc.ore, gc.shaped
RED = [(70, 10, 10), (140, 20, 20), (210, 44, 36), (250, 120, 96)]
BLUE = [(14, 26, 70), (30, 60, 150), (70, 120, 220), (150, 190, 250)]
CREAM = [(170, 156, 128), (206, 194, 166), (232, 222, 198), (246, 240, 224)]
RUBBER = [(18, 18, 20), (30, 30, 34), (44, 44, 50), (62, 62, 70)]
PURPLE = [(48, 20, 70), (96, 44, 140), (150, 90, 200), (210, 170, 240)]


def px(d, x, y, c):
    d.point((x, y), fill=c4(c))


def rivets(d, pts, pal=IRON):
    for x, y in pts:
        px(d, x, y, pal[4])


def casing(pal, seed):
    img, d = new(c4(pal[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(pal[0]))
    d.line((1, 1, 14, 1), fill=c4(pal[3])); d.line((1, 1, 1, 14), fill=c4(pal[3]))
    d.line((14, 2, 14, 14), fill=c4(pal[1])); d.line((2, 14, 14, 14), fill=c4(pal[1]))
    noise(img, 3, seed)
    return img, d


# ================================================================== textures
def textures():
    out = []
    # ---- sensor box: andesite casing with brass corners; back = redstone output port
    side, d = casing(ANDESITE, 301)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        d.rectangle((x, y, x + 1, y + 1), fill=c4(BRASS[2]))
    out.append(save(side, 'sensor_side'))
    back, d = casing(ANDESITE, 302)
    d.rectangle((5, 5, 10, 10), fill=c4(CHAR[0]), outline=c4(BRASS[1]))
    d.rectangle((7, 7, 8, 8), fill=c4(RED[2]))
    out.append(save(back, 'sensor_back'))
    fronts = {
        'distance_sensor_front': lambda d: (d.ellipse((3, 3, 12, 12), fill=c4(BRASS[1])), d.ellipse((4, 4, 11, 11), fill=c4((40, 90, 120))),
                                            d.ellipse((5, 5, 9, 9), fill=c4((90, 170, 210))), px(d, 6, 6, (230, 250, 255))),
        'impact_sensor_front': lambda d: (d.rectangle((3, 3, 12, 12), fill=c4(IRON[1]), outline=c4(IRON[0])),
                                          d.rectangle((5, 5, 10, 10), fill=c4(RED[2]), outline=c4(RED[0])), d.line((6, 6, 9, 6), fill=c4(RED[3]))),
        'gyroscopic_sensor_front': lambda d: (d.ellipse((2, 2, 13, 13), outline=c4(BRASS[3])), d.ellipse((4, 5, 11, 10), outline=c4(LILAC[1])),
                                              d.line((7, 2, 7, 13), fill=c4(BRASS[1])), d.rectangle((6, 6, 9, 9), fill=c4(LILAC[2]))),
        'dizzitron_front': lambda d: (d.rectangle((2, 4, 13, 11), fill=c4(BRASS[1]), outline=c4(BRASS[0])),
                                      d.ellipse((3, 5, 7, 10), fill=c4((236, 232, 220))), d.ellipse((8, 5, 12, 10), fill=c4((236, 232, 220))),
                                      d.rectangle((5, 7, 6, 8), fill=c4(PURPLE[1])), d.rectangle((9, 6, 10, 7), fill=c4(PURPLE[1]))),
    }
    for i, (name, draw) in enumerate(fronts.items()):
        img, d = casing(ANDESITE, 303 + i)
        draw(d)
        out.append(save(img, name))
    # ---- altimeter: brass box, top dial with a little balloon + needle
    s, d = casing(BRASS, 311)
    d.rectangle((3, 4, 12, 11), fill=c4(DARKWOOD[2]), outline=c4(BRASS[0]))
    d.line((4, 7, 11, 7), fill=c4(DARKWOOD[4]))
    out.append(save(s, 'alt_meter_side'))
    t, d = casing(BRASS, 312)
    d.ellipse((2, 2, 13, 13), fill=c4(CREAM[2]), outline=c4(BRASS[0]))
    for a in range(0, 360, 45):
        r = math.radians(a)
        px(d, round(7.5 + 5 * math.cos(r)), round(7.5 + 5 * math.sin(r)), CHAR[1])
    d.ellipse((6, 4, 9, 7), fill=c4(RED[2]))                                            # balloon
    d.line((7, 7, 7, 10), fill=c4(CHAR[2]))
    d.line((8, 8, 11, 5), fill=c4(RED[1]))                                               # needle
    out.append(save(t, 'alt_meter_top'))
    # ---- redstone resistor casing (encased shaft): andesite frame, a red resistor band window
    r, d = casing(ANDESITE, 321)
    d.rectangle((3, 3, 12, 12), fill=c4(CHAR[0]), outline=c4(BRASS[1]))
    for i, c in enumerate((BRASS[2], RED[2], RED[1], BRASS[2])):
        d.line((4 + i * 2, 4, 4 + i * 2, 11), fill=c4(c))
    out.append(save(r, 'redstone_resistor'))
    # ---- clock: cream dial with hour ticks on a dark-wood plate
    face, d = new(c4(DARKWOOD[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(DARKWOOD[0]))
    d.ellipse((1, 1, 14, 14), fill=c4(CREAM[2]), outline=c4(BRASS[1]))
    for h in range(12):
        a = math.radians(h * 30)
        px(d, round(7.5 + 5.6 * math.sin(a)), round(7.5 - 5.6 * math.cos(a)), CHAR[1] if h % 3 else BRASS[0])
    px(d, 7, 7, BRASS[1]); px(d, 8, 8, BRASS[1])
    out.append(save(face, 'clock_face'))
    wood, d = new(c4(DARKWOOD[2]))
    for y in (3, 8, 13):
        d.line((0, y, 15, y), fill=c4(DARKWOOD[1]))
    noise(wood, 4, 331)
    out.append(save(wood, 'clock_wood'))
    # ---- gyro: brass frame, the rotor (spun by the renderer) copper with a lilac hub
    g, d = casing(BRASS, 341)
    d.rectangle((4, 4, 11, 11), fill=c4(CHAR[1]))
    rivets(d, [(2, 2), (13, 2), (2, 13), (13, 13)], BRASS)
    out.append(save(g, 'gyro_frame'))
    core, d = new(c4(COPPER[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(COPPER[0]))
    for i in range(0, 16, 4):
        d.line((i, 1, i, 14), fill=c4(COPPER[3]))
    d.rectangle((6, 6, 9, 9), fill=c4(LILAC[2]), outline=c4(LILAC[0]))
    out.append(save(core, 'gyro_core'))
    # ---- reaction wheel: copper rim, iron spokes
    w, d = new(c4(IRON[2]))
    d.ellipse((0, 0, 15, 15), fill=c4(COPPER[2]), outline=c4(COPPER[0]))
    d.ellipse((3, 3, 12, 12), fill=c4(IRON[1]))
    d.line((3, 7, 12, 7), fill=c4(IRON[3])); d.line((7, 3, 7, 12), fill=c4(IRON[3]))
    d.rectangle((6, 6, 9, 9), fill=c4(BRASS[2]))
    out.append(save(w, 'reaction_wheel'))
    rim, d = new(c4(COPPER[2]))
    for x in range(0, 16, 3):
        d.line((x, 0, x, 15), fill=c4(COPPER[1]))
    out.append(save(rim, 'reaction_wheel_rim'))
    # ---- magnets: iron body, red north pole on top, blue south pole below
    for name, pal in (('magnet_north', RED), ('magnet_south', BLUE)):
        m, d = casing(IRON, 351 + len(name))
        d.ellipse((2, 2, 13, 13), fill=c4(pal[1]), outline=c4(pal[0]))
        d.ellipse((5, 5, 10, 10), fill=c4(pal[2]))
        out.append(save(m, name))
    ms, d = casing(IRON, 355)
    d.rectangle((1, 0, 14, 5), fill=c4(RED[1])); d.rectangle((1, 10, 14, 15), fill=c4(BLUE[1]))
    d.line((1, 7, 14, 7), fill=c4(IRON[3]))
    out.append(save(ms, 'magnet_side'))
    es, d = new(c4(COPPER[1]))                                   # electromagnet: copper coil windings
    for y in range(0, 16, 2):
        d.line((0, y, 15, y), fill=c4(COPPER[3]))
    d.rectangle((0, 0, 15, 1), fill=c4(IRON[1])); d.rectangle((0, 14, 15, 15), fill=c4(IRON[1]))
    out.append(save(es, 'electromagnet_side'))
    ee, d = casing(IRON, 356)
    d.ellipse((3, 3, 12, 12), fill=c4(COPPER[2]), outline=c4(COPPER[0]))
    d.rectangle((6, 6, 9, 9), fill=c4(IRON[3]))
    out.append(save(ee, 'electromagnet_end'))
    # ---- grip pad: black rubber tread on an andesite back
    gp, d = new(c4(RUBBER[1]))
    for y in range(1, 16, 3):
        for x in range((y // 3) % 2 * 2, 16, 4):
            d.rectangle((x, y, x + 1, y + 1), fill=c4(RUBBER[3]))
    noise(gp, 3, 361)
    out.append(save(gp, 'grip_pad_face'))
    gs, d = new(c4(RUBBER[0]))
    d.rectangle((0, 8, 15, 15), fill=c4(ANDESITE[2]))
    d.line((0, 8, 15, 8), fill=c4(ANDESITE[4]))
    out.append(save(gs, 'grip_pad_side'))
    # ---- sugar rocket: paper wrap with a red stripe, a cone cap and a char nozzle
    sr, d = new(c4(CREAM[3]))
    for x in (0, 5, 10, 15):
        d.line((x, 0, x, 15), fill=c4(CREAM[1]))
    d.rectangle((0, 6, 15, 9), fill=c4(RED[2])); d.line((0, 6, 15, 6), fill=c4(RED[3]))
    out.append(save(sr, 'sugar_rocket_side'))
    st, d = new(c4(CREAM[2]))
    d.line((0, 0, 15, 15), fill=c4(CREAM[0])); d.line((15, 0, 0, 15), fill=c4(CREAM[0]))
    d.rectangle((6, 6, 9, 9), fill=c4(RED[2]))
    out.append(save(st, 'sugar_rocket_top'))
    sb, d = new(c4(CREAM[2]))
    d.ellipse((2, 2, 13, 13), fill=c4(CHAR[1]), outline=c4(CREAM[0]))
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[0]))
    out.append(save(sb, 'sugar_rocket_bottom'))
    # ---- extendon: riveted iron cylinder with copper bands, a brass rod face
    ex, d = casing(IRON, 371)
    d.rectangle((0, 3, 15, 4), fill=c4(COPPER[2])); d.rectangle((0, 11, 15, 12), fill=c4(COPPER[2]))
    rivets(d, [(3, 7), (8, 7), (12, 7)])
    out.append(save(ex, 'extendon_side'))
    ef, d = casing(IRON, 372)
    d.ellipse((3, 3, 12, 12), fill=c4(BRASS[2]), outline=c4(BRASS[0]))
    d.ellipse((6, 6, 9, 9), fill=c4(BRASS[4]))
    out.append(save(ef, 'extendon_front'))
    eb, d = casing(IRON, 373)
    d.rectangle((4, 4, 11, 11), fill=c4(CHAR[0]), outline=c4(IRON[1]))
    out.append(save(eb, 'extendon_back'))
    # ---- items
    sd, d = new()
    d.line((2, 13, 5, 10), fill=c4(CRIMSON[2]), width=2)                     # handle
    d.line((6, 9, 12, 3), fill=c4(IRON[3]))
    d.line((7, 9, 12, 4), fill=c4(IRON[1]))
    px(d, 13, 2, IRON[4])
    ga.save_png(sd, 'item/screwdriver')
    out.append(sd)
    for name, bit in (('handheld_drill', 'drill'), ('handheld_saw', 'saw')):
        img, d = new()
        d.rectangle((2, 7, 9, 11), fill=c4(BRASS[2]), outline=c4(BRASS[0]))  # brass body
        d.line((3, 8, 8, 8), fill=c4(BRASS[4]))
        d.line((4, 12, 3, 15), fill=c4(DARKWOOD[2]), width=2)                # grip
        d.rectangle((5, 5, 7, 6), fill=c4(COPPER[2]))                        # air fitting
        if bit == 'drill':
            d.polygon([(10, 7), (15, 9), (10, 11)], fill=c4(IRON[3]), outline=c4(IRON[0]))
            d.line((11, 8, 13, 9), fill=c4(IRON[1]))
        else:
            d.ellipse((9, 4, 15, 14), fill=c4(IRON[3]), outline=c4(IRON[0]))
            for a in range(0, 360, 45):
                r = math.radians(a)
                px(d, round(12 + 3.4 * math.cos(r)), round(9 + 5 * math.sin(r)), IRON[4])
            px(d, 12, 9, BRASS[1])
        ga.save_png(img, 'item/' + name)
        out.append(img)
    return out


# ================================================================== models
def all_same(model_name):
    return {'variants': {'facing=' + f: {'model': model_name} for f in DIR6}}


def gen_models():
    mn = lambda n: 'create:clockwork/' + n
    # ---- sensors (drawn facing north: lens / plunger / eye at z = 0, output port on the south face)
    for name in ('distance_sensor', 'impact_sensor', 'gyroscopic_sensor', 'dizzitron'):
        tx = {'particle': T('sensor_side'), 'side': T('sensor_side'), 'back': T('sensor_back'), 'front': T(name + '_front')}
        els = [el([1, 1, 1], [15, 15, 16], f6(n='#front', s='#back', e='#side', w='#side', u='#side', d='#side')),
               el([4, 4, 0], [12, 12, 1], f6(n='#front', e='#side', w='#side', u='#side', d='#side'))]
        model(name, {'textures': tx, 'elements': els})
        blockstate(name, gc.dir_states(mn(name)))
        item_model(name, {'parent': 'create:block/clockwork/' + name})
    tx = {'particle': T('alt_meter_side'), 'side': T('alt_meter_side'), 'top': T('alt_meter_top'), 'bottom': T('sensor_side')}
    model('alt_meter', {'textures': tx, 'elements': [el([2, 0, 2], [14, 12, 14], f6(n='#side', s='#side', e='#side', w='#side', u='#top', d='#bottom')),
                                                     el([3, 12, 3], [13, 14, 13], f6(n='#side', s='#side', e='#side', w='#side', u='#top'))]})
    blockstate('alt_meter', all_same(mn('alt_meter')))
    item_model('alt_meter', {'parent': 'create:block/clockwork/alt_meter'})
    # ---- redstone resistor: Create's encased shaft with our casing
    for a in 'xyz':
        model('redstone_resistor_' + a, {'parent': 'create:block/encased_shaft_' + a,
                                         'textures': {'casing': T('redstone_resistor'), 'particle': T('redstone_resistor')}})
    blockstate('redstone_resistor', {'variants': {'axis=' + a: {'model': mn('redstone_resistor_' + a)} for a in 'xyz'}})
    item_model('redstone_resistor', {'parent': 'create:block/clockwork/redstone_resistor_y'})
    # ---- clock: a plate on the wall behind it, dial facing north
    tx = {'particle': T('clock_wood'), 'face': T('clock_face'), 'wood': T('clock_wood')}
    model('clock', {'textures': tx, 'elements': [el([0, 0, 13], [16, 16, 16], f6(n='#face', s='#wood', e='#wood', w='#wood', u='#wood', d='#wood')),
                                                 el([7, 7, 12.5], [9, 9, 13], f6(all_='#wood'))]})
    blockstate('clock', {'variants': {'facing=' + f: dict({'model': mn('clock')}, **DIR6[f]) for f in ('north', 'east', 'south', 'west')}})
    item_model('clock', {'parent': 'create:block/clockwork/clock'})
    # ---- gyro: frame (base plate, 4 posts, top ring); the rotor is a render part spun by the renderer
    tx = {'particle': T('gyro_frame'), 'frame': T('gyro_frame'), 'core': T('gyro_core')}
    frame = [el([1, 0, 1], [15, 2, 15], f6(all_='#frame'))]
    for x, z in ((1, 1), (13, 1), (1, 13), (13, 13)):
        frame.append(el([x, 2, z], [x + 2, 12, z + 2], f6(all_='#frame')))
    frame += [el([1, 12, 1], [15, 14, 3], f6(all_='#frame')), el([1, 12, 13], [15, 14, 15], f6(all_='#frame')),
              el([1, 12, 3], [3, 14, 13], f6(all_='#frame')), el([13, 12, 3], [15, 14, 13], f6(all_='#frame'))]
    core = [el([3, 6, 3], [13, 9, 13], f6(all_='#core')), el([6, 3, 6], [10, 12, 10], f6(all_='#core'))]
    model('gyro', {'textures': tx, 'elements': frame})
    model('gyro_core', {'textures': tx, 'elements': core})
    blockstate('gyro', {'variants': {'normal': {'model': mn('gyro')}}})
    blockstate('gyro_core', all_same(mn('gyro_core')))
    item_model('gyro', {'parent': 'block/block', 'textures': tx, 'elements': frame + core, 'display': gc.ITEM_DISPLAY_FLAT})
    # ---- reaction wheel: the block shows nothing fixed; the disc (drawn along z) is a render part
    tx = {'particle': T('reaction_wheel'), 'face': T('reaction_wheel'), 'rim': T('reaction_wheel_rim')}
    disc = [el([0, 3, 5], [16, 13, 11], f6(n='#face', s='#face', all_='#rim')), el([3, 0, 5], [13, 16, 11], f6(n='#face', s='#face', all_='#rim'))]
    model('reaction_wheel', {'textures': {'particle': T('reaction_wheel')}, 'elements': []})
    model('reaction_wheel_disc', {'textures': tx, 'elements': disc})
    blockstate('reaction_wheel', {'variants': {'axis=' + a: {'model': mn('reaction_wheel')} for a in 'xyz'}})
    blockstate('reaction_wheel_disc', gc.dir_states(mn('reaction_wheel_disc')))
    item_model('reaction_wheel', {'parent': 'block/block', 'textures': tx, 'elements': disc, 'display': gc.ITEM_DISPLAY_FLAT})
    # ---- magnets (full cubes, no facing: the Aeronautics magnet block they reuse has none)
    for name, side, top, bottom in (('magnet', 'magnet_side', 'magnet_north', 'magnet_south'),
                                    ('electromagnet', 'electromagnet_side', 'electromagnet_end', 'electromagnet_end')):
        tx = {'particle': T(side), 'side': T(side), 'top': T(top), 'bottom': T(bottom)}
        model(name, {'textures': tx, 'elements': [el([0, 0, 0], [16, 16, 16], f6(n='#side', s='#side', e='#side', w='#side', u='#top', d='#bottom'))]})
        blockstate(name, {'variants': {'normal': {'model': mn(name)}}})
        item_model(name, {'parent': 'create:block/clockwork/' + name})
    # ---- grip pad: half slab, rubber face north (the pad face), drawn in the south half
    tx = {'particle': T('grip_pad_face'), 'face': T('grip_pad_face'), 'side': T('grip_pad_side'), 'back': T('sensor_side')}
    model('grip_pad', {'textures': tx, 'elements': [el([0, 0, 8], [16, 16, 16], f6(n='#face', s='#back', e='#side', w='#side', u='#side', d='#side'))]})
    blockstate('grip_pad', gc.dir_states(mn('grip_pad')))
    item_model('grip_pad', {'parent': 'create:block/clockwork/grip_pad'})
    # ---- sugar rocket: cap toward the facing (north), nozzle behind
    tx = {'particle': T('sugar_rocket_side'), 'side': T('sugar_rocket_side'), 'top': T('sugar_rocket_top'), 'bottom': T('sugar_rocket_bottom')}
    model('sugar_rocket', {'textures': tx, 'elements': [el([2, 2, 1], [14, 14, 16], f6(n='#top', s='#bottom', all_='#side')),
                                                        el([5, 5, 0], [11, 11, 1], f6(n='#top', all_='#side'))]})
    blockstate('sugar_rocket', gc.dir_states(mn('sugar_rocket')))
    item_model('sugar_rocket', {'parent': 'create:block/clockwork/sugar_rocket'})
    # ---- extendon: cylinder body, brass rod face at the front (north), duct port behind
    tx = {'particle': T('extendon_side'), 'side': T('extendon_side'), 'front': T('extendon_front'), 'back': T('extendon_back')}
    model('extendon', {'textures': tx, 'elements': [el([1, 1, 3], [15, 15, 16], f6(n='#front', s='#back', all_='#side')),
                                                    el([5, 5, 0], [11, 11, 3], f6(n='#front', all_='#side'))]})
    blockstate('extendon', gc.dir_states(mn('extendon')))
    item_model('extendon', {'parent': 'create:block/clockwork/extendon'})
    # ---- items
    for name in ('screwdriver', 'handheld_drill', 'handheld_saw'):
        item_model(name, {'parent': 'item/handheld', 'textures': {'layer0': 'create:item/' + name}})


# ================================================================== recipes (Clockwork's, on this port's items)
def gen_recipes():
    ING = lambda i: it('create:ingredient', i)
    IRON_SHEET, BRASS_SHEET, ANDESITE_ALLOY, PRECISION, BRASS_HAND = ING(24), ING(23), ING(15), ING(14), ING(9)
    OBS = it('create:content_observer')
    shapeless = lambda name, ings, result, count=1: recipe(name, {'type': 'forge:ore_shapeless', 'ingredients': ings,
                                                                    'result': dict({'item': 'create:' + result}, **({'count': count} if count > 1 else {}))})
    shaped('alt_meter', [' W ', 'RSR', ' B '], {'W': it('minecraft:wool', 0), 'R': ore('dustRedstone'), 'S': ore('string'), 'B': it('create:casing', 2)}, 'alt_meter')
    shapeless('distance_sensor', [OBS, it('create:goggles')], 'distance_sensor')
    shapeless('impact_sensor', [OBS, ore('ingotIron'), ore('string')], 'impact_sensor')
    shapeless('gyroscopic_sensor', [OBS, it('minecraft:compass')], 'gyroscopic_sensor')
    shapeless('dizzitron', [it('create:gyroscopic_sensor'), it('create:shaft')], 'dizzitron')
    shaped('redstone_resistor', ['SAS', ' R '], {'S': it('create:shaft'), 'A': it('create:adjustable_chain_gearshift'), 'R': ore('dustRedstone')}, 'redstone_resistor')
    shaped('clock', [' S ', 'SCS', ' P '], {'S': ore('stickWood'), 'C': it('minecraft:clock'), 'P': ore('plankWood')}, 'clock')
    # Clockwork: wanderlite matrix / flywheel / turntable; ours: a precision mechanism for the matrix
    shaped('gyro', ['M', 'F', 'T'], {'M': PRECISION, 'F': it('create:flywheel'), 'T': it('create:turntable')}, 'gyro')
    # Clockwork applies a flywheel to a railway casing; ours on the crafting grid
    shapeless('reaction_wheel', [it('create:flywheel'), it('create:casing', 3)], 'reaction_wheel')
    shaped('magnet', ['IRI', 'ILI', 'III'], {'I': ore('ingotIron'), 'R': ore('dustRedstone'), 'L': ore('gemLapis')}, 'magnet')
    shaped('electromagnet', ['CRC', 'RMR', 'CRC'], {'C': ore('ingotCopper'), 'R': ore('dustRedstone'), 'M': it('create:magnet')}, 'electromagnet')
    shaped('grip_pad', ['SSS', 'IRI'], {'S': ore('slimeball'), 'I': ANDESITE_ALLOY, 'R': ore('dustRedstone')}, 'grip_pad', 2)
    shaped('sugar_rocket', ['PSP', 'SGS', 'PSP'], {'P': it('minecraft:paper'), 'S': it('minecraft:sugar'), 'G': ore('gunpowder')}, 'sugar_rocket')
    shaped('extendon', [' S ', 'NPN', 'DC '], {'S': it('create:shaft'), 'N': ore('nuggetZinc'), 'P': IRON_SHEET, 'D': it('create:duct'),
                                               'C': it('create:industrial_iron_block')}, 'extendon')
    shaped('screwdriver', ['  N', ' N ', 'S  '], {'N': ore('nuggetZinc'), 'S': ore('stickWood')}, 'screwdriver')
    # Clockwork's are mechanical-crafting builds around a drill / saw; ours on the crafting grid
    shaped('handheld_drill', [' D ', 'BMB', ' H '], {'D': it('create:drill'), 'B': BRASS_SHEET, 'M': PRECISION, 'H': BRASS_HAND}, 'handheld_drill')
    shaped('handheld_saw', [' D ', 'BMB', ' H '], {'D': it('create:saw'), 'B': BRASS_SHEET, 'M': PRECISION, 'H': BRASS_HAND}, 'handheld_saw')


# ================================================================== lang
LANG_LINES = [
    'tile.create.alt_meter.name=Altimeter',
    'tile.create.distance_sensor.name=Distance Sensor',
    'tile.create.impact_sensor.name=Impact Sensor',
    'tile.create.gyroscopic_sensor.name=Gyroscopic Sensor',
    'tile.create.dizzitron.name=Dizzitron',
    'tile.create.redstone_resistor.name=Redstone Resistor',
    'tile.create.clock.name=Clock',
    'tile.create.gyro.name=Gyro',
    'tile.create.reaction_wheel.name=Reaction Wheel',
    'tile.create.magnet.name=Magnet',
    'tile.create.electromagnet.name=Electromagnet',
    'tile.create.grip_pad.name=Grip Pad',
    'tile.create.sugar_rocket.name=Sugar Rocket',
    'tile.create.extendon.name=Extendon',
    'item.create.screwdriver.name=Screwdriver',
    'item.create.screwdriver.tooltip=Right-click a sensor to change its setting (range, predictiveness, axis, sensitivity)',
    'item.create.handheld_drill.name=Handheld Drill',
    'item.create.handheld_saw.name=Handheld Saw',
    'create.clockwork.sensor.altitude=Altimeter: %s | %s, signal %s (right-click: height = here, sneak: direction, Screwdriver: sensitivity)',
    'create.clockwork.sensor.distance=Distance Sensor: %s | %s, signal %s (Screwdriver: range)',
    'create.clockwork.sensor.impact=Impact Sensor: %s | %s, signal %s (Screwdriver: predictiveness)',
    'create.clockwork.sensor.gyroscopic=Gyroscopic Sensor: %s | %s, signal %s (Screwdriver: reference axis)',
    'create.clockwork.sensor.motion=Dizzitron: %s | %s, signal %s',
    'create.clockwork.resistor_max_to_none=Redstone Resistor: full speed at no signal, stopped at 15',
    'create.clockwork.resistor_none_to_max=Redstone Resistor: stopped at no signal, full speed at 15',
    'create.clockwork.sugar_rocket=Sugar Rocket: power %s, burns %s s',
    'create.clockwork.extendon_picked=Extendon picked - now right-click the other Extendon',
    'create.clockwork.extendon_linked=Extendons linked, %s blocks apart',
    'create.clockwork.extendon_unlinked=Extendon unlinked',
    'create.clockwork.extendon_too_far=Too far apart (%s blocks)',
    'create.clockwork.extendon_status=Extendon: length %s, target %s blocks, %s bar here (sneak: unlink)',
]


def gen_lang():
    marker = '# Create: Clockwork group, phase 3 curiosities'
    lines = ['', marker + ' (small physicalities, hand tools; our own text)'] + LANG_LINES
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
    imgs = textures()
    gen_models()
    gen_recipes()
    gen_lang()
    out = Image.new('RGBA', (len(imgs) * 72 + 8, 80), (30, 30, 34, 255))
    for i, im in enumerate(imgs):
        out.paste(im.resize((64, 64), Image.NEAREST), (8 + i * 72, 8))
    out.save(os.path.expanduser('~/mc-mods/research/clockwork3-textures.png'))


if __name__ == '__main__':
    main()
