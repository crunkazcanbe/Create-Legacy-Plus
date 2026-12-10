#!/usr/bin/env python3
"""Port a Create (1.20, MIT-era) block model to this 1.12 port: flattens create: parent chains into one file, maps
1.13+ vanilla texture names to 1.12 ones, drops keys 1.12 does not know, and copies every create: texture it references
(+ .mcmeta) from the Create checkout into ours.

Create assets are taken from commit 6cd9c9be (2025-09-19), the last revision whose LICENSE was plain MIT for the whole
repository (2025-09-21 Create re-licensed src/main/resources/assets as All Rights Reserved).

usage: port_create_model.py <create_checkout> <real model id e.g. block/basin/block> <our model path rel. models/>...
       (pairs: real id, our path; repeatable)"""
import json, os, shutil, sys

VANILLA = {  # 1.13+ name -> 1.12 name (textures/blocks/)
    'stripped_spruce_log_top': 'log_spruce_top', 'stripped_spruce_log': 'log_spruce', 'spruce_log': 'log_spruce',
    'spruce_log_top': 'log_spruce_top', 'oak_planks': 'planks_oak', 'spruce_planks': 'planks_spruce',
    'andesite': 'stone_andesite', 'polished_andesite': 'stone_andesite_smooth', 'smooth_stone': 'stone_slab_top',
    'iron_block': 'iron_block', 'gold_block': 'gold_block', 'stone': 'stone', 'iron_bars': 'iron_bars',
    'dark_oak_planks': 'planks_big_oak', 'oak_log': 'log_oak', 'oak_log_top': 'log_oak_top', 'black_wool': 'wool_colored_black',
    'white_wool': 'wool_colored_white', 'glass': 'glass', 'obsidian': 'obsidian', 'fire_0': 'fire_layer_0',
    'soul_fire_0': 'fire_layer_0', 'redstone_block': 'redstone_block', 'lever': 'lever', 'chain': 'iron_bars',
    'redstone_torch': 'redstone_torch_on', 'redstone_torch_off': 'redstone_torch_off', 'cobblestone': 'cobblestone', 'smooth_stone_slab_side': 'stone_slab_side',
    'piston_side': 'piston_side', 'piston_top': 'piston_top_normal', 'piston_top_sticky': 'piston_top_sticky',
    'piston_inner': 'piston_inner', 'piston_bottom': 'piston_bottom',
    'stripped_dark_oak_log_top': 'log_big_oak_top', 'stripped_dark_oak_log': 'log_big_oak', 'dark_oak_log': 'log_big_oak',
    'rail': 'rail_normal', 'powered_rail': 'rail_golden', 'powered_rail_on': 'rail_golden_powered',
    'detector_rail': 'rail_detector', 'detector_rail_on': 'rail_detector_powered', 'activator_rail': 'rail_activator',
    'activator_rail_on': 'rail_activator_powered', 'campfire_fire': 'fire_layer_0', 'soul_campfire_fire': 'fire_layer_0',
    'oak_slab': 'planks_oak', 'birch_planks': 'planks_birch', 'jungle_planks': 'planks_jungle', 'acacia_planks': 'planks_acacia',
    'iron_trapdoor': 'iron_trapdoor', 'white_wool': 'wool_colored_white', 'gray_wool': 'wool_colored_gray',
}
_WARNED = set()
DROP = {'render_type', 'loader', 'credit', 'format_version', 'ambientocclusion_off', 'groups'}
ANGLES = {-45, -22.5, 0, 22.5, 45}


def load(root, mid):
    ns, _, path = mid.partition(':') if ':' in mid else ('create', '', mid)
    for base in ('src/main/resources', 'src/generated/resources'):
        p = os.path.join(root, base, 'assets', ns, 'models', path + '.json')
        if os.path.exists(p):
            return json.load(open(p))
    raise FileNotFoundError(mid)


def flatten(root, mid):
    d = load(root, mid)
    par = d.get('parent')
    if par and (par.startswith('create:') or (':' not in par and par.startswith('block/') and par.split('/')[1] not in
                                              ('block', 'cube', 'cube_all', 'cube_column', 'thin_block'))):
        try:
            base = flatten(root, par if ':' in par else 'create:' + par)
        except FileNotFoundError:
            base = None
        if base is not None:
            tex = dict(base.get('textures', {})); tex.update(d.get('textures', {}))
            out = dict(base); out.update({k: v for k, v in d.items() if k != 'parent'})
            out['textures'] = tex
            if 'parent' in base: out['parent'] = base['parent']
            else: out.pop('parent', None)
            if 'elements' not in d and 'elements' in base: out['elements'] = base['elements']
            return out
    return d


def fix_tex(v, used):
    if v.startswith('#'): return v
    ns, _, p = v.partition(':') if ':' in v else ('minecraft', '', v)
    if ns == 'create':
        used.add(p); return 'create:' + p
    name = p.split('/', 1)[1] if '/' in p else p
    if name == 'stonecutter_saw':   # vanilla 1.14 art, not in 1.12: our own saw blade texture
        return 'create:block/saw'
    if name in ('copper_block', 'cut_copper', 'exposed_copper'):   # no copper in 1.12: Create's own copper casing art
        used.add('block/copper_casing'); return 'create:block/copper_casing'
    if name not in VANILLA and v not in _WARNED:
        _WARNED.add(v); print('  ! unmapped vanilla texture', v, file=sys.stderr)
    return 'blocks/' + VANILLA.get(name, name)


def convert(root, mid, ours_root):
    d = flatten(root, mid)
    used = set()
    d['textures'] = {k: fix_tex(v, used) for k, v in d.get('textures', {}).items()}
    t = d['textures']
    for _ in range(4):  # 1.12 cannot resolve '#a' -> '#b' inside one model ("upward reference"): inline them
        for k, v in t.items():
            if v.startswith('#') and v[1:] in t and v[1:] != k: t[k] = t[v[1:]]
    # resolve texture variables chains '#a' -> '#b' kept as is (1.12 resolves them)
    for k in list(d):
        if k in DROP: d.pop(k)
    if d.get('parent', '').startswith('minecraft:'): d['parent'] = d['parent'][10:]
    for e in d.get('elements', []):
        for k in ('name', 'color', 'forge_data', 'light_emission', 'render_type'): e.pop(k, None)
        r = e.get('rotation')
        if r:
            if r.get('angle', 0) not in ANGLES: print('  ! bad angle', r, file=sys.stderr)
            if r.get('angle', 0) == 0 and not r.get('rescale'): e.pop('rotation')
        for f in e['faces'].values():
            f.pop('emissivity', None)
    for p in used:
        for ext in ('.png', '.png.mcmeta'):
            src = os.path.join(root, 'src/main/resources/assets/create/textures', p + ext)
            if os.path.exists(src):
                dst = os.path.join(ours_root, 'textures', p + ext)
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                shutil.copyfile(src, dst)
            elif ext == '.png':
                print('  ! missing texture', p, file=sys.stderr)
    return d, used


if __name__ == '__main__':
    root = sys.argv[1]
    ours = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/create')
    args = sys.argv[2:]
    for mid, out in zip(args[::2], args[1::2]):
        d, used = convert(root, mid if ':' in mid else 'create:' + mid, ours)
        dst = os.path.join(ours, 'models', out if out.endswith('.json') else out + '.json')
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        json.dump(d, open(dst, 'w'), indent=1)
        print(mid, '->', out, 'textures:', ' '.join(sorted(used)))


def port_blockstate(root, real_bs, ours_bs, ours_root, rename=None, extra=None):
    """Rewrite our blockstate <ours_bs> so every one of OUR variant keys uses the model + rotation Create's generated
    blockstate <real_bs> gives the matching property values (rename: our prop -> (real prop, {our value: real value})),
    extra: real prop -> value to prefer for props we do not have. Ports each referenced model to the same path."""
    rename, extra = rename or {}, extra or {}
    real = json.load(open(os.path.join(root, 'src/generated/resources/assets/create/blockstates', real_bs + '.json')))['variants']
    real = [(dict(kv.split('=') for kv in k.split(',') if kv), v) for k, v in real.items()]
    p = os.path.join(ours_root, 'blockstates', ours_bs + '.json')
    ours = json.load(open(p))
    out = {}
    for key in ours['variants']:
        want = {}
        for kv in (key.split(',') if key not in ('normal', '') else []):
            k, v = kv.split('=')
            rk, vm = rename.get(k, (k, {}))
            if rk: want[rk] = vm.get(v, v)
        best = None
        for props, v in real:
            if all(props.get(k, val) == val for k, val in want.items()):
                score = sum(props.get(k) == val for k, val in extra.items())
                if best is None or score > best[0]: best = (score, v)
        if best is None: raise KeyError((ours_bs, key))
        v = dict(best[1] if isinstance(best[1], dict) else best[1][0])
        mid = v['model']
        d, _ = convert(root, mid, ours_root)
        rel = mid.split(':', 1)[1]
        dst = os.path.join(ours_root, 'models', rel + '.json')
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        json.dump(d, open(dst, 'w'), indent=1)
        v['model'] = 'create:' + rel[len('block/'):] if rel.startswith('block/') else 'create:' + rel
        out[key] = v
    ours['variants'] = out
    json.dump(ours, open(p, 'w'), indent=1)
    print(ours_bs, '<-', real_bs, ':', sorted({v['model'] for v in out.values()}))


def port_obj(root, real_rel, ours_root, out_rel, tex):
    """Copy Create OBJ model <real_rel> (path under models/, no .obj) to models/<out_rel>.obj for Forge 1.12's OBJLoader:
    v flipped (Create uses flip_v), its .mtl rewritten with map_Kd = tex[#key] (1.12 texture names), create textures copied."""
    src = os.path.join(root, 'src/main/resources/assets/create/models', real_rel)
    dst = os.path.join(ours_root, 'models', out_rel)
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    name = os.path.basename(out_rel)
    with open(src + '.obj') as f, open(dst + '.obj', 'w') as o:
        for line in f:
            if line.startswith('vt '):
                p = line.split(); line = 'vt %s %.6f\n' % (p[1], 1 - float(p[2]))
            elif line.startswith('mtllib'):
                line = 'mtllib %s.mtl\n' % name
            o.write(line)
    mtl = open(src.rsplit('/', 1)[0] + '/' + [l.split()[1] for l in open(src + '.obj') if l.startswith('mtllib')][0]).read()
    used = set()
    out = []
    for line in mtl.splitlines():
        if line.startswith('map_Kd'):
            line = 'map_Kd ' + fix_tex(tex[line.split()[1].lstrip('#')], used)
        out.append(line)
    open(dst + '.mtl', 'w').write('\n'.join(out) + '\n')
    for p in used:
        s = os.path.join(root, 'src/main/resources/assets/create/textures', p + '.png')
        if os.path.exists(s): shutil.copyfile(s, os.path.join(ours_root, 'textures', p + '.png'))
    print('obj', real_rel, '->', out_rel, sorted(used))


DIRS = {'north': (0, 0, -1), 'south': (0, 0, 1), 'west': (-1, 0, 0), 'east': (1, 0, 0), 'down': (0, -1, 0), 'up': (0, 1, 0)}


def _rot(v, axis, deg, c=8.0):
    """right-handed rotation of point v about the block-centre axis by a multiple of 90 degrees"""
    import math
    a = math.radians(deg); co, si = round(math.cos(a)), round(math.sin(a))
    x, y, z = v[0] - c, v[1] - c, v[2] - c
    if axis == 'y': x, z = x * co + z * si, -x * si + z * co
    elif axis == 'x': y, z = y * co - z * si, y * si + z * co
    else: x, y = x * co - y * si, x * si + y * co
    return [x + c, y + c, z + c]


def rotate_elements(elements, ops):
    """bake 90-degree rotations (list of (axis, degrees), applied to the vertices in order) into unrotated cuboids;
    face uvs are kept (fine for small detail parts like Create's crafter arrow / lid)"""
    import copy
    out = []
    for e in elements:
        e = copy.deepcopy(e)
        a, b = e['from'], e['to']
        for ax, deg in ops:
            a, b = _rot(a, ax, deg), _rot(b, ax, deg)
        e['from'] = [round(min(p, q), 4) for p, q in zip(a, b)]
        e['to'] = [round(max(p, q), 4) for p, q in zip(a, b)]
        faces = {}
        for name, f in e['faces'].items():
            n = DIRS[name]
            for ax, deg in ops:
                n = [round(t - 8.0) for t in _rot([n[0] + 8, n[1] + 8, n[2] + 8], ax, deg)]
            faces[[k for k, d in DIRS.items() if list(d) == n][0]] = f
        e['faces'] = faces
        out.append(e)
    return out


def port_multipart(root, real_bs, ours_bs, ours_root):
    """replace our multipart blockstate with Create's (same property names); rotations normalised to 0..270"""
    real = json.load(open(os.path.join(root, 'src/generated/resources/assets/create/blockstates', real_bs + '.json')))['multipart']
    out = []
    for p in real:
        a = dict(p['apply'])
        rel = a['model'].split(':', 1)[1]
        d, _ = convert(root, a['model'], ours_root)
        dst = os.path.join(ours_root, 'models', rel + '.json'); os.makedirs(os.path.dirname(dst), exist_ok=True)
        json.dump(d, open(dst, 'w'), indent=1)
        a['model'] = 'create:' + rel[6:]
        for k in ('x', 'y'):
            if k in a: a[k] = a[k] % 360
        out.append({'when': p['when'], 'apply': a} if 'when' in p else {'apply': a})
    json.dump({'multipart': out}, open(os.path.join(ours_root, 'blockstates', ours_bs + '.json'), 'w'), indent=1)
    print(ours_bs, '<- multipart', real_bs, len(out))
