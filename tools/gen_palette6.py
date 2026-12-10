"""Create 6 stone palette for Create Legacy+ (nl.melonstudios.create.palette.Palette6): textures, models, blockstates,
item models, crafting recipes and names for cut / polished cut / cut bricks / small bricks (+ slab, stairs, wall) of all
10 stones, and cut / layered / pillar for andesite, diorite and granite.
Create's palette art is ARR: everything here is drawn by us from this port's own cut-stone textures (same smooth stone
face + light top-left / dark bottom-right edge style the port already uses), laid out like Create 6's patterns.
Run from the repo root:  python3 tools/gen_palette6.py
"""
import json
import os
import shutil
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_bitsnbobs as g  # noqa: E402
import gen_bitsnbobs_wave2 as w  # noqa: E402

TEX, MODELS, STATES = g.TEX, g.MODELS, g.STATES
STONES = w.STONES
VANILLA = ['andesite', 'diorite', 'granite']   # Palette6.Vanilla order
BASE = {'andesite': (136, 136, 134), 'diorite': (190, 190, 186), 'granite': (150, 104, 86)}
PATTERNS = {   # Palette6.Pattern: full-block lang key, shape prefix, texture
    'cut': ('cut_%s', 'cut_%s'),
    'polished_cut': ('polished_cut_%s', 'polished_cut_%s'),
    'cut_brick': ('cut_%s_bricks', 'cut_%s_brick'),
    'small_brick': ('small_%s_bricks', 'small_%s_brick'),
}
RECIPES = os.path.join(g.ROOT, 'recipes', 'palette6')


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def cut_base(s):
    src = os.path.join(TEX, 'block/orestone/cut/%s.png' % s)
    if os.path.exists(src):
        return Image.open(src).convert('RGBA').crop((0, 0, 16, 16)).copy()
    return w.tinted(g.load('block/orestone/cut/limestone').crop((0, 0, 16, 16)), BASE[s], 0.9, 1.06)


def polished_cut(b):
    """smooth face with an engraved frame: raised outer rim, sunken inner line (Create 6 polished cut look)"""
    img = b.copy()
    p = img.load()
    for i in range(16):
        p[i, 0] = shade(p[i, 0], 1.18); p[0, i] = shade(p[0, i], 1.18)
        p[i, 15] = shade(p[i, 15], 0.58); p[15, i] = shade(p[15, i], 0.58)
    for i in range(2, 14):
        p[i, 2] = shade(p[i, 2], 0.7); p[2, i] = shade(p[2, i], 0.7)
        p[i, 13] = shade(p[i, 13], 1.14); p[13, i] = shade(p[13, i], 1.14)
    return img


def bricks(b, bw, bh):
    """running-bond bricks bw x bh px: dark mortar on the bottom / right of each brick, light top / left edge"""
    img = b.copy()
    p = img.load()
    for y in range(16):
        row = y // bh
        off = (bw // 2) * (row % 2)
        for x in range(16):
            lx, ly = (x + off) % bw, y % bh
            if ly == bh - 1 or lx == bw - 1:
                p[x, y] = shade(p[x, y], 0.56)
            elif ly == 0 or lx == 0:
                p[x, y] = shade(p[x, y], 1.15)
    return img


def tint_copy(src_rel, dst_rel, rgb):
    """recolour one of our limestone sheets (+ its CTM sheet and .mcmeta) for a vanilla stone"""
    img = w.tinted(g.load(src_rel), rgb, 0.6, 1.15)
    g.save_png(img, dst_rel)
    ctm = os.path.join(TEX, src_rel + '_ctm.png')
    if os.path.exists(ctm):
        g.save_png(w.tinted(g.load(src_rel + '_ctm'), rgb, 0.6, 1.15), dst_rel + '_ctm')
    meta = os.path.join(TEX, src_rel + '.png.mcmeta')
    if os.path.exists(meta):
        txt = open(meta).read().replace('create:block/' + src_rel[len('block/'):] + '_ctm', 'create:block/' + dst_rel[len('block/'):] + '_ctm')
        with open(os.path.join(TEX, dst_rel + '.png.mcmeta'), 'w') as f:
            f.write(txt)


def textures():
    for s in STONES:
        b = cut_base(s)
        if s in VANILLA:
            g.save_png(b, 'block/palette/cut_%s' % s)
        g.save_png(polished_cut(b), 'block/palette/polished_cut_%s' % s)
        g.save_png(bricks(b, 8, 4), 'block/palette/cut_%s_bricks' % s)
        g.save_png(bricks(b, 4, 4), 'block/palette/small_%s_bricks' % s)
    for s in VANILLA:
        tint_copy('block/orestone/layered/limestone', 'block/palette/layered_%s' % s, BASE[s])
        tint_copy('block/orestone/cap/limestone', 'block/palette/cap_%s' % s, BASE[s])
        tint_copy('block/orestone/pillar/limestone', 'block/palette/%s_pillar' % s, BASE[s])


def tex(pattern, s):
    if pattern == 'cut':
        return 'create:block/' + ('palette/cut_%s' % s if s in VANILLA else 'orestone/cut/%s' % s)
    return 'create:block/palette/' + {'polished_cut': 'polished_cut_%s', 'cut_brick': 'cut_%s_bricks', 'small_brick': 'small_%s_bricks'}[pattern] % s


def model(name, obj):
    g.save_json(obj, os.path.join(MODELS, 'block', 'palette6', name + '.json'))


def models_states_items():
    full_variants = {k: {} for k in ('palette_polished_cut', 'palette_cut_bricks', 'palette_small_bricks')}
    block_of = {'polished_cut': 'palette_polished_cut', 'cut_brick': 'palette_cut_bricks', 'small_brick': 'palette_small_bricks'}
    vcut = {}
    for pat, (full, pre_fmt) in PATTERNS.items():
        for s in STONES:
            t = tex(pat, s)
            fname = full % s
            # full block model (cut of the Create stones is the existing cut_orestone)
            if pat != 'cut' or s in VANILLA:
                model(fname, {'parent': 'block/cube_all', 'textures': {'all': t}})
                w.item(fname, {'parent': 'create:block/palette6/' + fname})
                if pat == 'cut':
                    vcut['stone=' + s] = {'model': 'create:palette6/' + fname}
                else:
                    full_variants[block_of[pat]]['stone=' + s] = {'model': 'create:palette6/' + fname}
            fullm = 'create:palette6/' + fname if (pat != 'cut' or s in VANILLA) else 'create:orestone/cut/' + s
            pre = pre_fmt % s
            tx = {'bottom': t, 'top': t, 'side': t}
            model(pre + '_slab', {'parent': 'block/half_slab', 'textures': tx})
            model(pre + '_slab_top', {'parent': 'block/upper_slab', 'textures': tx})
            w.state(pre + '_slab', {'variants': {'type=bottom': {'model': 'create:palette6/%s_slab' % pre},
                                                 'type=top': {'model': 'create:palette6/%s_slab_top' % pre},
                                                 'type=double': {'model': fullm}}})
            w.item(pre + '_slab', {'parent': 'create:block/palette6/%s_slab' % pre})
            for kind, parent in (('stairs', 'block/stairs'), ('inner_stairs', 'block/inner_stairs'), ('outer_stairs', 'block/outer_stairs')):
                model('%s_%s' % (pre, kind), {'parent': parent, 'textures': tx})
            w.state(pre + '_stairs', w.stairs_state('create:palette6/' + pre))
            w.item(pre + '_stairs', {'parent': 'create:block/palette6/%s_stairs' % pre})
            model(pre + '_wall_post', {'parent': 'block/wall_post', 'textures': {'wall': t}})
            model(pre + '_wall_side', {'parent': 'block/wall_side', 'textures': {'wall': t}})
            model(pre + '_wall_inventory', {'parent': 'block/wall_inventory', 'textures': {'wall': t}})
            w.state(pre + '_wall', {'multipart': [
                {'when': {'up': 'true'}, 'apply': {'model': 'create:palette6/%s_wall_post' % pre}},
                {'when': {'north': 'true'}, 'apply': {'model': 'create:palette6/%s_wall_side' % pre, 'uvlock': True}},
                {'when': {'east': 'true'}, 'apply': {'model': 'create:palette6/%s_wall_side' % pre, 'y': 90, 'uvlock': True}},
                {'when': {'south': 'true'}, 'apply': {'model': 'create:palette6/%s_wall_side' % pre, 'y': 180, 'uvlock': True}},
                {'when': {'west': 'true'}, 'apply': {'model': 'create:palette6/%s_wall_side' % pre, 'y': 270, 'uvlock': True}}]})
            w.item(pre + '_wall', {'parent': 'create:block/palette6/%s_wall_inventory' % pre})
    for k, v in full_variants.items():
        w.state(k, {'variants': v})
    w.state('palette_cut', {'variants': vcut})
    layered, pillar = {}, {}
    for s in VANILLA:
        model('layered_' + s, {'parent': 'block/cube_column', 'textures': {'end': 'create:block/palette/cap_' + s, 'side': 'create:block/palette/layered_' + s}})
        w.item('layered_' + s, {'parent': 'create:block/palette6/layered_' + s})
        layered['stone=' + s] = {'model': 'create:palette6/layered_' + s}
        model(s + '_pillar', {'parent': 'block/cube_column', 'textures': {'end': 'create:block/palette/cap_' + s, 'side': 'create:block/palette/%s_pillar' % s}})
        w.item(s + '_pillar', {'parent': 'create:block/palette6/%s_pillar' % s})
        for axis, rot in (('y', {}), ('x', {'x': 90, 'y': 90}), ('z', {'x': 90})):
            pillar['axis=%s,stone=%s' % (axis, s)] = dict({'model': 'create:palette6/%s_pillar' % s}, **rot)
    w.state('palette_layered', {'variants': layered})
    w.state('palette_pillar', {'variants': pillar})


def recipes():
    if os.path.isdir(RECIPES):
        shutil.rmtree(RECIPES)
    meta_block = {'polished_cut': 'palette_polished_cut', 'cut_brick': 'palette_cut_bricks', 'small_brick': 'palette_small_bricks'}
    orestone = ['asurine', 'crimsite', 'limestone', 'ochrum', 'scorchia', 'scoria', 'veridium']
    for pat, (full, pre_fmt) in PATTERNS.items():
        for i, s in enumerate(STONES):
            if pat == 'cut':
                src = {'item': 'create:palette_cut', 'data': VANILLA.index(s)} if s in VANILLA else {'item': 'create:cut_orestone', 'data': orestone.index(s)}
            else:
                src = {'item': 'create:' + meta_block[pat], 'data': i}
            pre = pre_fmt % s
            g.save_json({'type': 'minecraft:crafting_shaped', 'pattern': ['TTT'], 'key': {'T': src}, 'result': {'item': 'create:%s_slab' % pre, 'count': 6}},
                        os.path.join(RECIPES, pre + '_slab.json'))
            g.save_json({'type': 'minecraft:crafting_shaped', 'pattern': ['T  ', 'TT ', 'TTT'], 'key': {'T': src}, 'result': {'item': 'create:%s_stairs' % pre, 'count': 4}},
                        os.path.join(RECIPES, pre + '_stairs.json'))
            g.save_json({'type': 'minecraft:crafting_shaped', 'pattern': ['TTT', 'TTT'], 'key': {'T': src}, 'result': {'item': 'create:%s_wall' % pre, 'count': 6}},
                        os.path.join(RECIPES, pre + '_wall.json'))


def lang():
    p = os.path.join(g.ROOT, 'lang', 'en_us.lang')
    marker = '# ---- Create 6 stone palette (Palette6)'
    cur = open(p).read()
    if marker in cur:
        cur = cur[:cur.index(marker)]
    nice = lambda s: ' '.join(x.capitalize() for x in s.split('_'))
    lines = [marker + ' ----']
    for s in STONES:
        n = nice(s)
        names = {'cut_%s' % s: 'Cut ' + n, 'polished_cut_%s' % s: 'Polished Cut ' + n, 'cut_%s_bricks' % s: 'Cut %s Bricks' % n,
                 'small_%s_bricks' % s: 'Small %s Bricks' % n}
        for k, v in names.items():
            if k == 'cut_%s' % s and s not in VANILLA:
                continue   # existing cut orestone keeps its name
            lines.append('tile.create.%s.name=%s' % (k, v))
        for pre, n2 in (('cut_%s' % s, 'Cut ' + n), ('polished_cut_%s' % s, 'Polished Cut ' + n), ('cut_%s_brick' % s, 'Cut %s Brick' % n),
                        ('small_%s_brick' % s, 'Small %s Brick' % n)):
            for shape, sn in (('slab', 'Slab'), ('stairs', 'Stairs'), ('wall', 'Wall')):
                lines.append('tile.create.%s_%s.name=%s %s' % (pre, shape, n2, sn))
    for s in VANILLA:
        lines.append('tile.create.layered_%s.name=Layered %s' % (s, nice(s)))
        lines.append('tile.create.%s_pillar.name=%s Pillar' % (s, nice(s)))
    with open(p, 'w') as f:
        f.write(cur.rstrip('\n') + '\n\n' + '\n'.join(lines) + '\n')


if __name__ == '__main__':
    textures()
    models_states_items()
    recipes()
    lang()
    print('palette6 done')
