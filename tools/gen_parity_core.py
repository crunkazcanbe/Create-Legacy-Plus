#!/usr/bin/env python3
"""Create Legacy+ core parity pass (12-09): textures, models, blockstates, item models, crafting recipes and lang for
  * Bits 'n' Bobs: industrial / weathered iron encased shaft + cogs + flanged cogs, encased piston extension poles (x4)
  * Create Simulated: nameplate + portable engine (dye = tint), gyroscopic mechanism, incomplete items
  * Clockwork: nyx / wanderlite sets, ores, crystal / cube / matrix, goo, slicker, balloon casing (+ encased shaft),
    lodefocus, meteor spawner, aeronaut suit, radiator, heat exchanger, steam extractor, universal shaft, clampotron,
    combobulator, thinkable relay, thinkable, rope knot, lubricant, compressible shaft, triode, incomplete items.
Upstream art (Clockwork, Simulated) is All Rights Reserved and BnB's is only looked at: everything here is drawn with PIL
in this port's palette. Reused bases are our own Create-6cd9c9be-era textures (casings, shaft, cog side), recoloured.

Run from the repo root:  python3 tools/gen_parity_core.py
"""
import json
import math
import os
import random
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_aeronautics as ga      # noqa: E402
import gen_clockwork as gc        # noqa: E402
import gen_loconautics4 as gl4    # noqa: E402

c4, el, faces = ga.c4, ga.el, ga.faces
ROOT, TEX, MODELS, STATES, LANG = ga.ROOT, ga.TEX, ga.MODELS, ga.STATES, ga.LANG
RECIPES = os.path.join(ROOT, 'recipes', 'parity')
IRON, BRASS, ANDESITE, COPPER = ga.IRON, ga.BRASS, ga.ANDESITE, gc.ga.ANDESITE
COPPER = [(92, 46, 30), (140, 72, 46), (190, 106, 70), (226, 146, 100), (246, 190, 150)]
NYX = [(10, 8, 18), (22, 18, 36), (36, 30, 56), (52, 44, 78), (74, 64, 106)]
WAND = [(30, 80, 120), (50, 130, 180), (90, 190, 230), (160, 230, 250), (230, 252, 255)]
GOO = [(20, 70, 140), (40, 110, 200), (80, 160, 240), (150, 210, 255)]
CANVAS = gc.CANVAS
WOOD = ga.WOOD
DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'light_gray', 'cyan', 'purple',
        'blue', 'brown', 'green', 'red', 'black']
LANG_LINES = []


def L(k, v):
    LANG_LINES.append('%s=%s' % (k, v))


def tex(name):
    return 'create:block/parity/' + name


def save(img, name):
    ga.save_png(img, 'block/parity/' + name)
    return img


def save_item(img, name):
    ga.save_png(img, 'items/parity/' + name)
    return img


def model(name, obj):
    if 'elements' in obj and 'parent' not in obj:
        obj = dict({'parent': 'block/block'}, **obj)
    ga.save_json(obj, os.path.join(MODELS, 'block', 'parity', name + '.json'))
    return 'create:parity/' + name


def item_model(name, obj):
    ga.save_json(obj, os.path.join(MODELS, 'item', name + '.json'))


def state(name, obj):
    ga.save_json(obj, os.path.join(STATES, name + '.json'))


def recipe(name, obj):
    ga.save_json(obj, os.path.join(RECIPES, name + '.json'))


def shaped(name, pattern, key, result, count=1, data=None):
    r = {'item': result}
    if count != 1:
        r['count'] = count
    if data is not None:
        r['data'] = data
    recipe(name, {'type': 'forge:ore_shaped', 'pattern': pattern, 'key': key, 'result': r})


def shapeless(name, ings, result, count=1, data=None):
    r = {'item': result}
    if count != 1:
        r['count'] = count
    if data is not None:
        r['data'] = data
    recipe(name, {'type': 'forge:ore_shapeless', 'ingredients': ings, 'result': r})


it, ore = ga.it, ga.ore
ING = lambda i: it('create:ingredient', i)     # noqa: E731


def new(fill=(0, 0, 0, 0), size=16):
    img = Image.new('RGBA', (size, size), fill)
    return img, ImageDraw.Draw(img)


def noise(img, amount, seed):
    ga.noise(img, amount, seed)
    return img


def stone(pal, seed, amount=6):
    img, d = new(c4(pal[2]))
    rnd = random.Random(seed)
    for _ in range(28):
        x, y = rnd.randrange(16), rnd.randrange(16)
        d.point((x, y), fill=c4(pal[rnd.choice((1, 3))]))
    return noise(img, amount, seed), d


def bricks(pal, seed, rows=4):
    img, d = new(c4(pal[1]))
    h = 16 // rows
    for r in range(rows):
        off = 0 if r % 2 == 0 else 4
        for x0 in range(-8 + off, 16, 8):
            d.rectangle((x0 + 1, r * h + 1, x0 + 7, r * h + h - 1), fill=c4(pal[2]))
            d.line((x0 + 1, r * h + 1, x0 + 6, r * h + 1), fill=c4(pal[3]))
    return noise(img, 4, seed), d


def frame(pal, seed, inner=None):
    img, d = new(c4(pal[2]))
    ga.frame(d, pal)
    if inner:
        d.rectangle((3, 3, 12, 12), fill=c4(inner))
    return noise(img, 3, seed), d


def lum_recolor(path, rgb, mix=0.8):
    img = Image.open(os.path.join(TEX, path + '.png')).convert('RGBA')
    return gl4.recolor(img, rgb, mix)


# ================================================================ Bits 'n' Bobs
METALS = {'industrial_iron': (96, 100, 108), 'weathered_iron': (128, 92, 70)}


def gen_bnb():
    side_src = 'block/andesite_encased_cogwheel_side'
    for m, rgb in METALS.items():
        save(lum_recolor(side_src, rgb), m + '_encased_cogwheel_side')
        casing = 'create:block/palettes/%s_block' % m

        def tm(v, m=m, casing=casing):
            if v.endswith('andesite_casing'):
                return casing
            if v.endswith('andesite_encased_cogwheel_side'):
                return tex(m + '_encased_cogwheel_side')
            return v
        gl4.clone_tree('andesite_encased_shaft', m + '_encased_shaft', tm, 'bnb_' + m)
        gl4.clone_tree('andesite_encased_cogwheel', m + '_encased_cogwheel', tm, 'bnb_' + m)
        gl4.clone_tree('andesite_encased_large_cogwheel', m + '_encased_large_cogwheel', tm, 'bnb_' + m)
        gl4.clone_tree('andesite_encased_flanged_cogwheel', m + '_encased_flanged_cogwheel', tm, 'bnb_' + m)
        gl4.clone_tree('andesite_encased_large_flanged_cogwheel', m + '_encased_large_flanged_cogwheel', tm, 'bnb_' + m)
        nice = 'Industrial Iron' if m.startswith('industrial') else 'Weathered Iron'
        for k, lab in (('shaft', 'Shaft'), ('cogwheel', 'Cogwheel'), ('large_cogwheel', 'Large Cogwheel'), ('flanged_cogwheel', 'Flanged Cogwheel'),
                       ('large_flanged_cogwheel', 'Large Flanged Cogwheel')):
            L('tile.create.%s_encased_%s.name' % (m, k), '%s Encased %s' % (nice, lab))
    # encased piston extension poles: casing sides, end = casing rim with the pole's end (or an empty hole)
    pole_end = Image.open(os.path.join(TEX, 'block/piston/pole_end.png')).convert('RGBA')
    casings = {'andesite': 'block/andesite_casing', 'brass': 'block/brass_casing',
               'industrial_iron': 'block/palettes/industrial_iron_block', 'weathered_iron': 'block/palettes/weathered_iron_block'}
    for m, cp in casings.items():
        base = Image.open(os.path.join(TEX, cp + '.png')).convert('RGBA')
        full = base.copy()
        full.paste(pole_end.crop((4, 4, 12, 12)), (4, 4))
        save(full, m + '_encased_pole_end')
        empty = base.copy()
        d = ImageDraw.Draw(empty)
        d.rectangle((4, 4, 11, 11), fill=(18, 16, 14, 255))
        d.rectangle((5, 5, 10, 10), fill=(30, 26, 22, 255))
        save(empty, m + '_encased_pole_end_empty')
        side = 'create:' + cp
        n = '%s_encased_piston_extension_pole' % m
        for e in ('', '_empty'):
            model(n + e, {'parent': 'block/cube_column', 'textures': {'side': side, 'end': tex(m + '_encased_pole_end' + e), 'particle': side}})
        v = {}
        for ax, rot in (('x', {'x': 90, 'y': 90}), ('y', {}), ('z', {'x': 90})):
            for emp in ('false', 'true'):
                v['axis=%s,empty=%s' % (ax, emp)] = dict({'model': 'create:parity/' + n + ('_empty' if emp == 'true' else '')}, **rot)
        state(n, {'variants': v})
        L('tile.create.%s.name' % n, '%s Encased Piston Extension Pole' % m.replace('_', ' ').title())


# ================================================================ Create Simulated
def gen_simulated():
    # nameplate: neutral (white-ish) plate tinted by the dye, brass rivets + rim untinted
    plate, d = new(c4((220, 220, 220)))
    noise(plate, 5, 701)
    save(plate, 'nameplate_face')
    rim, d = new(c4(BRASS[2]))
    d.line((0, 0, 15, 0), fill=c4(BRASS[4])); d.line((0, 15, 15, 15), fill=c4(BRASS[0]))
    save(rim, 'nameplate_rim')
    for pos, (cl, cr) in {'single': (True, True), 'left': (True, False), 'middle': (False, False), 'right': (False, True)}.items():
        # drawn facing north: plate on the south wall (z 14..16), text side at z 14; LEFT end seen from the front = east (x 16)
        els = [el([0, 4, 14], [16, 12, 16], {'north': {'texture': '#face', 'tintindex': 0, 'uv': [0, 4, 16, 12]},
                                              'up': {'texture': '#rim'}, 'down': {'texture': '#rim'}, 'south': {'texture': '#face', 'tintindex': 0}})]
        els.append(el([0, 11, 13.6], [16, 12, 14], {'north': {'texture': '#rim'}, 'up': {'texture': '#rim'}, 'down': {'texture': '#rim'}}))
        els.append(el([0, 4, 13.6], [16, 5, 14], {'north': {'texture': '#rim'}, 'up': {'texture': '#rim'}, 'down': {'texture': '#rim'}}))
        if cl:
            els.append(el([15, 4, 13.6], [16, 12, 16], faces('#rim')))
        if cr:
            els.append(el([0, 4, 13.6], [1, 12, 16], faces('#rim')))
        model('nameplate_' + pos, {'textures': {'face': tex('nameplate_face'), 'rim': tex('nameplate_rim'), 'particle': tex('nameplate_rim')}, 'elements': els})
    v = {}
    for f, r in ga.DIR4.items():
        for pos in ('single', 'left', 'middle', 'right'):
            v['facing=%s,position=%s' % (f, pos)] = dict({'model': 'create:parity/nameplate_' + pos}, **r)
    state('nameplate', {'variants': v})
    item_model('nameplate', {'parent': 'create:block/parity/nameplate_single', 'display': {
        'gui': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [0.9, 0.9, 0.9]},
        'fixed': {'rotation': [0, 180, 0], 'scale': [0.8, 0.8, 0.8]},
        'thirdperson_righthand': {'rotation': [75, 180, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
        'firstperson_righthand': {'rotation': [0, 135, 0], 'scale': [0.4, 0.4, 0.4]}}})
    # portable engine: tinted body (neutral grey, dye tints it), iron frame, firebox door (lit glows), side hub, chimney
    body, d = new(c4((200, 200, 200)))
    d.rectangle((0, 0, 15, 15), outline=c4((150, 150, 150)))
    for y in (4, 9):
        d.line((1, y, 14, y), fill=c4((170, 170, 170)))
    save(noise(body, 4, 711), 'portable_engine_body')
    fr, d = frame(IRON, 712)
    save(fr, 'portable_engine_frame')
    for lit in (False, True):
        door, d = frame(IRON, 713)
        d.rectangle((3, 5, 12, 12), fill=c4(IRON[0]), outline=c4(IRON[3]))
        for x in (5, 8, 11):
            d.line((x, 6, x, 11), fill=c4((255, 170, 60) if lit else IRON[1]))
        if lit:
            d.rectangle((4, 9, 11, 11), fill=c4((255, 120, 30)))
        save(door, 'portable_engine_door' + ('_lit' if lit else ''))
    hub, d = frame(ANDESITE, 714)
    d.ellipse((4, 4, 11, 11), fill=c4(ANDESITE[1]), outline=c4(ANDESITE[0]))
    save(hub, 'portable_engine_hub')
    for lit in (False, True):
        T = {'body': tex('portable_engine_body'), 'frame': tex('portable_engine_frame'), 'door': tex('portable_engine_door' + ('_lit' if lit else '')),
             'hub': tex('portable_engine_hub'), 'particle': tex('portable_engine_frame')}
        tint = lambda t: {'texture': t, 'tintindex': 0}   # noqa: E731
        els = [el([1, 0, 1], [15, 2, 15], faces('#frame')),
               el([2, 2, 2], [14, 11, 14], {'north': {'texture': '#hub'}, 'south': {'texture': '#door'}, 'east': tint('#body'), 'west': tint('#body'),
                                             'up': tint('#body'), 'down': {'texture': '#frame'}}),
               el([1, 11, 1], [15, 12, 15], faces('#frame')),
               el([10, 12, 9], [13, 16, 12], faces('#frame'))]
        model('portable_engine' + ('_lit' if lit else ''), {'textures': T, 'elements': els})
    v = {}
    for f, r in ga.DIR4.items():
        for lit in ('false', 'true'):
            v['facing=%s,lit=%s' % (f, lit)] = dict({'model': 'create:parity/portable_engine' + ('_lit' if lit == 'true' else '')}, **r)
    state('portable_engine', {'variants': v})
    item_model('portable_engine', {'parent': 'create:block/parity/portable_engine'})
    # items
    for n, pal, seed in (('gyroscopic_mechanism', BRASS, 721), ('incomplete_gyroscopic_mechanism', IRON, 722)):
        img, d = new()
        d.ellipse((2, 2, 13, 13), outline=c4(pal[3]))
        d.ellipse((4, 5, 11, 10), outline=c4(pal[1]))
        d.line((8, 1, 8, 14), fill=c4(pal[2]))
        d.rectangle((6, 6, 9, 9), fill=c4(BRASS[3] if n.startswith('gyro') else IRON[2]))
        if n.startswith('incomplete'):
            d.rectangle((2, 12, 13, 14), fill=c4(IRON[1]))
        save_item(img, n)
        item_model(n, {'parent': 'item/generated', 'textures': {'layer0': 'create:items/parity/' + n}})
    img, d = new()
    d.rectangle((2, 4, 13, 12), fill=c4(IRON[1]), outline=c4(IRON[0]))
    d.rectangle((4, 6, 11, 10), fill=c4(IRON[3]))
    d.line((2, 12, 13, 12), fill=c4(IRON[4]))
    save_item(img, 'incomplete_engine_assembly')
    item_model('incomplete_engine_assembly', {'parent': 'item/generated', 'textures': {'layer0': 'create:items/parity/incomplete_engine_assembly'}})
    L('tile.create.nameplate.name', 'Nameplate')
    L('tile.create.portable_engine.name', 'Portable Engine')
    L('create.simulated.dyed', '%s %s')
    for c in DYES:
        key = 'silver' if c == 'light_gray' else c
        L('create.simulated.color.' + key, c.replace('_', ' ').title())
    L('create.simulated.nameplate_title', 'Nameplate')
    L('item.create.gyroscopic_mechanism.name', 'Gyroscopic Mechanism')
    L('item.create.incomplete_gyroscopic_mechanism.name', 'Incomplete Gyroscopic Mechanism')
    L('item.create.incomplete_engine_assembly.name', 'Incomplete Engine Assembly')
    # recipes (Simulated's): paper + stick + andesite alloy -> 4 white nameplates; any nameplate + dye -> that colour
    shapeless('nameplate', [it('minecraft:paper'), ore('stickWood'), ING(15)], 'create:nameplate', 4, 0)
    shaped('portable_engine', ['G', 'E', 'B'], {'G': ore('plateIron'), 'E': it('create:engine_assembly'), 'B': it('minecraft:furnace')}, 'create:portable_engine', 1, 14)
    for i, c in enumerate(DYES):
        dye = 'dye' + ''.join(w.title() for w in c.split('_'))
        shapeless('nameplate_dye_' + c, [it('create:nameplate', 32767), ore(dye)], 'create:nameplate', 1, i)
        shapeless('portable_engine_dye_' + c, [it('create:portable_engine', 32767), ore(dye)], 'create:portable_engine', 1, i)


# ================================================================ Clockwork
def cube(name, t, parent='block/cube_all', key='all', extra=None):
    textures = {key: t}
    if extra:
        textures.update(extra)
    model(name, {'parent': parent, 'textures': textures})
    state(name, {'variants': {'normal': {'model': 'create:parity/' + name}}})
    item_model(name, {'parent': 'create:block/parity/' + name})


def slab_stairs(base, t):
    model(base + '_slab', {'parent': 'block/half_slab', 'textures': {'bottom': t, 'top': t, 'side': t}})
    model(base + '_slab_top', {'parent': 'block/upper_slab', 'textures': {'bottom': t, 'top': t, 'side': t}})
    state(base + '_slab', {'variants': {'type=bottom': {'model': 'create:parity/%s_slab' % base}, 'type=top': {'model': 'create:parity/%s_slab_top' % base},
                                        'type=double': {'model': 'create:parity/' + base}}})
    item_model(base + '_slab', {'parent': 'create:block/parity/%s_slab' % base})
    for kind, parent in (('stairs', 'block/stairs'), ('inner_stairs', 'block/inner_stairs'), ('outer_stairs', 'block/outer_stairs')):
        model('%s_%s' % (base, kind), {'parent': parent, 'textures': {'bottom': t, 'top': t, 'side': t}})
    import gen_bitsnbobs_wave2 as bw
    state(base + '_stairs', bw.stairs_state('create:parity/' + base))
    item_model(base + '_stairs', {'parent': 'create:block/parity/%s_stairs' % base})


def item_tex(name, draw):
    img, d = new()
    draw(img, d)
    save_item(img, name)
    item_model(name, {'parent': 'item/generated', 'textures': {'layer0': 'create:items/parity/' + name}})


def gem(d, pal, box):
    x0, y0, x1, y1 = box
    cx = (x0 + x1) // 2
    d.polygon([(cx, y0), (x1, (y0 + y1) // 2), (cx, y1), (x0, (y0 + y1) // 2)], fill=c4(pal[2]), outline=c4(pal[0]))
    d.line((cx, y0 + 1, x1 - 1, (y0 + y1) // 2), fill=c4(pal[4]))
    d.point((cx - 1, (y0 + y1) // 2 - 1), fill=c4(pal[4]))


def gen_clockwork_blocks():
    nyx, _ = stone(NYX, 801, 5); save(nyx, 'nyx'); cube('nyx', tex('nyx'))
    cob, d = stone(NYX, 802, 7)
    for i in range(6):
        x, y = (i * 5) % 14, (i * 7) % 14
        d.rectangle((x, y, x + 2, y + 2), outline=c4(NYX[0]))
    save(cob, 'cobbled_nyx'); cube('cobbled_nyx', tex('cobbled_nyx'))
    ch, d = stone(NYX, 803, 5)
    rnd = random.Random(803)
    for _ in range(10):
        x, y = rnd.randrange(1, 15), rnd.randrange(1, 15)
        d.point((x, y), fill=c4((200, 120, 255))); d.point((x + 1, y), fill=c4((140, 70, 220)))
    save(ch, 'charged_nyx'); cube('charged_nyx', tex('charged_nyx'))
    sm, d = new(c4(NYX[2])); d.rectangle((0, 0, 15, 15), outline=c4(NYX[1])); noise(sm, 3, 804)
    save(sm, 'smooth_nyx'); cube('smooth_nyx', tex('smooth_nyx'))
    nb, _ = bricks(NYX, 805); save(nb, 'nyx_bricks'); cube('nyx_bricks', tex('nyx_bricks'))
    cn, d = new(c4(NYX[2])); d.rectangle((0, 0, 15, 15), outline=c4(NYX[0])); d.rectangle((3, 3, 12, 12), outline=c4(NYX[4]))
    d.rectangle((6, 6, 9, 9), fill=c4((150, 80, 220))); noise(cn, 3, 806)
    save(cn, 'chiseled_nyx'); cube('chiseled_nyx', tex('chiseled_nyx'))
    slab_stairs('nyx_bricks', tex('nyx_bricks')); slab_stairs('smooth_nyx', tex('smooth_nyx'))
    wb, d = new(c4(WAND[2]))
    for i in range(0, 16, 4):
        d.line((i, 0, 0, i), fill=c4(WAND[3])); d.line((15, i, i, 15), fill=c4(WAND[1]))
    noise(wb, 4, 811); save(wb, 'wanderlite_block'); cube('wanderlite_block', tex('wanderlite_block'))
    sw, d = new(c4(WAND[3])); d.rectangle((0, 0, 15, 15), outline=c4(WAND[2])); noise(sw, 3, 812)
    save(sw, 'smooth_wanderlite'); cube('smooth_wanderlite', tex('smooth_wanderlite'))
    wbr, _ = bricks(WAND[1:] + [WAND[4]], 813); save(wbr, 'wanderlite_bricks'); cube('wanderlite_bricks', tex('wanderlite_bricks'))
    cw, d = new(c4(WAND[3])); d.rectangle((0, 0, 15, 15), outline=c4(WAND[1])); gem(d, WAND, (4, 3, 11, 12)); noise(cw, 2, 814)
    save(cw, 'chiseled_wanderlite'); cube('chiseled_wanderlite', tex('chiseled_wanderlite'))
    slab_stairs('smooth_wanderlite', tex('smooth_wanderlite'))
    wg, d = new((170, 230, 250, 70)); d.rectangle((0, 0, 15, 15), outline=c4(WAND[2])); d.line((2, 3, 5, 0), fill=(255, 255, 255, 160))
    d.line((11, 15, 15, 11), fill=(255, 255, 255, 120))
    save(wg, 'wanderglass'); cube('wanderglass', tex('wanderglass'))
    for name, base_path, seed in (('wanderlite_end_ore', 'minecraft:blocks/end_stone', 821), ('wanderlite_nyx_ore', None, 822)):
        if base_path:
            import zipfile
            with zipfile.ZipFile(ga.os.path.expanduser('~/.gradle/caches/forge_gradle/minecraft_repo/versions/1.12.2/client.jar')) as z:
                import io
                img = Image.open(io.BytesIO(z.read('assets/minecraft/textures/blocks/end_stone.png'))).convert('RGBA')
        else:
            img = nyx.copy()
        d = ImageDraw.Draw(img)
        for (x, y) in ((3, 3), (10, 5), (5, 10), (11, 11)):
            gem(d, WAND, (x - 1, y - 2, x + 2, y + 2))
        save(img, name); cube(name, tex(name))
    gb, d = new((70, 150, 230, 190)); d.rectangle((0, 0, 15, 15), outline=(40, 100, 190, 230))
    d.ellipse((3, 3, 7, 7), fill=(170, 220, 255, 170)); noise(gb, 4, 831)
    save(gb, 'goo_block'); cube('goo_block', tex('goo_block'))
    sl, d = new((90, 200, 210, 200)); d.rectangle((0, 0, 15, 15), outline=c4(IRON[1]))
    for x in range(-16, 16, 5):
        d.line((x, 15, x + 15, 0), fill=(200, 250, 255, 220))
    save(sl, 'slicker'); cube('slicker', tex('slicker'))
    # balloon casing: canvas in a bamboo-coloured frame (+ the encased shaft clone)
    bc, d = new(c4(CANVAS[3]))
    d.rectangle((0, 0, 15, 15), outline=c4((150, 140, 70)))
    d.rectangle((1, 1, 14, 14), outline=c4((196, 186, 100)))
    for y in (5, 10):
        d.line((2, y, 13, y), fill=c4(CANVAS[1]))
    noise(bc, 3, 841); save(bc, 'balloon_casing'); cube('balloon_casing', tex('balloon_casing'))
    gl4.clone_tree('andesite_encased_shaft', 'balloon_encased_shaft', lambda v: tex('balloon_casing') if v.endswith('andesite_casing') else v, 'cw_balloon')
    # lodefocus: wanderglass with an iron rim + a compass rose
    lf, d = new((170, 230, 250, 90)); d.rectangle((0, 0, 15, 15), outline=c4(IRON[2])); d.rectangle((1, 1, 14, 14), outline=c4(IRON[4]))
    d.line((7, 3, 7, 12), fill=c4((200, 40, 40))); d.line((3, 7, 12, 7), fill=c4(IRON[3]))
    save(lf, 'lodefocus'); cube('lodefocus', tex('lodefocus'))
    # debug meteor spawner: nyx + a red target ring
    ms = nyx.copy(); d = ImageDraw.Draw(ms); d.ellipse((2, 2, 13, 13), outline=c4((220, 60, 40))); d.ellipse((6, 6, 9, 9), fill=c4((255, 140, 60)))
    save(ms, 'asteroid_block'); cube('asteroid_block', tex('asteroid_block'))
    for n, lab in (('nyx', 'Nyx'), ('cobbled_nyx', 'Cobbled Nyx'), ('charged_nyx', 'Charged Nyx'), ('chiseled_nyx', 'Chiseled Nyx'), ('nyx_bricks', 'Nyx Bricks'),
                   ('nyx_bricks_slab', 'Nyx Brick Slab'), ('nyx_bricks_stairs', 'Nyx Brick Stairs'), ('smooth_nyx', 'Smooth Nyx'), ('smooth_nyx_slab', 'Smooth Nyx Slab'),
                   ('smooth_nyx_stairs', 'Smooth Nyx Stairs'), ('wanderlite_block', 'Block of Wanderlite'), ('wanderlite_bricks', 'Wanderlite Bricks'),
                   ('chiseled_wanderlite', 'Chiseled Wanderlite'), ('smooth_wanderlite', 'Smooth Wanderlite'), ('smooth_wanderlite_slab', 'Smooth Wanderlite Slab'),
                   ('smooth_wanderlite_stairs', 'Smooth Wanderlite Stairs'), ('wanderglass', 'Wanderglass'), ('wanderlite_end_ore', 'Wanderlite End Ore'),
                   ('wanderlite_nyx_ore', 'Wanderlite Nyx Ore'), ('goo_block', 'Block of Goo'), ('slicker', 'Slicker'), ('balloon_casing', 'Balloon Casing'),
                   ('balloon_encased_shaft', 'Balloon Encased Shaft'), ('lodefocus', 'Lodefocus'), ('asteroid_block', 'Debug Meteor Spawner')):
        L('tile.create.%s.name' % n, lab)


def gen_clockwork_items():
    item_tex('wanderlite_crystal', lambda img, d: (gem(d, WAND, (3, 1, 12, 14)), noise(img, 2, 851)))
    item_tex('wanderlite_cube', lambda img, d: (d.rectangle((3, 3, 12, 12), fill=c4(WAND[2]), outline=c4(WAND[0])), d.line((4, 4, 11, 4), fill=c4(WAND[4])),
                                                d.line((4, 4, 4, 11), fill=c4(WAND[3]))))
    item_tex('wanderlite_matrix', lambda img, d: (d.rectangle((2, 2, 13, 13), fill=c4(WAND[1]), outline=c4(BRASS[1])),
                                                  [d.rectangle((x, y, x + 2, y + 2), fill=c4(WAND[3])) for x in (4, 9) for y in (4, 9)],
                                                  d.point((7, 7), fill=c4(WAND[4]))))
    item_tex('triode', lambda img, d: (d.ellipse((4, 1, 11, 11), fill=(190, 220, 240, 150), outline=c4(IRON[3])), d.line((7, 4, 7, 9), fill=c4((255, 150, 60))),
                                       d.rectangle((4, 10, 11, 12), fill=c4(BRASS[1])), [d.line((x, 13, x, 15), fill=c4(IRON[2])) for x in (5, 7, 10)]))
    for n, pal in (('incomplete_hose_spool', [(30, 30, 30), (50, 50, 50), (70, 70, 72), (100, 100, 104), (130, 130, 136)]),
                   ('incomplete_telescoping_mechanism', IRON), ('incomplete_wanderwand', BRASS)):
        def dr(img, d, pal=pal, n=n):
            if 'wand' in n:
                d.line((3, 13, 12, 4), fill=c4(pal[2])); d.line((4, 13, 12, 5), fill=c4(pal[1]))
            elif 'hose' in n:
                d.ellipse((2, 2, 13, 13), outline=c4(pal[3])); d.ellipse((4, 4, 11, 11), outline=c4(pal[2])); d.ellipse((6, 6, 9, 9), fill=c4(IRON[2]))
            else:
                d.rectangle((2, 6, 13, 9), fill=c4(pal[2]), outline=c4(pal[0])); d.rectangle((5, 5, 10, 10), outline=c4(pal[4]))
        item_tex(n, dr)
    item_tex('universal_shaft_item', lambda img, d: (d.line((2, 13, 13, 2), fill=c4(ANDESITE[3])), d.line((3, 13, 13, 3), fill=c4(ANDESITE[1])),
                                                     [d.rectangle((x - 1, 14 - x - 1, x + 1, 14 - x + 1), outline=c4(IRON[1])) for x in (4, 7, 10)]))
    item_tex('rope_knot', lambda img, d: (d.ellipse((3, 3, 12, 12), outline=c4((150, 120, 80))), d.ellipse((5, 5, 10, 10), outline=c4((190, 160, 110))),
                                          d.line((7, 12, 5, 15), fill=c4((150, 120, 80))), d.line((9, 12, 11, 15), fill=c4((150, 120, 80)))))
    item_tex('lubricant', lambda img, d: (d.rectangle((4, 4, 11, 14), fill=c4((60, 120, 140)), outline=c4(IRON[0])), d.rectangle((6, 1, 9, 4), fill=c4(IRON[2])),
                                          d.rectangle((5, 7, 10, 11), fill=c4((230, 220, 150)))))
    item_tex('thinkable', lambda img, d: (d.line((2, 12, 6, 4), fill=c4((180, 30, 30))), d.line((6, 4, 10, 12), fill=c4((180, 30, 30))),
                                          d.line((10, 12, 13, 6), fill=c4((180, 30, 30))), d.ellipse((1, 11, 4, 14), fill=c4(BRASS[2])),
                                          d.ellipse((11, 4, 14, 7), fill=c4(BRASS[2]))))
    # aeronaut suit: item icons + armour layers (64x32, our own drawing: leather coat, brass buckles, goggles)
    LEATH = [(60, 36, 22), (92, 58, 34), (124, 82, 50), (158, 110, 70), (190, 140, 96)]
    item_tex('aeronaut_goggles', lambda img, d: (d.line((1, 8, 14, 8), fill=c4(LEATH[1])), d.ellipse((2, 5, 7, 10), fill=c4(WAND[2]), outline=c4(BRASS[1])),
                                                 d.ellipse((8, 5, 13, 10), fill=c4(WAND[2]), outline=c4(BRASS[1]))))
    item_tex('aeronaut_jacket', lambda img, d: (d.polygon([(2, 3), (6, 1), (9, 1), (13, 3), (13, 14), (2, 14)], fill=c4(LEATH[2]), outline=c4(LEATH[0])),
                                                d.line((7, 2, 7, 14), fill=c4(LEATH[0])), [d.point((8, y), fill=c4(BRASS[3])) for y in (5, 8, 11)]))
    item_tex('aeronaut_jumpers', lambda img, d: (d.rectangle((3, 1, 12, 4), fill=c4(LEATH[2]), outline=c4(LEATH[0])),
                                                 d.rectangle((3, 4, 6, 14), fill=c4(LEATH[2]), outline=c4(LEATH[0])), d.rectangle((9, 4, 12, 14), fill=c4(LEATH[2]), outline=c4(LEATH[0]))))
    item_tex('aeronaut_boots', lambda img, d: (d.rectangle((2, 6, 6, 13), fill=c4(LEATH[1]), outline=c4(LEATH[0])), d.rectangle((9, 6, 13, 13), fill=c4(LEATH[1]), outline=c4(LEATH[0])),
                                               d.line((2, 13, 6, 13), fill=c4(NYX[1])), d.line((9, 13, 13, 13), fill=c4(NYX[1]))))
    for layer in (1, 2):
        img = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        if layer == 1:
            d.rectangle((0, 0, 31, 15), fill=c4(LEATH[1]))            # head
            d.rectangle((8, 8, 15, 11), fill=c4(LEATH[0]))
            d.rectangle((9, 9, 10, 10), fill=c4(WAND[2])); d.rectangle((13, 9, 14, 10), fill=c4(WAND[2]))
            d.rectangle((16, 16, 39, 31), fill=c4(LEATH[2]))          # body
            d.line((23, 20, 23, 31), fill=c4(LEATH[0]))
            for y in (22, 25, 28):
                d.point((24, y), fill=c4(BRASS[3]))
            d.rectangle((40, 16, 55, 31), fill=c4(LEATH[2]))          # arms
            d.rectangle((0, 16, 15, 31), fill=c4(LEATH[1]))           # legs/boots
            d.rectangle((0, 28, 15, 31), fill=c4(NYX[1]))
        else:
            d.rectangle((0, 16, 15, 31), fill=c4(LEATH[2]))
            d.rectangle((16, 16, 39, 31), fill=c4(LEATH[2]))
            d.line((16, 20, 39, 20), fill=c4(BRASS[2]))
        noise(img.crop((0, 0, 64, 32)), 3, 860 + layer)
        p = os.path.join(TEX, 'models', 'armor', 'aeronaut_layer_%d.png' % layer)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        img.save(p)
    for n, lab in (('wanderlite_crystal', 'Wanderlite Crystal'), ('wanderlite_cube', 'Wanderlite Cube'), ('wanderlite_matrix', 'Wanderlite Matrix'),
                   ('triode', 'Triode'), ('incomplete_hose_spool', 'Incomplete Hose Spool'), ('incomplete_telescoping_mechanism', 'Incomplete Telescoping Mechanism'),
                   ('incomplete_wanderwand', 'Incomplete Wanderwand'), ('universal_shaft_item', 'Compressible Shaft'), ('rope_knot', 'Rope Knot'),
                   ('lubricant', 'Lubricant'), ('thinkable', 'Thinkable'), ('aeronaut_goggles', 'Aeronaut Goggles'), ('aeronaut_jacket', 'Aeronaut Jacket'),
                   ('aeronaut_jumpers', 'Aeronaut Jumpers'), ('aeronaut_boots', 'Aeronaut Boots')):
        L('item.create.%s.name' % n, lab)


def gen_clockwork_machines():
    # radiator: copper duct with fins; ports on its axis (drawn facing up)
    side, d = new(c4(COPPER[2]))
    for x in range(1, 16, 3):
        d.line((x, 0, x, 15), fill=c4(COPPER[0])); d.line((x + 1, 0, x + 1, 15), fill=c4(COPPER[4]))
    save(noise(side, 2, 901), 'radiator_side')
    port, d = frame(COPPER, 902); d.ellipse((4, 4, 11, 11), fill=c4((30, 24, 20)), outline=c4(COPPER[0]))
    save(port, 'duct_port_copper')
    hx_side, d = frame(IRON, 903)
    for y in range(3, 14, 3):
        d.line((2, y, 13, y), fill=c4((200, 90, 60) if y < 8 else (70, 130, 200)))
    save(hx_side, 'heat_exchanger_side')
    iport, d = frame(IRON, 904); d.ellipse((4, 4, 11, 11), fill=c4((30, 30, 34)), outline=c4(IRON[0]))
    save(iport, 'duct_port_iron')
    st_side, d = frame(COPPER, 905)
    d.rectangle((4, 3, 11, 12), fill=c4(IRON[1])); [d.point((x, 6), fill=c4((235, 235, 235))) for x in (5, 8, 10)]
    save(st_side, 'steam_generator_side')
    for name, s, p, inset in (('radiator', 'radiator_side', 'duct_port_copper', 1), ('heat_exchanger', 'heat_exchanger_side', 'duct_port_iron', 0)):
        model(name, {'textures': {'side': tex(s), 'port': tex(p), 'particle': tex(s)},
                     'elements': [el([inset, 0, inset], [16 - inset, 16, 16 - inset], {'north': {'texture': '#side'}, 'south': {'texture': '#side'}, 'east': {'texture': '#side'},
                                                                                         'west': {'texture': '#side'}, 'up': {'texture': '#port'}, 'down': {'texture': '#port'}})]})
    # steam extractor: plate on the tank (bottom = back), stub port on top
    model('steam_generator', {'textures': {'side': tex('steam_generator_side'), 'port': tex('duct_port_copper'), 'particle': tex('steam_generator_side')},
                              'elements': [el([0, 0, 0], [16, 6, 16], faces('#side', up='#side')), el([4, 6, 4], [12, 16, 12], faces('#side', up='#port', down='#port'))]})
    up_states = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}
    for name in ('radiator', 'heat_exchanger', 'steam_generator'):
        state(name, {'variants': {'facing=' + f: dict({'model': 'create:parity/' + name}, **r) for f, r in up_states.items()}})
        item_model(name, {'parent': 'create:block/parity/' + name})
    # universal shaft joint (drawn facing up = shaft out of the top): andesite base + brass yoke
    base, d = frame(ANDESITE, 911); d.ellipse((5, 5, 10, 10), fill=c4(BRASS[2]), outline=c4(BRASS[0]))
    save(base, 'universal_shaft_base')
    yoke, d = new(c4(BRASS[2])); d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0])); noise(yoke, 3, 912)
    save(yoke, 'universal_shaft_yoke')
    model('universal_shaft', {'textures': {'base': tex('universal_shaft_base'), 'yoke': tex('universal_shaft_yoke'), 'particle': tex('universal_shaft_base')},
                              'elements': [el([2, 10, 2], [14, 16, 14], faces('#base')), el([4, 4, 4], [6, 10, 12], faces('#yoke')), el([10, 4, 4], [12, 10, 12], faces('#yoke')),
                                           el([6, 4, 6], [10, 7, 10], faces('#yoke'))]})
    state('universal_shaft', {'variants': {'facing=' + f: dict({'model': 'create:parity/universal_shaft'}, **r) for f, r in up_states.items()}})
    item_model('universal_shaft', {'parent': 'create:block/parity/universal_shaft'})
    # clampotron: brass housing, glowing emitter on the front (drawn facing up), shaft at the back (TESR)
    hs, d = frame(BRASS, 921); d.rectangle((6, 1, 9, 14), fill=c4(BRASS[1]))
    save(hs, 'clampotron_side')
    em, d = frame(BRASS, 922); d.ellipse((3, 3, 12, 12), fill=c4((40, 90, 120)), outline=c4(IRON[3])); d.ellipse((6, 6, 9, 9), fill=c4((150, 230, 255)))
    save(em, 'clampotron_front')
    bk, d = frame(ANDESITE, 923); d.ellipse((5, 5, 10, 10), fill=c4(ANDESITE[0]))
    save(bk, 'clampotron_back')
    model('clampotron', {'textures': {'side': tex('clampotron_side'), 'front': tex('clampotron_front'), 'back': tex('clampotron_back'), 'particle': tex('clampotron_side')},
                         'elements': [el([1, 0, 1], [15, 12, 15], faces('#side', up='#front', down='#back')), el([4, 12, 4], [12, 15, 12], faces('#side', up='#front'))]})
    state('clampotron', {'variants': {'facing=' + f: dict({'model': 'create:parity/clampotron'}, **r) for f, r in up_states.items()}})
    item_model('clampotron', {'parent': 'create:block/parity/clampotron'})
    # combobulator / relay: low brass-cased slabs with a screen / antenna (front = north)
    for name, seed in (('combobulator', 931), ('thinkable_relay', 932)):
        top, d = frame(BRASS, seed)
        if name == 'combobulator':
            d.rectangle((3, 3, 12, 9), fill=c4((20, 40, 30)), outline=c4(BRASS[0]))
            d.line((4, 7, 6, 5), fill=c4((90, 240, 140))); d.line((6, 5, 9, 8), fill=c4((90, 240, 140))); d.line((9, 8, 11, 4), fill=c4((90, 240, 140)))
            d.rectangle((3, 11, 5, 13), fill=c4((200, 40, 40))); d.rectangle((10, 11, 12, 13), fill=c4((40, 120, 200)))
        else:
            d.ellipse((5, 5, 10, 10), fill=c4((180, 30, 30)), outline=c4(BRASS[0]))
        save(top, name + '_top')
        sd, d = new(c4(BRASS[1])); d.line((0, 0, 15, 0), fill=c4(BRASS[3])); d.rectangle((6, 2, 9, 4), fill=c4((180, 30, 30)))
        save(sd, name + '_side')
        els = [el([0, 0, 0], [16, 6, 16], faces('#side', up='#top', down='#side'))]
        if name == 'thinkable_relay':
            els.append(el([7.5, 6, 7.5], [8.5, 13, 8.5], faces('#side')))
            els.append(el([7, 13, 7], [9, 15, 9], faces('#top')))
        model(name, {'textures': {'top': tex(name + '_top'), 'side': tex(name + '_side'), 'particle': tex(name + '_side')}, 'elements': els})
        state(name, {'variants': {'facing=' + f: dict({'model': 'create:parity/' + name}, **r) for f, r in ga.DIR4.items()}
                     | {'facing=up': {'model': 'create:parity/' + name}, 'facing=down': {'model': 'create:parity/' + name}}})
        item_model(name, {'parent': 'create:block/parity/' + name})
    for n, lab in (('radiator', 'Radiator'), ('heat_exchanger', 'Heat Exchanger'), ('steam_generator', 'Steam Extractor'), ('universal_shaft', 'Universal Shaft'),
                   ('clampotron', 'Clampotron'), ('combobulator', 'Combobulator'), ('thinkable_relay', 'Thinkable Relay')):
        L('tile.create.%s.name' % n, lab)
    for k, v in (('ushaft_started', 'Connection started... now right-click the other Universal Shaft'), ('ushaft_failed', 'Connection failed.'),
                 ('ushaft_far', 'Connection failed: joints are too far apart!'), ('ushaft_self', 'Connection failed: cannot connect a joint to itself!'),
                 ('ushaft_connected', 'Connected!'), ('ushaft_taken', 'That joint is already connected'),
                 ('rope_cancelled', 'Unfinished rope dropped'), ('lubricant_first', 'Select the opposite corner to apply lubricant'),
                 ('lubricant_big', 'Select at most 4096 blocks, with no side longer than 64 blocks'), ('lubricant_coated', 'Coated %s blocks'),
                 ('lubricant_removed', 'Lubricant scraped off'), ('thinkable_selected', 'Output selected. Use on a Thinkable input face.'),
                 ('thinkable_connected', 'Thinkable connected.'), ('thinkable_disconnected', 'Thinkable disconnected.'),
                 ('thinkable_no_input', 'That face is not a Thinkable input'), ('thinkable_far', 'Thinkables reach up to 24 blocks.'),
                 ('thinkable_tip', 'Click a device, then an input face of a Combobulator, Relay or Clampotron'), ('thinkable_from', 'From %s, %s, %s'),
                 ('clampotron_reach', 'Clampotron holding distance: %s blocks'), ('combobulator.constant', 'Constant C:'),
                 ('combobulator.live', 'A %s   B %s   ->  %s'), ('goggles_readout', 'Ship: %s t, height %s')):
        L('create.clockwork.' + k, v)
    for op, lab in (('add', 'A + B'), ('subtract', 'A - B'), ('multiply', 'A x B'), ('divide', 'A / B'), ('min', 'min'), ('max', 'max'), ('greater', 'A > B'),
                    ('less', 'A < B'), ('equal', 'A = B'), ('abs', '|A|'), ('negate', '-A'), ('constant', 'C'), ('scale', 'A x C')):
        L('create.clockwork.combobulator.op.' + op, lab)


def gen_clockwork_extra():
    # command seat: wool cushion on a brass-cased box, side shaft holes (drawn facing north = rider looks north)
    cush, d = new(c4((150, 40, 40))); noise(cush, 6, 951); d.rectangle((0, 0, 15, 15), outline=c4((110, 28, 28)))
    save(cush, 'command_seat_cushion')
    box, d = frame(BRASS, 952); d.ellipse((5, 5, 10, 10), fill=c4(ANDESITE[0]), outline=c4(ANDESITE[2]))
    save(box, 'command_seat_side')
    back, d = frame(WOOD, 953); save(back, 'command_seat_back')
    model('command_seat', {'textures': {'cushion': tex('command_seat_cushion'), 'side': tex('command_seat_side'), 'back': tex('command_seat_back'),
                                        'particle': tex('command_seat_side')},
                           'elements': [el([0, 0, 0], [16, 6, 16], faces('#side')), el([1, 6, 1], [15, 8, 15], faces('#cushion')),
                                        el([1, 8, 13], [15, 16, 15], faces('#back', north='#cushion'))]})
    state('command_seat', {'variants': {'facing=' + f: dict({'model': 'create:parity/command_seat'}, **r) for f, r in ga.DIR4.items()}})
    item_model('command_seat', {'parent': 'create:block/parity/command_seat'})
    # plotting table: brass-cased table, paper plan on top
    top, d = new(c4((230, 222, 196))); noise(top, 3, 961)
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[1]))
    for (a, b) in (((3, 4), (8, 4)), ((8, 4), (8, 10)), ((8, 10), (12, 10))):
        d.line(a + b, fill=c4((60, 90, 160)))
    for (x, y) in ((3, 4), (8, 10), (12, 10)):
        d.rectangle((x - 1, y - 1, x + 1, y + 1), fill=c4((180, 40, 40)))
    save(top, 'plotting_table_top')
    sd, d = frame(BRASS, 962); d.rectangle((2, 9, 13, 13), fill=c4(WOOD[2])); save(sd, 'plotting_table_side')
    model('plotting_table', {'textures': {'top': tex('plotting_table_top'), 'side': tex('plotting_table_side'), 'particle': tex('plotting_table_side')},
                             'elements': [el([0, 0, 0], [16, 14, 16], faces('#side', up='#top'))]})
    state('plotting_table', {'variants': {'normal': {'model': 'create:parity/plotting_table'}}})
    item_model('plotting_table', {'parent': 'create:block/parity/plotting_table'})
    BLUE = [(20, 40, 90), (40, 80, 160), (90, 140, 220), (170, 200, 245)]
    item_tex('empty_blueprint', lambda img, d: (d.rectangle((2, 3, 13, 13), fill=c4(BLUE[1]), outline=c4(BLUE[0])), d.line((2, 3, 13, 3), fill=c4(BLUE[3]))))
    item_tex('vdex_blueprint', lambda img, d: (d.rectangle((2, 3, 13, 13), fill=c4(BLUE[1]), outline=c4(BLUE[0])),
                                               d.polygon([(4, 9), (11, 9), (10, 11), (5, 11)], outline=c4(BLUE[3])), d.line((7, 5, 7, 9), fill=c4(BLUE[3])),
                                               d.polygon([(7, 5), (10, 8), (7, 8)], outline=c4(BLUE[3]))))
    for n, lab in (('command_seat', 'Command Seat'), ('plotting_table', 'Plotting Table')):
        L('tile.create.%s.name' % n, lab)
    L('item.create.empty_blueprint.name', 'Empty Blueprint')
    L('item.create.vdex_blueprint.name', 'Ship Schematic')
    for k, v in (('command_seat_side', 'Command Seat: %s side turns x%s while its key is held'), ('blueprint_no_ship', 'Use the blueprint on a ship'),
                 ('blueprint_failed', 'Could not save that ship (too big, or unreadable)'), ('blueprint_saved', 'Saved %s blocks as schematics/%s'),
                 ('plotting.combobulator', 'Combobulator %s %s %s: %s  (A: %s, B: %s)'), ('plotting.relay', 'Thinkable Relay %s %s %s  (from %s)'),
                 ('plotting.clampotron', 'Clampotron %s %s %s'), ('plotting.edit', 'Edit'), ('plotting.empty', 'No thinkable devices within 16 blocks')):
        L('create.clockwork.' + k, v)


def gen_recipes():
    # Clockwork's crafting recipes with this port's items (ingredient metas: 15 andesite alloy, 18 brass ingot, 20 zinc nugget,
    # 21 brass nugget, 22 copper sheet, 24 iron sheet, 14 precision mechanism)
    C = 'create:'
    shaped('wanderlite_block', ['###', '###', '###'], {'#': it(C + 'wanderlite_crystal')}, C + 'wanderlite_block')
    shapeless('wanderlite_crystal', [it(C + 'wanderlite_block')], C + 'wanderlite_crystal', 9)
    shaped('wanderlite_bricks', ['##', '##'], {'#': it(C + 'smooth_wanderlite')}, C + 'wanderlite_bricks', 4)
    shaped('smooth_wanderlite_slab', ['###'], {'#': it(C + 'smooth_wanderlite')}, C + 'smooth_wanderlite_slab', 6)
    shaped('smooth_wanderlite_stairs', ['#  ', '## ', '###'], {'#': it(C + 'smooth_wanderlite')}, C + 'smooth_wanderlite_stairs', 4)
    shaped('chiseled_wanderlite', ['#', '#'], {'#': it(C + 'smooth_wanderlite_slab')}, C + 'chiseled_wanderlite')
    shaped('nyx_bricks', ['##', '##'], {'#': it(C + 'smooth_nyx')}, C + 'nyx_bricks', 4)
    shaped('nyx_bricks_slab', ['###'], {'#': it(C + 'nyx_bricks')}, C + 'nyx_bricks_slab', 6)
    shaped('nyx_bricks_stairs', ['#  ', '## ', '###'], {'#': it(C + 'nyx_bricks')}, C + 'nyx_bricks_stairs', 4)
    shaped('smooth_nyx_slab', ['###'], {'#': it(C + 'smooth_nyx')}, C + 'smooth_nyx_slab', 6)
    shaped('smooth_nyx_stairs', ['#  ', '## ', '###'], {'#': it(C + 'smooth_nyx')}, C + 'smooth_nyx_stairs', 4)
    shaped('chiseled_nyx', ['#', '#'], {'#': it(C + 'smooth_nyx_slab')}, C + 'chiseled_nyx')
    shaped('wanderglass', ['GGG', 'GIG', 'GGG'], {'G': ore('blockGlass'), 'I': it(C + 'wanderlite_crystal')}, C + 'wanderglass', 8)
    shaped('lodefocus', ['GGG', 'GIG', 'GGG'], {'G': it(C + 'wanderglass'), 'I': ore('ingotIron')}, C + 'lodefocus', 8)
    shapeless('goo_block', [it('minecraft:slime'), ore('dyeLightBlue')], C + 'goo_block')
    shaped('balloon_casing', ['BWB', 'W W', 'BWB'], {'B': ore('stickWood'), 'W': it('minecraft:wool', 32767)}, C + 'balloon_casing', 12)
    shaped('radiator', [' P ', 'PDP', ' P '], {'P': ING(22), 'D': it(C + 'duct')}, C + 'radiator')
    shaped('heat_exchanger', [' P ', 'PDP', ' P '], {'P': ING(24), 'D': it(C + 'duct')}, C + 'heat_exchanger')
    shaped('steam_generator', [' D ', 'PPP'], {'P': ING(22), 'D': it(C + 'duct')}, C + 'steam_generator')
    shaped('universal_shaft', [' N ', 'NSN'], {'S': it(C + 'shaft'), 'N': ING(20)}, C + 'universal_shaft')
    shapeless('thinkable', [it(C + 'aero_spring'), ore('dustRedstone')], C + 'thinkable')
    shaped('thinkable_relay', [' R ', 'TCT'], {'R': ore('dustRedstone'), 'T': it(C + 'thinkable'), 'C': it(C + 'casing', 2)}, C + 'thinkable_relay')
    shaped('combobulator', [' R ', 'LCL', ' P '], {'R': ore('dustRedstone'), 'L': it(C + 'redstone_linker'), 'C': it(C + 'casing', 2), 'P': ING(14)}, C + 'combobulator')
    shaped('clampotron', [' B ', 'BGB', ' S '], {'B': ING(18), 'G': it(C + 'gravitron'), 'S': it(C + 'shaft')}, C + 'clampotron')
    shaped('command_seat', ['W  ', 'WBL', 'CAC'], {'W': it('minecraft:wool', 32767), 'B': ING(18), 'L': it(C + 'linked_controller'), 'C': it(C + 'cogwheel_small'),
                                                    'A': it(C + 'casing', 2)}, C + 'command_seat')
    shaped('plotting_table', ['PPP', 'ACA', ' B '], {'P': it('minecraft:paper'), 'A': ING(15), 'C': it(C + 'combobulator'), 'B': it(C + 'casing', 2)}, C + 'plotting_table')
    shapeless('empty_blueprint', [it('minecraft:paper'), ING(21), ore('dyeBlue')], C + 'empty_blueprint')
    shaped('rope_knot', ['SS', 'SS'], {'S': ore('string')}, C + 'rope_knot')
    shapeless('lubricant', [it('minecraft:glass_bottle'), it('minecraft:slime_ball'), it('minecraft:dye', 15)], C + 'lubricant', 4)
    shaped('slicker', ['LIL', 'I I', 'LIL'], {'L': it(C + 'lubricant'), 'I': ING(24)}, C + 'slicker', 4)
    # triode (Clockwork: ingredient of thinkable devices): glass + redstone + brass
    shaped('triode', [' G ', ' R ', 'NNN'], {'G': ore('paneGlass'), 'R': ore('dustRedstone'), 'N': ING(21)}, C + 'triode', 2)
    # aeronaut suit (Clockwork: mechanical crafting; here shaped, 3x3 subsets of theirs)
    shaped('aeronaut_boots', ['L L', 'NHN', 'C C'], {'L': it('minecraft:leather'), 'N': it(C + 'nyx'), 'H': it('minecraft:diamond_boots'), 'C': it(C + 'wanderlite_crystal')}, C + 'aeronaut_boots')
    shaped('aeronaut_jumpers', ['LCL', 'NHN', 'C C'], {'L': it('minecraft:leather'), 'N': it(C + 'nyx'), 'H': it('minecraft:diamond_leggings'), 'C': it(C + 'wanderlite_crystal')}, C + 'aeronaut_jumpers')
    shaped('aeronaut_jacket', ['LCL', 'NHN', 'LWL'], {'L': it('minecraft:leather'), 'N': it(C + 'nyx'), 'H': it('minecraft:diamond_chestplate'), 'C': it(C + 'wanderlite_crystal'),
                                                      'W': it('minecraft:wool', 32767)}, C + 'aeronaut_jacket')
    shaped('aeronaut_goggles', ['LCL', 'GHG'], {'L': it('minecraft:leather'), 'C': it(C + 'wanderlite_crystal'), 'G': it(C + 'wanderglass'), 'H': it('minecraft:diamond_helmet')}, C + 'aeronaut_goggles')


def write_lang():
    marker = '# Create Legacy+ core parity pass (12-09)'
    lines = ['', marker + ': Clockwork / Simulated / Bits \'n\' Bobs leftovers (our own text)'] + LANG_LINES
    with open(LANG) as f:
        cur = f.read()
    if marker in cur:
        start = cur.index('\n' + marker)
        rest = cur[start + 1:]
        nxt = rest.find('\n# ', 1)
        cur = cur[:start].rstrip('\n') + ('\n' + rest[nxt + 1:] if nxt >= 0 else '\n')
    with open(LANG, 'w') as f:
        f.write(cur.rstrip('\n') + '\n' + '\n'.join(lines) + '\n')


def main():
    gen_bnb()
    gen_simulated()
    gen_clockwork_blocks()
    gen_clockwork_items()
    gen_clockwork_machines()
    gen_clockwork_extra()
    gen_recipes()
    write_lang()
    print('ok', len(LANG_LINES), 'lang lines')


if __name__ == '__main__':
    main()
