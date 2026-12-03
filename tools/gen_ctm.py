#!/usr/bin/env python3
"""Connected textures for Create Legacy+ (CTM 1.12 "ctm" compact type).

For every entry in CT below:
  * <texture>_ctm.png  - 32x32 CTM compact sheet generated from OUR base texture
                         (TL all-connected, TR left+right border, BL top+bottom border, BR inner corners)
  * <texture>.png.mcmeta - CTM metadata (+ "connect_to" when the texture must join other blocks)
  * optional model retargets (models that used a duplicate texture now point at the CT one)

Run from the repo root:  python3 tools/gen_ctm.py [--preview out.png]
"""
import json, os, sys
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/create')
TEX = os.path.join(ROOT, 'textures/block')

ANDESITE = ['andesite_encased_shaft', 'andesite_encased_cogwheel', 'andesite_encased_large_cogwheel',
            'andesite_encased_flanged_cogwheel', 'andesite_encased_large_flanged_cogwheel']
BRASS = [b.replace('andesite', 'brass') for b in ANDESITE]

# texture (under textures/block) -> (how, layer, connect_to blocks or None = same block only)
#   how: None = keep the existing upstream _ctm sheet; ('wrap', w) = frame of w px replaced by the wrapped
#   inside pattern; ('clamp', w) = frame replaced by the line just inside it; ('create', sheet) = pick the 4
#   tiles out of an add-on's own Create-format 8x8 OMNIDIRECTIONAL sheet (full 6,6 / up-down 3,0 /
#   left-right 0,3 / inner corners 3,3 = AllCTTypes.OMNIDIRECTIONAL indices)
# layer, connect_to blocks or None = same block only)
# connect_to entries: "modid:block" or ("modid:block", {"prop": "value"})
CT = {
    # casings join their encased shafts / cogwheels / pipes like Create's EncasedCTBehaviour
    'casing/casing_andesite': (None, 'SOLID', [('create:casing', {'variant': 'andesite'})] + ['create:' + b for b in ANDESITE]),
    # crafter fronts use the brass casing texture: crafters keep joining each other (Create CrafterCTBehaviour)
    'casing/casing_brass': (None, 'SOLID', [('create:casing', {'variant': 'brass'}), 'create:crafter'] + ['create:' + b for b in BRASS]),
    'casing/casing_copper': (None, 'SOLID', [('create:casing', {'variant': 'copper'}), 'create:encased_fluid_pipe']),
    # palettes windows (Create: RECTANGLE CT)
    'glass/window_industrial': (('wrap', 1), 'CUTOUT', None),
    'glass/window_industrial_rusty': (('wrap', 1), 'CUTOUT', None),
    # machines
    'crafter_side': (('clamp', 2), 'SOLID', None),
    'train_trapdoor': (('clamp', 3), 'CUTOUT', None),
    'vault/vault_side_small': (('clamp', 2), 'SOLID', None),
    'vault/vault_front_small': (('clamp', 3), 'SOLID', None),
    # Create: New Age
    'newage/reactor_casing': (('create', 'newage/reactor_casing_connected'), 'SOLID', ['create:reactor_casing', 'create:reactor_encased_heat_pipe']),
    'newage/reactor_glass': (('create', 'newage/reactor_glass_connected'), 'CUTOUT', None),
    'newage/heat_casing': (('create', 'newage/heat_casing_connected'), 'SOLID', ['create:heat_casing', 'create:encased_heat_pipe']),
    'newage/redstone_magnet': (('create', 'newage/redstone_magnet_connected'), 'SOLID', None),
    # Create: Bits 'n' Bobs
    'industrial_grating': (('wrap', 3), 'CUTOUT', None),
}

# textures that were byte-identical copies of a CT texture: point these models at the CT one
RETARGET = {
    'create:block/andesite_casing': 'create:block/casing/casing_andesite',
    'create:block/brass_casing': 'create:block/casing/casing_brass',
}
RETARGET_MODEL_DIRS = ['models/block/encased_shaft', 'models/block/encased_cogwheel']


def inner(base, w, mode='wrap'):
    """The base texture with its frame replaced by the pattern inside it (wrapped or clamped)."""
    s = base.size[0]
    n = s - 2 * w
    out = Image.new('RGBA', base.size)
    for y in range(s):
        for x in range(s):
            if mode == 'wrap':
                out.putpixel((x, y), base.getpixel((w + (x - w) % n, w + (y - w) % n)))
            else:
                out.putpixel((x, y), base.getpixel((min(max(x, w), s - 1 - w), min(max(y, w), s - 1 - w))))
    return out


def from_create_sheet(path):
    big = Image.open(os.path.join(TEX, path + '.png')).convert('RGBA')
    t = big.size[0] // 8
    out = Image.new('RGBA', (t * 2, t * 2))
    for (sx, sy), (dx, dy) in {(6, 6): (0, 0), (3, 0): (1, 0), (0, 3): (0, 1), (3, 3): (1, 1)}.items():
        out.paste(big.crop((sx * t, sy * t, sx * t + t, sy * t + t)), (dx * t, dy * t))
    return out


def sheet(base, w, mode='wrap'):
    s = base.size[0]
    full = inner(base, w, mode)
    vert = full.copy()   # left + right border kept (connected up/down)
    horiz = full.copy()  # top + bottom border kept (connected left/right)
    corner = full.copy() # all connected, diagonal missing
    def along(v):   # a frame keeps running past the corners where the block joins its neighbours (no corner pieces)
        n = s - 2 * w
        return (w + (v - w) % n) if mode == 'wrap' else min(max(v, w), s - 1 - w)
    for y in range(s):
        for x in range(s):
            p = base.getpixel((x, y))
            if x < w or x >= s - w:
                vert.putpixel((x, y), base.getpixel((x, along(y))))
            if y < w or y >= s - w:
                horiz.putpixel((x, y), base.getpixel((along(x), y)))
            if (x < 1 or x >= s - 1) and (y < 1 or y >= s - 1):  # inner corner = outermost pixel only
                corner.putpixel((x, y), p)
    out = Image.new('RGBA', (s * 2, s * 2))
    out.paste(full, (0, 0)); out.paste(vert, (s, 0)); out.paste(horiz, (0, s)); out.paste(corner, (s, s))
    return out


def predicate(entry):
    if isinstance(entry, tuple):
        return {'block': entry[0], 'predicate': entry[1]}
    return {'block': entry}


def mcmeta(tex, layer, connect):
    ctm = {'ctm_version': 1, 'type': 'CTM', 'layer': layer, 'textures': ['create:block/' + tex + '_ctm']}
    if connect:
        ctm['extra'] = {'connect_to': [predicate(e) for e in connect]}
    return {'ctm': ctm}


def compose(base, sh, grid):
    """Render what CTM draws for a wall `grid` (list of strings, '#' = block) - used for previews."""
    s = base.size[0]; h = s // 2
    rows, cols = len(grid), len(grid[0])
    on = lambda r, c: 0 <= r < rows and 0 <= c < cols and grid[r][c] == '#'
    img = Image.new('RGBA', (cols * s, rows * s), (0, 0, 0, 0))
    tiles = {'full': (0, 0), 'vert': (s, 0), 'horiz': (0, s), 'corner': (s, s)}
    for r in range(rows):
        for c in range(cols):
            if not on(r, c):
                continue
            for qy in (0, 1):
                for qx in (0, 1):
                    dy, dx = (-1 if qy == 0 else 1), (-1 if qx == 0 else 1)
                    v, hz, d = on(r + dy, c), on(r, c + dx), on(r + dy, c + dx)
                    box = (qx * h, qy * h, qx * h + h, qy * h + h)
                    if not v and not hz:
                        src, off = base, (0, 0)
                    elif v and hz:
                        src, off = sh, tiles['full' if d else 'corner']
                    elif v:
                        src, off = sh, tiles['vert']
                    else:
                        src, off = sh, tiles['horiz']
                    q = src.crop((off[0] + box[0], off[1] + box[1], off[0] + box[2], off[1] + box[3]))
                    img.paste(q, (c * s + box[0], r * s + box[1]))
    return img


def main():
    preview = sys.argv[2] if len(sys.argv) > 2 and sys.argv[1] == '--preview' else None
    shots = []
    for tex, (w, layer, connect) in CT.items():
        base = Image.open(os.path.join(TEX, tex + '.png')).convert('RGBA')
        base = base.crop((0, 0, base.size[0], base.size[0]))  # first frame if animated
        if w is None:
            sh = Image.open(os.path.join(TEX, tex + '_ctm.png')).convert('RGBA')
        else:
            sh = from_create_sheet(w[1]) if w[0] == 'create' else sheet(base, w[1], w[0])
            sh.save(os.path.join(TEX, tex + '_ctm.png'))
        with open(os.path.join(TEX, tex + '.png.mcmeta'), 'w') as f:
            json.dump(mcmeta(tex, layer, connect), f, indent=2)
            f.write('\n')
        shots.append((tex, base, sh))
    for d in RETARGET_MODEL_DIRS:
        for fn in sorted(os.listdir(os.path.join(ROOT, d))):
            p = os.path.join(ROOT, d, fn)
            txt = open(p).read()
            new = txt
            for a, b in RETARGET.items():
                new = new.replace('"' + a + '"', '"' + b + '"')
            if new != txt:
                open(p, 'w').write(new)
    if preview:
        grid3 = ['###', '###', '###']; line = ['####']
        sc = 4
        rowh = 3 * 16 * sc + 20
        canvas = Image.new('RGBA', (16 * sc * 8, rowh * len(shots)), (60, 60, 60, 255))
        for i, (tex, base, sh) in enumerate(shots):
            a = compose(base, sh, grid3).resize((48 * sc, 48 * sc), Image.NEAREST)
            b = compose(base, sh, line).resize((64 * sc, 16 * sc), Image.NEAREST)
            canvas.paste(a, (0, i * rowh), a); canvas.paste(b, (52 * sc, i * rowh), b)
        canvas.save(preview)
    print('generated', len(shots), 'CT textures')


if __name__ == '__main__':
    main()
