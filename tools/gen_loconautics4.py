"""Create: Loconautics, part 4 (12-09): boilerworks + everything else that was missing. Our own art (PIL / recoloured
from this repo's own textures), our own model geometry, lang and the MIT recipe data turned into 1.12 JSON.
Run from the repo root: python3 tools/gen_loconautics4.py
"""
import json
import math
import os
import re
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_loconautics as G  # noqa: E402
from gen_loconautics import new, noise, shade, bevel, bolt, save_png, save_json, item_model, blockstate, recipe, faces, el, it, ore, IRON, BRASS, DYES, LABEL, DYE_ORE, HFACING  # noqa: E402

def model(name, obj):
    """1.12 face textures must be #keys: turn literal paths into texture variables"""
    obj = json.loads(json.dumps(obj))   # face dicts are shared between models: never edit them in place
    tex = dict(obj.get('textures', {}))
    keys = {}
    for e in obj.get('elements', []):
        for f in e['faces'].values():
            t = f['texture']
            if not t.startswith('#'):
                if t not in keys:
                    k = 't%d' % len(keys)
                    keys[t] = k
                    tex[k] = t
                f['texture'] = '#' + keys[t]
    if tex:
        obj['textures'] = tex
    G.model(name, obj)


STYLES = ['ribbed', 'paneled', 'plated', 'framed', 'slatted']
METALS = ['andesite', 'brass', 'copper', 'industrial', 'zinc']
COLORS = DYES + METALS
CASINGS = DYES + ['industrial']
SIZES = ['small', 'medium', 'big', 'double']
T = 'create:block/loconautics/'
SHEET = it('create:industrial_iron_sheet')
LBL = dict(LABEL, andesite='Andesite', brass='Brass', copper='Copper', industrial='Industrial', zinc='Zinc')
TEXROOT = G.TEX


def tpath(rel):
    return os.path.join(TEXROOT, rel + '.png')


def load(rel):
    return Image.open(tpath(rel)).convert('RGBA')


def grey(img, k=1.0):
    """luminance copy (for tint layers)"""
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            v = max(0, min(255, int((0.3 * r + 0.59 * g + 0.11 * b) * k)))
            px[x, y] = (v, v, v, a)
    return img


def recolor(img, rgb, mix=0.75):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            l = (0.3 * r + 0.59 * g + 0.11 * b) / 160.0
            px[x, y] = tuple(max(0, min(255, int(c * (1 - mix) + rgb[i] * l * mix))) for i, c in enumerate((r, g, b))) + (a,)
    return img


IND = (86, 90, 96)


# ------------------------------------------------------------------ textures
def tex_boiler():
    for st in STYLES:
        img, d = new(fill=(205, 205, 205, 255))
        noise(img, 5, seed=len(st))
        if st == 'ribbed':
            for y in (0, 5, 10, 15):
                d.line((0, y, 15, y), fill=(150, 150, 150, 255)); d.line((0, y + 1, 15, y + 1), fill=(235, 235, 235, 255))
        elif st == 'paneled':
            for x0 in (0, 8):
                bevel(d, x0, 0, x0 + 7, 15, (205, 205, 205))
        elif st == 'plated':
            d.line((0, 7, 15, 7), fill=(140, 140, 140, 255))
            for x in range(1, 16, 3):
                d.point((x, 1), fill=(245, 245, 245, 255)); d.point((x, 13), fill=(245, 245, 245, 255))
        elif st == 'framed':
            d.rectangle((0, 0, 15, 15), outline=(150, 150, 150, 255)); d.rectangle((2, 2, 13, 13), outline=(235, 235, 235, 255))
        else:
            for x in range(0, 16, 3):
                d.line((x, 0, x, 15), fill=(160, 160, 160, 255)); d.line((x + 1, 0, x + 1, 15), fill=(228, 228, 228, 255))
        save_png(img, 'block/loconautics/boiler_' + st)
    # untinted iron band / end ring / firebox front frame / soot / door
    img, d = new(fill=IRON[2] + (255,))
    noise(img, 6, seed=3)
    d.ellipse((1, 1, 14, 14), outline=IRON[4] + (255,)); d.ellipse((4, 4, 11, 11), fill=IRON[1] + (255,), outline=IRON[3] + (255,))
    for a in range(0, 360, 45):
        bolt(d, int(7 + 5.5 * math.cos(math.radians(a))), int(7 + 5.5 * math.sin(math.radians(a))))
    save_png(img, 'block/loconautics/boiler_end')
    img, d = new(fill=IRON[1] + (255,))
    bevel(d, 0, 0, 15, 15, IRON[3]); d.rectangle((3, 2, 12, 12), fill=(0, 0, 0, 0))
    for p in ((1, 1), (13, 1), (1, 13), (13, 13)):
        bolt(d, *p)
    save_png(img, 'block/loconautics/firebox_front')
    img, d = new(fill=(28, 24, 22, 255)); noise(img, 8, seed=9)
    for x in range(1, 16, 3):
        d.line((x, 12, x, 15), fill=(60, 56, 52, 255))
    save_png(img, 'block/loconautics/firebox_soot')
    img, d = new()
    d.rectangle((0, 2, 4, 12), fill=IRON[3] + (255,)); d.rectangle((0, 2, 4, 12), outline=IRON[1] + (255,))
    for y in range(4, 11, 2):
        d.line((1, y, 3, y), fill=(0, 0, 0, 0))   # grille slots: see the fire through the door
    d.point((3, 7), fill=BRASS[2] + (255,))
    save_png(img, 'block/loconautics/firebox_door')


def tex_parts():
    # driving wheel: iron tyre, 10 spokes, red hub (tinted hub would need tint on a TESR model - fixed red like the video)
    img, d = new()
    # 12-10: rim ring + 10 two-pixel spokes + a big red boss (the old 1 px spokes vanished inside the new 3D tyre)
    d.ellipse((0, 0, 15, 15), fill=IRON[1] + (255,)); d.ellipse((1, 1, 14, 14), fill=IRON[3] + (255,)); d.ellipse((2, 2, 13, 13), fill=(0, 0, 0, 0))
    for i in range(10):
        a = math.radians(i * 36 + 9)
        d.line((7.5, 7.5, 7.5 + 5.8 * math.cos(a), 7.5 + 5.8 * math.sin(a)), fill=IRON[2] + (255,), width=2)
    d.ellipse((4, 4, 11, 11), fill=(130, 24, 28, 255)); d.ellipse((5, 5, 10, 10), fill=(175, 40, 42, 255)); d.ellipse((6, 6, 9, 9), fill=(205, 60, 58, 255)); d.point((7, 7), fill=IRON[5] + (255,)); d.point((8, 8), fill=IRON[5] + (255,))
    save_png(img, 'block/loconautics/wheel_face')
    img, d = new(fill=IRON[2] + (255,)); d.line((0, 0, 15, 0), fill=IRON[4] + (255,)); d.line((0, 15, 15, 15), fill=IRON[0] + (255,)); noise(img, 5, seed=4)
    save_png(img, 'block/loconautics/wheel_tread')
    img, d = new(fill=(170, 174, 180, 255)); d.line((0, 0, 15, 0), fill=(220, 224, 228, 255)); d.line((0, 15, 15, 15), fill=(110, 114, 120, 255))
    save_png(img, 'block/loconautics/rod')
    img, d = new(fill=IRON[2] + (255,)); noise(img, 5, seed=5)
    for y in (2, 13):
        d.line((0, y, 15, y), fill=IRON[4] + (255,))
    for x in (1, 5, 10, 14):
        bolt(d, x, 4)
    save_png(img, 'block/loconautics/cylinder')
    # attachments
    img, d = new(fill=IND + (255,)); bevel(d, 0, 0, 15, 15, IND); d.ellipse((4, 4, 11, 11), fill=IRON[1] + (255,), outline=BRASS[2] + (255,)); d.rectangle((7, 4, 8, 11), fill=IRON[4] + (255,))
    save_png(img, 'block/loconautics/steam_takeoff')
    img, d = new(fill=BRASS[2] + (255,)); bevel(d, 0, 0, 15, 15, BRASS[2]); d.rectangle((5, 5, 10, 10), fill=BRASS[1] + (255,)); d.line((2, 8, 13, 8), fill=(190, 40, 30, 255))
    save_png(img, 'block/loconautics/safety_valve')
    img, d = new(fill=IND + (255,)); bevel(d, 0, 0, 15, 15, IND); d.rectangle((3, 3, 12, 12), fill=IRON[0] + (255,)); d.rectangle((4, 9, 11, 11), fill=(30, 30, 34, 255))
    for x in range(4, 12, 2):
        d.point((x, 10), fill=(70, 70, 74, 255))
    for p in ((1, 1), (13, 1), (1, 13), (13, 13)):
        bolt(d, *p)
    save_png(img, 'block/loconautics/firebox_stocker')
    img, d = new(fill=(200, 200, 200, 255)); bevel(d, 0, 0, 15, 15, (200, 200, 200)); d.ellipse((3, 3, 12, 12), fill=(110, 110, 110, 255)); d.ellipse((5, 5, 10, 10), fill=(60, 60, 60, 255))
    save_png(img, 'block/loconautics/nozzle_socket')
    img, d = new(fill=(60, 60, 64, 255)); d.ellipse((2, 2, 13, 13), fill=(232, 232, 220, 255)); d.ellipse((4, 4, 11, 11), fill=(250, 250, 240, 255))
    save_png(img, 'block/loconautics/headlight_lens')
    img, d = new(fill=(48, 50, 54, 255)); bevel(d, 0, 0, 15, 15, (48, 50, 54)); noise(img, 4, seed=8)
    save_png(img, 'block/loconautics/headlight_body')
    img, d = new(fill=(200, 200, 200, 255)); bevel(d, 0, 0, 15, 15, (200, 200, 200))
    for y in range(3, 13, 3):
        d.line((2, y, 13, y), fill=(120, 120, 120, 255))
    save_png(img, 'block/loconautics/engine_shell')
    img, d = new(fill=(30, 30, 32, 255)); d.rectangle((1, 1, 14, 14), outline=IRON[3] + (255,)); d.ellipse((4, 4, 11, 11), fill=IRON[2] + (255,))
    save_png(img, 'block/loconautics/hose_end')
    img, d = new(fill=IND + (255,)); bevel(d, 0, 0, 15, 15, IND); d.ellipse((2, 2, 13, 13), outline=BRASS[2] + (255,)); d.line((7, 2, 7, 13), fill=IRON[4] + (255,))
    save_png(img, 'block/loconautics/turntable_bearing')
    img, d = new(fill=(96, 72, 48, 255))
    for x in range(0, 16, 4):
        d.line((x, 0, x, 15), fill=(70, 52, 34, 255))
    d.rectangle((0, 0, 15, 15), outline=IRON[2] + (255,)); bolt(d, 1, 1); bolt(d, 13, 13)
    save_png(img, 'block/loconautics/turntable_plate')
    img, d = new(fill=(230, 230, 230, 255))
    d.rectangle((0, 0, 15, 3), fill=(52, 62, 150, 255)); d.rectangle((0, 6, 15, 9), fill=(150, 38, 36, 255)); d.rectangle((0, 12, 15, 15), fill=(232, 186, 44, 255))
    save_png(img, 'block/loconautics/ball')
    img, d = new(fill=(210, 60, 120, 255)); noise(img, 18, seed=11)
    for p in ((3, 3), (10, 5), (6, 11), (12, 12)):
        d.point(p, fill=(255, 170, 210, 255))
    save_png(img, 'block/loconautics/cerisene_block')
    for kind, frames in (('still', 16), ('flowing', 16)):
        img = Image.new('RGBA', (16, 16 * frames))
        for f in range(frames):
            fr, d = new(fill=(205, 70, 140, 230)); noise(fr, 14, seed=f + (0 if kind == 'still' else 50))
            img.paste(fr, (0, 16 * f))
        save_png(img, 'fluid/cerisene_' + kind)
        with open(tpath('fluid/cerisene_' + kind) + '.mcmeta', 'w') as fh:
            json.dump({'animation': {'frametime': 2 if kind == 'flowing' else 3}}, fh)
    # gauge parts
    img, d = new(fill=(40, 40, 44, 255)); d.ellipse((4, 4, 11, 11), fill=(190, 40, 30, 255))
    save_png(img, 'block/loconautics/gauge_button')
    img, d = new(fill=(170, 174, 180, 255)); d.rectangle((6, 0, 9, 15), fill=(60, 60, 64, 255))
    save_png(img, 'block/loconautics/gauge_lever')


def tex_items():
    def it_png(name, draw):
        img, d = new(); draw(d); save_png(img, 'item/' + name)
    it_png('train_wheel', lambda d: (d.ellipse((1, 1, 14, 14), fill=IRON[1] + (255,)), d.ellipse((2, 2, 13, 13), fill=IRON[4] + (255,)), d.ellipse((3, 3, 12, 12), fill=IRON[2] + (255,)),
                                     [d.line((7.5, 7.5, 7.5 + 4.5 * math.cos(math.radians(a)), 7.5 + 4.5 * math.sin(math.radians(a))), fill=IRON[4] + (255,)) for a in range(0, 360, 45)],
                                     d.ellipse((6, 6, 9, 9), fill=(170, 40, 40, 255))))
    it_png('boiler_tubes', lambda d: [d.rectangle((2 + 3 * i, 1, 3 + 3 * i, 14), fill=(196, 120, 70, 255), outline=(120, 70, 40, 255)) for i in range(4)])
    it_png('industrial_iron_rod', lambda d: (d.line((3, 13, 13, 3), fill=IND + (255,), width=2), d.line((3, 12, 12, 3), fill=IRON[4] + (255,))))
    it_png('valve_gear', lambda d: (d.line((2, 13, 13, 6), fill=IRON[4] + (255,), width=2), d.line((5, 4, 12, 12), fill=IRON[3] + (255,), width=2), d.ellipse((10, 2, 15, 7), fill=BRASS[2] + (255,))))
    it_png('locomotive_valve', lambda d: (d.ellipse((3, 2, 12, 11), fill=(196, 120, 70, 255), outline=(120, 70, 40, 255)), d.line((7, 11, 7, 15), fill=IND + (255,), width=2), d.line((5, 6, 10, 6), fill=IRON[4] + (255,))))
    it_png('tank_insert', lambda d: (d.rectangle((3, 1, 12, 14), fill=IRON[3] + (255,), outline=IRON[1] + (255,)), d.line((5, 3, 5, 12), fill=IRON[5] + (255,))))
    it_png('power_coupling', lambda d: (d.rectangle((1, 6, 14, 9), fill=IRON[3] + (255,)), d.rectangle((5, 3, 10, 12), fill=BRASS[2] + (255,), outline=BRASS[1] + (255,))))
    it_png('crankshaft', lambda d: (d.line((1, 8, 4, 8), fill=IRON[4] + (255,), width=2), d.rectangle((4, 4, 6, 12), fill=IRON[3] + (255,)), d.line((6, 5, 9, 5), fill=IRON[4] + (255,), width=2),
                                    d.rectangle((9, 4, 11, 12), fill=IRON[3] + (255,)), d.line((11, 8, 15, 8), fill=IRON[4] + (255,), width=2)))
    it_png('piston_assembly', lambda d: (d.rectangle((4, 1, 11, 7), fill=IRON[4] + (255,), outline=IRON[2] + (255,)), d.line((7, 7, 7, 14), fill=IRON[3] + (255,), width=2), d.ellipse((5, 11, 10, 15), outline=IRON[2] + (255,))))
    it_png('compression_chamber', lambda d: (d.rectangle((3, 2, 12, 13), fill=IND + (255,), outline=IRON[1] + (255,)), d.rectangle((5, 5, 10, 10), fill=(220, 120, 40, 255))))
    it_png('fuel_injector', lambda d: (d.rectangle((6, 1, 9, 10), fill=IRON[4] + (255,), outline=IRON[1] + (255,)), d.polygon([(6, 10), (9, 10), (7, 14)], fill=BRASS[2] + (255,))))
    it_png('steel_cable', lambda d: [d.arc((2 + i, 2 + i, 13 - i, 13 - i), 0, 330, fill=IRON[4 - i % 2] + (255,)) for i in range(0, 5, 2)])
    it_png('raw_cerisene', lambda d: (d.polygon([(3, 9), (7, 2), (12, 6), (11, 13), (5, 14)], fill=(210, 60, 120, 255), outline=(130, 30, 70, 255)), d.point((7, 6), fill=(255, 180, 220, 255))))
    it_png('hose', lambda d: (d.arc((1, 1, 14, 14), 0, 360, fill=(36, 36, 38, 255), width=3), d.arc((4, 4, 11, 11), 0, 300, fill=(50, 50, 52, 255), width=2)))
    it_png('bogey', lambda d: (d.rectangle((1, 5, 14, 8), fill=IRON[2] + (255,)), d.ellipse((1, 7, 6, 12), fill=IRON[4] + (255,), outline=IRON[1] + (255,)), d.ellipse((9, 7, 14, 12), fill=IRON[4] + (255,), outline=IRON[1] + (255,))))


# ------------------------------------------------------------------ models
def tinted(fc):
    return dict(fc, tintindex=0)


def barrel_elements(tex, end):
    side = lambda: {'texture': tex, 'tintindex': 0}
    endf = {'texture': end}
    return [el([1, 2, 0], [15, 14, 16], {'east': side(), 'west': side(), 'north': endf, 'south': endf}),
            el([2, 1, 0], [14, 15, 16], {'up': side(), 'down': side(), 'north': endf, 'south': endf}),
            el([0, 4, 0.01], [16, 12, 15.99], {'east': side(), 'west': side()}),
            el([4, 0, 0.01], [12, 16, 15.99], {'up': side(), 'down': side()}),
            el([0.5, 1.5, 3], [15.5, 14.5, 4], {'east': {'texture': T + 'rod'}, 'west': {'texture': T + 'rod'}, 'up': {'texture': T + 'rod'}}),
            el([0.5, 1.5, 12], [15.5, 14.5, 13], {'east': {'texture': T + 'rod'}, 'west': {'texture': T + 'rod'}, 'up': {'texture': T + 'rod'}})]


def gen_boilers():
    for st in STYLES:
        model('boiler_body_' + st, {'textures': {'particle': T + 'boiler_' + st}, 'elements': barrel_elements(T + 'boiler_' + st, T + 'boiler_end')})
        # firebox: walls, open front frame, sooty inside, grate
        side = {'texture': T + 'boiler_' + st, 'tintindex': 0}
        soot = {'texture': T + 'firebox_soot'}
        model('firebox_' + st, {'textures': {'particle': T + 'boiler_' + st}, 'elements': [
            el([0, 0, 0], [16, 16, 1], {'north': {'texture': T + 'firebox_front'}, 'south': soot, 'east': side, 'west': side, 'up': side, 'down': side}),
            el([0, 0, 1], [1, 16, 16], {'west': side, 'east': soot, 'up': side, 'down': side, 'south': side}),
            el([15, 0, 1], [16, 16, 16], {'east': side, 'west': soot, 'up': side, 'down': side, 'south': side}),
            el([1, 13, 1], [15, 16, 16], {'up': side, 'down': soot, 'south': side}),
            el([1, 0, 1], [15, 1, 16], {'down': side, 'up': {'texture': T + 'firebox_soot'}, 'south': side}),
            el([1, 1, 15], [15, 13, 16], {'north': soot, 'south': side}),
            el([1, 2, 2], [15, 2.5, 15], {'up': {'texture': 'blocks/iron_bars'}, 'down': {'texture': 'blocks/iron_bars'}})]})
    model('firebox_lit_glow', {})   # placeholder never used
    os.remove(os.path.join(G.MODELS, 'block', 'loconautics', 'firebox_lit_glow.json'))
    for st in STYLES:
        for c in COLORS:
            n = '%s_%s_boiler_body' % (c, st)
            v = {}
            for ax, rot in (('z', {}), ('x', {'y': 90}), ('y', {'x': 90})):
                for pos in ('false', 'true'):
                    for neg in ('false', 'true'):
                        v['axis=%s,neg=%s,pos=%s' % (ax, neg, pos)] = dict({'model': 'create:loconautics/boiler_body_' + st}, **rot)
            blockstate(n, v)
            item_model(n, {'parent': 'create:block/loconautics/boiler_body_' + st})
            n = '%s_%s_firebox' % (c, st)
            v = {}
            for f, y in HFACING.items():
                for lit in ('false', 'true'):
                    v['facing=%s,lit=%s' % (f, lit)] = dict({'model': 'create:loconautics/firebox_' + st}, **({'y': y} if y else {}))
            blockstate(n, v)
            item_model(n, {'parent': 'create:block/loconautics/firebox_' + st})
    # render-only parts (TESR)
    rod = T + 'rod'
    # driving wheel (12-10: was a 2 px disc with 4 tread strips = "flat as paper"): a real 16-sided tyre 4 px wide
    # with the tread outside, a flange ring on the inner side, the spoked web, a hub boss, and (drivers only) a crank
    # arm + crank pin the coupling rod rides on, counterweight opposite (Loconautics wheels are 6 px deep: tyre 4 + flange 2)
    tread = T + 'wheel_tread'

    def ring(x0, x1, r_in, r_out):
        half = r_out * math.tan(math.radians(11.25)) + 0.05
        out, tf = [], {k: {'texture': tread, 'uv': [2, 4, 14, 8]} for k in ('north', 'east', 'south', 'west', 'up', 'down')}
        for ang in (0, 22.5, 45, -22.5):
            rot = {'angle': ang, 'axis': 'x', 'origin': [8, 8, 8]} if ang else None
            out.append(el([x0, 8 + r_in, 8 - half], [x1, 8 + r_out, 8 + half], tf, rot))
            out.append(el([x0, 8 - r_out, 8 - half], [x1, 8 - r_in, 8 + half], tf, rot))
            out.append(el([x0, 8 - half, 8 + r_in], [x1, 8 + half, 8 + r_out], tf, rot))
            out.append(el([x0, 8 - half, 8 - r_out], [x1, 8 + half, 8 - r_in], tf, rot))
        return out
    web = el([7.5, 0, 0], [8.5, 16, 16], {'east': {'texture': T + 'wheel_face'}, 'west': {'texture': T + 'wheel_face'}})
    hub = [el([5, 6.5, 6.5], [10.5, 9.5, 9.5], faces(T + 'cylinder')), el([10.5, 7, 7], [11, 9, 9], faces(rod))]
    plain = ring(6, 10, 6.6, 8) + ring(5, 6, 7.2, 9) + [web] + hub
    model('part_wheel_plain', {'textures': {'particle': tread}, 'elements': plain})
    model('part_wheel', {'textures': {'particle': tread}, 'elements': plain + [
        el([9.5, 7, 7], [10.5, 12.5, 9], faces(rod)),                  # crank arm, hub -> pin
        el([10, 11, 7.25], [12.5, 12.5, 8.75], faces(rod)),            # crank pin (crank radius 0.35 block at the 1.5x scale)
        el([8.5, 2.5, 5.5], [9.5, 5, 10.5], faces(tread))]})           # balance weight opposite the crank
    item_model('train_wheel', {'parent': 'create:block/loconautics/part_wheel_plain', 'display': {
        'gui': {'rotation': [30, 225, 0], 'translation': [0, 0, 0], 'scale': [0.75, 0.75, 0.75]},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.4, 0.4, 0.4]},
        'fixed': {'rotation': [0, 90, 0], 'translation': [0, 0, 0], 'scale': [0.7, 0.7, 0.7]},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.4, 0.4, 0.4]},
        'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [0.45, 0.45, 0.45]}}})
    model('part_rod', {'textures': {'particle': rod}, 'elements': [el([7.5, 7, 0], [8.5, 9, 16], faces(rod))]})
    model('part_piston', {'textures': {'particle': T + 'cylinder'}, 'elements': [
        el([5, 5, 0], [11, 11, 12], faces(T + 'cylinder')), el([4.5, 4.5, 11], [11.5, 11.5, 12.5], faces(T + 'boiler_end')),
        el([7.5, 7.5, 12], [8.5, 8.5, 16], faces(rod))]})
    model('part_coal', {'textures': {'particle': 'blocks/coal_block'}, 'elements': [
        el([2, 1, 2], [14, 3, 14], faces('blocks/coal_block')), el([4, 3, 4], [12, 4, 11], faces('blocks/coal_block'))]})
    model('part_flame', {'textures': {'particle': 'blocks/fire_layer_0'}, 'elements': [
        el([2, 0, 8], [14, 9, 8], {'north': {'texture': 'blocks/fire_layer_0'}, 'south': {'texture': 'blocks/fire_layer_0'}}),
        el([8, 0, 3], [8, 9, 13], {'east': {'texture': 'blocks/fire_layer_0'}, 'west': {'texture': 'blocks/fire_layer_0'}})]})
    model('part_door', {'textures': {'particle': T + 'firebox_door'}, 'elements': [
        el([0, 2, -0.6], [5, 12, -0.1], {'north': {'texture': T + 'firebox_door', 'uv': [0, 2, 5, 12]}, 'south': {'texture': T + 'firebox_door', 'uv': [0, 2, 5, 12]},
                                         'east': {'texture': T + 'firebox_door', 'uv': [0, 2, 1, 12]}, 'west': {'texture': T + 'firebox_door', 'uv': [0, 2, 1, 12]}})]})
    # headlight beam: three nested translucent tubes widening along +z (stretched by the TESR)
    img = Image.new('RGBA', (16, 16), (255, 255, 255, 26)); save_png(img, 'block/loconautics/beam')
    bm = {'texture': T + 'beam', 'tintindex': 0}
    model('part_beam', {'textures': {'particle': T + 'beam'}, 'elements': [
        el([6, 6, 0], [10, 10, 5], {k: bm for k in ('up', 'down', 'east', 'west')}),
        el([4, 4, 5], [12, 12, 10], {k: bm for k in ('up', 'down', 'east', 'west')}),
        el([1, 1, 10], [15, 15, 16], {k: bm for k in ('up', 'down', 'east', 'west')})]})
    blockstate('loco_steam_part', {'part=' + p: {'model': 'create:loconautics/part_' + p} for p in ('wheel', 'rod', 'piston', 'coal', 'flame', 'door', 'beam', 'wheel_plain')})


def attached_states(name, mdl):
    """model points UP (sits on the face below); FACING rotates it"""
    rot = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'east': {'x': 90, 'y': 90}, 'west': {'x': 90, 'y': 270}}
    blockstate(name, {'facing=' + f: dict({'model': mdl}, **r) for f, r in rot.items()})


def gen_attachments():
    cyl = T + 'cylinder'
    model('steam_takeoff', {'textures': {'particle': T + 'steam_takeoff'}, 'elements': [
        el([0, 0, 0], [16, 4, 16], faces(T + 'steam_takeoff')), el([2, 4, 2], [14, 14, 14], faces(cyl)), el([0, 14, 0], [16, 16, 16], faces(T + 'steam_takeoff'))]})
    model('steam_takeoff_shaft', {'parent': 'create:block/loconautics/steam_takeoff'})
    attached_states('steam_takeoff', 'create:loconautics/steam_takeoff')
    model('smart_safety_valve', {'textures': {'particle': T + 'safety_valve'}, 'elements': [
        el([4, 0, 4], [12, 3, 12], faces(T + 'safety_valve')), el([6, 3, 6], [10, 10, 10], faces(cyl)), el([5, 10, 5], [11, 12, 11], faces(T + 'safety_valve')),
        el([2, 8, 7.5], [14, 9, 8.5], faces(T + 'rod'))]})
    attached_states('smart_safety_valve', 'create:loconautics/smart_safety_valve')
    model('firebox_stocker', {'parent': 'block/cube_all', 'textures': {'all': T + 'firebox_stocker'}})
    attached_states('firebox_stocker', 'create:loconautics/firebox_stocker')
    socket = {'texture': T + 'nozzle_socket', 'tintindex': 0}
    model('nozzle_socket', {'textures': {'particle': T + 'nozzle_socket'}, 'elements': [
        el([2, 0, 2], [14, 5, 14], {'up': socket, 'down': socket, 'north': socket, 'south': socket, 'east': socket, 'west': socket}),
        el([5, 5, 5], [11, 6, 11], faces(cyl))]})
    model('barrel_pipe_connector', {'textures': {'particle': cyl}, 'elements': [
        el([4, 0, 4], [12, 2, 12], faces(T + 'boiler_end')), el([5, 2, 5], [11, 8, 11], faces('create:block/fluid_pipe_body_u'))]})
    attached_states('barrel_pipe_connector', 'create:loconautics/barrel_pipe_connector')
    for c in CASINGS:
        attached_states(c + '_nozzle_socket', 'create:loconautics/nozzle_socket')
        item_model(c + '_nozzle_socket', {'parent': 'create:block/loconautics/nozzle_socket'})
    for n in ('steam_takeoff', 'smart_safety_valve', 'firebox_stocker', 'barrel_pipe_connector'):
        item_model(n, {'parent': 'create:block/loconautics/' + n})
    # hose ends
    he = T + 'hose_end'
    model('hose_connector', {'textures': {'particle': he}, 'elements': [el([4, 0, 4], [12, 3, 12], faces(T + 'boiler_end')), el([5, 3, 5], [11, 8, 11], faces(he))]})
    model('hose_nozzle', {'textures': {'particle': he}, 'elements': [el([5, 0, 5], [11, 2, 11], faces(T + 'boiler_end')), el([6, 2, 6], [10, 8, 10], faces(cyl)), el([5.5, 6, 5.5], [10.5, 8, 10.5], faces(he))]})
    model('hose_winch', {'textures': {'particle': T + 'steam_takeoff'}, 'elements': [el([0, 0, 0], [16, 4, 16], faces(T + 'steam_takeoff')), el([2, 4, 2], [14, 14, 14], faces(he)), el([0, 14, 0], [16, 16, 16], faces(T + 'steam_takeoff'))]})
    for n in ('hose_connector', 'hose_nozzle', 'hose_winch'):
        attached_states(n, 'create:loconautics/' + n)
        item_model(n, {'parent': 'create:block/loconautics/' + n})


def gen_lights_engines():
    lens = {'texture': T + 'headlight_lens', 'tintindex': 0}
    body = T + 'headlight_body'
    dims = {'small': (4, 12, 6), 'medium': (3, 13, 8), 'big': (1, 15, 8)}
    for sz, (a, b, d) in dims.items():
        model('headlight_' + sz, {'textures': {'particle': body}, 'elements': [
            el([a, a, 16 - d], [b, b, 16], dict(faces(body), north=lens)),
            el([a - 0.5, a - 0.5, 16 - d - 0.5], [b + 0.5, a + 0.5, 16 - d + 1], {k: {'texture': T + 'rod'} for k in ('up', 'down', 'east', 'west', 'north')}),
            el([a - 0.5, b - 0.5, 16 - d - 0.5], [b + 0.5, b + 0.5, 16 - d + 1], {k: {'texture': T + 'rod'} for k in ('up', 'down', 'east', 'west', 'north')})]})
    model('headlight_double', {'textures': {'particle': body}, 'elements': [
        el([1, 4, 8], [7.5, 12, 16], dict(faces(body), north=lens)), el([8.5, 4, 8], [15, 12, 16], dict(faces(body), north=lens)), el([7.5, 7, 10], [8.5, 9, 15], faces(T + 'rod'))]})
    rot = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
    shell = {'texture': T + 'engine_shell', 'tintindex': 0}
    model('small_combustion_engine', {'textures': {'particle': T + 'engine_shell'}, 'elements': [
        el([1, 1, 2], [15, 15, 15], {k: shell for k in ('north', 'east', 'south', 'west', 'up', 'down')}),
        el([4, 4, 15], [12, 12, 16], faces(T + 'cylinder')), el([6, 6, 0], [10, 10, 2], faces('create:block/axis')),
        el([3, 15, 4], [6, 16, 12], faces(T + 'cylinder')), el([10, 15, 4], [13, 16, 12], faces(T + 'cylinder'))]})
    for sz in SIZES:
        for c in DYES:
            n = '%s_%s_headlight' % (c, sz)
            blockstate(n, {'facing=%s,lit=%s' % (f, l): dict({'model': 'create:loconautics/headlight_' + sz}, **r) for f, r in rot.items() for l in ('false', 'true')})
            item_model(n, {'parent': 'create:block/loconautics/headlight_' + sz})
    erot = {'north': {'y': 180}, 'south': {}, 'east': {'y': 270}, 'west': {'y': 90}, 'up': {'x': 90}, 'down': {'x': 270}}   # shaft out of the -z side
    for c in DYES:
        n = c + '_small_combustion_engine'
        blockstate(n, {'facing=' + f: dict({'model': 'create:loconautics/small_combustion_engine'}, **r) for f, r in erot.items()})
        item_model(n, {'parent': 'create:block/loconautics/small_combustion_engine'})


def clone_tree(src_state, dst_state, texmap, tag):
    """copy a blockstate + every create: model it uses, with textures swapped by texmap(old)->new"""
    st = json.load(open(os.path.join(G.STATES, src_state + '.json')))
    done = {}

    def clone_model(ref):
        ns, path = ref.split(':', 1) if ':' in ref else ('minecraft', ref)
        if ns != 'create':
            return ref
        if ref in done:
            return done[ref]
        p = path if path.startswith('block/') else 'block/' + path
        mp = os.path.join(G.MODELS, p + '.json')
        if not os.path.exists(mp):
            return ref
        m = json.load(open(mp))
        if 'parent' in m:
            m['parent'] = clone_model(m['parent'])
        if 'textures' in m:
            m['textures'] = {k: (texmap(v) if isinstance(v, str) and not v.startswith('#') else v) for k, v in m['textures'].items()}
        newp = 'loco_reskin/%s/%s' % (tag, p.replace('block/', '', 1))
        save_json(m, os.path.join(G.MODELS, 'block', newp + '.json'))
        done[ref] = 'create:block/' + newp if path.startswith('block/') else 'create:' + newp
        return done[ref]

    def walk(o):
        if isinstance(o, dict):
            return {k: (clone_model(v) if k == 'model' and isinstance(v, str) else walk(v)) for k, v in o.items()}
        if isinstance(o, list):
            return [walk(x) for x in o]
        return o
    save_json(walk(st), os.path.join(G.STATES, dst_state + '.json'))
    item_src = os.path.join(G.MODELS, 'item', src_state + '.json')
    if os.path.exists(item_src):
        im = json.load(open(item_src))
        if 'parent' in im:
            im['parent'] = clone_model(im['parent'])
        if 'textures' in im:
            im['textures'] = {k: texmap(v) for k, v in im['textures'].items()}
        save_json(im, os.path.join(G.MODELS, 'item', dst_state + '.json'))
    return done


def casing_tex(c):
    return T + ('industrial_bolted_casing' if c == 'industrial' else 'bolted_casing_' + c)


def gen_bolted():
    side_src = load('block/andesite_encased_cogwheel_side')
    for c in CASINGS:
        rgb = IND if c == 'industrial' else G.DYE_RGB[c]
        save_png(recolor(side_src.copy(), rgb), 'block/loconautics/bolted_cogwheel_side_' + c)

        def tm(v, c=c):
            if v.endswith('andesite_casing'):
                return casing_tex(c)
            if v.endswith('andesite_encased_cogwheel_side'):
                return T + 'bolted_cogwheel_side_' + c
            if v.endswith('encased_pipe') or v.endswith('copper_casing'):
                return casing_tex(c)
            return v
        clone_tree('andesite_encased_shaft', c + '_bolted_encased_shaft', tm, 'bolted_' + c)
        clone_tree('andesite_encased_cogwheel', c + '_bolted_encased_cogwheel', tm, 'bolted_' + c)
        clone_tree('andesite_encased_large_cogwheel', c + '_bolted_encased_large_cogwheel', tm, 'bolted_' + c)
        clone_tree('encased_fluid_pipe', c + '_bolted_encased_fluid_pipe', tm, 'bolted_' + c)
        for k in ('shaft', 'cogwheel', 'large_cogwheel', 'fluid_pipe'):
            ip = os.path.join(G.MODELS, 'item', '%s_bolted_encased_%s.json' % (c, k))
            if not os.path.exists(ip):
                src = json.load(open(os.path.join(G.STATES, '%s_bolted_encased_%s.json' % (c, k))))
                first = next(iter(src['variants'].values())) if 'variants' in src else src['multipart'][0]['apply']
                first = first[0] if isinstance(first, list) else first
                ref = first['model']
                item_model('%s_bolted_encased_%s' % (c, k), {'parent': ref if '/' in ref.split(':')[1] and ref.split(':')[1].startswith('block/') else ref.replace('create:', 'create:block/')})


def gen_industrial():
    """industrial fluid set: Create's fluid textures recoloured to industrial iron (our own textures)"""
    made = {}

    def tm(v):
        name = v.split(':')[-1]
        if not any(k in name for k in ('pipe', 'pump', 'tank', 'valve', 'copper', 'glass', 'smart', 'gauge', 'fluid')):
            return v
        if name in made:
            return made[name]
        rel = name.replace('block/', 'block/', 1)
        src = tpath(rel) if v.startswith('create:') else None
        if not src or not os.path.exists(src):
            return v
        img = recolor(load(rel), IND, 0.85)
        out = 'block/loconautics/industrial/' + rel.split('/')[-1]
        save_png(img, out)
        meta = src + '.mcmeta'
        if os.path.exists(meta):
            with open(meta) as a, open(tpath(out) + '.mcmeta', 'w') as b:
                b.write(a.read())
        made[name] = 'create:' + out
        return made[name]
    for src, dst in (('fluid_pipe', 'industrial_pipe'), ('glass_fluid_pipe', 'industrial_glass_pipe'), ('smart_fluid_pipe', 'industrial_smart_pipe'),
                     ('fluid_valve', 'industrial_valve'), ('fluid_tank', 'industrial_fluid_tank'), ('mechanical_pump', 'industrial_pump')):
        clone_tree(src, dst, tm, dst)
        if not os.path.exists(os.path.join(G.MODELS, 'item', dst + '.json')):
            item_model(dst, {'parent': 'create:item/' + (src if os.path.exists(os.path.join(G.MODELS, 'item', src + '.json')) else 'industrial_pipe')})
    # transmission = gearshift in industrial bolted casing
    clone_tree('gearshift', 'transmission', lambda v: T + 'industrial_bolted_casing' if 'casing' in v else v, 'transmission')
    if not os.path.exists(os.path.join(G.MODELS, 'item', 'transmission.json')):
        item_model('transmission', {'parent': 'create:item/gearshift'})


def gen_misc():
    # gauge parts: vanilla button / lever block states with our small models
    model('gauge_button', {'parent': 'block/button', 'textures': {'texture': T + 'gauge_button'}})
    model('gauge_button_pressed', {'parent': 'block/button_pressed', 'textures': {'texture': T + 'gauge_button'}})
    model('gauge_button_inv', {'parent': 'block/button_inventory', 'textures': {'texture': T + 'gauge_button'}})
    vb = json.load(open(os.path.join(os.path.dirname(G.STATES), '..', '..', '..', '..', '..', 'tools', 'vanilla_button_state.json'))) if False else None
    bv = {}
    for f in ('east', 'west', 'south', 'north', 'up', 'down'):
        for p in ('false', 'true'):
            m = 'create:loconautics/gauge_button' + ('_pressed' if p == 'true' else '')
            r = {'east': {'y': 90}, 'west': {'y': 270}, 'south': {'y': 180}, 'north': {}, 'up': {}, 'down': {'x': 180}}[f]
            if f not in ('up', 'down'):
                r = dict(r, x=90, uvlock=True)
            bv['facing=%s,powered=%s' % (f, p)] = dict({'model': m}, **r)
    blockstate('gauge_button', bv)
    item_model('gauge_button', {'parent': 'create:block/loconautics/gauge_button_inv'})
    for n, tex in (('gauge_lever', T + 'gauge_lever'), ('gauge_switch', T + 'rod')):
        model(n, {'parent': 'block/lever_off', 'textures': {'particle': T + 'boiler_end', 'base': T + 'boiler_end', 'lever': tex}})
        model(n + '_on', {'parent': 'block/lever', 'textures': {'particle': T + 'boiler_end', 'base': T + 'boiler_end', 'lever': tex}})
        lv = {}
        rots = {'down_x': ({'x': 180, 'y': 90}), 'down_z': {'x': 180}, 'east': {'x': 90, 'y': 90}, 'west': {'x': 90, 'y': 270}, 'south': {'x': 90, 'y': 180},
                'north': {'x': 90}, 'up_z': {}, 'up_x': {'y': 90}}
        for f, r in rots.items():
            for p in ('false', 'true'):
                lv['facing=%s,powered=%s' % (f, p)] = dict({'model': 'create:loconautics/' + n + ('_on' if p == 'true' else '')}, **r)
        blockstate(n, lv)
        item_model(n, {'parent': 'item/generated', 'textures': {'layer0': tex.replace('create:block/', 'create:block/')}})
    # turntable bearing / plate, headstock, ball, cerisene, items
    model('turntable_bearing', {'parent': 'block/cube_bottom_top', 'textures': {'top': T + 'turntable_bearing', 'bottom': T + 'industrial_bolted_casing', 'side': T + 'industrial_bolted_casing'}})
    blockstate('turntable_bearing', {'facing=' + f: {'model': 'create:loconautics/turntable_bearing'} for f in ('up', 'down', 'north', 'south', 'east', 'west')})
    item_model('turntable_bearing', {'parent': 'create:block/loconautics/turntable_bearing'})
    model('turntable_plate', {'textures': {'particle': T + 'turntable_plate'}, 'elements': [el([0, 0, 0], [16, 12, 16], faces(T + 'industrial_bolted_casing', up=T + 'turntable_plate'))]})
    blockstate('turntable_plate', {'normal': {'model': 'create:loconautics/turntable_plate'}})
    item_model('turntable_plate', {'parent': 'create:block/loconautics/turntable_plate'})
    pnl = json.load(open(os.path.join(G.STATES, 'copycat_panel.json')))
    save_json({'variants': {'facing=' + f: {'model': 'create:copycat/headstock', **({'y': y} if y else {})} for f, y in HFACING.items()}}, os.path.join(G.STATES, 'copycat_headstock.json'))
    save_json({'parent': 'block/block', 'textures': {'particle': 'create:block/copycat_base', 'base': 'create:block/copycat_base'},
               'elements': [el([0, 5, 0], [16, 11, 4], faces('#base'))]}, os.path.join(G.MODELS, 'block', 'copycat', 'headstock.json'))
    item_model('copycat_headstock', {'parent': 'create:block/copycat/headstock'})
    model('ball', {'textures': {'particle': T + 'ball'}, 'elements': [
        el([2, 0, 3], [14, 12, 13], faces(T + 'ball')), el([3, 0, 2], [13, 12, 14], faces(T + 'ball')), el([3, 1, 3], [13, 11, 13], dict(faces(T + 'ball')))]})
    blockstate('ball', {'normal': {'model': 'create:loconautics/ball'}})
    item_model('ball', {'parent': 'create:block/loconautics/ball'})
    model('cerisene_block', {'parent': 'block/cube_all', 'textures': {'all': T + 'cerisene_block'}})
    blockstate('cerisene_block', {'normal': {'model': 'create:loconautics/cerisene_block'}})
    item_model('cerisene_block', {'parent': 'create:block/loconautics/cerisene_block'})
    save_json({'forge_marker': 1, 'variants': {'normal': {'model': 'forge:fluid', 'custom': {'fluid': 'cerisene'}}}}, os.path.join(G.STATES, 'cerisene_fluid.json'))
    for n in ('boiler_tubes', 'industrial_iron_rod', 'valve_gear', 'locomotive_valve', 'tank_insert', 'power_coupling', 'crankshaft',
              'piston_assembly', 'compression_chamber', 'fuel_injector', 'steel_cable', 'raw_cerisene', 'hose', 'bogey'):
        item_model(n, {'parent': 'item/generated', 'textures': {'layer0': 'create:item/' + n}})
    # boiler bogey / bearing axle: frame block model of the physics bogey; the TESR draws the wheels
    for n, top in (('boiler_bogey', 'motor_bogey_top'), ('bearing_axle', 'motor_bogey_top')):
        save_json(json.load(open(os.path.join(G.MODELS, 'block', 'loconautics', 'motor_bogey.json'))), os.path.join(G.MODELS, 'block', 'loconautics', n + '.json'))
        st = json.load(open(os.path.join(G.STATES, 'motor_bogey.json')))
        save_json(json.loads(json.dumps(st).replace('loconautics/motor_bogey', 'loconautics/' + n)), os.path.join(G.STATES, n + '.json'))
        item_model(n, {'parent': 'create:block/loconautics/' + n})
    for n in ('boiler_bogey_narrow', 'boiler_bogey_wide'):
        item_model(n, {'parent': 'create:block/loconautics/boiler_bogey'})


# ------------------------------------------------------------------ recipes (Loconautics MIT data -> 1.12)
def shaped(name, pattern, key, result, count=1):
    r = it(result) if isinstance(result, str) else result
    recipe(name, {'type': 'minecraft:crafting_shaped', 'pattern': pattern, 'key': key, 'result': dict(r, count=count) if count != 1 else r})


def shapeless(name, ings, result, count=1):
    r = it(result) if isinstance(result, str) else result
    recipe(name, {'type': 'minecraft:crafting_shapeless', 'ingredients': ings, 'result': dict(r, count=count) if count != 1 else r})


ING = lambda meta: it('create:ingredient', meta)
PIPE = it('create:fluid_pipe')
SHAFT = it('create:shaft')
COG = it('create:cogwheel_small')
IIB = it('create:industrial_iron_block')
RAILC = it('create:casing', 3)
TUBE = ING(10)
PREC = ING(14)
LINK = ING(11)


def gen_recipes():
    shaped('boiler_tubes', [' A ', 'AAA', ' A '], {'A': PIPE}, 'create:boiler_tubes')
    shaped('industrial_iron_rod', ['A', 'A', 'A'], {'A': SHEET}, 'create:industrial_iron_rod', 6)
    shaped('valve_gear', ['  A', ' AB', 'AC '], {'A': it('create:industrial_iron_rod'), 'B': it('create:cogwheel_large'), 'C': it('create:factory_gauge')}, 'create:valve_gear')
    shaped('locomotive_valve', ['ABA', ' C '], {'A': ore('plateCopper'), 'B': SHEET, 'C': it('create:industrial_iron_rod')}, 'create:locomotive_valve', 8)
    shaped('tank_insert', ['A', 'B', 'A'], {'A': SHEET, 'B': it('create:fluid_tank')}, 'create:tank_insert')
    shaped('power_coupling', ['ABA'], {'A': SHAFT, 'B': SHEET}, 'create:power_coupling', 2)
    shaped('crankshaft', ['A B', 'BAB', 'B A'], {'A': it('create:industrial_iron_rod'), 'B': SHEET}, 'create:crankshaft')
    shaped('piston_assembly', ['A', 'B', 'C'], {'A': SHEET, 'B': it('create:industrial_iron_rod'), 'C': ore('nuggetIron')}, 'create:piston_assembly', 2)
    shaped('compression_chamber', ['ABA', 'B B', 'ABA'], {'A': SHEET, 'B': ore('ingotIron')}, 'create:compression_chamber')
    shaped('fuel_injector', ['A', 'B', 'C'], {'A': PIPE, 'B': ore('plateBrass'), 'C': it('create:industrial_iron_rod')}, 'create:fuel_injector', 2)
    shaped('train_wheel', [' A ', 'ABA', ' A '], {'A': SHEET, 'B': IIB}, 'create:train_wheel', 2)
    shaped('steel_cable', [' A ', 'BAB', ' A '], {'A': it('create:industrial_iron_rod'), 'B': SHEET}, 'create:steel_cable')
    shaped('hose', ['ABA', 'CCC', 'ABA'], {'A': it('minecraft:dye', 0), 'B': ore('plateIron'), 'C': PIPE}, 'create:hose', 3)
    shaped('hose_connector', ['ABA', 'ACA'], {'A': ore('ingotIron'), 'B': SHEET, 'C': PIPE}, 'create:hose_connector')
    shaped('hose_nozzle', [' A ', 'BCB', ' D '], {'A': PIPE, 'B': ore('ingotIron'), 'C': SHEET, 'D': SHAFT}, 'create:hose_nozzle')
    shaped('hose_winch', [' A ', 'BCD', ' E '], {'A': SHEET, 'B': PIPE, 'C': SHAFT, 'D': it('create:hose'), 'E': IIB}, 'create:hose_winch')
    shaped('steam_takeoff', ['CSG', 'APA', 'GSC'], {'C': COG, 'S': SHAFT, 'G': SHEET, 'A': it('create:casing', 0), 'P': ING(7)}, 'create:steam_takeoff')
    shaped('smart_safety_valve', ['ABA', 'CDC', 'EFE'], {'A': it('create:locomotive_valve'), 'B': PIPE, 'C': RAILC, 'D': PREC, 'E': TUBE, 'F': ore('ingotBrass')}, 'create:smart_safety_valve')
    shaped('firebox_stocker', ['ABA', 'CDC', 'ABA'], {'A': ore('ingotIron'), 'B': it('create:chute'), 'C': SHEET, 'D': it('create:item_vault')}, 'create:firebox_stocker')
    shaped('barrel_pipe_connector', ['A', 'B'], {'A': PIPE, 'B': SHEET}, 'create:barrel_pipe_connector', 2)
    shaped('industrial_nozzle_socket', ['A', 'B', 'C'], {'A': it('minecraft:iron_trapdoor'), 'B': PIPE, 'C': SHEET}, 'create:industrial_nozzle_socket', 2)
    for c in DYES:
        shapeless('%s_nozzle_socket_with_dye' % c, [ore('createNozzleSocket'), ore(DYE_ORE[c])], 'create:%s_nozzle_socket' % c)
    # boilers: red base recipe, dye any of a style, metal from material
    for st in STYLES:
        shaped('red_%s_boiler_body' % st, [' A ', 'BCB', ' B '], {'A': it('create:boiler_tubes'), 'B': SHEET, 'C': it('create:fluid_tank')}, 'create:red_%s_boiler_body' % st)
        shaped('red_%s_firebox' % st, ['ABA', 'CDC', 'AEA'], {'A': IIB, 'B': RAILC, 'C': SHEET, 'D': it('minecraft:iron_bars'), 'E': it('minecraft:coal', 1)}, 'create:red_%s_firebox' % st)
        for c in DYES:
            shapeless('%s_%s_boiler_body_with_dye' % (c, st), [ore('createBoilerBody' + st.title()), ore(DYE_ORE[c])], 'create:%s_%s_boiler_body' % (c, st))
            shapeless('%s_%s_firebox_with_dye' % (c, st), [ore('createFirebox' + st.title()), ore(DYE_ORE[c])], 'create:%s_%s_firebox' % (c, st))
        mat = {'andesite': ING(15), 'brass': ore('ingotBrass'), 'copper': ore('ingotCopper'), 'industrial': SHEET, 'zinc': ore('ingotZinc')}
        for m, ing in mat.items():
            shapeless('%s_%s_boiler_body_from_material' % (m, st), [ore('createBoilerBody' + st.title()), ing], 'create:%s_%s_boiler_body' % (m, st))
            shapeless('%s_%s_firebox_from_material' % (m, st), [ore('createFirebox' + st.title()), ing], 'create:%s_%s_firebox' % (m, st))
        # cycle style: a body / firebox of one style + a sheet -> the next style
        nxt = STYLES[(STYLES.index(st) + 1) % len(STYLES)]
        shapeless('red_%s_boiler_body_from_%s' % (nxt, st), [ore('createBoilerBody' + st.title()), it('create:industrial_iron_rod')], 'create:red_%s_boiler_body' % nxt)
        shapeless('red_%s_firebox_from_%s' % (nxt, st), [ore('createFirebox' + st.title()), it('create:industrial_iron_rod')], 'create:red_%s_firebox' % nxt)
    # headlights / engines
    hl = {'small': ['A', 'B'], 'medium': ['A', 'B', 'B'], 'big': ['AA', 'BB'], 'double': ['A A', 'BBB']}
    for sz, pat in hl.items():
        shaped('red_%s_headlight' % sz, pat, {'A': it('minecraft:glowstone'), 'B': SHEET}, 'create:red_%s_headlight' % sz, 2 if sz == 'small' else 1)
        for c in DYES:
            shapeless('%s_%s_headlight_with_dye' % (c, sz), [ore('createHeadlight' + sz.title()), ore(DYE_ORE[c])], 'create:%s_%s_headlight' % (c, sz))
    for c in DYES:
        shaped('%s_small_combustion_engine_with_dye' % c, ['SDS', 'PCP', 'SAS'], {'S': SHEET, 'D': ore(DYE_ORE[c]), 'P': it('create:piston_assembly'), 'C': it('create:industrial_fluid_tank'), 'A': SHAFT},
               'create:%s_small_combustion_engine' % c)
    # bolted encased: also by hand (casing + shaft / cog / pipe)
    for c in CASINGS:
        cas = it('create:industrial_bolted_casing') if c == 'industrial' else it('create:bolted_casing', DYES.index(c))
        for k, src in (('shaft', SHAFT), ('cogwheel', COG), ('large_cogwheel', it('create:cogwheel_large')), ('fluid_pipe', PIPE)):
            shapeless('%s_bolted_encased_%s' % (c, k), [cas, src], 'create:%s_bolted_encased_%s' % (c, k))
    # industrial fluids
    shaped('industrial_pipe', ['A', 'B', 'A'], {'A': SHEET, 'B': ore('ingotIron')}, 'create:industrial_pipe', 4)
    shapeless('industrial_glass_pipe', [it('create:industrial_pipe'), ore('blockGlass')], 'create:industrial_glass_pipe')
    shaped('industrial_smart_pipe', ['A', 'B', 'C'], {'A': ore('plateBrass'), 'B': it('create:industrial_pipe'), 'C': TUBE}, 'create:industrial_smart_pipe')
    shaped('industrial_valve', ['AB'], {'A': ore('plateIron'), 'B': it('create:industrial_pipe')}, 'create:industrial_valve')
    shaped('industrial_pump', ['AB'], {'A': COG, 'B': it('create:industrial_pipe')}, 'create:industrial_pump')
    shaped('industrial_fluid_tank', ['A', 'B', 'A'], {'A': SHEET, 'B': ore('chestWood')}, 'create:industrial_fluid_tank')
    # drivetrain / misc
    shaped('boiler_bogey', ['L', 'T', 'B'], {'L': LINK, 'T': it('create:boiler_tubes'), 'B': IIB}, 'create:boiler_bogey')
    shaped('bearing_axle', ['L', 'B', 'G'], {'L': LINK, 'B': IIB, 'G': it('create:gearshift')}, 'create:bearing_axle')
    shapeless('boiler_bogey_narrow', [it('create:boiler_bogey'), SHEET], 'create:boiler_bogey_narrow')
    shapeless('boiler_bogey_wide', [it('create:boiler_bogey'), IIB], 'create:boiler_bogey_wide')
    shaped('bogey', ['A', 'B'], {'A': SHEET, 'B': it('create:physics_bogey')}, 'create:bogey')
    shaped('transmission', ['L', 'B', 'T'], {'L': LINK, 'B': IIB, 'T': it('create:gearshift')}, 'create:transmission')
    shaped('turntable_bearing', [' A ', 'BCB', ' D '], {'A': it('minecraft:compass'), 'B': ore('ingotBrass'), 'C': it('create:turntable'), 'D': ore('dustRedstone')}, 'create:turntable_bearing')
    shaped('turntable_plate', ['AAA'], {'A': SHEET}, 'create:turntable_plate', 3)
    shaped('copycat_headstock', ['AA'], {'A': ore('ingotZinc')}, 'create:copycat_headstock', 4)
    shaped('ball', ['WBY', 'RWR', 'YBW'], {'W': it('minecraft:wool', 0), 'B': it('minecraft:wool', 11), 'Y': it('minecraft:wool', 4), 'R': it('minecraft:wool', 14)}, 'create:ball')
    shaped('gauge_button', ['A', 'B'], {'A': it('minecraft:stone_button'), 'B': SHEET}, 'create:gauge_button', 8)
    shaped('gauge_lever', ['A', 'B'], {'A': it('create:analog_lever'), 'B': SHEET}, 'create:gauge_lever', 8)
    shaped('gauge_switch', ['A', 'B'], {'A': it('minecraft:lever'), 'B': SHEET}, 'create:gauge_switch', 8)


def oredict_note():
    """the createBoilerBody<Style> / createFirebox<Style> / createNozzleSocket / createHeadlight<Size> ores are registered in LocoExtras"""


# ------------------------------------------------------------------ lang
def gen_lang():
    L = ['# Create: Loconautics boilerworks (part 4, 12-09; based on Create: Loconautics by Lycoris, MIT)']
    for st in STYLES:
        for c in COLORS:
            L.append('tile.create.%s_%s_boiler_body.name=%s %s Boiler Body' % (c, st, LBL[c], st.title()))
            L.append('tile.create.%s_%s_firebox.name=%s %s Firebox' % (c, st, LBL[c], st.title()))
    for c in CASINGS:
        L.append('tile.create.%s_nozzle_socket.name=%s Nozzle Socket' % (c, LBL[c]))
        for k, lab in (('shaft', 'Shaft'), ('cogwheel', 'Cogwheel'), ('large_cogwheel', 'Large Cogwheel'), ('fluid_pipe', 'Fluid Pipe')):
            L.append('tile.create.%s_bolted_encased_%s.name=%s Bolted Encased %s' % (c, k, LBL[c], lab))
    for sz in SIZES:
        for c in DYES:
            L.append('tile.create.%s_%s_headlight.name=%s %s Headlight' % (c, sz, LBL[c], sz.title()))
    for c in DYES:
        L.append('tile.create.%s_small_combustion_engine.name=%s Small Combustion Engine' % (c, LBL[c]))
    simple = {'steam_takeoff': 'Steam Takeoff', 'smart_safety_valve': 'Smart Safety Valve', 'firebox_stocker': 'Firebox Stocker',
              'barrel_pipe_connector': 'Barrel Pipe Connector', 'industrial_pipe': 'Industrial Pipe', 'industrial_glass_pipe': 'Industrial Glass Pipe',
              'industrial_smart_pipe': 'Industrial Smart Pipe', 'industrial_valve': 'Industrial Valve', 'industrial_fluid_tank': 'Industrial Fluid Tank',
              'industrial_pump': 'Industrial Pump', 'hose_connector': 'Hose Connector', 'hose_nozzle': 'Hose Nozzle', 'hose_winch': 'Hose Winch',
              'gauge_button': 'Gauge Button', 'gauge_lever': 'Gauge Lever', 'gauge_switch': 'Gauge Switch', 'transmission': 'Transmission',
              'turntable_bearing': 'Turntable Bearing', 'turntable_plate': 'Turntable Plate', 'copycat_headstock': 'Copycat Headstock', 'ball': 'Ball',
              'cerisene_block': 'Block of Cerisene', 'cerisene_fluid': 'Cerisene', 'loco_steam_part': 'Steam Part', 'boiler_bogey': 'Boiler Bogey',
              'bearing_axle': 'Bearing Axle', 'gondola_swivel': 'Gondola Swivel', 'boiler_bogey_narrow': 'Narrow Gauge Boiler Bogey', 'boiler_bogey_wide': 'Wide Gauge Boiler Bogey'}
    for k, v in simple.items():
        L.append('tile.create.%s.name=%s' % (k, v))
    items = {'train_wheel': 'Train Wheel', 'boiler_tubes': 'Boiler Tubes', 'industrial_iron_rod': 'Industrial Iron Rod', 'valve_gear': 'Valve Gear',
             'locomotive_valve': 'Locomotive Valve', 'tank_insert': 'Tank Insert', 'power_coupling': 'Power Coupling', 'crankshaft': 'Crankshaft',
             'piston_assembly': 'Piston Assembly', 'compression_chamber': 'Compression Chamber', 'fuel_injector': 'Fuel Injector', 'steel_cable': 'Steel Cable',
             'raw_cerisene': 'Raw Cerisene', 'hose': 'Hose', 'bogey': 'Bogey'}
    for k, v in items.items():
        L.append('item.create.%s.name=%s' % (k, v))
    L.append('fluid.create.cerisene=Cerisene')
    L.append('entity.create.loco_ball.name=Ball')
    L.append('create.gondola_swivel=Gondola Swivel')
    L.append('title.ponder.create.gondola_swivel=Hanging gondolas that stay level')
    for i, t in enumerate(['Put a Gondola Swivel under the carriage and hang a cabin from it (glue the cabin)',
                           'Right-click the swivel: the cabin becomes a gondola', 'Up any slope the cabin stays level - yaw follows the track',
                           'Sneak + right-click the swivel to turn the pendulum sway on or off']):
        L.append('tooltip.ponder.create.gondola_swivel.%d=%s' % (i, t))
    with open(G.LANG) as f:
        cur = f.read()
    head = '\n' + L[0]
    block = '\n'.join(L) + '\n'
    if head in cur:
        a = cur.index(head) + 1
        nxt = cur.find('\n# ', a + 2)
        cur = cur[:a] + block + (cur[nxt + 1:] if nxt >= 0 else '')
    else:
        cur = cur.rstrip('\n') + '\n\n' + block
    with open(G.LANG, 'w') as f:
        f.write(cur)


def gen_gondola():
    """Gondola Swivel (our idea): a top plate, a gimbal ring on two pins, the hanger eye below"""
    img, d = new()
    d.ellipse((1, 1, 14, 14), outline=BRASS[2] + (255,)); d.ellipse((2, 2, 13, 13), outline=BRASS[1] + (255,))
    d.rectangle((6, 6, 9, 9), fill=IRON[3] + (255,)); d.point((7, 7), fill=IRON[5] + (255,))
    save_png(img, 'block/loconautics/gondola_ring')
    ring = {'texture': T + 'gondola_ring'}
    model('gondola_swivel', {'textures': {'particle': T + 'industrial_bolted_casing'}, 'elements': [
        el([3, 13, 3], [13, 16, 13], faces(T + 'industrial_bolted_casing')),
        el([7, 9, 7], [9, 13, 9], faces(T + 'rod')),
        el([3, 3, 7.5], [13, 9, 8.5], {'north': ring, 'south': ring}),
        el([7.5, 3, 3], [8.5, 9, 13], {'east': ring, 'west': ring}),
        el([6, 0, 6], [10, 3, 10], faces(T + 'cylinder'))]})
    blockstate('gondola_swivel', {'normal': {'model': 'create:loconautics/gondola_swivel'}})
    item_model('gondola_swivel', {'parent': 'create:block/loconautics/gondola_swivel'})
    shaped('gondola_swivel', ['A', 'B', 'C'], {'A': SHEET, 'B': ore('ingotBrass'), 'C': it('minecraft:iron_bars')}, 'create:gondola_swivel')


def main():
    tex_boiler(); tex_parts(); tex_items()
    gen_boilers(); gen_attachments(); gen_lights_engines(); gen_bolted(); gen_industrial(); gen_misc()
    gen_recipes(); gen_gondola(); gen_lang()
    print('ok')


if __name__ == '__main__':
    main()
