#!/usr/bin/env python3
"""Create: Clockwork group (nl.melonstudios.create.clockwork): textures, models, blockstates, item models, recipes, lang.
Port of Clockwork by the Valkyrien Skies team (code Apache-2.0). Their ART is All Rights Reserved: every texture here
is drawn with PIL in this port's palette, every model is our own geometry, made to read like Clockwork's blocks
(same silhouettes / colour families: wood + andesite flap bearing with a green-topped tilting plate, brass-and-gem
smart flap bearing, cream canvas wings with dark undersides and brass corner caps, dark-iron brass propeller bearing,
andesite blade controller with wooden blades and teal tips, brass gimbal cradle, iron-framed Sterling engine with
radiator ends, crimson-handled Wanderwand with a lilac crystal) - compared side by side in
~/mc-mods/research/clockwork-compare.png.

Run from the repo root:  python3 tools/gen_clockwork.py
"""
import json
import os
import random
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_aeronautics as ga  # noqa: E402  (palette + small helpers; its main() does not run on import)

ROOT = ga.ROOT
TEX = ga.TEX
MODELS = ga.MODELS
STATES = ga.STATES
RECIPES = os.path.join(ROOT, 'recipes', 'clockwork')
LANG = ga.LANG

c4, shade, new, noise, el, faces = ga.c4, ga.shade, ga.new, ga.noise, ga.el, ga.faces
ANDESITE, BRASS, WOOD, IRON, COPPER = ga.ANDESITE, ga.BRASS, ga.WOOD, ga.IRON, ga.COPPER
DARKWOOD = [(46, 30, 20), (66, 44, 28), (88, 60, 38), (112, 78, 50), (136, 98, 64)]
CANVAS = [(150, 138, 118), (196, 184, 160), (222, 212, 190), (236, 228, 210), (248, 244, 232)]
CHAR = [(22, 23, 26), (32, 34, 38), (44, 46, 52), (58, 61, 68), (76, 80, 88)]
MOSS = [(40, 84, 30), (62, 120, 40), (92, 160, 56), (128, 196, 78), (176, 226, 120)]
TEAL = [(28, 96, 86), (44, 136, 120), (64, 176, 156), (110, 210, 190)]
CRIMSON = [(70, 14, 18), (104, 22, 28), (140, 32, 38), (176, 52, 56)]
LILAC = [(120, 80, 170), (170, 130, 220), (214, 176, 246), (240, 220, 255)]
GEM_RED = [(90, 10, 14), (170, 24, 30), (230, 70, 70)]
GEM_BLUE = [(14, 30, 90), (34, 70, 180), (90, 140, 240)]

P = 'create:block/clockwork/'


def T(name):
    return P + name


def save(img, name):
    ga.save_png(img, 'block/clockwork/' + name)
    return img


def model(name, obj):
    if 'elements' in obj and 'parent' not in obj:
        obj = dict({'parent': 'block/block'}, **obj)
    ga.save_json(obj, os.path.join(MODELS, 'block', 'clockwork', name + '.json'))


def item_model(name, obj):
    ga.save_json(obj, os.path.join(MODELS, 'item', name + '.json'))


def blockstate(name, obj):
    ga.save_json(obj, os.path.join(STATES, name + '.json'))


def recipe(name, obj):
    ga.save_json(obj, os.path.join(RECIPES, name + '.json'))


# ================================================================== textures
def px(d, x, y, c):
    d.point((x, y), fill=c4(c))


def tex_andesite_frame(d, w=1):
    """andesite casing border like Create's andesite casing (light top-left, dark bottom-right)"""
    d.rectangle((0, 0, 15, 15), outline=c4(ANDESITE[0]))
    for i in range(1, w + 1):
        d.line((i, i, 15 - i, i), fill=c4(ANDESITE[3]))
        d.line((i, i, i, 15 - i), fill=c4(ANDESITE[3]))
        d.line((i, 15 - i, 15 - i, 15 - i), fill=c4(ANDESITE[1]))
        d.line((15 - i, i, 15 - i, 15 - i), fill=c4(ANDESITE[1]))


def planks_v(d, pal, x0, y0, x1, y1, seed):
    rnd = random.Random(seed)
    d.rectangle((x0, y0, x1, y1), fill=c4(pal[2]))
    for x in range(x0, x1 + 1):
        if (x - x0) % 4 == 3:
            d.line((x, y0, x, y1), fill=c4(pal[0]))
        elif (x - x0) % 4 == 0:
            d.line((x, y0, x, y1), fill=c4(pal[3]))
    for _ in range(10):
        x, y = rnd.randint(x0, x1), rnd.randint(y0, y1)
        px(d, x, y, pal[1] if rnd.random() < 0.6 else pal[4])


def tex_flap_bearing():
    """wood casing in an andesite frame with an andesite diamond-square emblem (Clockwork's andesite flap bearing look)"""
    side, d = new()
    planks_v(d, DARKWOOD, 0, 0, 15, 15, 11)
    tex_andesite_frame(d, 1)
    d.line((1, 3, 14, 3), fill=c4(ANDESITE[2]))                 # andesite bands like Clockwork's casing
    d.line((1, 12, 14, 12), fill=c4(ANDESITE[2]))
    # emblem: andesite square frame, darker centre
    d.rectangle((5, 5, 10, 10), fill=c4(ANDESITE[2]), outline=c4(ANDESITE[0]))
    d.line((6, 6, 9, 6), fill=c4(ANDESITE[4]))
    d.line((6, 6, 6, 9), fill=c4(ANDESITE[4]))
    d.rectangle((7, 7, 8, 8), fill=c4(ANDESITE[1]))
    noise(side, 4, 21)
    save(side, 'flap_bearing_side')
    top, d = new(c4(CHAR[2]))                               # the casing face under the tilting plate
    tex_andesite_frame(d, 1)
    d.rectangle((3, 3, 12, 12), fill=c4(CHAR[1]))
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[0]))
    save(top, 'flap_bearing_front')
    back, d = new(c4(ANDESITE[2]))
    tex_andesite_frame(d, 1)
    d.ellipse((5, 5, 10, 10), fill=c4(ANDESITE[0]))
    d.ellipse((6, 6, 9, 9), fill=c4(CHAR[0]))
    noise(back, 4, 22)
    save(back, 'flap_bearing_back')
    # tilting plate: dark slate rim, green circuit-moss centre, andesite studs (own pattern)
    plate, d = new(c4(CHAR[3]))
    d.rectangle((0, 0, 15, 15), outline=c4(CHAR[0]))
    d.line((1, 1, 14, 1), fill=c4(CHAR[4]))
    d.rectangle((3, 3, 12, 12), fill=c4(MOSS[1]))
    rnd = random.Random(5)
    for y in range(3, 13):
        for x in range(3, 13):
            r = rnd.random()
            if r < 0.30:
                px(d, x, y, MOSS[3])
            elif r < 0.45:
                px(d, x, y, MOSS[4])
            elif r < 0.55:
                px(d, x, y, MOSS[0])
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        px(d, x, y, BRASS[3])
    d.line((5, 7, 10, 7), fill=c4(MOSS[4]))
    d.line((7, 5, 7, 10), fill=c4(MOSS[4]))
    save(plate, 'flap_plate_top')
    pside, d = new(c4(CHAR[2]))
    d.line((0, 0, 15, 0), fill=c4(CHAR[4]))
    d.line((0, 15, 15, 15), fill=c4(CHAR[0]))
    for x in range(1, 15, 3):
        px(d, x, 7, CHAR[0])
    save(pside, 'flap_plate_side')
    stud, d = new(c4(ANDESITE[3]))
    d.rectangle((0, 0, 15, 15), outline=c4(ANDESITE[1]))
    d.line((1, 1, 14, 1), fill=c4(ANDESITE[4]))
    save(stud, 'andesite_stud')
    return [side, top, plate]


def tex_smart_flap_bearing():
    """brass-trimmed wood with a gold square emblem; the two power faces carry a red and a blue gem"""
    def body(gems):
        img, d = new()
        planks_v(d, DARKWOOD, 0, 4, 15, 15, 12)
        d.rectangle((0, 12, 15, 15), fill=c4(CHAR[2]))                 # dark iron foot band
        d.line((0, 12, 15, 12), fill=c4(CHAR[4]))
        d.rectangle((0, 0, 15, 4), fill=c4(BRASS[2]))                  # brass crown band
        d.line((0, 0, 15, 0), fill=c4(BRASS[4]))
        d.line((0, 4, 15, 4), fill=c4(BRASS[0]))
        for x in range(1, 15, 3):
            px(d, x, 2, BRASS[1])
        d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
        if gems:
            for x0, pal in ((2, GEM_RED), (9, GEM_BLUE)):
                d.rectangle((x0, 6, x0 + 4, 10), fill=c4(BRASS[3]), outline=c4(BRASS[0]))
                d.rectangle((x0 + 1, 7, x0 + 3, 9), fill=c4(pal[1]))
                px(d, x0 + 1, 7, pal[2])
                px(d, x0 + 3, 9, pal[0])
        else:
            d.rectangle((4, 5, 11, 11), fill=c4(BRASS[3]), outline=c4(BRASS[0]))
            d.rectangle((6, 7, 9, 9), fill=c4(BRASS[1]))
            d.line((5, 6, 10, 6), fill=c4(BRASS[4]))
        noise(img, 3, 31 if gems else 32)
        return img
    save(body(False), 'smart_flap_bearing_side')
    save(body(True), 'smart_flap_bearing_power')
    back, d = new(c4(CHAR[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[1]))
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[0]))
    save(back, 'smart_flap_bearing_back')
    return [body(False), body(True)]


def tex_wing():
    """cream canvas top with a stitched hem, charcoal underside / edges, brass (wing) or copper (flap) corner caps"""
    out = []
    for name, accent in (('wing', BRASS), ('flap', ANDESITE)):
        top, d = new(c4(CANVAS[3]))
        rnd = random.Random(41 if name == 'wing' else 42)
        for y in range(16):
            for x in range(16):
                if (x + y) % 4 == 0 and rnd.random() < 0.5:
                    px(d, x, y, CANVAS[2])
                elif rnd.random() < 0.06:
                    px(d, x, y, CANVAS[4])
        d.rectangle((0, 0, 15, 15), outline=c4(CANVAS[1]))
        for i in range(1, 15, 2):                                      # stitches along the hem
            px(d, i, 1, CANVAS[1]); px(d, i, 14, CANVAS[1]); px(d, 1, i, CANVAS[1]); px(d, 14, i, CANVAS[1])
        if name == 'flap':                                             # flaps: two tan bands across the cloth
            for y in (5, 10):
                d.line((2, y, 13, y), fill=c4(CANVAS[1]))
        out.append(save(top, name + '_top'))
        bottom, d = new(c4(CHAR[2]))
        d.rectangle((0, 0, 15, 15), outline=c4(CHAR[0]))
        for x in (5, 10):
            d.line((x, 1, x, 14), fill=c4(CHAR[1]))
        d.line((1, 7, 14, 7), fill=c4(CHAR[3]))
        noise(bottom, 3, 43)
        save(bottom, name + '_bottom')
        edge, d = new(c4(CHAR[2]))
        d.line((0, 6, 15, 6), fill=c4(CHAR[4]))
        d.line((0, 9, 15, 9), fill=c4(CHAR[0]))
        d.line((0, 7, 15, 7), fill=c4(accent[1]))
        d.line((0, 8, 15, 8), fill=c4(accent[2]))
        save(edge, name + '_edge')
        cap, d = new(c4(accent[2]))
        d.rectangle((0, 0, 15, 15), outline=c4(accent[0]))
        d.line((1, 1, 14, 1), fill=c4(accent[4]))
        d.line((1, 1, 1, 14), fill=c4(accent[3]))
        px(d, 7, 7, accent[0]); px(d, 8, 8, accent[0])
        save(cap, name + '_cap')
    return out


def tex_brass_prop():
    """dark iron body, brass corners, a brass arch emblem on the sides (Clockwork's brass propeller bearing look)"""
    side, d = new(c4(CHAR[3]))
    d.rectangle((0, 0, 15, 15), outline=c4(CHAR[0]))
    d.line((1, 1, 14, 1), fill=c4(CHAR[4]))
    for x0, y0 in ((0, 0), (13, 0), (0, 13), (13, 13)):
        d.rectangle((x0, y0, x0 + 2, y0 + 2), fill=c4(BRASS[3]), outline=c4(BRASS[0]))
    d.rectangle((5, 3, 10, 12), fill=c4(DARKWOOD[1]))                     # dark recess
    d.rectangle((6, 4, 9, 12), fill=c4(BRASS[2]))                         # brass keystone / arch
    d.line((6, 4, 9, 4), fill=c4(BRASS[4]))
    d.rectangle((7, 6, 8, 9), fill=c4(BRASS[0]))
    d.line((3, 13, 12, 13), fill=c4(BRASS[1]))
    noise(side, 3, 51)
    save(side, 'brass_propeller_bearing_side')
    back, d = new(c4(CHAR[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[0]))
    save(back, 'brass_propeller_bearing_back')
    front, d = new(c4(CHAR[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[1]))
    d.ellipse((3, 3, 12, 12), outline=c4(BRASS[2]))
    d.ellipse((6, 6, 9, 9), fill=c4(CHAR[0]))
    save(front, 'brass_propeller_bearing_front')
    plate, d = new(c4(ANDESITE[2]))                                       # spinning top plate: andesite, recessed centre
    tex_andesite_frame(d, 1)
    d.rectangle((4, 4, 11, 11), fill=c4(ANDESITE[1]), outline=c4(ANDESITE[0]))
    d.rectangle((6, 6, 9, 9), fill=c4(ANDESITE[3]))
    noise(plate, 4, 52)
    save(plate, 'brass_prop_plate')
    cap, d = new(c4(BRASS[3]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
    d.line((1, 1, 14, 1), fill=c4(BRASS[4]))
    save(cap, 'brass_cap')
    return [side, plate]


def tex_blade_controller():
    side, d = new(c4(ANDESITE[2]))
    tex_andesite_frame(d, 1)
    planks_v(d, WOOD, 1, 6, 14, 10, 61)                                   # wooden band round the middle
    d.line((1, 5, 14, 5), fill=c4(ANDESITE[0]))
    d.line((1, 11, 14, 11), fill=c4(ANDESITE[4]))
    noise(side, 3, 62)
    save(side, 'blade_controller_side')
    top, d = new(c4(ANDESITE[2]))
    tex_andesite_frame(d, 1)
    d.rectangle((3, 3, 12, 12), outline=c4(WOOD[1]))
    d.rectangle((5, 5, 10, 10), fill=c4(ANDESITE[1]), outline=c4(ANDESITE[0]))
    d.rectangle((7, 7, 8, 8), fill=c4(ANDESITE[4]))
    noise(top, 3, 63)
    save(top, 'blade_controller_top')
    blade, d = new()
    planks_v(d, WOOD, 0, 0, 15, 15, 64)
    d.line((0, 0, 0, 15), fill=c4(WOOD[0]))
    d.line((15, 0, 15, 15), fill=c4(WOOD[4]))
    save(blade, 'propeller_blade')
    root, d = new(c4(IRON[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.line((1, 1, 14, 1), fill=c4(IRON[4]))
    save(root, 'blade_root')
    tip, d = new(c4(TEAL[1]))
    d.line((0, 0, 15, 0), fill=c4(TEAL[3]))
    d.line((0, 15, 15, 15), fill=c4(TEAL[0]))
    save(tip, 'blade_tip')
    return [side, top, blade]


def tex_gimbal():
    ring, d = new(c4(BRASS[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
    d.line((1, 1, 14, 1), fill=c4(BRASS[4]))
    d.line((1, 14, 14, 14), fill=c4(BRASS[1]))
    for x0, pal in ((3, GEM_RED), (10, GEM_BLUE)):
        d.rectangle((x0, 5, x0 + 2, 10), fill=c4(pal[1]), outline=c4(BRASS[0]))
        px(d, x0, 6, pal[2])
    noise(ring, 3, 71)
    save(ring, 'gimbal_ring')
    plate, d = new(c4(ANDESITE[2]))
    tex_andesite_frame(d, 1)
    d.ellipse((2, 2, 13, 13), outline=c4(ANDESITE[0]))                     # engraved ring
    d.ellipse((3, 3, 12, 12), outline=c4(ANDESITE[4]))
    d.rectangle((6, 6, 9, 9), fill=c4(LILAC[1]), outline=c4(ANDESITE[0]))  # lilac wanderlite boss
    px(d, 7, 7, LILAC[3])
    noise(plate, 3, 72)
    save(plate, 'gimbal_plate')
    base, d = new(c4(ANDESITE[2]))
    tex_andesite_frame(d, 2)
    d.rectangle((5, 5, 10, 10), fill=c4(BRASS[2]), outline=c4(BRASS[0]))
    noise(base, 4, 73)
    save(base, 'gimbal_base')
    return [ring, plate, base]


def tex_sterling():
    frame, d = new(c4(IRON[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.line((1, 1, 14, 1), fill=c4(IRON[3]))
    d.line((1, 1, 1, 14), fill=c4(IRON[2]))
    for i in range(3, 14, 4):
        px(d, i, 8, IRON[0])
    save(frame, 'sterling_frame')
    rad, d = new(c4(IRON[1]))                                              # radiator end plate
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.rectangle((2, 2, 13, 13), fill=c4(CHAR[0]))
    for y in range(3, 13, 2):
        d.line((3, y, 12, y), fill=c4(IRON[2]))
    d.ellipse((6, 6, 9, 9), fill=c4(IRON[3]))
    save(rad, 'sterling_radiator')
    core, d = new(c4(IRON[3]))                                             # steel displacer cylinder, copper rings
    for x in range(16):
        k = 0.82 + 0.25 * (1 - abs(x - 7.5) / 7.5)
        d.line((x, 0, x, 15), fill=shade(IRON[3], k))
    for y in (2, 13):
        d.line((0, y, 15, y), fill=c4(COPPER[2]))
        d.line((0, y + 1, 15, y + 1), fill=c4(COPPER[1]))
    save(core, 'sterling_core')
    piston, d = new(c4(IRON[4]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[1]))
    d.rectangle((0, 0, 15, 3), fill=c4(BRASS[2]))
    save(piston, 'sterling_piston')
    return [frame, rad, core]


def tex_wand():
    handle, d = new(c4(CRIMSON[2]))
    for y in range(0, 16, 4):
        d.line((0, y, 15, y), fill=c4(CRIMSON[0]))
        d.line((0, y + 1, 15, y + 1), fill=c4(CRIMSON[3]))
    d.line((0, 0, 0, 15), fill=c4(CRIMSON[1]))
    save(handle, 'wanderwand_handle')
    head, d = new(c4(CHAR[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(CHAR[0]))
    d.line((1, 1, 14, 1), fill=c4(CHAR[4]))
    d.line((1, 1, 1, 14), fill=c4(CHAR[3]))
    px(d, 4, 4, IRON[3])
    save(head, 'wanderwand_head')
    crystal, d = new(c4(LILAC[2]))
    d.rectangle((0, 0, 15, 15), outline=c4(LILAC[0]))
    d.line((2, 2, 13, 13), fill=c4(LILAC[3]))
    d.line((2, 3, 12, 13), fill=c4(LILAC[1]))
    save(crystal, 'wanderwand_crystal')
    return [handle, head, crystal]


# ================================================================== models
DIR6 = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}


def f6(n=None, s=None, e=None, w=None, u=None, d=None, all_=None):
    out = {}
    for k, v in (('north', n), ('south', s), ('east', e), ('west', w), ('up', u), ('down', d)):
        t = v or all_
        if t:
            out[k] = {'texture': t}
    return out


def dir_states(model_name, extra=None, uvlock=False):
    v = {}
    for f, r in DIR6.items():
        key = 'facing=' + f
        if extra:
            for ev, mn in extra.items():
                v[key + ',' + ev] = dict({'model': mn}, **r)
        else:
            v[key] = dict({'model': model_name}, **r)
    return {'variants': v}


def bearing_casing(tex):
    """drawn facing north: the working face at z = 0; casing z 4..16"""
    return [el([0, 0, 4], [16, 16, 16], f6(n='#front', s='#back', e='#side_e', w='#side_w', u='#side_u', d='#side_d'))]


def gen_models():
    # ---------------- flap bearings
    for name, side, power, back in (('flap_bearing', T('flap_bearing_side'), T('flap_bearing_side'), T('flap_bearing_back')),
                                    ('smart_flap_bearing', T('smart_flap_bearing_side'), T('smart_flap_bearing_power'), T('smart_flap_bearing_back'))):
        tx = {'particle': side, 'front': T('flap_bearing_front'), 'back': back, 'side_e': power, 'side_w': power, 'side_u': side, 'side_d': side}
        model(name, {'textures': tx, 'elements': bearing_casing(tx)})
        blockstate(name, {'variants': {('assembled=%s,facing=%s' % (a, f)): dict({'model': 'create:clockwork/' + name}, **r)
                                       for f, r in DIR6.items() for a in ('false', 'true')}})
    top_tx = {'particle': T('flap_plate_top'), 'plate': T('flap_plate_top'), 'pside': T('flap_plate_side'), 'stud': T('andesite_stud')}
    top_els = [el([1, 1, 0.5], [15, 15, 4], f6(n='#plate', s='#pside', e='#pside', w='#pside', u='#pside', d='#pside'))]
    for x0, y0 in ((0, 0), (13, 0), (0, 13), (13, 13)):
        top_els.append(el([x0, y0, 0], [x0 + 3, y0 + 3, 4], f6(all_='#stud')))
    model('flap_bearing_top', {'textures': top_tx, 'elements': top_els})
    blockstate('flap_bearing_top', dir_states('create:clockwork/flap_bearing_top'))
    for name in ('flap_bearing', 'smart_flap_bearing'):
        src = json.load(open(os.path.join(MODELS, 'block', 'clockwork', name + '.json')))
        item_model(name, {'parent': 'block/block', 'textures': dict(src['textures'], **top_tx), 'elements': face_up(src['elements'] + top_els),
                          'display': ITEM_DISPLAY_UP})

    # ---------------- wings / flaps: per-axis plate + four corner caps (multipart: caps only where the panel ends)
    for name in ('wing', 'flap'):
        tx = {'particle': T(name + '_top'), 'top': T(name + '_top'), 'bottom': T(name + '_bottom'), 'edge': T(name + '_edge'), 'cap': T(name + '_cap')}
        parts = []
        all_y = []
        for axis in ('x', 'y', 'z'):
            plate = panel_el([0, 6.5, 0], [16, 9.5, 16], axis, plate=True)
            model('%s_%s' % (name, axis), {'textures': tx, 'elements': [plate]})
            parts.append({'when': {'axis': axis}, 'apply': {'model': 'create:clockwork/%s_%s' % (name, axis)}})
            for corner, (x0, z0) in (('nw', (0, 0)), ('ne', (13, 0)), ('sw', (0, 13)), ('se', (13, 13))):
                cap = panel_el([x0, 5.5, z0], [x0 + 3, 10.5, z0 + 3], axis, plate=False)
                model('%s_cap_%s_%s' % (name, axis, corner), {'textures': tx, 'elements': [cap]})
                parts.append({'when': {'axis': axis, corner[0]: 'false', corner[1]: 'false'},
                              'apply': {'model': 'create:clockwork/%s_cap_%s_%s' % (name, axis, corner)}})
                if axis == 'y':
                    all_y.append(cap)
            if axis == 'y':
                all_y.insert(0, plate)
        blockstate(name, {'multipart': parts})
        item_model(name, {'parent': 'block/block', 'textures': tx, 'elements': all_y, 'display': ITEM_DISPLAY_FLAT})

    # ---------------- brass propeller bearing + its spinning plate
    tx = {'particle': T('brass_propeller_bearing_side'), 'front': T('brass_propeller_bearing_front'), 'back': T('brass_propeller_bearing_back'),
          'side_e': T('brass_propeller_bearing_side'), 'side_w': T('brass_propeller_bearing_side'), 'side_u': T('brass_propeller_bearing_side'),
          'side_d': T('brass_propeller_bearing_side')}
    model('brass_propeller_bearing', {'textures': tx, 'elements': bearing_casing(tx)})
    blockstate('brass_propeller_bearing', {'variants': {('assembled=%s,facing=%s' % (a, f)): dict({'model': 'create:clockwork/brass_propeller_bearing'}, **r)
                                                        for f, r in DIR6.items() for a in ('false', 'true')}})
    ptx = {'particle': T('brass_prop_plate'), 'plate': T('brass_prop_plate'), 'cap': T('brass_cap'), 'pside': T('flap_plate_side')}
    pels = [el([0, 0, 1], [16, 16, 4], f6(n='#plate', s='#pside', e='#pside', w='#pside', u='#pside', d='#pside'))]
    for x0, y0 in ((-0.5, -0.5), (12.5, -0.5), (-0.5, 12.5), (12.5, 12.5)):
        pels.append(el([x0, y0, 0], [x0 + 4, y0 + 4, 3], f6(all_='#cap')))
    model('brass_propeller_bearing_top', {'textures': ptx, 'elements': pels})
    blockstate('brass_propeller_bearing_top', dir_states('create:clockwork/brass_propeller_bearing_top'))
    item_model('brass_propeller_bearing', {'parent': 'block/block', 'textures': dict(tx, **ptx), 'elements': face_up(bearing_casing(tx) + pels),
                                           'display': ITEM_DISPLAY_UP})

    # ---------------- blade controller (front = away from the bearing, back z = 16 sits on it)
    btx = {'particle': T('blade_controller_side'), 'side': T('blade_controller_side'), 'top': T('blade_controller_top'),
           'band': T('blade_controller_side'), 'stud': T('andesite_stud')}
    bels = [el([0, 0, 14], [16, 16, 16], f6(n='#top', s='#top', all_='#stud')),
            el([1, 1, 5], [15, 15, 14], f6(n='#top', s='#top', all_='#side')),
            el([3, 3, 2], [13, 13, 5], f6(n='#top', all_='#stud')),
            el([6, 6, 0], [10, 10, 2], f6(all_='#stud'))]
    for x0, y0, x1, y1 in ((-1, 6, 1, 10), (15, 6, 17, 10), (6, -1, 10, 1), (6, 15, 10, 17)):
        bels.append(el([x0, y0, 6], [x1, y1, 12], f6(all_='#stud')))
    model('blade_controller', {'textures': btx, 'elements': bels})
    blockstate('blade_controller', dir_states('create:clockwork/blade_controller'))
    item_model('blade_controller', {'parent': 'block/block', 'textures': btx, 'elements': face_up(bels), 'display': ITEM_DISPLAY_UP})

    # ---------------- blade segments (render parts: the renderer stacks them along the blade, +Y)
    for name, w in (('propeller_blade_segment', 1.25), ('wide_propeller_blade_segment', 2)):
        stx = {'particle': T('propeller_blade'), 'wood': T('propeller_blade'), 'root': T('blade_root'), 'tip': T('blade_tip')}
        model(name, {'textures': stx, 'elements': [el([8 - w, 0, 7.25], [8 + w, 16, 8.75], f6(all_='#wood'))]})
        blockstate(name, dir_states('create:clockwork/' + name))
    blade_item_els = lambda w: [el([7.25, 0, 7.25], [8.75, 4, 8.75], f6(all_='#root')),
                                el([8 - w, 3, 7.25], [8 + w, 15, 8.75], f6(all_='#wood')),
                                el([8 - w, 15, 7.25], [8 + w, 16, 8.75], f6(all_='#tip'))]
    stx = {'particle': T('propeller_blade'), 'wood': T('propeller_blade'), 'root': T('blade_root'), 'tip': T('blade_tip')}
    item_model('propeller_blade', {'parent': 'block/block', 'textures': stx, 'elements': blade_item_els(1.25), 'display': ITEM_DISPLAY_STICK})
    item_model('wide_propeller_blade', {'parent': 'block/block', 'textures': stx, 'elements': blade_item_els(2), 'display': ITEM_DISPLAY_STICK})

    # ---------------- gimbal bearing (facing north) + plate
    gtx = {'particle': T('gimbal_base'), 'base': T('gimbal_base'), 'ring': T('gimbal_ring'), 'plate': T('gimbal_plate'),
           'front': T('flap_bearing_front'), 'back': T('flap_bearing_back')}
    casing = [el([0, 0, 4], [16, 16, 16], f6(n='#front', s='#back', all_='#base'))]
    posts = [el([x0, y0, 0], [x0 + 2, y0 + 2, 4], f6(all_='#ring')) for x0, y0 in ((0, 0), (14, 0), (0, 14), (14, 14))]
    cradle = [el([0, 0, 1], [16, 2, 4], f6(all_='#ring')), el([0, 14, 1], [16, 16, 4], f6(all_='#ring')),
              el([0, 2, 1], [2, 14, 4], f6(all_='#ring')), el([14, 2, 1], [16, 14, 4], f6(all_='#ring'))]
    plate = [el([2, 2, 0.5], [14, 14, 3.5], f6(n='#plate', all_='#base'))]
    model('gimbal_bearing', {'textures': gtx, 'elements': casing + cradle + plate})
    model('gimbal_bearing_assembled', {'textures': gtx, 'elements': casing + posts})
    blockstate('gimbal_bearing', {'variants': {('assembled=%s,facing=%s' % (a, f)): dict({'model': 'create:clockwork/gimbal_bearing' + ('_assembled' if a == 'true' else '')}, **r)
                                               for f, r in DIR6.items() for a in ('false', 'true')}})
    model('gimbal_plate', {'textures': gtx, 'elements': [el([0, 0, 0], [16, 16, 4], f6(n='#plate', all_='#base')),
                                                         el([5, 5, 4], [11, 11, 4.5], f6(all_='#ring'))]})
    # the plate sits on the rotor ship: facing = the bearing's facing, it fills the bearing's top quarter
    blockstate('gimbal_plate', dir_states('create:clockwork/gimbal_plate'))
    item_model('gimbal_bearing', {'parent': 'block/block', 'textures': gtx, 'elements': face_up(casing + cradle + plate), 'display': ITEM_DISPLAY_UP})

    # ---------------- sterling engine (shaft along z = facing)
    stx = {'particle': T('sterling_frame'), 'frame': T('sterling_frame'), 'rad': T('sterling_radiator'), 'core': T('sterling_core'),
           'piston': T('sterling_piston')}
    sels = []
    for (x0, y0) in ((0, 0), (14, 0), (0, 14), (14, 14)):                        # the four long edges along the shaft
        sels.append(el([x0, y0, 0], [x0 + 2, y0 + 2, 16], f6(all_='#frame')))
    for z0 in (0, 14):                                                            # end frames + radiator plates
        sels += [el([2, 0, z0], [14, 2, z0 + 2], f6(all_='#frame')), el([2, 14, z0], [14, 16, z0 + 2], f6(all_='#frame')),
                 el([0, 2, z0], [2, 14, z0 + 2], f6(all_='#frame')), el([14, 2, z0], [16, 14, z0 + 2], f6(all_='#frame')),
                 el([2, 2, z0 + (1 if z0 == 0 else 0)], [14, 14, z0 + (2 if z0 == 0 else 1)], f6(n='#rad', s='#rad', all_='#frame'))]
    sels.append(el([4, 4, 2], [12, 12, 14], f6(n='#rad', s='#rad', all_='#core')))
    sels.append(el([4, 4, 2.01], [12, 12, 13.99], f6(all_='#core'), {'origin': [8, 8, 8], 'axis': 'z', 'angle': 45}))
    model('sterling_engine', {'textures': stx, 'elements': sels})
    blockstate('sterling_engine', dir_states('create:clockwork/sterling_engine'))
    model('sterling_engine_piston', {'textures': stx, 'elements': [el([7, 11, 7], [9, 14, 9], f6(all_='#frame')),
                                                                  el([5.5, 14, 5.5], [10.5, 15.5, 10.5], f6(all_='#piston'))]})
    blockstate('sterling_engine_piston', dir_states('create:clockwork/sterling_engine_piston'))
    item_model('sterling_engine', {'parent': 'create:block/clockwork/sterling_engine', 'display': ITEM_DISPLAY_UP})

    # ---------------- wanderwand (3D item: crimson handle, black claw, lilac crystal)
    wtx = {'particle': T('wanderwand_handle'), 'handle': T('wanderwand_handle'), 'head': T('wanderwand_head'), 'crystal': T('wanderwand_crystal')}
    wels = [el([7, 0, 7], [9, 10, 9], f6(all_='#handle')),
            el([6.5, 10, 6.5], [9.5, 11.5, 9.5], f6(all_='#head')),
            el([5, 11, 7], [6.5, 15, 9], f6(all_='#head'), {'origin': [6, 11, 8], 'axis': 'z', 'angle': 22.5}),
            el([9.5, 11, 7], [11, 15, 9], f6(all_='#head'), {'origin': [10, 11, 8], 'axis': 'z', 'angle': -22.5}),
            el([7, 11, 5], [9, 15, 6.5], f6(all_='#head'), {'origin': [8, 11, 6], 'axis': 'x', 'angle': -22.5}),
            el([7, 11, 9.5], [9, 15, 11], f6(all_='#head'), {'origin': [8, 11, 10], 'axis': 'x', 'angle': 22.5}),
            el([6.75, 11.75, 6.75], [9.25, 15.25, 9.25], f6(all_='#crystal'), {'origin': [8, 13.5, 8], 'axis': 'y', 'angle': 45})]
    item_model('wanderwand', {'parent': 'block/block', 'textures': wtx, 'elements': wels, 'display': ITEM_DISPLAY_STICK})


ITEM_DISPLAY_UP = {
    'gui': {'rotation': [30, 225, 0], 'translation': [0, 0, 0], 'scale': [0.625, 0.625, 0.625]},
    'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.25, 0.25, 0.25]},
    'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.5, 0.5, 0.5]},
    'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
    'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [0.40, 0.40, 0.40]},
    'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, 0, 0], 'scale': [0.40, 0.40, 0.40]}}
ITEM_DISPLAY_FLAT = dict(ITEM_DISPLAY_UP, gui={'rotation': [30, 225, 0], 'translation': [0, 1, 0], 'scale': [0.7, 0.7, 0.7]})
ITEM_DISPLAY_STICK = {
    'gui': {'rotation': [0, 90, -45], 'translation': [0, 0, 0], 'scale': [1.0, 1.0, 1.0]},
    'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5, 0.5, 0.5]},
    'fixed': {'rotation': [0, 90, -45], 'translation': [0, 0, 0], 'scale': [1, 1, 1]},
    'thirdperson_righthand': {'rotation': [0, 90, 0], 'translation': [0, 3, 1], 'scale': [0.85, 0.85, 0.85]},
    'firstperson_righthand': {'rotation': [0, 90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
    'firstperson_lefthand': {'rotation': [0, -90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]}}


def face_up(els):
    """north-drawn elements (working face at z = 0) turned so it faces up: (x, y, z) -> (x, 16 - z, y)"""
    out = []
    remap = {'north': 'up', 'south': 'down', 'up': 'south', 'down': 'north', 'east': 'east', 'west': 'west'}
    for e in els:
        a, b = e['from'], e['to']
        lo = [a[0], 16 - b[2], a[1]]
        hi = [b[0], 16 - a[2], b[1]]
        out.append({'from': lo, 'to': hi, 'faces': {remap[k]: v for k, v in e['faces'].items()}})
    return out


def panel_el(fr, to, axis, plate):
    """a wing element drawn for axis y, turned to the axis (see CwAero.Wing.inPlane): x -> (y, x, z), z -> (x, 16 - z, y)"""
    def tf(p):
        x, y, z = p
        if axis == 'x':
            return [y, x, z]
        if axis == 'z':
            return [x, 16 - z, y]
        return [x, y, z]
    a, b = tf(fr), tf(to)
    lo = [min(a[i], b[i]) for i in range(3)]
    hi = [max(a[i], b[i]) for i in range(3)]
    if not plate:
        return el(lo, hi, f6(all_='#cap'))
    pos = {'x': 'east', 'y': 'up', 'z': 'north' if False else 'south'}[axis]
    neg = {'x': 'west', 'y': 'down', 'z': 'north'}[axis]
    if axis == 'z':                                        # for z the plate "top" (canvas) faces +z (model up -> +z)
        pos, neg = 'south', 'north'
    fc = {}
    for k in ('north', 'south', 'east', 'west', 'up', 'down'):
        fc[k] = {'texture': '#top' if k == pos else '#bottom' if k == neg else '#edge'}
    return el(lo, hi, fc)


# ================================================================== recipes
it, ore = ga.it, ga.ore


def shaped(name, pattern, key, result, count=1, data=None):
    r = {'item': 'create:' + result}
    if count != 1:
        r['count'] = count
    if data is not None:
        r['data'] = data
    recipe(name, {'type': 'forge:ore_shaped', 'pattern': pattern, 'key': key, 'result': r})


def gen_recipes():
    ING = lambda i: it('create:ingredient', i)
    # Clockwork's own recipes, with this port's items where Clockwork uses things we don't have
    shaped('wing', ['WB', 'BO'], {'W': it('minecraft:wool', 32767), 'B': ING(21), 'O': ING(24)}, 'wing', 4)
    shaped('flap', ['WB', 'BO'], {'W': it('minecraft:wool', 32767), 'B': ING(20), 'O': ING(24)}, 'flap', 4)
    shaped('flap_bearing', ['H', 'A', 'S'], {'H': it('create:copper_valve_handle'), 'A': it('create:casing', 0), 'S': ING(24)}, 'flap_bearing')
    shaped('smart_flap_bearing', ['LAL', ' B '], {'L': ING(11), 'A': it('create:flap_bearing'), 'B': ING(23)}, 'smart_flap_bearing')
    shaped('brass_propeller_bearing', ['W', 'A', 'E'], {'W': ore('slabWood'), 'A': it('create:cogwheel_small'), 'E': it('create:clockwork_bearing')},
           'brass_propeller_bearing')
    shaped('blade_controller', [' A ', 'AEA'], {'A': ING(20), 'E': it('create:chassis_radial')}, 'blade_controller')
    shaped('propeller_blade', ['P', 'S'], {'P': ore('slabWood'), 'S': ore('stickWood')}, 'propeller_blade')
    shaped('wide_propeller_blade', ['P', 'S'], {'P': ore('plankWood'), 'S': ore('stickWood')}, 'wide_propeller_blade')
    # Clockwork: turntables, andesite alloy, brass, transmitters + a wanderlite matrix (no wanderlite here: precision mechanism)
    shaped('gimbal_bearing', ['TAT', 'B B', 'ROR'], {'T': it('create:turntable'), 'A': ING(15), 'B': ING(18), 'R': ING(11), 'O': ING(14)},
           'gimbal_bearing')
    # Clockwork: duct tank + cogwheel (no gas ducts yet: a fluid tank, a cog and copper)
    shaped('sterling_engine', ['C', 'T', 'G'], {'C': ING(22), 'T': it('create:fluid_tank'), 'G': it('create:cogwheel_small')}, 'sterling_engine')
    # Clockwork deploys a wanderlite matrix onto a wand frame; ours: an eye of ender on a rose-quartz-and-blaze rod
    shaped('wanderwand', ['  E', ' Q ', 'R  '], {'E': it('minecraft:ender_eye'), 'Q': ING(4), 'R': it('minecraft:blaze_rod')}, 'wanderwand')


# ================================================================== lang
LANG_LINES = [
    'tile.create.wing.name=Wing',
    'tile.create.flap.name=Flap',
    'tile.create.flap_bearing.name=Flap Bearing',
    'tile.create.smart_flap_bearing.name=Smart Flap Bearing',
    'tile.create.brass_propeller_bearing.name=Brass Propeller Bearing',
    'tile.create.blade_controller.name=Blade Controller',
    'tile.create.gimbal_bearing.name=Gimbal Bearing',
    'tile.create.gimbal_plate.name=Gimbal Plate',
    'tile.create.sterling_engine.name=Sterling Engine',
    'tile.create.flap_bearing_top.name=Flap Bearing Top',
    'tile.create.brass_propeller_bearing_top.name=Brass Propeller Bearing Top',
    'tile.create.propeller_blade_segment.name=Propeller Blade Segment',
    'tile.create.wide_propeller_blade_segment.name=Wide Propeller Blade Segment',
    'tile.create.sterling_engine_piston.name=Sterling Engine Piston',
    'item.create.propeller_blade.name=Propeller Blade',
    'item.create.wide_propeller_blade.name=Wide Propeller Blade',
    'item.create.wanderwand.name=Wanderwand',
    'entity.create.wand_link.name=Wanderwand Joint',
    'create.clockwork.flap_status=Flap Bearing: angle %s deg (target %s), redstone %s, role %s, %s wing blocks',
    'create.clockwork.flap_too_big=Too many blocks for a flap bearing (see create_clockwork.cfg)',
    'create.clockwork.prop_status=Brass Propeller Bearing: %s blades at %s deg pitch, %s RPM, %s kN, throttle %s%%',
    'create.clockwork.blades=Blade Controller: %s blades, pitch %s deg (wrench-scroll a side to change it)',
    'create.clockwork.blade_length=Length: %s blocks',
    'create.clockwork.blade_tip=Put up to 8 into a Blade Controller. Two blades in a crafting grid make a longer one (max 8)',
    'create.clockwork.gimbal_mode.locked=Gimbal: LOCKED - holds the bearing\'s orientation (+ redstone tilt)',
    'create.clockwork.gimbal_mode.gyroscopic=Gimbal: GYROSCOPIC - holds its orientation in the world (+ redstone tilt)',
    'create.clockwork.gimbal_mode.unlocked=Gimbal: UNLOCKED - swings free, redstone pushes it',
    'create.clockwork.gimbal_status=Gimbal Bearing: %s, %s RPM, rotor %s, tilt %s deg',
    'create.clockwork.gimbal_assembled=Gimbal assembled: the blocks on its face swing on it (needs rotation to hold them)',
    'create.clockwork.gimbal_disassembled=Gimbal disassembled',
    'create.clockwork.sterling_status=Sterling Engine: %s K, efficiency %s/20, %s RPM, %s SU',
    'create.clockwork.wand_tool.attach=Wanderwand: ATTACH - click two faces to hold them together as they are',
    'create.clockwork.wand_tool.bind=Wanderwand: BIND - click two faces to tie a rope; click an end to reel in (sneak: pay out)',
    'create.clockwork.wand_tool.weld=Wanderwand: WELD - click a ship, then where it should join: its blocks move over',
    'create.clockwork.wand_tool_line=Tool: %s',
    'create.clockwork.wand_tip=Sneak + right-click the air: next tool. Left-click an anchor: remove the joint',
    'create.clockwork.wand_first.attach=First face picked - now the face to attach it to',
    'create.clockwork.wand_first.bind=Rope end tied - now the other end',
    'create.clockwork.wand_first.weld=Ship picked - now where it should be welded on',
    'create.clockwork.wand_world_world=Both ends are in the world - one of them must be a ship',
    'create.clockwork.wand_same_ship=Both ends are on the same ship',
    'create.clockwork.wand_unloaded=That ship is not loaded',
    'create.clockwork.wand_weld_world_first=Pick the SHIP first, then where it goes',
    'create.clockwork.wand_too_far=Too far for a rope (%s blocks)',
    'create.clockwork.wand_attached=Attached (%s blocks apart)',
    'create.clockwork.wand_bound=Rope tied: %s blocks',
    'create.clockwork.wand_rope=Rope: %s blocks',
    'create.clockwork.wand_welded=Welded',
    'create.clockwork.wand_removed=Joint removed',
]


def gen_lang():
    marker = '# Create: Clockwork group'
    lines = ['', marker + ' (port of Clockwork by the Valkyrien Skies team, code Apache-2.0; our own names / text)'] + LANG_LINES
    with open(LANG) as f:
        cur = f.read()
    if marker in cur:
        start = cur.index('\n' + marker)
        rest = cur[start + 1:]
        # our block runs until the next "# " section header or the end
        nxt = rest.find('\n# ', 1)
        cur = cur[:start].rstrip('\n') + ('\n' + rest[nxt + 1:] if nxt >= 0 else '\n')
    with open(LANG, 'w') as f:
        f.write(cur.rstrip('\n') + '\n' + '\n'.join(lines) + '\n')


def gen_preview(imgs):
    out = Image.new('RGBA', (len(imgs) * 136 + 8, 144), (30, 30, 34, 255))
    for i, im in enumerate(imgs):
        out.paste(im.resize((128, 128), Image.NEAREST), (8 + i * 136, 8))
    out.save(os.path.expanduser('~/mc-mods/research/clockwork-textures.png'))


def main():
    imgs = tex_flap_bearing() + tex_smart_flap_bearing() + tex_wing() + tex_brass_prop() + tex_blade_controller() + tex_gimbal() \
        + tex_sterling() + tex_wand()
    gen_models()
    gen_recipes()
    gen_lang()
    gen_preview(imgs)


if __name__ == '__main__':
    main()
