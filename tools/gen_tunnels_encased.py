#!/usr/bin/env python3
"""Create Legacy+: textures, models and blockstates for the belt tunnels and the encased shafts / cogwheels.

Our own art: every texture is derived from this port's existing casing textures (andesite_casing.png /
brass_casing.png) with PIL. Nothing here is copied or traced from Create's (All Rights Reserved) assets;
the model geometry is our own too.

Run from the repo root:  python3 tools/gen_tunnels_encased.py
"""
import json
import os

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'create')
TEX = os.path.join(ROOT, 'textures', 'block')
MODELS = os.path.join(ROOT, 'models', 'block')
ITEM_MODELS = os.path.join(ROOT, 'models', 'item')
STATES = os.path.join(ROOT, 'blockstates')

MATERIALS = {
    'andesite': {'casing': 'andesite_casing.png', 'hole': 'create:block/gearbox',
                 'slot': [(0x1c, 0x1d, 0x1c), (0x2b, 0x2d, 0x2b), (0x35, 0x38, 0x36)],
                 'rim': (0xa8, 0xb3, 0xab),
                 'flap': [(0x3a, 0x3d, 0x3b), (0x4a, 0x4e, 0x4b), (0x58, 0x5c, 0x59)], 'rivet': (0xa8, 0xb3, 0xab)},
    'brass': {'casing': 'brass_casing.png', 'hole': 'create:block/gearbox_brass',
              'slot': [(0x1a, 0x10, 0x07), (0x29, 0x1a, 0x0c), (0x33, 0x21, 0x0f)],
              'rim': (0xff, 0xeb, 0x8c),
              'flap': [(0x4a, 0x2c, 0x16), (0x5e, 0x3a, 0x1d), (0x6e, 0x46, 0x24)], 'rivet': (0xf7, 0xcb, 0x6c)},
}


def save_png(img, rel):
    path = os.path.join(TEX, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def save_json(obj, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


# ---------------------------------------------------------------- textures
def casing(mat):
    return Image.open(os.path.join(TEX, MATERIALS[mat]['casing'])).convert('RGBA')


def cog_side_texture(mat):
    """Casing with a dark slot across the middle where the cog teeth run (rows 6..9)."""
    m = MATERIALS[mat]
    img = casing(mat)
    dark, mid, light = m['slot']
    for x in range(1, 15):
        img.putpixel((x, 5), m['rim'] + (255,))
        img.putpixel((x, 6), dark + (255,))
        img.putpixel((x, 7), mid + (255,))
        img.putpixel((x, 8), mid + (255,))
        img.putpixel((x, 9), light + (255,))
        img.putpixel((x, 10), m['rim'] + (255,))
    return img


def window_texture(mat):
    """Tunnel roof with a small glass window in the middle (shape=window)."""
    m = MATERIALS[mat]
    img = casing(mat)
    glass = [(0xb9, 0xd4, 0xd6), (0xa4, 0xc4, 0xc7), (0xd8, 0xea, 0xeb)]
    for y in range(4, 12):
        for x in range(4, 12):
            edge = x in (4, 11) or y in (4, 11)
            if edge:
                c = m['slot'][0]
            elif x - y in (0, 1) or x - y == -4:
                c = glass[2]
            else:
                c = glass[0] if (x + y) % 3 else glass[1]
            img.putpixel((x, y), c + (255,))
    return img


def flap_texture(mat):
    """Four 3px flap strips (with a rivet on top) - the TESR uses u 0..3 / v 0..13 of each strip."""
    m = MATERIALS[mat]
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    dark, mid, light = m['flap']
    for strip in range(4):
        x0 = strip * 4
        for y in range(16):
            for dx in range(3):
                c = mid
                if dx == 0:
                    c = light
                elif dx == 2:
                    c = dark
                if y >= 13:
                    c = dark
                img.putpixel((x0 + dx, y), c + (255,))
        img.putpixel((x0 + 1, 1), m['rivet'] + (255,))
    return img


# ---------------------------------------------------------------- model helpers
def v(y):
    """tunnel models span y -4..12, map that onto the 16px texture"""
    return max(0.0, min(16.0, 12.0 - y))


def face(tex, d, frm, to, cull=None, tunnel=False):
    x1, y1, z1 = frm
    x2, y2, z2 = to
    if d in ('up', 'down'):
        uv = [x1, z1, x2, z2]
    else:
        vy1, vy2 = (v(y2), v(y1)) if tunnel else (16 - y2, 16 - y1)
        if d in ('north', 'south'):
            uv = [x1, vy1, x2, vy2]
        else:
            uv = [z1, vy1, z2, vy2]
    f = {'uv': uv, 'texture': tex}
    if cull:
        f['cullface'] = cull
    return f


def box(frm, to, texmap, cull=False, tunnel=False):
    faces = {}
    for d, tex in texmap.items():
        if tex is None:
            continue
        c = None
        if cull:
            if d == 'north' and frm[2] == 0 or d == 'south' and to[2] == 16 or d == 'west' and frm[0] == 0 \
                    or d == 'east' and to[0] == 16 or d == 'down' and frm[1] == 0 or d == 'up' and to[1] == 16:
                c = d
        faces[d] = face(tex, d, frm, to, c, tunnel)
    return {'from': list(frm), 'to': list(to), 'faces': faces}


ALL = ('north', 'south', 'east', 'west', 'up', 'down')


# ---------------------------------------------------------------- encased cogwheel (axis Y, rotated by the blockstate)
def encased_cog_model(top, bottom):
    b = 2 if bottom else 0
    t = 14 if top else 16
    els = [box((0, b, 0), (16, t, 16), {
        'north': '#side', 'south': '#side', 'east': '#side', 'west': '#side',
        'up': '#hole' if top else '#casing', 'down': '#hole' if bottom else '#casing'}, cull=True)]
    for on, y1, y2, end in ((top, 14, 16, 'up'), (bottom, 0, 2, 'down')):
        if not on:
            continue
        for frm, to in (((0, y1, 0), (16, y2, 2)), ((0, y1, 14), (16, y2, 16)),
                        ((0, y1, 2), (2, y2, 14)), ((14, y1, 2), (16, y2, 14))):
            tm = {d: '#side' for d in ('north', 'south', 'east', 'west')}
            tm[end] = '#hole'
            els.append(box(frm, to, tm, cull=True))
    return {'parent': 'block/block', 'textures': {'particle': '#casing'}, 'elements': els}


# ---------------------------------------------------------------- tunnel (axis Z, ends north/south, left = west)
TUNNEL_SHAPES = ('straight', 'window', 'closed', 't_left', 't_right', 'cross')


def tunnel_model(shape):
    els = [box((0, 10, 0), (16, 12, 16), {
        'up': '#window' if shape == 'window' else '#top', 'down': '#side',
        'north': '#side', 'south': '#side', 'east': '#side', 'west': '#side'}, tunnel=True)]
    open_west = shape in ('t_left', 'cross')
    open_east = shape in ('t_right', 'cross')
    walls = {d: '#side' for d in ALL if d != 'up'}
    for x1, x2, opened in ((0, 2, open_west), (14, 16, open_east)):
        if opened:
            els.append(box((x1, -4, 0), (x2, 10, 2), walls, tunnel=True))
            els.append(box((x1, -4, 14), (x2, 10, 16), walls, tunnel=True))
        else:
            els.append(box((x1, -4, 0), (x2, 10, 16), walls, tunnel=True))
    return {'parent': 'block/block', 'ambientocclusion': False,
            'textures': {'particle': '#top'}, 'elements': els}


def main():
    for mat in MATERIALS:
        save_png(cog_side_texture(mat), 'encased_cogwheel_side_%s.png' % mat)
        save_png(window_texture(mat), 'tunnel/%s_tunnel_window.png' % mat)
        save_png(flap_texture(mat), 'tunnel/%s_tunnel_flap.png' % mat)

    # shared geometry
    for top in (False, True):
        for bottom in (False, True):
            save_json(encased_cog_model(top, bottom),
                      os.path.join(MODELS, 'encased_cogwheel', 'base_%s%s.json' % ('t' if top else 'n', 'b' if bottom else 'n')))
    for shape in TUNNEL_SHAPES:
        save_json(tunnel_model(shape), os.path.join(MODELS, 'tunnel', 'base_%s.json' % shape))

    rot = {'x': {'x': 90, 'y': 90}, 'y': {}, 'z': {'x': 270}}
    for mat, m in MATERIALS.items():
        casing_tex = 'create:block/%s_casing' % mat
        # encased shaft: reuses the port's encased_shaft_<axis> geometry (gearshift/clutch use it too)
        variants = {}
        for axis in 'xyz':
            name = 'encased_shaft/%s_%s' % (mat, axis)
            save_json({'parent': 'create:block/encased_shaft_%s' % axis,
                       'textures': {'casing': casing_tex, 'gearbox': m['hole'], 'particle': casing_tex}},
                      os.path.join(MODELS, name + '.json'))
            variants['axis=%s' % axis] = {'model': 'create:' + name}
        save_json({'variants': variants}, os.path.join(STATES, '%s_encased_shaft.json' % mat))

        # encased cogwheels (small + large share the casing models)
        for top in (False, True):
            for bottom in (False, True):
                flags = '%s%s' % ('t' if top else 'n', 'b' if bottom else 'n')
                save_json({'parent': 'create:block/encased_cogwheel/base_' + flags,
                           'textures': {'casing': casing_tex, 'hole': m['hole'],
                                        'side': 'create:block/encased_cogwheel_side_' + mat}},
                          os.path.join(MODELS, 'encased_cogwheel', '%s_%s.json' % (mat, flags)))
        for large in (False, True):
            variants = {}
            for axis in 'xyz':
                for bottom in (False, True):
                    for top in (False, True):
                        flags = '%s%s' % ('t' if top else 'n', 'b' if bottom else 'n')
                        var = {'model': 'create:encased_cogwheel/%s_%s' % (mat, flags)}
                        var.update(rot[axis])
                        variants['axis=%s,bottom_shaft=%s,top_shaft=%s' % (axis, str(bottom).lower(), str(top).lower())] = var
            save_json({'variants': variants},
                      os.path.join(STATES, '%s_encased_%scogwheel.json' % (mat, 'large_' if large else '')))

        # tunnels
        variants = {}
        for shape in TUNNEL_SHAPES:
            name = 'tunnel/%s_%s' % (mat, shape)
            save_json({'parent': 'create:block/tunnel/base_' + shape,
                       'textures': {'side': casing_tex, 'top': casing_tex,
                                    'window': 'create:block/tunnel/%s_tunnel_window' % mat}},
                      os.path.join(MODELS, name + '.json'))
            variants['axis=z,shape=%s' % shape] = {'model': 'create:' + name}
            variants['axis=x,shape=%s' % shape] = {'model': 'create:' + name, 'y': 270}
        save_json({'variants': variants}, os.path.join(STATES, '%s_tunnel.json' % mat))
        save_json({'parent': 'create:block/tunnel/%s_straight' % mat}, os.path.join(ITEM_MODELS, '%s_tunnel.json' % mat))


if __name__ == '__main__':
    main()
