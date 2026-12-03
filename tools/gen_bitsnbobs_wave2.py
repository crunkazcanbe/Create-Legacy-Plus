#!/usr/bin/env python3
"""Create: Bits 'n' Bobs group, wave 2: art + models for the rest of the mod (carriage, gargantuan cogwheel, flywheel
bearing, throttle lever, lights, nixies, chairs, struts, weathered girders, tiles, grating, truss, dyed pipes / tanks,
cogwheel wood types, encased flanged cogwheels). Run through tools/gen_bitsnbobs.py.

All art is ours: drawn with PIL or re-coloured from this port's own textures. Model shapes follow the original's
proportions (looked at, not copied); vanilla 1.12 textures are only referenced by name.
"""
from fit_out_of_block_uvs import fix_element  # out-of-block faces: explicit uv, no atlas bleed
import json
import math
import os
import random

from PIL import Image, ImageDraw

import gen_bitsnbobs as g

ROOT, TEX, MODELS, STATES = g.ROOT, g.TEX, g.MODELS, g.STATES
DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'silver', 'cyan', 'purple',
        'blue', 'brown', 'green', 'red', 'black']
DYE_RGB = {'white': (233, 236, 236), 'orange': (240, 118, 19), 'magenta': (189, 68, 179), 'light_blue': (58, 175, 217),
           'yellow': (248, 197, 39), 'lime': (112, 185, 25), 'pink': (237, 141, 172), 'gray': (62, 68, 71),
           'silver': (142, 142, 134), 'cyan': (21, 137, 145), 'purple': (121, 42, 172), 'blue': (53, 57, 157),
           'brown': (114, 71, 40), 'green': (84, 109, 27), 'red': (161, 39, 34), 'black': (20, 21, 25)}
WOODS = ['oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak']
WOOD_RGB = {'oak': (162, 130, 78), 'spruce': (114, 84, 48), 'birch': (196, 179, 123), 'jungle': (160, 115, 80),
            'acacia': (168, 90, 50), 'dark_oak': (66, 43, 20)}
STONES = ['andesite', 'asurine', 'crimsite', 'diorite', 'granite', 'limestone', 'ochrum', 'scorchia', 'scoria', 'veridium']
HFACING = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
FACING6 = {'up': (0, 0), 'down': (180, 0), 'north': (90, 0), 'south': (90, 180), 'east': (90, 90), 'west': (90, 270)}


def shades(rgb, n=5, lo=0.55, hi=1.25):
    out = []
    for i in range(n):
        f = lo + (hi - lo) * i / (n - 1)
        out.append(tuple(max(0, min(255, int(c * f))) for c in rgb))
    return out


def tinted(src, rgb, lo=0.55, hi=1.25, mask=None):
    return g.remap(src, shades(rgb, 6, lo, hi), mask=mask)


def save(img, rel):
    g.save_png(img, rel)


def model(name, obj):
    g.model(name, obj)


def state(name, obj):
    g.save_json(obj, os.path.join(STATES, name + '.json'))


def item(name, obj):
    g.item_model(name, obj)


def face(tex, uv=None, rot=None, cull=None, tint=None):
    f = {'texture': tex}
    if uv is not None:
        f['uv'] = [round(v, 3) for v in uv]
    if rot:
        f['rotation'] = rot
    if cull:
        f['cullface'] = cull
    if tint is not None:
        f['tintindex'] = tint
    return f


def box(fr, to, tex, faces=('north', 'east', 'south', 'west', 'up', 'down'), rot=None, name=None, per=None):
    """a cube with positional uvs (the textures are drawn block-space)"""
    e = {'from': [round(v, 4) for v in fr], 'to': [round(v, 4) for v in to],
         'faces': {f: face((per or {}).get(f, tex)) for f in faces}}
    if rot:
        e['rotation'] = rot
    if name:
        e['name'] = name
    fix_element(e)
    return e


def load_json(rel):
    with open(os.path.join(ROOT, rel)) as f:
        return json.load(f)


# ------------------------------------------------------------------------------------------------ re-textured copies
def model_textures(ref):
    """resolved texture map of one of our models (following create: parents)"""
    ns, _, path = ref.partition(':')
    p = os.path.join(MODELS, 'block', path + '.json')
    if not os.path.exists(p):
        return {}
    with open(p) as f:
        m = json.load(f)
    tx = {}
    par = m.get('parent', '')
    if par.startswith('create:'):
        tx.update(model_textures(par.replace('create:block/', 'create:')))
    tx.update(m.get('textures', {}))
    return tx


def retexture_state(src, dst, texfn, skip=lambda m: False):
    """copy blockstate src -> dst; every model gets a child under bitsnbobs/<dst>/ with textures mapped by texfn"""
    bs = load_json('blockstates/%s.json' % src)
    made = {}

    def child(ref):
        if skip(ref):
            return ref
        if ref in made:
            return made[ref]
        path = ref.split(':', 1)[1]
        name = 'bitsnbobs/%s/%s' % (dst, path.replace('/', '_'))
        tx = {k: texfn(v) for k, v in model_textures(ref).items() if not v.startswith('#')}
        g.save_json({'parent': 'create:block/' + path, 'textures': tx}, os.path.join(MODELS, 'block', name + '.json'))
        made[ref] = 'create:' + name
        return made[ref]

    def walk(o):
        if isinstance(o, dict):
            return {k: (child(v) if k == 'model' else walk(v)) for k, v in o.items()}
        if isinstance(o, list):
            return [walk(v) for v in o]
        return o

    state(dst, walk(bs))
    return made


def recolor_tex(src_rel, dst_rel, fn):
    p = os.path.join(TEX, src_rel + '.png')
    if not os.path.exists(p):
        return False
    save(fn(Image.open(p).convert('RGBA')), dst_rel)
    return True


# ------------------------------------------------------------------------------------------------ weathered
RUST = (112, 88, 64)


def weather(img):
    """our metal, rusted: browner, darker, a few green-grey patina specks"""
    rnd = random.Random(5)
    out = tinted(img, RUST, 0.45, 1.15)
    p = out.load()
    for y in range(out.height):
        for x in range(out.width):
            c = p[x, y]
            if c[3] and rnd.random() < 0.16:
                p[x, y] = (int(c[0] * 0.72), int(c[1] * 0.9), int(c[2] * 0.76), c[3])
    return out


def weathered():
    for t in ['girder_side', 'girder_top', 'girder_pole', 'girder_end', 'girder_pole_top', 'metal_bracket']:
        recolor_tex('block/deco/' + t, 'block/deco/weathered_' + t, weather)
    wt = lambda v: v.replace('create:block/deco/', 'create:block/deco/weathered_') if '/deco/girder' in v or '/deco/metal_bracket' in v else v
    retexture_state('metal_girder', 'weathered_metal_girder', wt)
    retexture_state('metal_girder_encased_shaft', 'weathered_metal_girder_encased_shaft', wt)
    retexture_state('metal_bracket', 'weathered_metal_bracket', wt)
    gi = load_json('models/item/metal_girder.json')
    gi['textures'] = {k: wt(v) for k, v in gi['textures'].items()}
    item('weathered_metal_girder', gi)
    item('weathered_metal_bracket', {'parent': 'create:block/bitsnbobs/weathered_metal_bracket/bracket_metal_shaft_z'})
    # strut textures: the girder strut beam (I-beam) and the weathered one, the cable
    recolor_tex('block/deco/girder_side', 'block/strut_girder', lambda i: i)
    recolor_tex('block/deco/weathered_girder_side', 'block/weathered_girder', lambda i: i)
    cable = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(cable)
    for y in range(16):
        d.line((0, y, 15, y), fill=(52, 50, 48, 255) if y % 3 else (74, 70, 66, 255))
    save(cable, 'block/strut_cable')


# ------------------------------------------------------------------------------------------------ dyed pipes / tanks
def dye_tint(rgb):
    def f(img):
        # recolour the copper, keep dark outlines and glass
        def copperish(c):
            return c[0] > c[2] + 20 and c[0] > 60
        return tinted(img, rgb, 0.45, 1.2, mask=copperish)
    return f


def dyed():
    pipe_tex = ['pipes', 'pipes_connected']
    tank_tex = ['fluid_tank', 'fluid_tank_top', 'fluid_tank_inner', 'fluid_tank_connected', 'fluid_tank_top_connected',
                'fluid_tank_inner_connected', 'fluid_tank_window', 'fluid_tank_window_single']
    for dye in DYES:
        for t in pipe_tex + tank_tex:
            recolor_tex('block/' + t, 'block/dyed/%s_%s' % (dye, t), dye_tint(DYE_RGB[dye]))
        fn = lambda v, dye=dye: ('create:block/dyed/%s_%s' % (dye, v.split('/')[-1])) if v.split('/')[-1] in pipe_tex + tank_tex else v
        retexture_state('fluid_pipe', dye + '_fluid_pipe', fn, skip=lambda m: '/bracket/' in m or 'bracket/' in m)
        made = retexture_state('fluid_tank', dye + '_fluid_tank', fn)
        item(dye + '_fluid_tank', {'parent': made['create:fluid_tank/block_single_window'].replace('create:', 'create:block/')})


# ------------------------------------------------------------------------------------------------ cogwheel wood types
def woods():
    flanged = {}
    for w in WOODS:
        rgb = WOOD_RGB[w]
        recolor_tex('block/cogwheel', 'block/cog_material/%s_cogwheel' % w, lambda i, rgb=rgb: tinted(i, rgb, 0.5, 1.3))
        recolor_tex('block/large_cogwheel', 'block/cog_material/%s_large_cogwheel' % w, lambda i, rgb=rgb: tinted(i, rgb, 0.5, 1.3))
        recolor_tex('block/flanged_cogwheel_top', 'block/cog_material/%s_flanged_top' % w, lambda i, rgb=rgb: tinted(i, rgb, 0.6, 1.25))
    variants = {}
    for w in WOODS:
        planks = 'minecraft:blocks/planks_' + ('big_oak' if w == 'dark_oak' else w)
        model('cog_material/%s_small' % w, {'parent': 'create:block/cogwheel_small', 'textures': {'1_2': 'create:block/cog_material/%s_cogwheel' % w, 'particle': 'create:block/cog_material/%s_cogwheel' % w}})
        model('cog_material/%s_large' % w, {'parent': 'create:block/cogwheel_large', 'textures': {'4': 'create:block/cog_material/%s_large_cogwheel' % w, 'particle': 'create:block/cog_material/%s_large_cogwheel' % w}})
        for k in ('small', 'large'):
            model('cog_material/%s_%s_flanged' % (w, k), {'parent': 'create:block/bitsnbobs/%s_flanged_cogwheel' % k,
                                                         'textures': {'planks': planks, 'end': 'create:block/cog_material/%s_flanged_top' % w, 'particle': planks}})
        for kind, m in (('small', 'small'), ('large', 'large'), ('small_flanged', 'small_flanged'), ('large_flanged', 'large_flanged')):
            for axis, r in (('y', {}), ('x', {'x': 90, 'y': 90}), ('z', {'x': 90})):
                variants['axis=%s,kind=%s,wood=%s' % (axis, kind, w)] = dict({'model': 'create:bitsnbobs/cog_material/%s_%s' % (w, m)}, **r)
    state('cogwheel_material_render', {'variants': variants})


# ------------------------------------------------------------------------------------------------ encased flanged
def encased_flanged():
    for metal in ('andesite', 'brass'):
        for large in ('', 'large_'):
            bs = load_json('blockstates/%s_encased_%scogwheel.json' % (metal, large))
            state('%s_encased_%sflanged_cogwheel' % (metal, large), bs)


# ------------------------------------------------------------------------------------------------ textures (drawn)
def tex_lights():
    # lightbulb: warm glass (translucent), dark base, cage bars
    glass = Image.new('RGBA', (16, 16), (236, 228, 204, 120))
    p = glass.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                p[x, y] = (250, 246, 226, 170)
    p[3, 3] = p[4, 3] = p[3, 4] = (255, 255, 255, 210)
    save(glass, 'block/lightbulb_glass')
    on = Image.new('RGBA', (16, 16), (255, 236, 168, 215))
    po = on.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                po[x, y] = (255, 250, 220, 235)
    po[3, 3] = po[4, 3] = po[3, 4] = (255, 255, 255, 255)
    save(on, 'block/lightbulb_glass_on')
    base = g.remap(g.load('block/andesite_casing'), [(40, 38, 36), (54, 51, 48), (70, 66, 62), (88, 83, 78)])
    save(base, 'block/lightbulb_base')
    cage = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(cage)
    for x in (0, 5, 10, 15):
        d.line((x, 0, x, 15), fill=(58, 56, 54, 255))
    d.line((0, 0, 15, 0), fill=(72, 70, 66, 255))
    d.line((0, 15, 15, 15), fill=(72, 70, 66, 255))
    save(cage, 'block/lightbulb_cage')
    filament = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    ImageDraw.Draw(filament).line((7, 2, 8, 13), fill=(120, 90, 60, 255))
    save(filament, 'block/lightbulb_filament')
    fon = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    ImageDraw.Draw(fon).line((7, 2, 8, 13), fill=(255, 250, 210, 255))
    save(fon, 'block/lightbulb_filament_on')
    # brass lamp: our brass casing round a yellow glass
    brass = g.load('block/brass_casing')
    save(brass, 'block/brass_lamp_frame')
    for on_, rgb in ((False, (196, 150, 70)), (True, (255, 214, 120))):
        gl = Image.new('RGBA', (16, 16), rgb + (170 if not on_ else 230,))
        d = ImageDraw.Draw(gl)
        d.rectangle((0, 0, 15, 15), outline=tuple(int(c * 0.8) for c in rgb) + (220,))
        d.line((3, 3, 5, 3), fill=(255, 255, 240, 220))
        save(gl, 'block/brass_lamp_glass' + ('_on' if on_ else ''))
    # headlamp: dark body, white lens (dye tints it in the renderer)
    body = g.remap(g.load('block/andesite_casing'), [(34, 34, 36), (46, 46, 48), (60, 60, 62), (76, 76, 78)])
    save(body, 'block/headlamp_body')
    for on_ in (False, True):
        lens = Image.new('RGBA', (16, 16), (210, 210, 205, 255) if not on_ else (255, 255, 246, 255))
        d = ImageDraw.Draw(lens)
        for y in range(1, 16, 3):
            d.line((0, y, 15, y), fill=(180, 180, 176, 255) if not on_ else (240, 238, 220, 255))
        save(lens, 'block/headlamp_lens' + ('_on' if on_ else ''))


def tex_nixie():
    glass = Image.new('RGBA', (16, 16), (214, 200, 196, 70))
    p = glass.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                p[x, y] = (236, 226, 222, 120)
    save(glass, 'block/nixie_glass')
    frame = g.remap(g.load('block/andesite_casing'), [(54, 42, 34), (72, 56, 44), (92, 72, 56), (110, 88, 68)])
    save(frame, 'block/nixie_frame')


def tex_chairs():
    for dye in DYES:
        rgb = DYE_RGB[dye]
        img = Image.new('RGBA', (16, 16))
        p = img.load()
        pal = shades(rgb, 4, 0.7, 1.15)
        for y in range(16):
            for x in range(16):
                # tufted cushion: 4x4 quilting, a brass stud in each corner of a tuft
                gx, gy = x % 5, y % 5
                c = pal[2] if (gx + gy) % 4 else pal[3]
                if gx == 0 or gy == 0:
                    c = pal[1]
                p[x, y] = c + (255,)
        for y in range(0, 16, 5):
            for x in range(0, 16, 5):
                p[x, y] = (214, 176, 82, 255)
        save(img, 'block/chair/%s_cushion' % dye)


def tex_misc():
    # throttle lever: dark iron body, handle with a red grip line
    body = g.remap(g.load('block/andesite_casing'), [(30, 30, 32), (42, 42, 44), (56, 56, 58), (72, 72, 74)])
    save(body, 'block/throttle_lever_body')
    handle = Image.new('RGBA', (16, 16), (52, 52, 54, 255))
    d = ImageDraw.Draw(handle)
    d.line((0, 0, 15, 0), fill=(78, 78, 80, 255))
    d.rectangle((0, 12, 15, 15), fill=(150, 36, 32, 255))
    save(handle, 'block/throttle_lever_handle')
    # grating: dark iron with a grid of holes (cutout)
    gr = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    p = gr.load()
    for y in range(16):
        for x in range(16):
            frame = x < 2 or y < 2 or x > 13 or y > 13
            if frame:
                p[x, y] = ((70, 72, 74) if x in (0, 15) or y in (0, 15) else (88, 90, 92)) + (255,)
            elif x % 2 == 0 or y % 2 == 0:
                p[x, y] = ((58, 60, 62) if (x + y) % 4 else (72, 74, 76)) + (255,)
    save(gr, 'block/industrial_grating')
    # truss: lattice of diagonal bars in a frame (cutout)
    tr = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(tr)
    d.rectangle((0, 0, 15, 15), outline=(70, 72, 74, 255))
    d.rectangle((1, 1, 14, 14), outline=(56, 58, 60, 255))
    d.line((1, 14, 14, 1), fill=(78, 80, 82, 255))
    d.line((2, 14, 14, 2), fill=(58, 60, 62, 255))
    save(tr, 'block/industrial_truss')
    # carriage: andesite casing body, iron hook, green wool pads
    save(g.load('block/andesite_casing'), 'block/carriage_body')
    pad = Image.new('RGBA', (16, 16))
    pp = pad.load()
    pal = shades((96, 150, 60), 4, 0.7, 1.1)
    for y in range(16):
        for x in range(16):
            pp[x, y] = pal[(x * 3 + y * 5) % 3 + (1 if (x // 4 + y // 4) % 2 else 0)] + (255,)
    save(pad, 'block/carriage_pad')
    # flywheel bearing: our bearing re-coloured to brass + dark wood
    recolor_tex('block/bearing_side', 'block/flywheel_bearing_side', lambda i: tinted(i, (196, 150, 64), 0.5, 1.2))
    recolor_tex('block/large_cogwheel', 'block/flywheel_dark_cog', lambda i: tinted(i, (64, 62, 66), 0.5, 1.3))
    # gargantuan cogwheel metal band
    band = g.remap(g.load('block/andesite_casing'), [(46, 46, 50), (62, 62, 66), (80, 80, 84), (100, 100, 104)])
    save(band, 'block/gigantic_cog_band')
    # tiles: 2x2 tiles with grout, from our stone colours
    base = {'andesite': (136, 136, 134), 'diorite': (190, 190, 186), 'granite': (150, 104, 86)}
    for s in STONES:
        src = os.path.join(TEX, 'block/orestone/cut/%s.png' % s)
        if os.path.exists(src):
            img = Image.open(src).convert('RGBA').copy()
        else:
            img = tinted(g.load('block/orestone/cut/limestone'), base[s], 0.6, 1.15)
        p = img.load()
        for y in range(16):
            for x in range(16):
                c = p[x, y]
                if x % 8 == 0 or y % 8 == 0:
                    p[x, y] = (int(c[0] * 0.62), int(c[1] * 0.62), int(c[2] * 0.62), 255)
                elif x % 8 == 1 or y % 8 == 1:
                    p[x, y] = (min(255, int(c[0] * 1.12)), min(255, int(c[1] * 1.12)), min(255, int(c[2] * 1.12)), 255)
        save(img, 'block/tiles/%s' % s)


# ------------------------------------------------------------------------------------------------ models
def directional6(name, models_by_on=None, extra=''):
    pass


def models_lights():
    t = {'glass': 'create:block/lightbulb_glass', 'base': 'create:block/lightbulb_base', 'cage': 'create:block/lightbulb_cage',
         'fil': 'create:block/lightbulb_filament', 'particle': 'create:block/lightbulb_base'}
    for on in (False, True):
        for cage in (False, True):
            tx = dict(t)
            if on:
                tx['glass'] = 'create:block/lightbulb_glass_on'
                tx['fil'] = 'create:block/lightbulb_filament_on'
            els = [box((6, 0, 6), (10, 2, 10), '#base'), box((5, 2, 5), (11, 5, 11), '#base'),
                   box((4.75, 4, 4.75), (11.25, 5, 11.25), '#base', faces=('north', 'east', 'south', 'west')),
                   box((5, 5, 5), (11, 13.5, 11), '#glass', name='bulbglass'),
                   box((6.5, 5, 8), (9.5, 10, 8), '#fil', faces=('north', 'south'))]
            if cage:
                els.append(box((4, 5, 4), (12, 14.5, 12), '#cage', faces=('north', 'east', 'south', 'west', 'up')))
            model('lightbulb/%s%s' % ('caged' if cage else 'uncaged', '_on' if on else ''), {'parent': 'block/block', 'textures': tx, 'elements': els})
    variants = {}
    for f, (x, y) in FACING6.items():
        for on in (False, True):
            for cage in (False, True):
                variants['cage=%s,facing=%s,on=%s' % (str(cage).lower(), f, str(on).lower())] = dict(
                    {'model': 'create:bitsnbobs/lightbulb/%s%s' % ('caged' if cage else 'uncaged', '_on' if on else '')}, **({'x': x} if x else {}), **({'y': y} if y else {}))
    state('lightbulb', {'variants': variants})
    item('lightbulb', {'parent': 'create:block/bitsnbobs/lightbulb/uncaged'})

    for on in (False, True):
        tx = {'frame': 'create:block/brass_lamp_frame', 'glass': 'create:block/brass_lamp_glass' + ('_on' if on else ''), 'particle': 'create:block/brass_lamp_frame'}
        els = [box((6, 0, 6), (10, 3, 10), '#frame'), box((6, 3, 6), (10, 4, 10), '#frame'), box((1, 1, 1), (15, 4, 15), '#frame'),
               box((2, 4, 2), (14, 11, 14), '#glass'), box((3, 11, 3), (13, 14, 13), '#frame'), box((5, 14, 5), (11, 16, 11), '#frame')]
        model('brass_lamp/lamp' + ('_on' if on else ''), {'parent': 'block/block', 'textures': tx, 'elements': els})
    variants = {}
    for f, (x, y) in FACING6.items():
        for on in (False, True):
            variants['facing=%s,on=%s' % (f, str(on).lower())] = dict({'model': 'create:bitsnbobs/brass_lamp/lamp' + ('_on' if on else '')}, **({'x': x} if x else {}), **({'y': y} if y else {}))
    state('brass_lamp', {'variants': variants})
    item('brass_lamp', {'parent': 'create:block/bitsnbobs/brass_lamp/lamp'})

    for on in (False, True):
        tx = {'body': 'create:block/headlamp_body', 'lens': 'create:block/headlamp_lens' + ('_on' if on else ''), 'particle': 'create:block/headlamp_body'}
        els = [box((4.5, 0, 4.5), (11.5, 2, 11.5), '#body'), box((4.25, 2, 4.25), (11.75, 5, 11.75), '#body'),
               box((4, 5, 4), (12, 7, 12), '#body', per={'up': '#lens'})]
        model('headlamp/lamp' + ('_on' if on else ''), {'parent': 'block/block', 'textures': tx, 'elements': els})
    model('headlamp/block', {'textures': {'particle': 'create:block/headlamp_body'}})
    variants = {}
    for f in FACING6:
        for on in (False, True):
            variants['facing=%s,on=%s' % (f, str(on).lower())] = {'model': 'create:bitsnbobs/headlamp/block'}
    state('headlamp', {'variants': variants})
    item('headlamp', {'parent': 'create:block/bitsnbobs/headlamp/lamp'})


def models_nixie():
    tx = {'glass': 'create:block/nixie_glass', 'frame': 'create:block/nixie_frame', 'particle': 'create:block/nixie_frame'}
    board = [box((0, 0, 7), (16, 3, 9), '#frame'), box((0, 3, 7), (2, 15, 9), '#frame'), box((14, 3, 7), (16, 15, 9), '#frame'),
             box((1, 3, 7.5), (15, 19, 8.5), '#glass')]
    model('nixie/board', {'parent': 'block/block', 'textures': tx, 'elements': board})
    tube = [box((2, 0, 2), (14, 3, 14), '#frame'), box((0, 0, 6), (16, 3, 10), '#frame'), box((3, 3, 3), (13, 16, 13), '#glass')]
    model('nixie/tube', {'parent': 'block/block', 'textures': tx, 'elements': tube})
    state('nixie_render', {'variants': {'large=false': {'model': 'create:bitsnbobs/nixie/board'}, 'large=true': {'model': 'create:bitsnbobs/nixie/tube'}}})
    for n, m in (('nixie_board', 'board'), ('large_nixie_tube', 'tube')):
        state(n, {'variants': {'facing=%s' % f: {'model': 'create:bitsnbobs/nixie/%s' % m} for f in FACING6}})
        item(n, {'parent': 'create:block/bitsnbobs/nixie/%s' % m})


def models_chairs():
    for dye in DYES:
        tx = {'cushion': 'create:block/chair/%s_cushion' % dye, 'wood': 'minecraft:blocks/planks_spruce', 'particle': 'create:block/chair/%s_cushion' % dye}
        base = [box((0, 0, 0), (16, 2, 16), '#wood'), box((0, 2, 0), (16, 8, 16), '#cushion', per={'down': '#wood'})]
        back = [box((0, 8.225, 13.25), (16, 20.225, 17.25), '#cushion', rot={'angle': 22.5, 'axis': 'x', 'origin': [8, 8, 15]}),
                box((1, 7, 15), (15, 9, 17), '#wood', rot={'angle': 22.5, 'axis': 'x', 'origin': [8, 8, 15]})]
        back_flat = [box((0, 10, 11.975), (16, 22, 15.975), '#cushion'), box((1, 8, 13), (15, 10, 15), '#wood')]
        back_tl = [box((0, 10, 11.975), (15, 22, 15.975), '#cushion'), box((1, 8, 14), (14, 10, 16), '#wood')]
        back_tr = [box((1, 10, 11.975), (16, 22, 15.975), '#cushion'), box((2, 8, 14), (15, 10, 16), '#wood')]
        larm = [box((13, 7, 4), (17.995, 12, 15), '#cushion', rot={'angle': -45, 'axis': 'z', 'origin': [15.5, 9.5, 9.5]})]
        rarm = [box((-1.94573, 6.99823, 4), (3.04927, 11.99823, 15), '#cushion', rot={'angle': 45, 'axis': 'z', 'origin': [0.5, 9.5, 9.5]})]
        corner = base[:1] + [box((0, 2, 0), (16, 8, 16), '#cushion', per={'down': '#wood'})]
        p = 'chair/%s_' % dye
        model(p + 'base', {'parent': 'block/block', 'textures': tx, 'elements': base})
        model(p + 'corner', {'parent': 'block/block', 'textures': tx, 'elements': corner})
        model(p + 'back', {'parent': 'block/block', 'textures': tx, 'elements': back})
        model(p + 'back_flat', {'parent': 'block/block', 'textures': tx, 'elements': back_flat})
        model(p + 'back_flat_trimmed_left', {'parent': 'block/block', 'textures': tx, 'elements': back_tl})
        model(p + 'back_flat_trimmed_right', {'parent': 'block/block', 'textures': tx, 'elements': back_tr})
        model(p + 'left_arm', {'parent': 'block/block', 'textures': tx, 'elements': larm})
        model(p + 'right_arm', {'parent': 'block/block', 'textures': tx, 'elements': rarm})
        model(p + 'item', {'parent': 'block/block', 'textures': tx, 'elements': base + back + larm + rarm})
        item(dye + '_chair', {'parent': 'create:block/bitsnbobs/%sitem' % p})
        mp = []
        m = lambda part: 'create:bitsnbobs/%s%s' % (p, part)
        for f, a in {'south': 0, 'west': 90, 'north': 180, 'east': 270}.items():   # Direction#toYRot
            y0 = lambda off, a=a: (a + off) % 360
            def part(model_name, rot, **when):
                cond = {'facing': f}
                cond.update({k: str(v).lower() for k, v in when.items()})
                ap = {'model': m(model_name)}
                if rot:
                    ap['y'] = rot
                mp.append({'when': cond, 'apply': ap})
            base_rot = y0(180)
            part('base', base_rot, corner=False)
            part('base', base_rot, corner=True, left_arm=False, right_arm=False, inverted_corner=False)
            part('base', base_rot, corner=True, left_arm=True, right_arm=True, inverted_corner=False)
            part('base', base_rot, corner=True, inverted_corner=True)
            part('corner', base_rot, corner=True, left_arm=False, right_arm=True, inverted_corner=False)
            part('corner', y0(90), corner=True, left_arm=True, right_arm=False, inverted_corner=False)
            part('left_arm', base_rot, left_arm=True, corner=False, inverted_corner=False)
            part('right_arm', base_rot, right_arm=True, corner=False, inverted_corner=False)
            # rounded backs (neither flat nor forced flat)
            for lr, rot in (((False, True), y0(270)), ((True, False), y0(90))):
                part('back', rot, left_arm=lr[0], right_arm=lr[1], corner=True, back_flat=False, forced_back_flat=False, inverted_corner=False)
                part('back', base_rot, left_arm=lr[0], right_arm=lr[1], corner=True, back_flat=False, forced_back_flat=False, inverted_corner=False)
            part('back', base_rot, back_flat=False, forced_back_flat=False, corner=False, inverted_corner=False)
            # flat backs: back_flat OR forced_back_flat
            for flag in ('back_flat', 'forced_back_flat'):
                other = 'forced_back_flat' if flag == 'back_flat' else 'back_flat'
                for ov in ((False, True) if flag == 'back_flat' else (False,)):
                    w = {flag: True, other: ov}
                    part('back_flat_trimmed_left', y0(270), corner=True, left_arm=False, right_arm=True, inverted_corner=False, **w)
                    part('back_flat_trimmed_right', y0(90), corner=True, left_arm=True, right_arm=False, inverted_corner=False, **w)
                    part('back_flat', base_rot, corner=False, inverted_corner=False, **w)
                    part('back_flat', base_rot, corner=True, left_arm=False, right_arm=False, inverted_corner=False, **w)
                    part('back_flat', base_rot, corner=True, left_arm=True, right_arm=True, inverted_corner=False, **w)
                    part('back_flat_trimmed_right', base_rot, corner=True, left_arm=False, right_arm=True, inverted_corner=False, **w)
                    part('back_flat_trimmed_left', base_rot, corner=True, left_arm=True, right_arm=False, inverted_corner=False, **w)
        state(dye + '_chair', {'multipart': mp})


def models_misc():
    # throttle lever: housing (block) + handle (rendered turning)
    tx = {'body': 'create:block/throttle_lever_body', 'handle': 'create:block/throttle_lever_handle', 'particle': 'create:block/throttle_lever_body'}
    housing = [box((2.75, 0, 0.275), (13.25, 1, 15.725), '#body'), box((3, 1, 1), (13, 9, 15), '#body'),
               box((2.75, 1, 0.275), (13.25, 9.5, 15.725), '#body', faces=('north', 'south', 'east', 'west')),
               box((3.125, 1, 4), (12.875, 7.978, 12), '#body', faces=('up',))]
    handle = [box((13.525, 0, 6), (13.525, 13, 10), '#handle', faces=('east', 'west')), box((2.475, 0, 6), (2.475, 13, 10), '#handle', faces=('east', 'west')),
              box((2.025, 1.025, 6), (13.975, 5.025, 10), '#body'), box((1, 2, 7), (15, 4, 9), '#body'),
              box((1, 10, 7), (15, 12, 9), '#handle', rot={'angle': 45, 'axis': 'x', 'origin': [8, 11, 8]})]
    model('throttle/housing', {'parent': 'block/block', 'textures': tx, 'elements': housing})
    model('throttle/handle', {'parent': 'block/block', 'textures': tx, 'elements': handle})
    tilted = []
    for e in handle:
        e = json.loads(json.dumps(e))
        if 'rotation' not in e:
            e['rotation'] = {'angle': -45, 'axis': 'x', 'origin': [8, 6, 8]}
        tilted.append(e)
    model('throttle/item', {'parent': 'block/block', 'textures': tx, 'elements': housing + tilted})
    variants = {}
    for face_, x in (('floor', 0), ('wall', 90), ('ceiling', 180)):
        for f, a in HFACING.items():
            y = (a + 180) % 360
            # 1.12 horizontal angle: south 0, west 90, north 180, east 270
            ang = {'south': 0, 'west': 90, 'north': 180, 'east': 270}[f]
            y = (ang + 180) % 360
            variants['face=%s,facing=%s' % (face_, f)] = dict({'model': 'create:bitsnbobs/throttle/housing'}, **({'x': x} if x else {}), **({'y': y} if y else {}))
    state('throttle_lever', {'variants': variants})
    item('throttle_lever', {'parent': 'create:block/bitsnbobs/throttle/item'})

    # flywheel bearing: our bearing top/bottom, brass coloured, with a dark large cog round the middle
    ftx = {'side': 'create:block/flywheel_bearing_side', 'top': 'create:block/bearing_top', 'cog': 'create:block/flywheel_dark_cog',
           'particle': 'create:block/flywheel_bearing_side'}
    fb = [box((0, 0, 0), (16, 6, 16), '#side', per={'up': '#top', 'down': '#top'}), box((0, 10, 0), (16, 12, 16), '#side', per={'up': '#top', 'down': '#top'}),
          box((0, 12, 0), (16, 16, 16), '#side', per={'up': '#top'}), box((1, 6, 1), (15, 10, 15), '#cog')]
    for ang in (0, 45):
        fb.append(box((-2, 6.5 + (0.025 if ang else 0), -2), (18, 9.5 - (0.025 if ang else 0), 18), '#cog', rot={'angle': ang, 'axis': 'y', 'origin': [8, 8, 8]} if ang else None))
    for ang in (0, 22.5, -22.5, 45):
        fb.append(box((-7, 6.025, 6.5), (23, 9.975, 9.5), '#cog', rot={'angle': ang, 'axis': 'y', 'origin': [8, 8, 8]} if ang else None))
        fb.append(box((6.5, 6.025, -7), (9.5, 9.975, 23), '#cog', rot={'angle': ang, 'axis': 'y', 'origin': [8, 8, 8]} if ang else None))
    model('flywheel_bearing/block', {'parent': 'block/block', 'textures': ftx, 'elements': fb})
    bs = load_json('blockstates/bearing.json')
    for k, v in bs['variants'].items():
        v['model'] = 'create:bitsnbobs/flywheel_bearing/block'
    state('flywheel_bearing', bs)
    item('flywheel_bearing', {'parent': 'create:block/bitsnbobs/flywheel_bearing/block'})

    # carriage: a casing tray with a hanger arm to the chain above
    ctx = {'body': 'create:block/carriage_body', 'pad': 'minecraft:blocks/planks_spruce', 'iron': 'create:block/throttle_lever_handle', 'particle': 'create:block/carriage_body'}
    car = [box((0, 0, 0), (16, 10, 16), '#body'), box((1, 10, 5), (5, 12, 11), '#pad'), box((11, 10, 5), (15, 12, 11), '#pad'),
           box((5, 10, 1), (11, 12, 5), '#pad'), box((5, 10, 11), (11, 12, 15), '#pad'),
           box((12.07567, 10.84664, 7), (12.07567, 18.84664, 9), '#iron', faces=('east', 'west'), rot={'angle': 22.5, 'axis': 'z', 'origin': [12, 11, 8]}),
           box((3.92433, 10.84664, 7), (3.92433, 18.84664, 9), '#iron', faces=('east', 'west'), rot={'angle': -22.5, 'axis': 'z', 'origin': [4, 11, 8]}),
           box((6.5, 18.5, 6.5), (9.5, 21.5, 9.5), '#iron'), box((5.5, 20.5, 8), (10.5, 26.5, 8), '#iron', faces=('north', 'south'))]
    model('carriage/block', {'parent': 'block/block', 'textures': ctx, 'elements': car})
    state('cogwheel_chain_carriage', {'variants': {'facing=%s' % f: dict({'model': 'create:bitsnbobs/carriage/block'}, **({'y': (a) % 360} if a else {})) for f, a in HFACING.items()}})
    item('cogwheel_chain_carriage', {'parent': 'create:block/bitsnbobs/carriage/block'})

    # struts: anchor plates + item
    for kind, tex in (('girder_strut', 'create:block/strut_girder'), ('weathered_girder_strut', 'create:block/weathered_girder'), ('cable_girder_strut', 'create:block/strut_cable')):
        stx = {'plate': 'create:block/deco/girder_end' if 'cable' not in kind else 'create:block/throttle_lever_body', 'beam': tex, 'particle': tex}
        if kind == 'weathered_girder_strut':
            stx['plate'] = 'create:block/deco/weathered_girder_end'
        if 'cable' in kind:
            els = [box((4, 0, 4), (12, 3, 12), '#plate'), box((7, 3, 5), (9, 5, 11), '#plate')]
        else:
            els = [box((3, 0, 3), (13, 4, 13), '#plate'), box((6, 4, 4), (10, 6, 12), '#beam')]
        model('strut/' + kind, {'parent': 'block/block', 'textures': stx, 'elements': els})
        state(kind, {'variants': {'facing=%s' % f: dict({'model': 'create:bitsnbobs/strut/' + kind}, **({'x': x} if x else {}), **({'y': y} if y else {})) for f, (x, y) in FACING6.items()}})
        if 'cable' not in kind:
            beam = [box((6, 4, 2), (10, 12, 14), '#beam'), box((4, 2, 2), (12, 4, 14), '#beam'), box((4, 12, 2), (12, 14, 14), '#beam'),
                    box((3, 1, -1), (13, 15, 2), '#plate'), box((3, 1, 14), (13, 15, 17), '#plate')]
        else:
            beam = [box((7.5, 7.5, 3), (8.5, 8.5, 13), '#beam'), box((4, 4, -1), (12, 12, 3), '#plate'), box((4, 4, 13), (12, 12, 17), '#plate')]
        model('strut/%s_item' % kind, {'parent': 'block/block', 'textures': stx, 'elements': beam})
        item(kind, {'parent': 'create:block/bitsnbobs/strut/%s_item' % kind})

    # grating
    model('grating/block', {'parent': 'block/cube_all', 'textures': {'all': 'create:block/industrial_grating'}})
    state('industrial_grating', {'variants': {'normal': {'model': 'create:bitsnbobs/grating/block'}}})
    item('industrial_grating', {'parent': 'create:block/bitsnbobs/grating/block'})
    model('grating/panel', {'parent': 'block/block', 'textures': {'g': 'create:block/industrial_grating', 'particle': 'create:block/industrial_grating'},
                            'elements': [box((0, 0, 0), (16, 3, 16), '#g')]})
    # the panel lies on the face it was placed against: facing = away from that face, panel at the far side
    state('industrial_grating_panel', {'variants': {'facing=%s' % f: dict({'model': 'create:bitsnbobs/grating/panel'}, **({'x': x} if x else {}), **({'y': y} if y else {}))
                                                    for f, (x, y) in {'up': (0, 0), 'down': (180, 0), 'north': (270, 0), 'south': (270, 180), 'east': (270, 90), 'west': (270, 270)}.items()}})
    item('industrial_grating_panel', {'parent': 'create:block/bitsnbobs/grating/panel'})

    # truss + truss shaft / pipe
    ttx = {'t': 'create:block/industrial_truss', 'particle': 'create:block/industrial_truss'}
    truss = [box((2, 0, 2), (14, 16, 14), '#t', faces=('north', 'east', 'south', 'west')),
             box((0, 0, 0), (3, 16, 3), '#t'), box((13, 0, 0), (16, 16, 3), '#t'), box((0, 0, 13), (3, 16, 16), '#t'), box((13, 0, 13), (16, 16, 16), '#t')]
    model('truss/truss', {'parent': 'block/block', 'textures': ttx, 'elements': truss})
    state('industrial_truss', {'variants': {'axis=y': {'model': 'create:bitsnbobs/truss/truss'}, 'axis=x': {'model': 'create:bitsnbobs/truss/truss', 'x': 90, 'y': 90},
                                            'axis=z': {'model': 'create:bitsnbobs/truss/truss', 'x': 90}}})
    item('industrial_truss', {'parent': 'create:block/bitsnbobs/truss/truss'})
    state('industrial_truss_shaft', {'variants': {'axis=y': {'model': 'create:bitsnbobs/truss/truss'}, 'axis=x': {'model': 'create:bitsnbobs/truss/truss', 'x': 90, 'y': 90},
                                                  'axis=z': {'model': 'create:bitsnbobs/truss/truss', 'x': 90}}})
    ptx = {'p': 'create:block/pipes', 'particle': 'create:block/pipes'}
    model('truss/pipe_core', {'parent': 'block/block', 'textures': ptx, 'elements': [box((4, 4, 4), (12, 12, 12), '#p')]})
    model('truss/pipe_arm', {'parent': 'block/block', 'textures': ptx, 'elements': [box((4, 12, 4), (12, 16, 12), '#p', faces=('north', 'east', 'south', 'west', 'up'))]})
    mp = [{'apply': {'model': 'create:bitsnbobs/truss/truss'}}, {'apply': {'model': 'create:bitsnbobs/truss/pipe_core'}}]
    for f, (x, y) in FACING6.items():
        mp.append({'when': {f: 'true'}, 'apply': dict({'model': 'create:bitsnbobs/truss/pipe_arm'}, **({'x': x} if x else {}), **({'y': y} if y else {}))})
    state('industrial_truss_pipe', {'multipart': mp})

    # tiles, slabs, stairs, walls
    variants = {}
    for s in STONES:
        t = 'create:block/tiles/' + s
        model('tiles/' + s, {'parent': 'block/cube_all', 'textures': {'all': t}})
        variants['stone=' + s] = {'model': 'create:bitsnbobs/tiles/' + s}
        item(s + '_tiles', {'parent': 'create:block/bitsnbobs/tiles/' + s})
        model('tiles/%s_slab' % s, {'parent': 'block/half_slab', 'textures': {'bottom': t, 'top': t, 'side': t}})
        model('tiles/%s_slab_top' % s, {'parent': 'block/upper_slab', 'textures': {'bottom': t, 'top': t, 'side': t}})
        state(s + '_tile_slab', {'variants': {'type=bottom': {'model': 'create:bitsnbobs/tiles/%s_slab' % s}, 'type=top': {'model': 'create:bitsnbobs/tiles/%s_slab_top' % s},
                                              'type=double': {'model': 'create:bitsnbobs/tiles/' + s}}})
        item(s + '_tile_slab', {'parent': 'create:block/bitsnbobs/tiles/%s_slab' % s})
        for kind, parent in (('stairs', 'block/stairs'), ('inner_stairs', 'block/inner_stairs'), ('outer_stairs', 'block/outer_stairs')):
            model('tiles/%s_%s' % (s, kind), {'parent': parent, 'textures': {'bottom': t, 'top': t, 'side': t}})
        state(s + '_tile_stairs', stairs_state('create:bitsnbobs/tiles/' + s))
        item(s + '_tile_stairs', {'parent': 'create:block/bitsnbobs/tiles/%s_stairs' % s})
        model('tiles/%s_wall_post' % s, {'parent': 'block/wall_post', 'textures': {'wall': t}})
        model('tiles/%s_wall_side' % s, {'parent': 'block/wall_side', 'textures': {'wall': t}})
        model('tiles/%s_wall_inventory' % s, {'parent': 'block/wall_inventory', 'textures': {'wall': t}})
        state(s + '_tile_wall', {'multipart': [
            {'when': {'up': 'true'}, 'apply': {'model': 'create:bitsnbobs/tiles/%s_wall_post' % s}},
            {'when': {'north': 'true'}, 'apply': {'model': 'create:bitsnbobs/tiles/%s_wall_side' % s, 'uvlock': True}},
            {'when': {'east': 'true'}, 'apply': {'model': 'create:bitsnbobs/tiles/%s_wall_side' % s, 'y': 90, 'uvlock': True}},
            {'when': {'south': 'true'}, 'apply': {'model': 'create:bitsnbobs/tiles/%s_wall_side' % s, 'y': 180, 'uvlock': True}},
            {'when': {'west': 'true'}, 'apply': {'model': 'create:bitsnbobs/tiles/%s_wall_side' % s, 'y': 270, 'uvlock': True}}]})
        item(s + '_tile_wall', {'parent': 'create:block/bitsnbobs/tiles/%s_wall_inventory' % s})
    state('tiles', {'variants': variants})


VANILLA_JAR = os.path.expanduser('~/.gradle/caches/forge_gradle/minecraft_repo/versions/1.12.2/client.jar')


def stairs_state(prefix):
    """vanilla 1.12's stairs blockstate layout (read from the game jar), pointed at our stairs models"""
    import zipfile
    with zipfile.ZipFile(VANILLA_JAR) as z:
        bs = json.loads(z.read('assets/minecraft/blockstates/oak_stairs.json').decode())
    txt = json.dumps(bs).replace('"oak_stairs"', '"%s_stairs"' % prefix).replace('"oak_inner_stairs"', '"%s_inner_stairs"' % prefix) \
        .replace('"oak_outer_stairs"', '"%s_outer_stairs"' % prefix)
    return json.loads(txt)


# ------------------------------------------------------------------------------------------------ render-only parts
def gigantic_obj():
    """our own gargantuan cogwheel: 40 plank teeth on a stripped-wood disc with a metal band, 5 blocks across"""
    V, VT, F = [], [], []
    cur = {'mat': None}

    def quad(ps, uvs, mat, centre=None):
        if centre is not None:   # wind counter-clockwise seen from outside (normal away from the box centre)
            a, b, c = ps[0], ps[1], ps[2]
            u = [b[i] - a[i] for i in range(3)]
            v = [c[i] - a[i] for i in range(3)]
            n = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]]
            fc = [sum(p[i] for p in ps) / 4 for i in range(3)]
            if sum(n[i] * (fc[i] - centre[i]) for i in range(3)) < 0:
                ps, uvs = ps[::-1], uvs[::-1]
        idx = []
        for p, uv in zip(ps, uvs):
            V.append(p)
            VT.append(uv)
            idx.append(len(V))
        F.append((mat, idx))

    def boxr(cx, cz, w, d, y0, y1, ang, mat, faces='all'):
        """box centred at (cx, cz) in block-centre pixels, w along the radial dir, d tangential, turned by ang"""
        c, s = math.cos(ang), math.sin(ang)
        corners = []
        for (a, b) in ((-w / 2, -d / 2), (w / 2, -d / 2), (w / 2, d / 2), (-w / 2, d / 2)):
            corners.append((cx + a * c - b * s, cz + a * s + b * c))
        def P(xz, y):
            return ((xz[0] + 8) / 16.0, y / 16.0, (xz[1] + 8) / 16.0)
        ctr = ((cx + 8) / 16.0, (y0 + y1) / 32.0, (cz + 8) / 16.0)
        top = [P(corners[i], y1) for i in (0, 3, 2, 1)]
        bot = [P(corners[i], y0) for i in (0, 1, 2, 3)]
        uv4 = [(0, 0), (0, 1), (1, 1), (1, 0)]
        quad(top, [(0, 0), (0, d / 16), (w / 16, d / 16), (w / 16, 0)], mat, ctr)
        quad(bot, [(0, 0), (w / 16, 0), (w / 16, d / 16), (0, d / 16)], mat, ctr)
        h = (y1 - y0) / 16
        for i in range(4):
            a, b = corners[i], corners[(i + 1) % 4]
            L = math.hypot(b[0] - a[0], b[1] - a[1]) / 16
            quad([P(a, y0), P(b, y0), P(b, y1), P(a, y1)], [(0, h), (min(1, L), h), (min(1, L), 0), (0, 0)], mat, ctr)

    # teeth (40), the band ring segments, the disc segments, the hub + shaft
    for i in range(40):
        a = 2 * math.pi * i / 40
        boxr(36 * math.cos(a), 36 * math.sin(a), 8, 4.5, 5, 11, a, 'planks')
    for i in range(24):
        a = 2 * math.pi * (i + 0.5) / 24
        boxr(30 * math.cos(a), 30 * math.sin(a), 4, 8.2, 4, 12, a, 'band')
    for i in range(16):
        a = 2 * math.pi * (i + 0.5) / 16
        boxr(17 * math.cos(a), 17 * math.sin(a), 22, 7.2, 6, 10, a, 'disc')
    for i in range(6):
        a = 2 * math.pi * i / 6
        boxr(15 * math.cos(a), 15 * math.sin(a), 26, 2.5, 6.5, 9.8, a, 'band')
    boxr(0, 0, 10, 10, 3, 13, 0, 'band')
    boxr(0, 0, 4, 4, 0, 16, 0, 'shaft')
    out = ['# Create Legacy+ - gargantuan cogwheel, generated by tools/gen_bitsnbobs_wave2.py (our own geometry)',
           'mtllib gigantic_cogwheel.mtl', 'o gigantic_cogwheel']
    for v in V:
        out.append('v %.5f %.5f %.5f' % v)
    for t in VT:
        out.append('vt %.5f %.5f' % (max(0, min(1, t[0])), max(0, min(1, t[1]))))
    last = None
    for mat, idx in F:
        if mat != last:
            out.append('usemtl ' + mat)
            last = mat
        out.append('f ' + ' '.join('%d/%d' % (i, i) for i in idx))
    d = os.path.join(MODELS, 'block', 'bitsnbobs')
    os.makedirs(d, exist_ok=True)
    with open(os.path.join(d, 'gigantic_cogwheel.obj'), 'w') as f:
        f.write('\n'.join(out) + '\n')
    with open(os.path.join(d, 'gigantic_cogwheel.mtl'), 'w') as f:
        f.write('newmtl planks\nmap_Kd minecraft:blocks/planks_spruce\nnewmtl band\nmap_Kd create:block/gigantic_cog_band\n'
                'newmtl disc\nmap_Kd create:block/flanged_cogwheel_top\nnewmtl shaft\nmap_Kd create:block/shaft\n')


def render_states():
    rot = {'y': {}, 'x': {'x': 90, 'y': 90}, 'z': {'x': 90}}
    parts = {
        'small_flanged_shaftless': 'create:bitsnbobs/small_flanged_cogwheel_shaftless',
        'large_flanged_shaftless': 'create:bitsnbobs/large_flanged_cogwheel_shaftless',
        'throttle_handle': 'create:bitsnbobs/throttle/handle',
        'gigantic_cogwheel': 'create:bitsnbobs/gigantic_cogwheel.obj',
        'strut_girder': 'create:bitsnbobs/strut/girder_strut',
        'strut_weathered': 'create:bitsnbobs/strut/weathered_girder_strut',
        'strut_cable': 'create:bitsnbobs/strut/cable_girder_strut',
        'headlamp': 'create:bitsnbobs/headlamp/lamp',
        'headlamp_on': 'create:bitsnbobs/headlamp/lamp_on',
    }
    variants = {}
    for part, m in parts.items():
        for axis, r in rot.items():
            if part.endswith('shaftless') or part == 'gigantic_cogwheel':
                variants['axis=%s,part=%s' % (axis, part)] = [dict({'model': m}, **r)]
            else:
                variants['axis=%s,part=%s' % (axis, part)] = [{'model': m}]
    g.save_json({'forge_marker': 1, 'variants': variants}, os.path.join(STATES, 'bitsnbobs_render.json'))
    # shaftless flanged cogwheels for the encased ones
    for k in ('small', 'large'):
        with open(os.path.join(MODELS, 'block', 'bitsnbobs', '%s_flanged_cogwheel.json' % k)) as f:
            m = json.load(f)
        m['elements'] = [e for e in m['elements'] if e.get('name') != 'Axis']
        g.save_json(m, os.path.join(MODELS, 'block', 'bitsnbobs', '%s_flanged_cogwheel_shaftless.json' % k))
    # satellites / gigantic block: particle only (the renderer draws it)
    model('gigantic/particle', {'textures': {'particle': 'minecraft:blocks/planks_spruce'}})
    state('gigantic_cogwheel', {'variants': {'axis=%s' % a: {'model': 'create:bitsnbobs/gigantic/particle'} for a in 'xyz'}})
    state('gigantic_cogwheel_satellite', {'variants': {'facing=%s' % f: {'model': 'create:bitsnbobs/gigantic/particle'} for f in FACING6}})
    item('gigantic_cogwheel', {'parent': 'create:block/bitsnbobs/gigantic/item'})
    # item: a smaller stand-in model of the gargantuan cog (3 blocks wide fits the slot at 0.25 scale)
    els = []
    for i in range(8):
        a = i * 45
        els.append({'from': [-14, 5, 6.5], 'to': [30, 11, 9.5], 'rotation': {'angle': [0, 45, -45, 22.5, -22.5, 0, 0, 0][i] if i < 5 else 0, 'axis': 'y', 'origin': [8, 8, 8]},
                    'faces': {f: {'texture': '#planks'} for f in ('north', 'east', 'south', 'west', 'up', 'down')}})
    els = els[:5] + [{'from': [6.5, 5, -14], 'to': [9.5, 11, 30], 'faces': {f: {'texture': '#planks'} for f in ('north', 'east', 'south', 'west', 'up', 'down')}}]
    els.append({'from': [-10, 6, -10], 'to': [26, 10, 26], 'rotation': {'angle': 45, 'axis': 'y', 'origin': [8, 8, 8]}, 'faces': {f: {'texture': '#disc'} for f in ('north', 'east', 'south', 'west', 'up', 'down')}})
    els.append({'from': [-10, 6, -10], 'to': [26, 10, 26], 'faces': {f: {'texture': '#disc'} for f in ('north', 'east', 'south', 'west', 'up', 'down')}})
    els.append({'from': [6, 0, 6], 'to': [10, 16, 10], 'faces': {f: {'texture': '#shaft'} for f in ('north', 'east', 'south', 'west', 'up', 'down')}})
    model('gigantic/item', {'parent': 'block/block', 'textures': {'planks': 'minecraft:blocks/planks_spruce', 'disc': 'create:block/flanged_cogwheel_top', 'shaft': 'create:block/shaft',
                                                                  'particle': 'minecraft:blocks/planks_spruce'},
                            'display': {'gui': {'rotation': [30, 225, 0], 'scale': [0.3, 0.3, 0.3]}, 'fixed': {'scale': [0.25, 0.25, 0.25]},
                                        'ground': {'scale': [0.15, 0.15, 0.15]}, 'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.2, 0.2, 0.2]},
                                        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.2, 0.2, 0.2]}},
                            'elements': els})


def lang():
    p = os.path.join(ROOT, 'lang', 'en_us.lang')
    with open(p) as f:
        cur = f.read()
    marker = '# ---- Create: Bits \'n\' Bobs group, wave 2'
    if marker in cur:
        cur = cur[:cur.index(marker)].rstrip('\n') + '\n'
    names = {
        'cogwheel_chain_carriage': 'Cogwheel Chain Carriage', 'gigantic_cogwheel': 'Gargantuan Cogwheel', 'gigantic_cogwheel_satellite': 'Gargantuan Cogwheel',
        'flywheel_bearing': 'Flywheel Bearing', 'throttle_lever': 'Throttle Lever', 'lightbulb': 'Lightbulb', 'brass_lamp': 'Brass Lamp', 'headlamp': 'Headlamp',
        'nixie_board': 'Nixie Board', 'large_nixie_tube': 'Large Nixie Tube', 'weathered_metal_girder': 'Weathered Metal Girder',
        'weathered_metal_girder_encased_shaft': 'Weathered Metal Girder Encased Shaft', 'weathered_metal_bracket': 'Weathered Metal Bracket',
        'girder_strut': 'Girder Strut', 'weathered_girder_strut': 'Weathered Girder Strut', 'cable_girder_strut': 'Cable Strut',
        'industrial_grating': 'Industrial Grating', 'industrial_grating_panel': 'Industrial Grating Panel', 'industrial_truss': 'Industrial Truss',
        'industrial_truss_shaft': 'Industrial Truss', 'industrial_truss_pipe': 'Industrial Truss',
        'andesite_encased_flanged_cogwheel': 'Andesite Encased Flanged Cogwheel', 'andesite_encased_large_flanged_cogwheel': 'Andesite Encased Large Flanged Cogwheel',
        'brass_encased_flanged_cogwheel': 'Brass Encased Flanged Cogwheel', 'brass_encased_large_flanged_cogwheel': 'Brass Encased Large Flanged Cogwheel'}
    nice = lambda s: ' '.join(w.capitalize() for w in s.replace('silver', 'light_gray').split('_'))
    lines = [marker + ' (based on Create: Bits \'n\' Bobs by Industrialists of Create, MIT; our own wording) ----']
    for k, v in names.items():
        lines.append('tile.create.%s.name=%s' % (k, v))
    for d in DYES:
        lines.append('tile.create.%s_chair.name=%s Chair' % (d, nice(d)))
        lines.append('tile.create.%s_fluid_pipe.name=%s Fluid Pipe' % (d, nice(d)))
        lines.append('tile.create.%s_fluid_tank.name=%s Fluid Tank' % (d, nice(d)))
    for s in STONES:
        lines.append('tile.create.%s_tiles.name=%s Tiles' % (s, nice(s)))
        lines.append('tile.create.%s_tile_slab.name=%s Tile Slab' % (s, nice(s)))
        lines.append('tile.create.%s_tile_stairs.name=%s Tile Stairs' % (s, nice(s)))
        lines.append('tile.create.%s_tile_wall.name=%s Tile Wall' % (s, nice(s)))
    lines += [
        'create.bitsnbobs.chain.riding_hint=Hanging on - sneak to let go',
        'create.bitsnbobs.chain.partial_edit_hint=Putting a cogwheel into the chain - click where it goes (sneak to stop)',
        'create.bitsnbobs.carriage.no_chain_to_attach_to=No chain drive just above to hang from',
        'create.bitsnbobs.strut.first=First end marked - click the other end (sneak to start over)',
        'create.bitsnbobs.strut.too_far=The ends must be different and at most 16 blocks apart',
        'create.bitsnbobs.strut.not_enough=This strut needs %s struts',
        'create.bitsnbobs.flywheel.stats=Flywheel:',
        'create.bitsnbobs.flywheel.angular_mass=Angular mass:',
        'create.bitsnbobs.flywheel.mass.none=(none)', 'create.bitsnbobs.flywheel.mass.super_light=(very light)', 'create.bitsnbobs.flywheel.mass.light=(light)',
        'create.bitsnbobs.flywheel.mass.medium=(medium)', 'create.bitsnbobs.flywheel.mass.heavy=(heavy)', 'create.bitsnbobs.flywheel.mass.super_heavy=(very heavy)',
        'create.bitsnbobs.flywheel.mass.absurdly_heavy=(ridiculously heavy)',
    ]
    with open(p, 'w') as f:
        f.write(cur.rstrip('\n') + '\n\n' + '\n'.join(lines) + '\n')


def recipes():
    ore = lambda o: {'type': 'forge:ore_dict', 'ore': o}
    it = lambda i, d=None: dict({'item': i}, **({'data': d} if d is not None else {}))
    R = g.recipe
    R('cogwheel_chain_carriage', {'type': 'minecraft:crafting_shaped', 'pattern': ['PN', 'W ', 'C '], 'key': {'P': ore('plateIron'), 'N': ore('nuggetIron'), 'W': it('minecraft:wool', 32767), 'C': it('create:casing', 0)},
                                  'result': {'item': 'create:cogwheel_chain_carriage'}})
    R('flywheel_bearing', {'type': 'minecraft:crafting_shaped', 'pattern': [' S ', 'ACA', ' G '], 'key': {'S': it('minecraft:wooden_slab', 32767), 'A': it('create:ingredient', 15),
                           'C': it('create:casing', 2), 'G': it('create:cogwheel_large')}, 'result': {'item': 'create:flywheel_bearing'}})
    R('gigantic_cogwheel', {'type': 'minecraft:crafting_shaped', 'pattern': ['LLL', 'LCL', 'LLL'], 'key': {'L': it('create:cogwheel_large'), 'C': ore('plankWood')},
                            'result': {'item': 'create:gigantic_cogwheel'}})
    R('throttle_lever', {'type': 'minecraft:crafting_shaped', 'pattern': ['S', 'A'], 'key': {'S': ore('stickWood'), 'A': it('create:ingredient', 15)}, 'result': {'item': 'create:throttle_lever'}})
    R('lightbulb', {'type': 'minecraft:crafting_shapeless', 'ingredients': [ore('dustRedstone'), ore('dustGlowstone'), ore('blockGlass')], 'result': {'item': 'create:lightbulb', 'count': 3}})
    R('brass_lamp', {'type': 'minecraft:crafting_shaped', 'pattern': ['B', 'L'], 'key': {'B': ore('plateBrass'), 'L': it('create:lightbulb')}, 'result': {'item': 'create:brass_lamp'}})
    R('headlamp', {'type': 'minecraft:crafting_shapeless', 'ingredients': [it('create:lightbulb')], 'result': {'item': 'create:headlamp', 'count': 2}})
    R('nixie_board', {'type': 'minecraft:crafting_shaped', 'pattern': ['QQQ', 'QQQ', ' P '], 'key': {'Q': it('create:ingredient', 4), 'P': ore('plateIron')}, 'result': {'item': 'create:nixie_board', 'count': 8}})
    R('large_nixie_tube', {'type': 'minecraft:crafting_shaped', 'pattern': ['QQ', 'QQ', 'PP'], 'key': {'Q': it('create:ingredient', 4), 'P': ore('plateIron')}, 'result': {'item': 'create:large_nixie_tube', 'count': 4}})
    R('girder_strut', {'type': 'minecraft:crafting_shaped', 'pattern': ['A  ', 'GGG', '  A'], 'key': {'A': it('create:ingredient', 15), 'G': it('create:metal_girder')}, 'result': {'item': 'create:girder_strut', 'count': 6}})
    R('weathered_girder_strut', {'type': 'minecraft:crafting_shaped', 'pattern': ['A  ', 'GGG', '  A'], 'key': {'A': it('create:ingredient', 15), 'G': it('create:weathered_metal_girder')}, 'result': {'item': 'create:weathered_girder_strut', 'count': 6}})
    R('cable_girder_strut', {'type': 'minecraft:crafting_shaped', 'pattern': ['A  ', 'GGG', '  A'], 'key': {'A': it('create:ingredient', 15), 'G': ore('nuggetIron')}, 'result': {'item': 'create:cable_girder_strut', 'count': 6}})
    R('industrial_truss', {'type': 'minecraft:crafting_shaped', 'pattern': ['PPP', 'NNN', 'PPP'], 'key': {'P': ore('plateIron'), 'N': ore('nuggetIron')}, 'result': {'item': 'create:industrial_truss', 'count': 8}})
    R('industrial_grating', {'type': 'minecraft:crafting_shaped', 'pattern': ['NBN', 'BNB', 'NBN'], 'key': {'N': ore('nuggetIron'), 'B': it('minecraft:iron_bars')}, 'result': {'item': 'create:industrial_grating', 'count': 8}})
    R('industrial_grating_panel', {'type': 'minecraft:crafting_shaped', 'pattern': ['GGG'], 'key': {'G': it('create:industrial_grating')}, 'result': {'item': 'create:industrial_grating_panel', 'count': 6}})
    R('industrial_grating_from_panels', {'type': 'minecraft:crafting_shaped', 'pattern': ['P', 'P'], 'key': {'P': it('create:industrial_grating_panel')}, 'result': {'item': 'create:industrial_grating'}})
    for i, d in enumerate(DYES):
        R('%s_chair' % d, {'type': 'minecraft:crafting_shapeless', 'ingredients': [it('minecraft:wool', i), ore('stairWood')], 'result': {'item': 'create:%s_chair' % d}})
    src = {'andesite': it('minecraft:stone', 6), 'diorite': it('minecraft:stone', 4), 'granite': it('minecraft:stone', 2)}
    orestone = ['asurine', 'crimsite', 'limestone', 'ochrum', 'scorchia', 'scoria', 'veridium']
    for i, s in enumerate(STONES):
        stone = src[s] if s in src else it('create:cut_orestone', orestone.index(s))
        R('%s_tiles' % s, {'type': 'minecraft:crafting_shaped', 'pattern': ['SS', 'SS'], 'key': {'S': stone}, 'result': {'item': 'create:tiles', 'data': i, 'count': 4}})
        T = it('create:tiles', i)
        R('%s_tile_slab' % s, {'type': 'minecraft:crafting_shaped', 'pattern': ['TTT'], 'key': {'T': T}, 'result': {'item': 'create:%s_tile_slab' % s, 'count': 6}})
        R('%s_tile_stairs' % s, {'type': 'minecraft:crafting_shaped', 'pattern': ['T  ', 'TT ', 'TTT'], 'key': {'T': T}, 'result': {'item': 'create:%s_tile_stairs' % s, 'count': 4}})
        R('%s_tile_wall' % s, {'type': 'minecraft:crafting_shaped', 'pattern': ['TTT', 'TTT'], 'key': {'T': T}, 'result': {'item': 'create:%s_tile_wall' % s, 'count': 6}})


def main():
    weathered()
    dyed()
    woods()
    encased_flanged()
    tex_lights()
    tex_nixie()
    tex_chairs()
    tex_misc()
    models_lights()
    models_nixie()
    models_chairs()
    models_misc()
    gigantic_obj()
    render_states()
    lang()
    recipes()


if __name__ == '__main__':
    main()
