#!/usr/bin/env python3
"""Create Legacy+ "casings on more blocks" (12-09): art + models for
  * shafts / cogwheels / large cogwheels in copper, railway, refined radiance and shadow steel casing
  * fluid pipes in andesite, brass, railway, refined radiance and shadow steel casing
  * gearbox / gearshift / clutch / encased chain drive / adjustable chain gearshift re-cased in brass, copper, railway
  * the Casing Frame (encase any block)
Feature idea: Create: Encased by iglee42 (MIT). All textures here are re-coloured from our own MIT-era Create
textures (<= 6cd9c9be) by this script; nothing is copied from the add-on.
"""
import colorsys
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_aeronautics as ga      # noqa: E402
import gen_loconautics4 as gl4    # noqa: E402

TEX, MODELS, LANG = ga.TEX, ga.MODELS, ga.LANG
OUT = 'block/encase/'

# id -> (casing end texture, casing side texture, lang name)
CASINGS = {
    'andesite': ('block/casing/casing_andesite', 'block/casing/casing_andesite', 'Andesite'),
    'brass': ('block/casing/casing_brass', 'block/casing/casing_brass', 'Brass'),
    'copper': ('block/casing/casing_copper', 'block/casing/casing_copper', 'Copper'),
    'railway': ('block/casing/casing_train', 'block/casing/casing_train_side', 'Railway'),
    'refined_radiance': ('block/casing/refined_radiance_casing', 'block/casing/refined_radiance_casing', 'Refined Radiance'),
    'shadow_steel': ('block/casing/shadow_steel_casing', 'block/casing/shadow_steel_casing', 'Shadow Steel'),
}
KINETIC = ['copper', 'railway', 'refined_radiance', 'shadow_steel']           # andesite / brass exist
PIPES = ['andesite', 'brass', 'railway', 'refined_radiance', 'shadow_steel']   # copper exists
RELAY_CASINGS = ['brass', 'copper', 'railway']                                 # andesite = the normal block
RELAYS = [('gearbox', 'Gearbox'), ('gearshift', 'Gearshift'), ('clutch', 'Clutch'), ('encased_chain_drive', 'Encased Chain Drive'),
          ('adjustable_chain_gearshift', 'Adjustable Chain Gearshift')]
ANDESITE_CASING = ('andesite_casing', 'casing_andesite')
COPPER_CASING = ('copper_casing', 'casing_copper')
LANG_LINES = []


def load(path):
    return Image.open(os.path.join(TEX, path + '.png')).convert('RGBA')


def lum(c):
    return 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]


def palette(path):
    """(rim, inside) average colours of a casing texture: 2 px rim, the middle 8x8"""
    px = load(path).load()
    rim = [px[x, y][:3] for y in range(16) for x in range(16) if min(x, y, 15 - x, 15 - y) < 2]
    mid = [px[x, y][:3] for y in range(4, 12) for x in range(4, 12)]
    avg = lambda l: tuple(sum(c[i] for c in l) / len(l) for i in range(3))   # noqa: E731
    return avg(rim), avg(mid)


SRC_RIM, SRC_MID = palette(CASINGS['andesite'][0])


def recase(name, casing):
    """an andesite-cased machine texture in another casing: grey rim pixels -> that rim, wood pixels -> that inside;
    holes, redstone and white stay"""
    dst = OUT + casing + '_' + name.split('/')[-1]
    rim, mid = palette(CASINGS[casing][0])
    img = load(name)
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            l = lum((r, g, b))
            if a == 0 or l < 40 or min(r, g, b) > 235 or (r > 90 and r > g * 1.8):
                continue
            sat = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)[1]
            to, frm = (rim, SRC_RIM) if sat < 0.16 else (mid, SRC_MID)
            k = l / lum(frm)
            px[x, y] = tuple(max(0, min(255, int(c * k))) for c in to) + (a,)
    ga.save_png(img, dst)
    return 'create:' + dst


def pipe_face(name, casing):
    """the copper pipe mouth (middle 10x10) set into another casing"""
    dst = OUT + casing + '_' + name.split('/')[-1]
    img = load(CASINGS[casing][0])
    img.paste(load(name).crop((3, 3, 13, 13)), (3, 3))
    ga.save_png(img, dst)
    return 'create:' + dst


def texmap(casing, pipe=False):
    end, side = CASINGS[casing][0], CASINGS[casing][1]

    def tm(v):
        if not v.startswith('create:block/'):
            return v
        name = v[len('create:'):]
        base = name.split('/')[-1]
        if base in (COPPER_CASING if pipe else ANDESITE_CASING):
            return 'create:' + side
        if pipe:
            return pipe_face(name, casing) if base in ('encased_pipe', 'encased_fluid_pipe_open') else v
        if base in ('axis', 'axis_top') or 'funnel' in name or not os.path.exists(os.path.join(TEX, name + '.png')):
            return v
        return recase(name, casing)
    return tm


def frame_art():
    """Casing Frame: an angle-iron edge frame (our own pixels), block overlay + item icon"""
    metal = [(58, 60, 62), (92, 96, 98), (128, 133, 134), (164, 169, 168)]
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = min(x, y, 15 - x, 15 - y)
            if d == 0:
                px[x, y] = metal[2 if (x + y) % 5 else 3] + (255,)
            elif d == 1:
                px[x, y] = metal[1 if (x * 3 + y) % 4 else 0] + (255,)
    for cx, cy in ((1, 1), (14, 1), (1, 14), (14, 14)):   # rivets
        px[cx, cy] = metal[3] + (255,)
    for cx, cy in ((2, 2), (13, 2), (2, 13), (13, 13)):   # corner gussets
        px[cx, cy] = metal[1] + (255,)
    ga.save_png(img, OUT + 'casing_frame')
    icon = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    icon.paste(img.resize((12, 12), Image.NEAREST), (1, 3))
    back = img.resize((12, 12), Image.NEAREST)
    icon.alpha_composite(back, (3, 1))
    ga.save_png(icon, 'items/encase/casing_frame')
    gl4.save_json({'parent': 'item/generated', 'textures': {'layer0': 'create:items/encase/casing_frame'}},
                  os.path.join(MODELS, 'item', 'casing_frame.json'))
    LANG_LINES.append('item.create.casing_frame.name=Casing Frame')
    LANG_LINES.append('create.casing_frame.tooltip=Right-click any block to frame it. Click a face with a casing (or any solid block) for a panel.')
    LANG_LINES.append('create.casing_frame.tooltip2=Wrench a panel to take it off, sneak-wrench to take the frame off. The block inside keeps working.')


def write_lang():
    marker = '# Create Legacy+ casings on more blocks (12-09)'
    with open(LANG) as f:
        cur = f.read()
    if marker in cur:
        start = cur.index('\n' + marker)
        rest = cur[start + 1:]
        nxt = rest.find('\n# ', 1)
        cur = cur[:start].rstrip('\n') + ('\n' + rest[nxt + 1:] if nxt >= 0 else '\n')
    with open(LANG, 'w') as f:
        f.write(cur.rstrip('\n') + '\n' + '\n'.join(['', marker] + LANG_LINES) + '\n')


def main():
    for c in KINETIC:
        nice = CASINGS[c][2]
        for k, lab in (('shaft', 'Shaft'), ('cogwheel', 'Cogwheel'), ('large_cogwheel', 'Large Cogwheel')):
            gl4.clone_tree('andesite_encased_' + k, '%s_encased_%s' % (c, k), texmap(c), 'encase_' + c)
            LANG_LINES.append('tile.create.%s_encased_%s.name=%s Encased %s' % (c, k, nice, lab))
    for c in PIPES:
        gl4.clone_tree('encased_fluid_pipe', c + '_encased_fluid_pipe', texmap(c, True), 'encase_' + c)
        LANG_LINES.append('tile.create.%s_encased_fluid_pipe.name=%s Encased Fluid Pipe' % (c, CASINGS[c][2]))
    for c in RELAY_CASINGS:
        for r, lab in RELAYS:
            gl4.clone_tree(r, '%s_%s' % (c, r), texmap(c), 'encase_' + c)
            LANG_LINES.append('tile.create.%s_%s.name=%s %s' % (c, r, CASINGS[c][2], lab))
    frame_art()
    write_lang()
    print('ok', len(LANG_LINES), 'lang lines')


if __name__ == '__main__':
    main()
