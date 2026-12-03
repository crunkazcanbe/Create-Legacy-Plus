#!/usr/bin/env python3
"""Create: Aeronautics group, phase 1 (nl.melonstudios.create.aeronautics): textures, models, blockstates, item models,
recipes and lang lines. "Based on Create Aeronautics / Create Simulated by the Simulated Team (code MIT)" - their ART
is All Rights Reserved, so every texture here is drawn with PIL in this port's own palette (andesite / brass / wood
taken from our andesite_casing.png and brass_casing.png colours) and every model is our own geometry.

Run from the repo root:  python3 tools/gen_aeronautics.py
"""
import json
import os
import random

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'create')
TEX = os.path.join(ROOT, 'textures')
MODELS = os.path.join(ROOT, 'models')
STATES = os.path.join(ROOT, 'blockstates')
RECIPES = os.path.join(ROOT, 'recipes', 'aeronautics')
LANG = os.path.join(ROOT, 'lang', 'en_us.lang')

DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'silver', 'cyan', 'purple',
        'blue', 'brown', 'green', 'red', 'black']
DYE_UNLOC = {'light_blue': 'lightBlue'}
DYE_RGB = {'white': (232, 232, 226), 'orange': (232, 122, 36), 'magenta': (186, 76, 178), 'light_blue': (90, 170, 214),
           'yellow': (236, 196, 54), 'lime': (118, 186, 44), 'pink': (230, 142, 170), 'gray': (84, 88, 94),
           'silver': (156, 158, 152), 'cyan': (36, 138, 146), 'purple': (122, 56, 170), 'blue': (60, 72, 160),
           'brown': (120, 80, 50), 'green': (84, 110, 38), 'red': (164, 44, 40), 'black': (40, 40, 46)}
DYE_ORE = {'white': 'dyeWhite', 'orange': 'dyeOrange', 'magenta': 'dyeMagenta', 'light_blue': 'dyeLightBlue',
           'yellow': 'dyeYellow', 'lime': 'dyeLime', 'pink': 'dyePink', 'gray': 'dyeGray', 'silver': 'dyeLightGray',
           'cyan': 'dyeCyan', 'purple': 'dyePurple', 'blue': 'dyeBlue', 'brown': 'dyeBrown', 'green': 'dyeGreen',
           'red': 'dyeRed', 'black': 'dyeBlack'}
LABEL = {d: ('Light Gray' if d == 'silver' else d.replace('_', ' ').title()) for d in DYES}

# our palette (from this port's andesite_casing.png / brass_casing.png), dark -> light
ANDESITE = [(70, 74, 72), (104, 108, 104), (130, 135, 132), (154, 164, 157), (176, 186, 178)]
BRASS = [(114, 71, 49), (158, 105, 71), (206, 160, 90), (247, 203, 108), (255, 235, 140)]
WOOD = [(72, 46, 26), (104, 70, 40), (140, 98, 58), (172, 126, 78), (198, 152, 98)]
IRON = [(46, 48, 52), (72, 76, 82), (104, 108, 114), (140, 144, 150), (186, 190, 196)]
LEVI = [(90, 62, 120), (150, 112, 190), (198, 160, 232), (232, 206, 250), (255, 246, 255)]
GLOW = [(120, 40, 10), (214, 96, 20), (250, 160, 40), (255, 222, 110), (255, 250, 210)]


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
    save_json(obj, os.path.join(MODELS, 'block', 'aeronautics', name + '.json'))


def item_model(name, obj):
    save_json(obj, os.path.join(MODELS, 'item', name + '.json'))


def blockstate(name, variants):
    save_json({'variants': variants}, os.path.join(STATES, name + '.json'))


def recipe(name, obj):
    save_json(obj, os.path.join(RECIPES, name + '.json'))


def c4(c):
    return tuple(c[:3]) + (255,)


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3]) + (255,)


def new(fill=(0, 0, 0, 0)):
    img = Image.new('RGBA', (16, 16), fill)
    return img, ImageDraw.Draw(img)


def noise(img, amount=6, seed=1):
    rnd = random.Random(seed)
    px = img.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a:
                n = rnd.randint(-amount, amount)
                px[x, y] = (max(0, min(255, r + n)), max(0, min(255, g + n)), max(0, min(255, b + n)), a)


def frame(d, pal, inset=0):
    """Create-style casing frame: dark outline, light top-left bevel, dark bottom-right, plain middle"""
    a, b = inset, 15 - inset
    d.rectangle((a, a, b, b), outline=c4(pal[0]))
    d.line((a + 1, a + 1, b - 1, a + 1), fill=c4(pal[4]))
    d.line((a + 1, a + 1, a + 1, b - 1), fill=c4(pal[3]))
    d.line((a + 1, b - 1, b - 1, b - 1), fill=c4(pal[1]))
    d.line((b - 1, a + 1, b - 1, b - 1), fill=c4(pal[1]))


def planks(d, pal, x0, y0, x1, y1, seed=3, vertical=False):
    rnd = random.Random(seed)
    d.rectangle((x0, y0, x1, y1), fill=c4(pal[2]))
    if vertical:
        for x in range(x0, x1 + 1, 4):
            d.line((x, y0, x, y1), fill=c4(pal[1]))
        for _ in range(6):
            x, y = rnd.randint(x0, x1), rnd.randint(y0, y1)
            d.point((x, y), fill=c4(pal[3]))
    else:
        for y in range(y0, y1 + 1, 4):
            d.line((x0, y, x1, y), fill=c4(pal[1]))
        for _ in range(6):
            x, y = rnd.randint(x0, x1), rnd.randint(y0, y1)
            d.point((x, y), fill=c4(pal[3]))


# ------------------------------------------------------------------ textures
def tex_assembler():
    """brass casing frame round an andesite plate with a glowing lilac 'lift' core (our own design)"""
    out = {}
    for face in ('top', 'side', 'bottom'):
        img, d = new(c4(BRASS[2]))
        frame(d, BRASS)
        d.rectangle((3, 3, 12, 12), fill=c4(ANDESITE[2]), outline=c4(ANDESITE[0]))
        d.line((4, 4, 11, 4), fill=c4(ANDESITE[3]))
        if face == 'top':
            d.ellipse((5, 5, 10, 10), fill=c4(LEVI[1]), outline=c4(LEVI[0]))
            d.rectangle((6, 6, 9, 9), fill=c4(LEVI[2]))
            d.point((7, 7), fill=c4(LEVI[4])); d.point((6, 7), fill=c4(LEVI[3])); d.point((7, 6), fill=c4(LEVI[3]))
            for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
                d.point((x, y), fill=c4(BRASS[4]))
        elif face == 'side':
            # up arrows: "this lifts the whole build"
            for x in (5, 10):
                d.line((x, 6, x, 10), fill=c4(LEVI[2]))
                d.line((x - 2, 7, x, 5), fill=c4(LEVI[3])); d.line((x, 5, x + 2, 7), fill=c4(LEVI[3]))
                d.point((x, 5), fill=c4(LEVI[4]))
            d.line((4, 11, 11, 11), fill=c4(ANDESITE[1]))
        else:
            d.rectangle((6, 6, 9, 9), fill=c4(ANDESITE[1]))
        noise(img, 4, seed=len(face))
        save_png(img, 'block/aeronautics/physics_assembler_' + face)
        out[face] = img
    return out


def tex_propeller():
    hub, d = new(c4(ANDESITE[2]))
    frame(d, ANDESITE)
    d.ellipse((4, 4, 11, 11), fill=c4(ANDESITE[3]), outline=c4(ANDESITE[0]))
    d.rectangle((7, 7, 8, 8), fill=c4(BRASS[3]))
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point((x, y), fill=c4(ANDESITE[4]))
    noise(hub, 4, 7)
    save_png(hub, 'block/aeronautics/propeller_hub')
    blade, d = new(c4(ANDESITE[3]))
    for y in range(16):
        d.line((0, y, 15, y), fill=c4(ANDESITE[2] if y % 4 == 3 else ANDESITE[3]))
    d.line((0, 0, 15, 0), fill=c4(ANDESITE[4]))
    d.line((0, 15, 15, 15), fill=c4(ANDESITE[1]))
    for x in (2, 13):
        d.point((x, 7), fill=c4(BRASS[3])); d.point((x, 8), fill=c4(BRASS[1]))
    noise(blade, 5, 8)
    save_png(blade, 'block/aeronautics/propeller_blade')
    return hub, blade


def tex_burner():
    side, d = new(c4(IRON[2]))
    frame(d, IRON)
    for x in (4, 7, 10):                                       # vent slots
        d.rectangle((x, 5, x + 1, 10), fill=c4(IRON[0]))
        d.point((x, 5), fill=c4(GLOW[1]))
    noise(side, 4, 9)
    save_png(side, 'block/aeronautics/hot_air_burner_side')
    out = {'side': side}
    for lit in (False, True):
        top, d = new(c4(IRON[1]))
        frame(d, IRON)
        for i in range(3, 13, 3):                              # grate
            d.line((3, i, 12, i), fill=c4(GLOW[2] if lit else IRON[0]))
            d.line((i, 3, i, 12), fill=c4(GLOW[1] if lit else IRON[0]))
        if lit:
            d.rectangle((6, 6, 9, 9), fill=c4(GLOW[3]))
            d.point((7, 7), fill=c4(GLOW[4])); d.point((8, 8), fill=c4(GLOW[4]))
        noise(top, 3, 10 + lit)
        save_png(top, 'block/aeronautics/hot_air_burner_top' + ('_lit' if lit else ''))
        out['top_lit' if lit else 'top'] = top
    base, d = new(c4(ANDESITE[2]))
    frame(d, ANDESITE)
    d.line((3, 8, 12, 8), fill=c4(ANDESITE[1]))
    noise(base, 4, 12)
    save_png(base, 'block/aeronautics/hot_air_burner_base')
    out['base'] = base
    return out


def tex_envelope(color):
    """balloon cloth: canvas weave, a stitched seam grid and a brass grommet at one corner"""
    base = DYE_RGB[color]
    img, d = new(shade(base, 1.0))
    rnd = random.Random(hash(color) & 0xFFFF)
    px = img.load()
    for y in range(16):
        for x in range(16):
            k = 1.0 + (0.05 if (x + y) % 2 == 0 else -0.04) + rnd.uniform(-0.03, 0.03)
            px[x, y] = shade(base, k)
    for i in range(16):                                        # seams every 8 px, stitched
        for s in (0, 8):
            d.point((i, s), fill=shade(base, 0.72))
            d.point((s, i), fill=shade(base, 0.72))
            if i % 2 == 0:
                d.point((i, s + 1), fill=shade(base, 1.18))
                d.point((s + 1, i), fill=shade(base, 1.18))
    d.point((3, 3), fill=c4(BRASS[3])); d.point((4, 3), fill=c4(BRASS[2])); d.point((3, 4), fill=c4(BRASS[1]))
    save_png(img, 'block/aeronautics/envelope_' + color)
    return img


def tex_levitite():
    """pale lilac crystal rock with bright facets (our own)"""
    img, d = new(c4(LEVI[1]))
    rnd = random.Random(44)
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = c4(LEVI[1 + ((x * 3 + y * 5) // 7 + rnd.randint(0, 1)) % 2])
    for (x0, y0, x1, y1) in ((1, 2, 6, 6), (8, 1, 14, 5), (2, 9, 7, 14), (9, 8, 14, 13)):
        d.polygon([(x0, y1), ((x0 + x1) // 2, y0), (x1, y1)], fill=c4(LEVI[3]), outline=c4(LEVI[0]))
        d.point(((x0 + x1) // 2, y0 + 1), fill=c4(LEVI[4]))
    save_png(img, 'block/aeronautics/levitite')
    return img


def tex_helm():
    wood, d = new()
    planks(d, WOOD, 0, 0, 15, 15, seed=5)
    noise(wood, 4, 13)
    save_png(wood, 'block/aeronautics/helm_wood')
    brass, d = new(c4(BRASS[2]))
    frame(d, BRASS)
    d.rectangle((4, 4, 11, 11), fill=c4(BRASS[3]))
    d.point((5, 5), fill=c4(BRASS[4]))
    noise(brass, 3, 14)
    save_png(brass, 'block/aeronautics/helm_brass')
    return wood, brass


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


# drawn facing north (front at z = 0); the blockstate turns them
DIR6 = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
DIR4 = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}}

PROP_HUB = [
    el([2, 2, 12], [14, 14, 16], faces('#hub')),                              # mounting plate at the back
    el([4, 4, 5], [12, 12, 12], faces('#hub')),                               # hub body
]
PROP_BLADES = [
    el([6, 6, 1], [10, 10, 5], faces('#hub')),                                # spinner
    el([-8, 7, 2.5], [24, 9, 3.5], faces('#blade'), {'origin': [8, 8, 3], 'axis': 'x', 'angle': 22.5}),
    el([7, -8, 2.5], [9, 24, 3.5], faces('#blade'), {'origin': [8, 8, 3], 'axis': 'y', 'angle': -22.5}),
]


def gen_models():
    model('physics_assembler', {'parent': 'block/cube', 'textures': {
        'particle': 'create:block/aeronautics/physics_assembler_side',
        'up': 'create:block/aeronautics/physics_assembler_top', 'down': 'create:block/aeronautics/physics_assembler_bottom',
        'north': 'create:block/aeronautics/physics_assembler_side', 'south': 'create:block/aeronautics/physics_assembler_side',
        'east': 'create:block/aeronautics/physics_assembler_side', 'west': 'create:block/aeronautics/physics_assembler_side'}})
    blockstate('physics_assembler', {'normal': {'model': 'create:aeronautics/physics_assembler'}})

    tx = {'particle': 'create:block/aeronautics/propeller_hub', 'hub': 'create:block/aeronautics/propeller_hub',
          'blade': 'create:block/aeronautics/propeller_blade'}
    model('andesite_propeller', {'textures': tx, 'elements': PROP_HUB})
    model('andesite_propeller_blades', {'textures': tx, 'elements': PROP_BLADES})
    model('andesite_propeller_item', {'textures': tx, 'elements': PROP_HUB + PROP_BLADES,
                                      'display': {'gui': {'rotation': [30, 225, 0], 'scale': [0.5, 0.5, 0.5]}}})
    blockstate('andesite_propeller', {'facing=' + f: dict({'model': 'create:aeronautics/andesite_propeller'}, **r) for f, r in DIR6.items()})
    blockstate('andesite_propeller_blades', {'facing=' + f: dict({'model': 'create:aeronautics/andesite_propeller_blades'}, **r) for f, r in DIR6.items()})

    for lit in ('', '_lit'):
        model('hot_air_burner' + lit, {'textures': {
            'particle': 'create:block/aeronautics/hot_air_burner_side', 'side': 'create:block/aeronautics/hot_air_burner_side',
            'top': 'create:block/aeronautics/hot_air_burner_top' + lit, 'base': 'create:block/aeronautics/hot_air_burner_base'},
            'elements': [
                el([1, 0, 1], [15, 4, 15], faces('#base')),
                el([3, 4, 3], [13, 12, 13], faces('#side', up='#top', down='#base')),
                el([2, 12, 2], [14, 14, 14], faces('#side', up='#top', down='#base')),
            ]})
    blockstate('hot_air_burner', {'lit=false': {'model': 'create:aeronautics/hot_air_burner'},
                                  'lit=true': {'model': 'create:aeronautics/hot_air_burner_lit'}})

    for c in DYES:
        model('envelope_' + c, {'parent': 'block/cube_all', 'textures': {'all': 'create:block/aeronautics/envelope_' + c}})
        item_model(c + '_envelope', {'parent': 'create:block/aeronautics/envelope_' + c})
    blockstate('envelope', {'color=' + c: {'model': 'create:aeronautics/envelope_' + c} for c in DYES})

    model('levitite', {'parent': 'block/cube_all', 'textures': {'all': 'create:block/aeronautics/levitite'}})
    blockstate('levitite', {'normal': {'model': 'create:aeronautics/levitite'}})

    # helm: wooden pedestal + brass hub + an 8-spoke wheel standing toward the player (south side)
    wheel = []
    z0, z1 = 9, 10.5
    for a in (0, 45):                                                          # rim: two crossed squares = octagon
        r = {'origin': [8, 10, 9.75], 'axis': 'z', 'angle': a} if a else None
        wheel += [el([3, 14, z0], [13, 15, z1], faces('#wood'), r), el([3, 5, z0], [13, 6, z1], faces('#wood'), r),
                  el([3, 6, z0], [4, 14, z1], faces('#wood'), r), el([12, 6, z0], [13, 14, z1], faces('#wood'), r)]
    for a in (0, 45, 90, 135):                                                 # spokes + handles
        r = {'origin': [8, 10, 9.75], 'axis': 'z', 'angle': a % 90 or 0} if a % 90 else None
        if a in (0, 45):
            wheel.append(el([1, 9.5, z0 + 0.25], [15, 10.5, z1 - 0.25], faces('#wood'), r))
        else:
            wheel.append(el([7.5, 3, z0 + 0.25], [8.5, 17, z1 - 0.25], faces('#wood'), r))
    wheel.append(el([6.5, 8.5, 8], [9.5, 11.5, 11.5], faces('#brass')))         # hub
    helm_tx = {'particle': 'create:block/aeronautics/helm_wood',
               'wood': 'create:block/aeronautics/helm_wood', 'brass': 'create:block/aeronautics/helm_brass'}
    helm_base = [el([3, 0, 3], [13, 2, 13], faces('#wood')),
                 el([6, 2, 5], [10, 8, 9], faces('#wood')),
                 el([6.5, 7, 5.5], [9.5, 10, 8.5], faces('#brass'))]
    # the wheel turns with the pilot's A/D: a TESR part (pivot 8, 10, 9.75 about z, drawn facing north); item = both
    model('physics_helm', {'textures': helm_tx, 'elements': helm_base})
    model('physics_helm_wheel', {'textures': helm_tx, 'elements': wheel})
    model('physics_helm_item', {'textures': helm_tx, 'elements': helm_base + wheel})
    blockstate('physics_helm', {'facing=' + f: dict({'model': 'create:aeronautics/physics_helm'}, **r) for f, r in DIR4.items()})
    blockstate('physics_helm_wheel', {'facing=' + f: {'model': 'create:aeronautics/physics_helm_wheel'} for f in DIR6})

    for n in ('physics_assembler', 'hot_air_burner', 'levitite'):
        item_model(n, {'parent': 'create:block/aeronautics/' + n})
    item_model('physics_helm', {'parent': 'create:block/aeronautics/physics_helm_item'})
    item_model('andesite_propeller', {'parent': 'create:block/aeronautics/andesite_propeller_item'})


# ------------------------------------------------------------------ recipes
def it(name, data=None):
    d = {'item': name}
    if data is not None:
        d['data'] = data
    return d


def ore(name):
    return {'type': 'forge:ore_dict', 'ore': name}


def gen_recipes():
    recipe('physics_assembler', {'type': 'minecraft:crafting_shaped', 'pattern': ['M', 'C', 'S'],
                                 'key': {'M': it('create:ingredient', 14), 'C': it('create:casing', 2), 'S': it('create:shaft')},
                                 'result': it('create:physics_assembler')})
    recipe('andesite_propeller', {'type': 'minecraft:crafting_shaped', 'pattern': [' A ', 'APA', ' S '],
                                  'key': {'A': it('create:ingredient', 15), 'P': it('create:ingredient', 7), 'S': it('create:shaft')},
                                  'result': it('create:andesite_propeller')})
    recipe('hot_air_burner', {'type': 'forge:ore_shaped', 'pattern': ['I I', 'IFI', 'ICI'],
                              'key': {'I': it('create:ingredient', 24), 'F': it('minecraft:flint_and_steel'), 'C': it('create:casing', 0)},
                              'result': it('create:hot_air_burner')})
    recipe('envelope', {'type': 'forge:ore_shaped', 'pattern': ['WSW'],
                        'key': {'W': it('minecraft:wool', 0), 'S': ore('string')},
                        'result': {'item': 'create:envelope', 'data': 0, 'count': 3}})
    for i, c in enumerate(DYES):
        if c == 'white':
            continue
        recipe('envelope_' + c, {'type': 'forge:ore_shapeless', 'ingredients': [it('create:envelope', 0), ore(DYE_ORE[c])],
                                 'result': {'item': 'create:envelope', 'data': i}})
    recipe('levitite', {'type': 'minecraft:crafting_shaped', 'pattern': ['EPE', 'PQP', 'EPE'],
                        'key': {'E': it('minecraft:end_stone'), 'P': it('minecraft:chorus_fruit_popped'), 'Q': it('create:ingredient', 3)},
                        'result': {'item': 'create:levitite', 'count': 4}})
    recipe('physics_helm', {'type': 'forge:ore_shaped', 'pattern': ['P P', ' S ', 'PCP'],
                            'key': {'P': ore('plankWood'), 'S': it('create:shaft'), 'C': it('create:casing', 0)},
                            'result': it('create:physics_helm')})


# ================================================================== phase 2 (own art, same palette)
RUBBER = [(22, 22, 24), (36, 36, 40), (52, 52, 58), (70, 70, 78), (92, 92, 100)]
COPPER = [(110, 54, 34), (156, 82, 52), (196, 112, 70), (226, 148, 98), (246, 192, 140)]
STEAM = [(150, 160, 166), (190, 198, 204), (222, 228, 232), (240, 244, 246), (255, 255, 255)]


def tex_propellers2():
    out = {}
    for name, pal, inner in (('wooden', WOOD, WOOD), ('smart', BRASS, ANDESITE)):
        hub, d = new(c4(pal[2]))
        frame(d, pal)
        if name == 'wooden':
            planks(d, WOOD, 2, 2, 13, 13, seed=21)
        d.ellipse((4, 4, 11, 11), fill=c4(inner[3]), outline=c4(inner[0]))
        d.rectangle((7, 7, 8, 8), fill=c4(BRASS[4] if name == 'smart' else ANDESITE[3]))
        if name == 'smart':                                    # the little redstone eye that aims it
            d.point((7, 4), fill=(200, 30, 30, 255)); d.point((8, 4), fill=(255, 70, 60, 255))
        noise(hub, 4, 30 + len(name))
        save_png(hub, 'block/aeronautics/%s_propeller_hub' % name)
        blade, d = new(c4(pal[3]))
        if name == 'wooden':
            planks(d, WOOD, 0, 0, 15, 15, seed=22)
            d.line((0, 0, 15, 0), fill=c4(WOOD[4])); d.line((0, 15, 15, 15), fill=c4(WOOD[0]))
        else:
            for y in range(16):
                d.line((0, y, 15, y), fill=c4(BRASS[2] if y % 4 == 3 else BRASS[3]))
            d.line((0, 0, 15, 0), fill=c4(BRASS[4])); d.line((0, 15, 15, 15), fill=c4(BRASS[1]))
            for x in (3, 12):
                d.point((x, 7), fill=c4(ANDESITE[1])); d.point((x, 8), fill=c4(ANDESITE[0]))
        noise(blade, 5, 40 + len(name))
        save_png(blade, 'block/aeronautics/%s_propeller_blade' % name)
        out[name] = (hub, blade)
    return out


def tex_bearing_side(name, accent):
    img, d = new(c4(WOOD[2]))
    planks(d, WOOD, 0, 0, 15, 15, seed=50 + len(name), vertical=True)
    frame(d, ANDESITE)
    d.rectangle((2, 6, 13, 9), fill=c4(accent[2]), outline=c4(accent[0]))
    d.line((3, 7, 12, 7), fill=c4(accent[4]))
    if name == 'gyroscopic':                                   # gimbal ring
        d.ellipse((5, 3, 10, 12), outline=c4(BRASS[3]))
    noise(img, 4, 60 + len(name))
    save_png(img, 'block/aeronautics/%s_bearing_side' % name)
    return img


def tex_vent():
    side, d = new(c4(COPPER[2]))
    frame(d, COPPER)
    for y in (4, 8, 12):
        d.line((2, y, 13, y), fill=c4(COPPER[1]))
        d.point((3, y - 1), fill=c4(COPPER[4])); d.point((12, y - 1), fill=c4(COPPER[4]))
    noise(side, 4, 70)
    save_png(side, 'block/aeronautics/steam_vent_side')
    top, d = new(c4(IRON[1]))
    frame(d, COPPER)
    d.ellipse((3, 3, 12, 12), fill=c4(IRON[0]), outline=c4(COPPER[3]))
    for i in range(4, 12, 2):
        d.line((4, i, 11, i), fill=c4(IRON[2]))
    d.point((7, 7), fill=c4(STEAM[3])); d.point((8, 8), fill=c4(STEAM[2]))
    noise(top, 3, 71)
    save_png(top, 'block/aeronautics/steam_vent_top')
    return side, top


def tex_winch():
    frm, d = new(c4(WOOD[2]))
    planks(d, WOOD, 0, 0, 15, 15, seed=80)
    frame(d, ANDESITE)
    d.ellipse((5, 5, 10, 10), fill=c4(ANDESITE[2]), outline=c4(ANDESITE[0]))
    d.point((7, 7), fill=c4(BRASS[3]))
    noise(frm, 4, 81)
    save_png(frm, 'block/aeronautics/rope_winch_side')
    drum, d = new(c4((150, 110, 70)))
    rope = [(84, 58, 34), (122, 86, 52), (160, 118, 74), (190, 150, 100)]
    for y in range(16):                                        # coiled rope: diagonal twists
        for x in range(16):
            k = (x + y * 2) % 4
            d.point((x, y), fill=c4(rope[k]))
    for y in range(0, 16, 4):
        d.line((0, y, 15, y), fill=c4(rope[0]))
    save_png(drum, 'block/aeronautics/rope_winch_drum')
    eye, d = new(c4(IRON[2]))
    frame(d, IRON)
    d.ellipse((4, 4, 11, 11), outline=c4(IRON[4]))
    d.ellipse((5, 5, 10, 10), outline=c4(IRON[0]))
    noise(eye, 3, 82)
    save_png(eye, 'block/aeronautics/rope_connector')
    return frm, drum, eye


SENSOR_ACCENT = {'altitude': LEVI, 'velocity': GLOW, 'tilt': [(30, 90, 60), (40, 140, 90), (70, 190, 120), (120, 230, 160), (200, 255, 220)]}


def tex_sensors():
    out = {}
    side, d = new(c4(ANDESITE[2]))
    frame(d, ANDESITE)
    d.line((3, 9, 12, 9), fill=c4((180, 30, 30)))               # redstone strip
    noise(side, 4, 90)
    save_png(side, 'block/aeronautics/sensor_side')
    for k, acc in SENSOR_ACCENT.items():
        img, d = new(c4(ANDESITE[2]))
        frame(d, BRASS)
        d.ellipse((2, 2, 13, 13), fill=c4((236, 232, 216)), outline=c4(BRASS[1]))
        for a in range(0, 360, 45):                            # dial ticks
            import math
            x = 7.5 + 5 * math.cos(math.radians(a)); y = 7.5 + 5 * math.sin(math.radians(a))
            d.point((round(x), round(y)), fill=c4(ANDESITE[0]))
        if k == 'altitude':
            d.line((7, 11, 7, 4), fill=c4(acc[1])); d.line((5, 6, 7, 4), fill=c4(acc[1])); d.line((7, 4, 9, 6), fill=c4(acc[1]))
        elif k == 'velocity':
            d.line((4, 10, 10, 5), fill=c4(acc[1])); d.point((7, 8), fill=c4(ANDESITE[0]))
        else:
            d.line((3, 9, 12, 6), fill=c4(acc[1])); d.point((7, 7), fill=c4(ANDESITE[0]))
        d.point((7, 7), fill=c4(BRASS[3]))
        save_png(img, 'block/aeronautics/sensor_%s' % k)
        out[k] = img
    return side, out


def tex_wheel():
    tire, d = new(c4(RUBBER[1]))
    for y in range(16):                                        # chevron tread
        for x in range(16):
            k = 2 if ((x + (y if x < 8 else 15 - y)) % 6) < 2 else 1
            d.point((x, y), fill=c4(RUBBER[k]))
    d.line((0, 0, 0, 15), fill=c4(RUBBER[0])); d.line((15, 0, 15, 15), fill=c4(RUBBER[0]))
    noise(tire, 3, 100)
    save_png(tire, 'block/aeronautics/wheel_tire')
    rim, d = new(c4(RUBBER[2]))
    d.ellipse((1, 1, 14, 14), fill=c4(IRON[2]), outline=c4(RUBBER[0]))
    d.ellipse((4, 4, 11, 11), fill=c4(IRON[3]), outline=c4(IRON[0]))
    for x, y in ((7, 2), (7, 12), (2, 7), (12, 7)):
        d.point((x, y), fill=c4(IRON[0]))
    d.rectangle((6, 6, 9, 9), fill=c4(BRASS[3]))
    save_png(rim, 'block/aeronautics/wheel_rim')
    mount, d = new(c4(IRON[2]))
    frame(d, IRON)
    d.rectangle((2, 2, 13, 5), fill=c4(ANDESITE[3]))
    d.line((7, 6, 7, 13), fill=c4(IRON[0])); d.line((8, 6, 8, 13), fill=c4(IRON[4]))   # spring strut
    for y in range(7, 13, 2):
        d.line((5, y, 10, y), fill=c4(BRASS[2]))
    noise(mount, 3, 101)
    save_png(mount, 'block/aeronautics/wheel_mount')
    return tire, rim, mount


def tex_staff():
    img, d = new()
    for i in range(3, 15):                                     # wooden shaft, bottom-left to top-right
        d.point((i - 2, 16 - i), fill=c4(WOOD[2])); d.point((i - 1, 16 - i), fill=c4(WOOD[1]))
    d.ellipse((9, 1, 14, 6), fill=c4(LEVI[2]), outline=c4(LEVI[0]))
    d.point((11, 3), fill=c4(LEVI[4])); d.point((12, 2), fill=c4(LEVI[3]))
    d.line((8, 6, 10, 8), fill=c4(BRASS[3]))
    p = os.path.join(TEX, 'item', 'physics_staff.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)
    return img


def gen_models2():
    for name in ('wooden', 'smart'):
        tx = {'particle': 'create:block/aeronautics/%s_propeller_hub' % name, 'hub': 'create:block/aeronautics/%s_propeller_hub' % name,
              'blade': 'create:block/aeronautics/%s_propeller_blade' % name}
        model('%s_propeller' % name, {'textures': tx, 'elements': PROP_HUB})
        model('%s_propeller_blades' % name, {'textures': tx, 'elements': PROP_BLADES})
        model('%s_propeller_item' % name, {'textures': tx, 'elements': PROP_HUB + PROP_BLADES,
                                           'display': {'gui': {'rotation': [30, 225, 0], 'scale': [0.5, 0.5, 0.5]}}})
        blockstate('%s_propeller' % name, {'facing=' + f: dict({'model': 'create:aeronautics/%s_propeller' % name}, **r) for f, r in DIR6.items()})
        blockstate('%s_propeller_blades' % name, {'facing=' + f: dict({'model': 'create:aeronautics/%s_propeller_blades' % name}, **r) for f, r in DIR6.items()})
        item_model('%s_propeller' % name, {'parent': 'create:block/aeronautics/%s_propeller_item' % name})

    # propeller bearings: Create's windmill-bearing geometry with our side texture
    BR = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'east': {'x': 90, 'y': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}}
    for name, reg in (('propeller', 'propeller_bearing'), ('gyroscopic', 'gyroscopic_propeller_bearing')):
        side = 'create:block/aeronautics/%s_bearing_side' % name
        model(reg, {'parent': 'create:block/bearing_windmill', 'textures': {'particle': side, 'side': side}})
        model(reg + '_assembled', {'parent': 'create:block/bearing_windmill_assembled', 'textures': {'particle': side, 'side': side}})
        v = {}
        for a in ('false', 'true'):
            for f, r in BR.items():
                v['assembled=%s,facing=%s' % (a, f)] = dict({'model': 'create:aeronautics/' + reg + ('_assembled' if a == 'true' else '')}, **r)
        blockstate(reg, v)
        item_model(reg, {'parent': 'create:block/aeronautics/' + reg})

    # steam vent: a base, a copper body and a flared outlet, drawn pointing up
    vt = {'particle': 'create:block/aeronautics/steam_vent_side', 'side': 'create:block/aeronautics/steam_vent_side',
          'top': 'create:block/aeronautics/steam_vent_top', 'base': 'create:block/aeronautics/hot_air_burner_base'}
    model('steam_vent', {'textures': vt, 'elements': [
        el([1, 0, 1], [15, 3, 15], faces('#base')),
        el([4, 3, 4], [12, 11, 12], faces('#side', up='#top', down='#base')),
        el([2, 11, 2], [14, 16, 14], faces('#side', up='#top', down='#base')),
    ]})
    UPR = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'east': {'x': 90, 'y': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}}
    blockstate('steam_vent', {'facing=%s,lit=%s' % (f, l): dict({'model': 'create:aeronautics/steam_vent'}, **r) for f, r in UPR.items() for l in ('false', 'true')})
    item_model('steam_vent', {'parent': 'create:block/aeronautics/steam_vent'})

    # winch: two side cheeks + base, drum is the render part (drawn with its axle along x, facing east)
    wt = {'particle': 'create:block/aeronautics/rope_winch_side', 'side': 'create:block/aeronautics/rope_winch_side',
          'drum': 'create:block/aeronautics/rope_winch_drum'}
    frame_els = [el([0, 0, 0], [16, 3, 16], faces('#side')),
                 el([0, 3, 2], [2, 15, 14], faces('#side')), el([14, 3, 2], [16, 15, 14], faces('#side'))]
    drum_els = [el([2, 4, 4], [14, 12, 12], faces('#drum', east='#side', west='#side')),
                el([1.5, 3, 3], [2.5, 13, 13], faces('#side')), el([13.5, 3, 3], [14.5, 13, 13], faces('#side'))]
    model('rope_winch', {'textures': wt, 'elements': frame_els})
    model('rope_winch_drum', {'textures': wt, 'elements': drum_els})
    model('rope_winch_item', {'textures': wt, 'elements': frame_els + drum_els})
    E4 = {'east': {}, 'south': {'y': 90}, 'west': {'y': 180}, 'north': {'y': 270}}
    blockstate('rope_winch', {'facing=' + f: dict({'model': 'create:aeronautics/rope_winch'}, **r) for f, r in E4.items()})
    blockstate('rope_winch_drum', {'facing=' + f: dict({'model': 'create:aeronautics/rope_winch_drum'}, **r) for f, r in
                                   dict(E4, up={'x': 90}, down={'x': 90}).items()})
    item_model('rope_winch', {'parent': 'create:block/aeronautics/rope_winch_item'})

    ct = {'particle': 'create:block/aeronautics/rope_connector', 'eye': 'create:block/aeronautics/rope_connector'}
    model('rope_connector', {'textures': ct, 'elements': [
        el([4, 0, 4], [12, 2, 12], faces('#eye')),
        el([7, 2, 7], [9, 5, 9], faces('#eye')),
        el([5, 5, 7.5], [11, 6, 8.5], faces('#eye')), el([5, 9, 7.5], [11, 10, 8.5], faces('#eye')),
        el([5, 5, 7.5], [6, 10, 8.5], faces('#eye')), el([10, 5, 7.5], [11, 10, 8.5], faces('#eye')),
    ]})
    blockstate('rope_connector', {'normal': {'model': 'create:aeronautics/rope_connector'}})
    item_model('rope_connector', {'parent': 'create:block/aeronautics/rope_connector'})

    for k in SENSOR_ACCENT:
        model('%s_sensor' % k, {'textures': {'particle': 'create:block/aeronautics/sensor_side', 'side': 'create:block/aeronautics/sensor_side',
                                              'top': 'create:block/aeronautics/sensor_%s' % k},
                                 'elements': [el([0, 0, 0], [16, 6, 16], faces('#side', up='#top'))]})
        blockstate('%s_sensor' % k, {'normal': {'model': 'create:aeronautics/%s_sensor' % k}})
        item_model('%s_sensor' % k, {'parent': 'create:block/aeronautics/%s_sensor' % k})

    # wheel mount: a top plate + spring strut + axle stub toward the tyre side (drawn with the tyre to the east)
    wm = {'particle': 'create:block/aeronautics/wheel_mount', 'mount': 'create:block/aeronautics/wheel_mount',
          'tire': 'create:block/aeronautics/wheel_tire', 'rim': 'create:block/aeronautics/wheel_rim'}
    mount_els = [el([0, 12, 0], [16, 16, 16], faces('#mount')),
                 el([2, 6, 6], [6, 12, 10], faces('#mount')),
                 el([2, 7, 7], [9, 9, 9], faces('#mount'))]
    tire_els = []
    for a in (0, 45):                                          # octagon tyre: two crossed boxes
        r = {'origin': [8, 8, 8], 'axis': 'x', 'angle': a} if a else None
        tire_els.append(el([8, 1, 3.5], [15, 15, 12.5], faces('#tire', east='#rim', west='#rim'), r))
        tire_els.append(el([8, 3.5, 1], [15, 12.5, 15], faces('#tire', east='#rim', west='#rim'), r))
    model('wheel_mount', {'textures': wm, 'elements': mount_els})
    model('wheel_tire', {'textures': wm, 'elements': tire_els})
    model('wheel_mount_item', {'textures': wm, 'elements': mount_els + tire_els})
    blockstate('wheel_mount', {'facing=' + f: dict({'model': 'create:aeronautics/wheel_mount'}, **r) for f, r in E4.items()})
    blockstate('wheel_tire', {'facing=' + f: dict({'model': 'create:aeronautics/wheel_tire'}, **r) for f, r in
                              dict(E4, up={'x': 90}, down={'x': 90}).items()})
    item_model('wheel_mount', {'parent': 'create:block/aeronautics/wheel_mount_item'})

    item_model('physics_staff', {'parent': 'minecraft:item/handheld', 'textures': {'layer0': 'create:item/physics_staff'}})


def gen_recipes2():
    recipe('wooden_propeller', {'type': 'forge:ore_shaped', 'pattern': [' P ', 'PSP', ' A '],
                                'key': {'P': ore('plankWood'), 'S': ore('stickWood'), 'A': it('create:shaft')},
                                'result': it('create:wooden_propeller')})
    recipe('smart_propeller', {'type': 'minecraft:crafting_shaped', 'pattern': [' B ', 'BPB', ' E '],
                               'key': {'B': it('create:ingredient', 23), 'P': it('create:andesite_propeller'), 'E': it('create:ingredient', 10)},
                               'result': it('create:smart_propeller')})
    recipe('propeller_bearing', {'type': 'minecraft:crafting_shaped', 'pattern': ['P', 'B'],
                                 'key': {'P': it('create:ingredient', 7), 'B': it('create:bearing')},
                                 'result': it('create:propeller_bearing')})
    recipe('gyroscopic_propeller_bearing', {'type': 'minecraft:crafting_shaped', 'pattern': ['M', 'B'],
                                            'key': {'M': it('create:gyro_mechanism'), 'B': it('create:propeller_bearing')},
                                            'result': it('create:gyroscopic_propeller_bearing')})
    recipe('steam_vent', {'type': 'minecraft:crafting_shaped', 'pattern': ['C C', 'C C', 'CBC'],
                          'key': {'C': it('create:ingredient', 22), 'B': it('minecraft:iron_bars')},
                          'result': it('create:steam_vent')})
    recipe('rope_winch', {'type': 'forge:ore_shaped', 'pattern': ['PSP', 'LAL', 'PCP'],
                          'key': {'P': ore('plankWood'), 'S': it('create:shaft'), 'L': it('minecraft:lead'), 'A': it('create:ingredient', 15),
                                  'C': it('create:casing', 0)},
                          'result': it('create:rope_winch')})
    recipe('rope_connector', {'type': 'forge:ore_shaped', 'pattern': [' N ', 'N N', 'III'],
                              'key': {'N': ore('nuggetIron'), 'I': it('create:ingredient', 24)},
                              'result': {'item': 'create:rope_connector', 'count': 2}})
    for k, mid in (('altitude', it('minecraft:feather')), ('velocity', it('minecraft:sugar')), ('tilt', it('minecraft:compass'))):
        recipe('%s_sensor' % k, {'type': 'minecraft:crafting_shaped', 'pattern': [' X ', 'RCR'],
                                 'key': {'X': mid, 'R': it('minecraft:redstone'), 'C': it('create:ingredient', 14)},
                                 'result': it('create:%s_sensor' % k)})
    recipe('wheel_mount', {'type': 'minecraft:crafting_shaped', 'pattern': ['III', ' S ', 'KAK'],
                           'key': {'I': it('create:ingredient', 24), 'S': it('create:shaft'), 'K': it('minecraft:dye', 0),
                                   'A': it('create:ingredient', 15)},
                           'result': {'item': 'create:wheel_mount', 'count': 2}})


LANG2 = [
    'tile.create.wooden_propeller.name=Wooden Propeller',
    'tile.create.smart_propeller.name=Smart Propeller',
    'tile.create.propeller_bearing.name=Propeller Bearing',
    'tile.create.gyroscopic_propeller_bearing.name=Gyroscopic Propeller Bearing',
    'tile.create.steam_vent.name=Steam Vent',
    'tile.create.rope_winch.name=Rope Winch',
    'tile.create.rope_connector.name=Rope Connector',
    'tile.create.altitude_sensor.name=Altitude Sensor',
    'tile.create.velocity_sensor.name=Velocity Sensor',
    'tile.create.tilt_sensor.name=Tilt Sensor',
    'tile.create.wheel_mount.name=Wheel Mount',
    'tile.create.wooden_propeller_blades.name=Wooden Propeller Blades',
    'tile.create.smart_propeller_blades.name=Smart Propeller Blades',
    'tile.create.rope_winch_drum.name=Rope Winch Drum',
    'tile.create.wheel_tire.name=Tire',
    'item.create.physics_staff.name=Physics Staff',
    'create.aeronautics.burner_status2=Hot Air Burner: output %s/15, %s, fuel %ss, balloon %s blocks (shared by %s)',
    'create.aeronautics.vent_status=Steam Vent: output %s/15, %s, water %s mB, %s',
    'create.aeronautics.rope_taken=Rope end taken: right-click a Rope Connector to tie it',
    'create.aeronautics.rope_tied=Rope tied, %s blocks long',
    'create.aeronautics.rope_cut=Rope cut',
    'create.aeronautics.rope_lost=That rope\'s winch is gone',
    'create.aeronautics.winch_status=Rope Winch: rope %s blocks (turn the drum to reel in / pay out; sneak to cut)',
    'create.aeronautics.sensor_status=%s - redstone %s',
    'create.aeronautics.staff_no_ship=That is not a ship',
    'create.aeronautics.staff_no_assembler=This ship has no Physics Assembler to push it',
    'create.aeronautics.staff_grab=Grabbed: look around to move it, right-click to let go',
    'create.aeronautics.staff_nudge=Nudge!',
    'create.aeronautics.staff_release=Let go',
    'create.aeronautics.staff_tip=Creative: right-click a ship to grab it, sneak to nudge',
    'create.aeronautics.helm_tip=Right-click on an assembled ship to take the helm',
    'create.aeronautics.helm_keys=%s throttle, %s steer, %s up, %s down, %s boost, %s let go',
    'create.aeronautics.helm_tip_rebind=Keys: Options > Controls > Valkyrien Skies',
    'create.aeronautics.hud_title=Physics Helm',
    'create.aeronautics.hud_alt=Altitude %s',
    'create.aeronautics.wheel_status=Wheel Mount: %s RPM, %s blocks above ground, steering %s deg',
]


# ================================================================== phase 3 (own art, same palette)
HONEY = [(150, 90, 10), (200, 130, 20), (236, 170, 40), (250, 204, 80), (255, 234, 150)]
SLIME = [(60, 110, 50), (90, 150, 70), (120, 190, 90), (160, 220, 120), (210, 250, 180)]


def tex_phase3():
    out = {}
    # swivel bearing: brass ring face + andesite side
    side, d = new(c4(ANDESITE[2]))
    frame(d, ANDESITE)
    d.rectangle((2, 6, 13, 9), fill=c4(BRASS[2]), outline=c4(BRASS[0]))
    d.line((3, 7, 12, 7), fill=c4(BRASS[4]))
    noise(side, 4, 200)
    save_png(side, 'block/aeronautics/swivel_bearing_side')
    top, d = new(c4(BRASS[2]))
    frame(d, BRASS)
    d.ellipse((2, 2, 13, 13), fill=c4(ANDESITE[1]), outline=c4(BRASS[0]))
    d.ellipse((5, 5, 10, 10), fill=c4(BRASS[3]), outline=c4(BRASS[1]))
    for x, y in ((7, 3), (12, 7), (7, 12), (3, 7)):
        d.point((x, y), fill=c4(BRASS[4]))
    noise(top, 3, 201)
    save_png(top, 'block/aeronautics/swivel_bearing_top')
    plate, d = new(c4(BRASS[3]))
    frame(d, BRASS)
    d.ellipse((4, 4, 11, 11), outline=c4(BRASS[1]))
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point((x, y), fill=c4(ANDESITE[0]))
    noise(plate, 3, 202)
    save_png(plate, 'block/aeronautics/swivel_plate')
    out['swivel'] = (side, top, plate)
    # spring: iron cap + coil side
    coil, d = new(c4(IRON[1]))
    for y in range(1, 15, 3):
        d.line((1, y, 14, y + 1), fill=c4(IRON[4]))
        d.line((1, y + 1, 14, y + 2), fill=c4(IRON[2]))
    d.rectangle((0, 0, 15, 1), fill=c4(ANDESITE[2])); d.rectangle((0, 14, 15, 15), fill=c4(ANDESITE[2]))
    noise(coil, 3, 210)
    save_png(coil, 'block/aeronautics/spring_side')
    cap, d = new(c4(ANDESITE[2]))
    frame(d, ANDESITE)
    d.ellipse((4, 4, 11, 11), fill=c4(IRON[3]), outline=c4(IRON[0]))
    d.point((7, 7), fill=c4(IRON[0])); d.point((8, 8), fill=c4(IRON[0]))
    noise(cap, 3, 211)
    save_png(cap, 'block/aeronautics/spring_top')
    out['spring'] = (coil, cap)
    # docking connector: brass collar with a hatched latch face
    dside, d = new(c4(ANDESITE[2]))
    frame(d, BRASS)
    d.rectangle((3, 3, 12, 12), fill=c4(ANDESITE[1]))
    d.line((3, 7, 12, 7), fill=c4(BRASS[3])); d.line((3, 8, 12, 8), fill=c4(BRASS[1]))
    noise(dside, 4, 220)
    save_png(dside, 'block/aeronautics/docking_connector_side')
    dface, d = new(c4(BRASS[2]))
    frame(d, BRASS)
    d.rectangle((3, 3, 12, 12), fill=c4(IRON[0]))
    for i in range(3, 13, 3):
        d.line((3, i, i, 3), fill=c4((240, 196, 40)))
    d.rectangle((6, 6, 9, 9), fill=c4(BRASS[4]), outline=c4(BRASS[0]))
    noise(dface, 3, 221)
    save_png(dface, 'block/aeronautics/docking_connector_face')
    out['dock'] = (dside, dface)
    # redstone magnet: iron horseshoe on red
    mag, d = new(c4((150, 30, 26)))
    frame(d, IRON)
    d.arc((3, 2, 12, 11), 180, 360, fill=c4(IRON[3]), width=2)
    d.rectangle((3, 7, 4, 13), fill=c4(IRON[3])); d.rectangle((11, 7, 12, 13), fill=c4(IRON[3]))
    d.rectangle((3, 12, 4, 13), fill=c4(IRON[4])); d.rectangle((11, 12, 12, 13), fill=c4(IRON[4]))
    noise(mag, 5, 230)
    save_png(mag, 'block/aeronautics/ship_magnet')
    out['magnet'] = mag
    # sensor tops for the new kinds
    def dial(name, draw):
        img, d = new(c4(ANDESITE[2]))
        frame(d, BRASS)
        d.ellipse((2, 2, 13, 13), fill=c4((236, 232, 216)), outline=c4(BRASS[1]))
        draw(d)
        save_png(img, 'block/aeronautics/sensor_%s' % name)
        return img
    out['pilot'] = dial('pilot', lambda d: (d.polygon([(7, 3), (10, 7), (8, 7), (8, 11), (7, 11), (7, 7), (5, 7)], fill=c4(WOOD[1])),))
    out['navigation'] = dial('navigation', lambda d: (d.polygon([(7, 3), (9, 8), (7, 7), (5, 8)], fill=c4((180, 30, 30))), d.polygon([(7, 12), (9, 8), (7, 9), (5, 8)], fill=c4(ANDESITE[1]))))
    out['optical'] = dial('optical', lambda d: (d.ellipse((5, 5, 10, 10), fill=c4((30, 60, 120)), outline=c4(ANDESITE[0])), d.point((7, 6), fill=c4((200, 230, 255)))))
    out['gimbal'] = dial('gimbal', lambda d: (d.ellipse((4, 4, 11, 11), outline=c4(BRASS[1])), d.line((3, 7, 12, 8), fill=c4((40, 140, 90))), d.line((7, 3, 8, 12), fill=c4((40, 140, 90)))))
    # items: tyres, honey glue, merging glue
    for i, (name, r) in enumerate((('small', 4), ('normal', 5), ('large', 6), ('monstrous', 7))):
        img, d = new()
        d.ellipse((7 - r, 7 - r, 8 + r, 8 + r), fill=c4(RUBBER[1]), outline=c4(RUBBER[0]))
        for a in range(0, 360, 30):
            import math
            x = 7.5 + (r - 0.5) * math.cos(math.radians(a)); y = 7.5 + (r - 0.5) * math.sin(math.radians(a))
            d.point((round(x), round(y)), fill=c4(RUBBER[3]))
        h = max(1, r // 2)
        d.ellipse((7 - h, 7 - h, 8 + h, 8 + h), fill=c4(IRON[3]), outline=c4(IRON[0]))
        d.point((7, 7), fill=c4(BRASS[3]))
        p = os.path.join(TEX, 'item', 'tire_%s.png' % name)
        img.save(p)
        out['tire_' + name] = img
    for name, pal in (('honey_glue', HONEY), ('merging_glue', SLIME)):
        img, d = new()
        d.rectangle((4, 5, 11, 14), fill=c4(pal[2]), outline=c4(pal[0]))       # a little jar
        d.rectangle((5, 3, 10, 5), fill=c4(WOOD[2]), outline=c4(WOOD[0]))
        d.line((5, 7, 5, 12), fill=c4(pal[4])); d.point((6, 7), fill=c4(pal[4]))
        if name == 'merging_glue':
            d.line((7, 9, 10, 9), fill=c4(pal[0])); d.line((8, 8, 8, 11), fill=c4(pal[0]))
        img.save(os.path.join(TEX, 'item', name + '.png'))
        out[name] = img
    return out


def gen_models3():
    UPR = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'east': {'x': 90, 'y': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}}
    def states(reg, model_name):
        blockstate(reg, {'facing=' + f: dict({'model': 'create:aeronautics/' + model_name}, **r) for f, r in UPR.items()})
    # swivel bearing (drawn facing up: the turning face on top). The top quarter is the plate, which turns with the
    # rotor: assembled, the bearing shows only its 12/16 body (brass ring on top) and the rotor ship carries the plate
    # in the bearing's own place, so the rotor's blocks sit right on it (Aeronautics look, no gap).
    st = {'particle': 'create:block/aeronautics/swivel_bearing_side', 'side': 'create:block/aeronautics/swivel_bearing_side',
          'top': 'create:block/aeronautics/swivel_bearing_top', 'bottom': 'create:block/andesite_casing',
          'plate': 'create:block/aeronautics/swivel_plate'}
    body = el([0, 0, 0], [16, 12, 16], faces('#side', up='#top', down='#bottom'))
    plate = el([0, 12, 0], [16, 16, 16], faces('#plate'))
    model('swivel_bearing', {'textures': st, 'elements': [body, plate]})
    model('swivel_bearing_base', {'textures': st, 'elements': [body]})
    blockstate('swivel_bearing', {'assembled=%s,facing=%s' % (a, f): dict({'model': 'create:aeronautics/' + ('swivel_bearing_base' if a == 'true' else 'swivel_bearing')}, **r)
                                  for f, r in UPR.items() for a in ('false', 'true')})
    item_model('swivel_bearing', {'parent': 'create:block/aeronautics/swivel_bearing'})
    pt = {'particle': 'create:block/aeronautics/swivel_plate', 'plate': 'create:block/aeronautics/swivel_plate'}
    model('swivel_plate', {'textures': pt, 'elements': [plate]})
    states('swivel_plate', 'swivel_plate')
    # spring: base, coil, cap
    sp = {'particle': 'create:block/aeronautics/spring_top', 'coil': 'create:block/aeronautics/spring_side', 'cap': 'create:block/aeronautics/spring_top'}
    model('aero_spring', {'textures': sp, 'elements': [el([1, 0, 1], [15, 3, 15], faces('#cap')), el([4, 3, 4], [12, 13, 12], faces('#coil', up='#cap', down='#cap')),
                                                       el([3, 13, 3], [13, 16, 13], faces('#cap'))]})
    states('aero_spring', 'aero_spring')
    item_model('aero_spring', {'parent': 'create:block/aeronautics/aero_spring'})
    dk = {'particle': 'create:block/aeronautics/docking_connector_side', 'side': 'create:block/aeronautics/docking_connector_side',
          'face': 'create:block/aeronautics/docking_connector_face'}
    model('docking_connector', {'textures': dk, 'elements': [el([0, 0, 0], [16, 12, 16], faces('#side', up='#face')),
                                                             el([2, 12, 2], [14, 16, 14], faces('#side', up='#face'))]})
    states('docking_connector', 'docking_connector')
    item_model('docking_connector', {'parent': 'create:block/aeronautics/docking_connector'})
    model('ship_magnet', {'parent': 'block/cube_all', 'textures': {'all': 'create:block/aeronautics/ship_magnet'}})
    blockstate('ship_magnet', {'normal': {'model': 'create:aeronautics/ship_magnet'}})
    item_model('ship_magnet', {'parent': 'create:block/aeronautics/ship_magnet'})
    for reg, top in (('pilot_link', 'pilot'), ('navigation_table', 'navigation'), ('optical_sensor', 'optical'), ('gimbal_sensor', 'gimbal')):
        model(reg, {'textures': {'particle': 'create:block/aeronautics/sensor_side', 'side': 'create:block/aeronautics/sensor_side',
                                 'top': 'create:block/aeronautics/sensor_%s' % top},
                    'elements': [el([0, 0, 0], [16, 6, 16], faces('#side', up='#top'))]})
        blockstate(reg, {'normal': {'model': 'create:aeronautics/%s' % reg}})
        item_model(reg, {'parent': 'create:block/aeronautics/%s' % reg})
    for n in ('small', 'normal', 'large', 'monstrous'):
        item_model('tire_' + n, {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'create:item/tire_' + n}})
    for n in ('honey_glue', 'merging_glue'):
        item_model(n, {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'create:item/' + n}})


def gen_recipes3():
    recipe('swivel_bearing', {'type': 'minecraft:crafting_shaped', 'pattern': [' P ', 'BCB', ' S '],
                              'key': {'P': it('minecraft:heavy_weighted_pressure_plate'), 'B': it('create:ingredient', 23), 'C': it('create:bearing'), 'S': it('create:shaft')},
                              'result': it('create:swivel_bearing')})
    recipe('aero_spring', {'type': 'forge:ore_shaped', 'pattern': ['P', 'I', 'P'],
                           'key': {'P': it('create:ingredient', 24), 'I': ore('ingotIron')},
                           'result': {'item': 'create:aero_spring', 'count': 2}})
    recipe('docking_connector', {'type': 'minecraft:crafting_shaped', 'pattern': ['BSB', 'BCB'],
                                 'key': {'B': it('create:ingredient', 23), 'S': it('minecraft:slime_ball'), 'C': it('create:casing', 0)},
                                 'result': {'item': 'create:docking_connector', 'count': 2}})
    recipe('ship_magnet', {'type': 'forge:ore_shaped', 'pattern': ['III', 'IRI', 'I I'],
                               'key': {'I': ore('ingotIron'), 'R': ore('blockRedstone')},
                               'result': it('create:ship_magnet')})
    for reg, mid in (('pilot_link', it('create:physics_helm')), ('navigation_table', it('minecraft:compass')),
                     ('optical_sensor', it('minecraft:ender_eye')), ('gimbal_sensor', it('create:ingredient', 14))):
        recipe(reg, {'type': 'minecraft:crafting_shaped', 'pattern': [' X ', 'RCR'],
                     'key': {'X': mid, 'R': it('minecraft:redstone'), 'C': it('create:ingredient', 14)},
                     'result': it('create:' + reg)})
    for i, (n, mid) in enumerate((('small', 1), ('normal', 2), ('large', 4), ('monstrous', 6))):
        recipe('tire_' + n, {'type': 'forge:ore_shaped', 'pattern': ['KKK', 'KIK', 'KKK'] if mid > 2 else [' K ', 'KIK', ' K '],
                             'key': {'K': it('minecraft:dye', 0), 'I': ore('ingotIron') if mid < 4 else ore('blockIron')},
                             'result': {'item': 'create:tire', 'data': i, 'count': 2 if mid < 4 else 1}})
    recipe('honey_glue', {'type': 'minecraft:crafting_shapeless', 'ingredients': [it('minecraft:slime_ball'), it('minecraft:sugar'), it('minecraft:glass_bottle')],
                          'result': {'item': 'create:honey_glue', 'count': 4}})
    recipe('merging_glue', {'type': 'minecraft:crafting_shapeless', 'ingredients': [it('create:honey_glue'), it('minecraft:slime_ball'), it('minecraft:redstone')],
                            'result': {'item': 'create:merging_glue', 'count': 2}})


LANG3 = [
    'tile.create.swivel_bearing.name=Swivel Bearing',
    'tile.create.swivel_plate.name=Swivel Plate',
    'tile.create.aero_spring.name=Spring',
    'tile.create.docking_connector.name=Docking Connector',
    'tile.create.ship_magnet.name=Ship Magnet',
    'tile.create.pilot_link.name=Pilot Link',
    'tile.create.navigation_table.name=Navigation Table',
    'tile.create.optical_sensor.name=Optical Sensor',
    'tile.create.gimbal_sensor.name=Gimbal Sensor',
    'item.create.tire_small.name=Small Tire',
    'item.create.tire_normal.name=Tire',
    'item.create.tire_large.name=Large Tire',
    'item.create.tire_monstrous.name=Monstrous Tire',
    'item.create.honey_glue.name=Honey Glue',
    'item.create.merging_glue.name=Merging Glue',
    'entity.create.honey_glue.name=Honey Glue',
    'create.aeronautics.tire_tip=%s blocks across, grip x%s - right-click a Wheel Mount to fit',
    'create.aeronautics.tire_fitted=Fitted: %s',
    'create.aeronautics.winch_mode=Rope Winch: %s (rope %s blocks; sneak to cut)',
    'create.aeronautics.winch_mode_0=the shaft reels it (turn one way in, the other out)',
    'create.aeronautics.winch_mode_1=redstone sets the length (signal x 4 blocks, 0 = hold)',
    'create.aeronautics.winch_mode_2=the helm reels it (Space in, X out)',
    'create.aeronautics.nav_how=Use a Compass (world spawn) or a Name Tag / Paper renamed "x z"',
    'create.aeronautics.nav_set=Navigation target: %s %s',
    'create.aeronautics.swivel_blocked=Nothing to turn: put the blocks to swing right on the Swivel Bearing\'s plate first',
    'create.aeronautics.swivel_failed=Could not build the rotor',
    'create.aeronautics.swivel_assembled=Rotor built: the plate and everything standing on it swing on the bearing',
    'create.aeronautics.swivel_disassembled=Rotor put back',
    'create.aeronautics.merge_not_upright=Line them up first: they must stand upright to each other',
    'create.aeronautics.merge_nothing=Nothing to merge',
    'create.aeronautics.merged=Merged into one ship',
    'create.aeronautics.dock_docked=Docked (redstone on either connector lets go; Merging Glue joins them for good)',
    'create.aeronautics.dock_free=Not docked: bring another Docking Connector face to face',
    'create.aeronautics.merging_glue_tip=Right-click a docked Docking Connector: both ships become one',
    'create.aeronautics.spring_picked=Spring picked: right-click another Spring to link them',
    'create.aeronautics.spring_linked=Springs linked, %s blocks apart (click: stiffness, sneak: unhook)',
    'create.aeronautics.spring_unhooked=Spring unhooked',
    'create.aeronautics.spring_stiffness=Spring: %s',
    'create.aeronautics.honey_first=First corner set: right-click the opposite corner',
    'create.aeronautics.honey_done=Honey box %s x %s x %s: a ship assembled inside takes exactly these blocks',
    'create.aeronautics.honey_too_big=Too big (64 blocks at most)',
    'create.aeronautics.honey_removed=Honey box removed',
    'create.aeronautics.honey_tip=Click two corners: a ship built inside takes exactly the blocks in the box (sneak-click inside to remove)',
    'create.aeronautics.hud_throttle=Throttle %s%%',
]


def tex_phase3b():
    out = {}
    def save_item(img, name):
        img.save(os.path.join(TEX, 'item', name + '.png'))
    # auger: copper screw blades
    hub, d = new(c4(COPPER[2]))
    frame(d, COPPER)
    d.ellipse((4, 4, 11, 11), fill=c4(ANDESITE[2]), outline=c4(COPPER[0]))
    noise(hub, 4, 300)
    save_png(hub, 'block/aeronautics/auger_hub')
    blade, d = new(c4(COPPER[3]))
    for y in range(16):
        d.line((0, y, 15, y), fill=c4(COPPER[2] if (y // 2) % 2 else COPPER[3]))
    for x in range(0, 16, 4):
        d.line((x, 0, x + 3, 15), fill=c4(COPPER[1]))
    save_png(blade, 'block/aeronautics/auger_blade')
    out['auger'] = blade
    # transmission casings: andesite casing + a dial / arrows window
    for name, accent in (('analog_transmission', BRASS), ('directional_gearshift', [(30, 90, 140), (50, 120, 180), (80, 160, 220), (130, 200, 240), (200, 235, 255)])):
        img, d = new(c4(ANDESITE[2]))
        frame(d, ANDESITE)
        d.rectangle((3, 3, 12, 12), fill=c4(WOOD[2]), outline=c4(ANDESITE[0]))
        if name == 'analog_transmission':
            d.ellipse((4, 4, 11, 11), fill=c4((236, 232, 216)), outline=c4(accent[1]))
            d.line((7, 7, 10, 5), fill=c4((180, 30, 30)))
        else:
            d.polygon([(4, 7), (7, 4), (7, 6), (11, 6), (11, 9), (7, 9), (7, 11)], fill=c4(accent[2]))
        noise(img, 3, 310 + len(name))
        save_png(img, 'block/aeronautics/' + name)
        out[name] = img
    # accumulator / inductor: a redstone slab with a coil or a column of lamps
    for name in ('redstone_accumulator', 'redstone_inductor'):
        img, d = new(c4((150, 150, 146)))
        d.rectangle((0, 0, 15, 15), outline=c4((90, 90, 88)))
        d.line((7, 12, 7, 15), fill=c4((200, 30, 30))); d.line((7, 0, 7, 3), fill=c4((255, 60, 50)))
        if name == 'redstone_accumulator':
            for i, y in enumerate(range(4, 12, 2)):
                d.rectangle((5, y, 10, y + 1), fill=c4((120 + i * 30, 20, 20)))
        else:
            for y in range(4, 12, 2):
                d.arc((4, y - 1, 11, y + 2), 0, 180, fill=c4(COPPER[3]))
        save_png(img, 'block/aeronautics/' + name)
        out[name] = img
    # absorber: honeycomb sponge
    ab, d = new(c4((210, 190, 80)))
    for y in range(0, 16, 4):
        for x in range((y // 4 % 2) * 2, 16, 4):
            d.ellipse((x, y, x + 2, y + 2), fill=c4((150, 130, 40)))
    frame(d, BRASS)
    save_png(ab, 'block/aeronautics/absorber')
    out['absorber'] = ab
    # handles
    for name, pal in (('iron_handle', IRON), ('copper_handle', COPPER)):
        img, d = new(c4(pal[2]))
        for y in range(16):
            d.line((0, y, 15, y), fill=c4(pal[3] if y % 3 else pal[1]))
        save_png(img, 'block/aeronautics/' + name)
        out[name] = img
    # envelope encased shaft: white cloth casing with a shaft hole
    es, d = new(c4(DYE_RGB['white']))
    for y in range(0, 16, 3):
        d.line((0, y, 15, y), fill=c4((210, 210, 204)))
    d.rectangle((0, 0, 15, 15), outline=c4((176, 176, 170)))
    save_png(es, 'block/aeronautics/envelope_encased_shaft')
    out['envshaft'] = es
    # pearlescent levitite: levitite with a mother-of-pearl sheen
    pl, d = new(c4(LEVI[3]))
    rnd = random.Random(320)
    for _ in range(40):
        x, y = rnd.randint(0, 15), rnd.randint(0, 15)
        d.point((x, y), fill=c4(rnd.choice([(255, 220, 240), (210, 240, 255), (240, 255, 220), LEVI[4], LEVI[2]])))
    frame(d, LEVI)
    save_png(pl, 'block/aeronautics/pearlescent_levitite')
    out['pearl'] = pl
    # mounted potato cannon: barrel side + muzzle
    cs, d = new(c4(COPPER[2]))
    frame(d, COPPER)
    for y in (5, 10):
        d.line((1, y, 14, y), fill=c4(BRASS[3]))
    save_png(cs, 'block/aeronautics/potato_cannon_side')
    cm, d = new(c4(COPPER[2]))
    d.ellipse((2, 2, 13, 13), fill=c4((30, 26, 24)), outline=c4(BRASS[3]))
    save_png(cm, 'block/aeronautics/potato_cannon_muzzle')
    out['cannon'] = cs
    # symmetric sail
    sl, d = new(c4((236, 236, 230)))
    d.rectangle((0, 0, 15, 15), outline=c4(WOOD[1]))
    d.line((0, 0, 15, 15), fill=c4(WOOD[2])); d.line((15, 0, 0, 15), fill=c4(WOOD[2]))
    save_png(sl, 'block/aeronautics/white_symmetric_sail')
    out['sail'] = sl
    # items: goggles, engine assembly, gyro mechanism
    g, d = new()
    d.rectangle((1, 6, 14, 8), fill=c4(WOOD[1]))
    for x0 in (2, 9):
        d.ellipse((x0, 4, x0 + 5, 9), fill=c4((120, 190, 220)), outline=c4(BRASS[1]))
        d.point((x0 + 1, 5), fill=c4((230, 250, 255)))
    save_item(g, 'aviator_goggles')
    out['goggles'] = g
    e, d = new()
    d.rectangle((3, 4, 12, 12), fill=c4(ANDESITE[2]), outline=c4(ANDESITE[0]))
    for x in (4, 7, 10):
        d.line((x, 2, x, 4), fill=c4(COPPER[3]))
    d.ellipse((5, 6, 10, 11), fill=c4(BRASS[3]), outline=c4(BRASS[0]))
    save_item(e, 'engine_assembly')
    gy, d = new()
    d.ellipse((2, 2, 13, 13), outline=c4(BRASS[2]))
    d.ellipse((4, 5, 11, 10), outline=c4(BRASS[3]))
    d.ellipse((6, 6, 9, 9), fill=c4(ANDESITE[3]), outline=c4(ANDESITE[0]))
    save_item(gy, 'gyro_mechanism')
    out['gyro'] = gy
    # goggles armour layer (64x32 player head area only)
    arm = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    ad = ImageDraw.Draw(arm)
    ad.rectangle((0, 10, 31, 11), fill=c4(WOOD[1]))                            # strap round the head
    for x0 in (9, 13):
        ad.rectangle((x0, 10, x0 + 2, 12), fill=c4((120, 190, 220)), outline=c4(BRASS[1]))
    os.makedirs(os.path.join(TEX, 'models', 'armor'), exist_ok=True)
    arm.save(os.path.join(TEX, 'models', 'armor', 'aviator_layer_1.png'))
    return out


def gen_models3b():
    UPR = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'east': {'x': 90, 'y': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}}
    # auger: our propeller geometry, copper, long thin screw blades
    tx = {'particle': 'create:block/aeronautics/auger_hub', 'hub': 'create:block/aeronautics/auger_hub', 'blade': 'create:block/aeronautics/auger_blade'}
    auger_blades = [el([6, 6, -2], [10, 10, 5], faces('#hub')),
                    el([1, 7, 0], [15, 9, 4], faces('#blade'), {'origin': [8, 8, 2], 'axis': 'z', 'angle': 22.5}),
                    el([7, 1, 0], [9, 15, 4], faces('#blade'), {'origin': [8, 8, 2], 'axis': 'z', 'angle': 22.5})]
    model('auger_shaft', {'textures': tx, 'elements': PROP_HUB})
    model('auger_shaft_blades', {'textures': tx, 'elements': auger_blades})
    model('auger_shaft_item', {'textures': tx, 'elements': PROP_HUB + auger_blades, 'display': {'gui': {'rotation': [30, 225, 0], 'scale': [0.6, 0.6, 0.6]}}})
    blockstate('auger_shaft', {'facing=' + f: dict({'model': 'create:aeronautics/auger_shaft'}, **r) for f, r in DIR6.items()})
    blockstate('auger_shaft_blades', {'facing=' + f: dict({'model': 'create:aeronautics/auger_shaft_blades'}, **r) for f, r in DIR6.items()})
    item_model('auger_shaft', {'parent': 'create:block/aeronautics/auger_shaft_item'})
    # transmissions / envelope shaft: Create's encased shaft shape with our casing
    for reg, tex in (('analog_transmission', 'analog_transmission'), ('directional_gearshift', 'directional_gearshift'),
                     ('envelope_encased_shaft', 'envelope_encased_shaft')):
        for a in 'xyz':
            save_json({'parent': 'create:block/encased_shaft_' + a,
                       'textures': {'casing': 'create:block/aeronautics/' + tex, 'particle': 'create:block/aeronautics/' + tex}},
                      os.path.join(MODELS, 'block', 'aeronautics', '%s_%s.json' % (reg, a)))
        blockstate(reg, {'axis=' + a: {'model': 'create:aeronautics/%s_%s' % (reg, a)} for a in 'xyz'})
        item_model(reg, {'parent': 'create:block/aeronautics/%s_y' % reg})
    # diodes (drawn with the output to the north, like the vanilla repeater's texture)
    for reg in ('redstone_accumulator', 'redstone_inductor'):
        t = 'create:block/aeronautics/' + reg
        model(reg, {'textures': {'particle': t, 'top': t, 'side': 'create:block/aeronautics/sensor_side'},
                    'elements': [el([0, 0, 0], [16, 2, 16], faces('#side', up='#top', down='#side')),
                                 el([6, 2, 6], [10, 5, 10], faces('#side', up='#top'))]})
        blockstate(reg, {'facing=' + f: dict({'model': 'create:aeronautics/' + reg}, **r) for f, r in
                         {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}}.items()})
        item_model(reg, {'parent': 'create:block/aeronautics/' + reg})
    for reg, tex in (('absorber', 'absorber'), ('pearlescent_levitite', 'pearlescent_levitite'), ('white_symmetric_sail', 'white_symmetric_sail')):
        model(reg, {'parent': 'block/cube_all', 'textures': {'all': 'create:block/aeronautics/' + tex}})
        blockstate(reg, {'normal': {'model': 'create:aeronautics/' + reg}})
        item_model(reg, {'parent': 'create:block/aeronautics/' + reg})
    # handles: a bar on two posts, drawn standing on the floor (facing up)
    for reg in ('iron_handle', 'copper_handle'):
        t = 'create:block/aeronautics/' + reg
        model(reg, {'textures': {'particle': t, 'bar': t}, 'elements': [
            el([3, 0, 7], [5, 10, 9], faces('#bar')), el([11, 0, 7], [13, 10, 9], faces('#bar')), el([3, 10, 7], [13, 12, 9], faces('#bar'))]})
        blockstate(reg, {'facing=' + f: dict({'model': 'create:aeronautics/' + reg}, **r) for f, r in UPR.items()})
        item_model(reg, {'parent': 'create:block/aeronautics/' + reg})
    ct = {'particle': 'create:block/aeronautics/potato_cannon_side', 'side': 'create:block/aeronautics/potato_cannon_side',
          'muzzle': 'create:block/aeronautics/potato_cannon_muzzle', 'base': 'create:block/andesite_casing'}
    model('mounted_potato_cannon', {'textures': ct, 'elements': [el([1, 0, 1], [15, 4, 15], faces('#base')),
                                                                el([4, 4, 4], [12, 16, 12], faces('#side', up='#muzzle', down='#base'))]})
    blockstate('mounted_potato_cannon', {'facing=' + f: dict({'model': 'create:aeronautics/mounted_potato_cannon'}, **r) for f, r in UPR.items()})
    item_model('mounted_potato_cannon', {'parent': 'create:block/aeronautics/mounted_potato_cannon'})
    for n in ('aviator_goggles', 'engine_assembly', 'gyro_mechanism'):
        item_model(n, {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'create:item/' + n}})


def gen_recipes3b():
    recipe('auger_shaft', {'type': 'minecraft:crafting_shaped', 'pattern': [' C ', 'CSC', ' C '],
                           'key': {'C': it('create:ingredient', 22), 'S': it('create:shaft')}, 'result': it('create:auger_shaft')})
    recipe('analog_transmission', {'type': 'minecraft:crafting_shaped', 'pattern': ['C', 'G', 'R'],
                                   'key': {'C': it('create:casing', 0), 'G': it('create:cogwheel_small'), 'R': it('minecraft:comparator')}, 'result': it('create:analog_transmission')})
    recipe('directional_gearshift', {'type': 'minecraft:crafting_shaped', 'pattern': ['C', 'G', 'R'],
                                     'key': {'C': it('create:casing', 0), 'G': it('create:gearshift'), 'R': it('minecraft:redstone')}, 'result': it('create:directional_gearshift')})
    recipe('redstone_accumulator', {'type': 'minecraft:crafting_shaped', 'pattern': ['RTR', 'SSS'],
                                    'key': {'R': it('minecraft:redstone'), 'T': it('minecraft:comparator'), 'S': it('minecraft:stone_slab', 0)}, 'result': it('create:redstone_accumulator')})
    recipe('redstone_inductor', {'type': 'minecraft:crafting_shaped', 'pattern': ['RTR', 'SSS'],
                                 'key': {'R': it('minecraft:redstone'), 'T': it('minecraft:repeater'), 'S': it('minecraft:stone_slab', 0)}, 'result': it('create:redstone_inductor')})
    recipe('absorber', {'type': 'minecraft:crafting_shaped', 'pattern': ['BSB'], 'key': {'B': it('create:ingredient', 23), 'S': it('minecraft:sponge', 0)},
                        'result': it('create:absorber')})
    recipe('iron_handle', {'type': 'forge:ore_shaped', 'pattern': ['III', 'N N'], 'key': {'I': it('create:ingredient', 24), 'N': ore('nuggetIron')},
                           'result': {'item': 'create:iron_handle', 'count': 2}})
    recipe('copper_handle', {'type': 'minecraft:crafting_shaped', 'pattern': ['CCC', 'N N'], 'key': {'C': it('create:ingredient', 22), 'N': it('create:ingredient', 19)},
                             'result': {'item': 'create:copper_handle', 'count': 2}})
    recipe('envelope_encased_shaft', {'type': 'minecraft:crafting_shapeless', 'ingredients': [it('create:shaft'), it('create:envelope', 0)],
                                      'result': it('create:envelope_encased_shaft')})
    recipe('pearlescent_levitite', {'type': 'minecraft:crafting_shaped', 'pattern': [' P ', 'PLP', ' P '],
                                    'key': {'P': it('minecraft:ender_pearl'), 'L': it('create:levitite')}, 'result': it('create:pearlescent_levitite')})
    recipe('mounted_potato_cannon', {'type': 'minecraft:crafting_shaped', 'pattern': ['P', 'C'],
                                     'key': {'P': it('create:potato_cannon'), 'C': it('create:casing', 0)}, 'result': it('create:mounted_potato_cannon')})
    recipe('white_symmetric_sail', {'type': 'forge:ore_shaped', 'pattern': ['SWS'], 'key': {'S': ore('stickWood'), 'W': it('minecraft:wool', 0)},
                                    'result': {'item': 'create:white_symmetric_sail', 'count': 2}})
    recipe('aviator_goggles', {'type': 'minecraft:crafting_shaped', 'pattern': ['LLL', 'GBG'],
                               'key': {'L': it('minecraft:leather'), 'G': it('minecraft:glass_pane'), 'B': it('create:ingredient', 23)}, 'result': it('create:aviator_goggles')})
    recipe('engine_assembly', {'type': 'minecraft:crafting_shaped', 'pattern': ['CAC', 'SGS'],
                               'key': {'C': it('create:ingredient', 22), 'A': it('create:ingredient', 15), 'S': it('create:shaft'), 'G': it('create:cogwheel_small')},
                               'result': it('create:engine_assembly')})
    recipe('gyro_mechanism', {'type': 'minecraft:crafting_shaped', 'pattern': ['BPB', ' C '],
                              'key': {'B': it('create:ingredient', 23), 'P': it('create:ingredient', 14), 'C': it('minecraft:compass')},
                              'result': it('create:gyro_mechanism')})


LANG3B = [
    'tile.create.auger_shaft.name=Auger Shaft',
    'tile.create.auger_shaft_blades.name=Auger Blades',
    'tile.create.analog_transmission.name=Analog Transmission',
    'tile.create.directional_gearshift.name=Directional Gearshift',
    'tile.create.redstone_accumulator.name=Redstone Accumulator',
    'tile.create.redstone_inductor.name=Redstone Inductor',
    'tile.create.absorber.name=Absorber',
    'tile.create.iron_handle.name=Iron Handle',
    'tile.create.copper_handle.name=Copper Handle',
    'tile.create.envelope_encased_shaft.name=Envelope Encased Shaft',
    'tile.create.pearlescent_levitite.name=Pearlescent Levitite',
    'tile.create.mounted_potato_cannon.name=Mounted Potato Cannon',
    'tile.create.white_symmetric_sail.name=White Symmetric Sail',
    'item.create.aviator_goggles.name=Aviator\'s Goggles',
    'item.create.engine_assembly.name=Engine Assembly',
    'item.create.gyro_mechanism.name=Gyro Mechanism',
    'create.aeronautics.logic_status=Output %s, one step every %s ticks (click to change)',
    'create.aeronautics.handle_ground=Handles hold you on a moving ship',
    'create.aeronautics.handle_hold=Holding on (sneak to let go)',
    'create.aeronautics.cannon_status=Mounted Potato Cannon: %s (a redstone pulse fires)',
    'create.aeronautics.goggles_alt=Alt %s (sea level %s)',
    'create.aeronautics.goggles_speed=%s m/s, climb %s',
    'create.aeronautics.goggles_heading=Heading %s %s',
    'create.aeronautics.goggles_fps=%s fps',
    'create.aeronautics.swivel_status=Swivel Bearing: %s RPM, rotor %s, %s, at %s deg (sneak-click: this; click: build / put back)',
    'create.aeronautics.hud_cruise=Held throttle %s%% (redstone on the helm keeps it)',
]


def gen_lang():
    lines = ['', '# Create: Aeronautics group (based on Create Aeronautics / Simulated by the Simulated Team, code MIT; our own names / text)',
             'tile.create.physics_assembler.name=Physics Assembler',
             'tile.create.andesite_propeller.name=Andesite Propeller',
             'tile.create.andesite_propeller_blades.name=Andesite Propeller Blades',
             'tile.create.hot_air_burner.name=Hot Air Burner',
             'tile.create.levitite.name=Levitite',
             'tile.create.physics_helm.name=Physics Helm',
             'tile.create.envelope.name=Envelope']
    for c in DYES:
        lines.append('tile.create.envelope.%s.name=%s Envelope' % (DYE_UNLOC.get(c, c), LABEL[c]))
    lines += ['create.aeronautics.assembled=Assembling the ship - everything touching the assembler takes off with it',
              'create.aeronautics.disassembling=Landing: the ship lines up with the world and turns back into blocks',
              'create.aeronautics.anchor_down=Anchor dropped: the ship holds still',
              'create.aeronautics.anchor_up=Anchor raised: the ship flies again',
              'create.aeronautics.burner_status=Hot Air Burner: output %s/15, %s blocks of balloon',
              'create.aeronautics.helm_no_ship=Assemble the ship first (Physics Assembler)',
              'create.aeronautics.helm_taken=At the helm - keys in the corner (rebind: Controls > Valkyrien Skies)'] + LANG2 + LANG3 + LANG3B
    with open(LANG) as f:
        cur = f.read()
    if 'Create: Aeronautics group' in cur:
        cur = cur[:cur.index('\n# Create: Aeronautics group')].rstrip('\n') + '\n'
    with open(LANG, 'w') as f:
        f.write(cur.rstrip('\n') + '\n' + '\n'.join(lines) + '\n')


def gen_preview(imgs):
    """one sheet of every new texture at 8x, for a quick look (not shipped)"""
    out = Image.new('RGBA', (len(imgs) * 136 + 8, 144), (30, 30, 34, 255))
    for i, im in enumerate(imgs):
        out.paste(im.resize((128, 128), Image.NEAREST), (8 + i * 136, 8))
    p = os.path.expanduser('~/mc-mods/research/aeronautics-textures.png')
    out.save(p)


def main():
    a = tex_assembler()
    hub, blade = tex_propeller()
    b = tex_burner()
    envs = [tex_envelope(c) for c in DYES]
    lev = tex_levitite()
    wood, brass = tex_helm()
    gen_models()
    gen_recipes()
    gen_lang()
    p2 = tex_propellers2()
    bs = [tex_bearing_side('propeller', ANDESITE), tex_bearing_side('gyroscopic', BRASS)]
    vs, vtop = tex_vent()
    wf, wd, we = tex_winch()
    sside, sens = tex_sensors()
    tire, rim, mount = tex_wheel()
    staff = tex_staff()
    gen_models2()
    gen_recipes2()
    p3 = tex_phase3()
    gen_models3()
    gen_recipes3()
    p3b = tex_phase3b()
    gen_models3b()
    gen_recipes3b()
    gen_preview([a['top'], a['side'], hub, blade, b['side'], b['top_lit'], envs[0], envs[14], lev, wood, brass,
                 p2['wooden'][0], p2['wooden'][1], p2['smart'][0], p2['smart'][1], bs[0], bs[1], vs, vtop, wf, wd, we,
                 sens['altitude'], sens['velocity'], sens['tilt'], tire, rim, mount, staff,
                 p3['swivel'][1], p3['swivel'][2], p3['spring'][0], p3['dock'][1], p3['magnet'], p3['pilot'], p3['navigation'],
                 p3['tire_large'], p3['honey_glue'], p3['merging_glue'], p3b['auger'], p3b['analog_transmission'],
                 p3b['directional_gearshift'], p3b['redstone_accumulator'], p3b['absorber'], p3b['pearl'], p3b['cannon'], p3b['goggles'], p3b['gyro']])


if __name__ == '__main__':
    main()
