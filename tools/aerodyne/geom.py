"""Tiny helpers that build vanilla 1.12 block-model elements (cuboids, one-axis rotation of 0 / +-22.5 / +-45 degrees),
so every model stays loadable by the 1.12 model baker. Round parts are 8- or 16-sided from rotated strips / panels."""
import math

ALLOWED = (0, 22.5, -22.5, 45, -45)
# decal-like textures always map their whole 16x16 onto a face, whatever its size
FULL_UV = {'gauge', 'redstone_port', 'glass_blue', 'glow_blue', 'knob_red', 'spinner', 'vent', 'mount_plate',
           'andesite_casing', 'brass_casing', 'glow_core', 'nozzle_heat', 'tank_side', 'fan_blade'}
DIRS = ('north', 'south', 'west', 'east', 'up', 'down')


def r2(v):
    return round(v * 1000) / 1000


def box(f, t, tex, rot=None, faces=DIRS, uvscale=1.0, name=None):
    f = [r2(min(a, b)) for a, b in zip(f, t)]
    t2 = [r2(max(a, b)) for a, b in zip(f, t)]
    t = t2
    sx, sy, sz = (t[0] - f[0]), (t[1] - f[1]), (t[2] - f[2])
    fd = {}
    texs = tex if isinstance(tex, dict) else {}
    for d in faces:
        tx = texs.get(d, texs.get('*', tex)) if texs else tex
        if tx is None:
            continue
        w, h = {'north': (sx, sy), 'south': (sx, sy), 'west': (sz, sy), 'east': (sz, sy),
                'up': (sx, sz), 'down': (sx, sz)}[d]
        w, h = min(16, max(0.5, w * uvscale)), min(16, max(0.5, h * uvscale))
        if tx in FULL_UV:
            w, h = 16, 16
        fd[d] = {'uv': [0, 0, r2(w), r2(h)], 'texture': '#' + tx}
    e = {'from': f, 'to': t, 'faces': fd}
    if rot:
        axis, angle, origin = rot
        if angle:
            assert angle in ALLOWED, angle
            e['rotation'] = {'angle': angle, 'axis': axis, 'origin': [r2(o) for o in origin]}
    if name:
        e['name'] = name
    return e


AX = {'x': 0, 'y': 1, 'z': 2}


def _plane(axis):
    """the two in-plane axes (u, v) for a cylinder along `axis`"""
    return {'x': (1, 2), 'y': (0, 2), 'z': (0, 1)}[axis]


# 16 directions from 4 base panels x 4 allowed rotations
_RING16 = [(b, r) for b in (0, 90, 180, 270) for r in (0, 22.5, -22.5, 45)]
_RING8 = [(b, r) for b in (0, 90, 180, 270) for r in (0, 45)]


def _dedupe(lst):
    seen, out = set(), []
    for b, r in lst:
        k = (b + r) % 360
        if k in seen:
            continue
        seen.add(k)
        out.append((b, r))
    return out


def _sign_axis_rot(axis):
    # direction of the in-plane angle for a right-hand rotation about `axis`: about z, u=x v=y -> +; about x, u=y v=z -> +;
    # about y, u=x v=z -> rotation from z toward x, i.e. negative in (x,z)
    return -1 if axis == 'y' else 1


def ring(axis, c, a, t, l0, l1, tex, n=16, width_scale=1.06, end_tex=None, inner_tex=None):
    """hollow ring: n panels, apothem a (outer face), radial thickness t, along axis from l0 to l1"""
    ui, vi = _plane(axis)
    ai = AX[axis]
    half = a * math.tan(math.pi / n) * width_scale
    out = []
    lst = _dedupe(_RING16 if n == 16 else _RING8)
    for base, rot in lst:
        lo = [0, 0, 0]
        hi = [0, 0, 0]
        lo[ai], hi[ai] = l0, l1
        if base in (0, 180):          # panel on +u / -u side: thin along u
            s = 1 if base == 0 else -1
            lo[ui], hi[ui] = c[ui] + s * (a - t), c[ui] + s * a
            lo[vi], hi[vi] = c[vi] - half, c[vi] + half
        else:
            s = 1 if base == 90 else -1
            lo[vi], hi[vi] = c[vi] + s * (a - t), c[vi] + s * a
            lo[ui], hi[ui] = c[ui] - half, c[ui] + half
        faces = {'*': tex}
        if end_tex:
            for d in _end_faces(axis):
                faces[d] = end_tex
        if inner_tex:
            faces[_inner_face(axis, base)] = inner_tex
        out.append(box(lo, hi, faces, rot=(axis, rot * _sign_axis_rot(axis), c)))
    return out


def _end_faces(axis):
    return {'x': ('west', 'east'), 'y': ('up', 'down'), 'z': ('north', 'south')}[axis]


def _inner_face(axis, base):
    ui, vi = _plane(axis)
    names = {0: ('west', 'east'), 1: ('down', 'up'), 2: ('north', 'south')}
    if base == 0:
        return names[ui][0]
    if base == 180:
        return names[ui][1]
    if base == 90:
        return names[vi][0]
    return names[vi][1]


def cyl(axis, c, a, l0, l1, tex, n=16, end_tex=None):
    """solid prism: n/2 strips through the centre + filler squares"""
    ui, vi = _plane(axis)
    ai = AX[axis]
    half = a * math.tan(math.pi / n) * 1.04
    out = []
    rots = [0, 22.5, -22.5, 45] if n == 16 else [0, 45]
    faces = {'*': tex}
    if end_tex:
        for d in _end_faces(axis):
            faces[d] = end_tex
    for base in (0, 90):
        for r in rots:
            if base == 90 and r == 45:
                continue
            if n == 8 and base == 90 and r != 0:
                continue
            lo, hi = [0, 0, 0], [0, 0, 0]
            lo[ai], hi[ai] = l0, l1
            if base == 0:
                lo[ui], hi[ui] = c[ui] - a, c[ui] + a
                lo[vi], hi[vi] = c[vi] - half, c[vi] + half
            else:
                lo[vi], hi[vi] = c[vi] - a, c[vi] + a
                lo[ui], hi[ui] = c[ui] - half, c[ui] + half
            out.append(box(lo, hi, faces, rot=(axis, r * _sign_axis_rot(axis), c)))
    s = a * 0.70
    for r in ((22.5, -22.5) if n == 8 else (0, 45)):
        lo, hi = [0, 0, 0], [0, 0, 0]
        lo[ai], hi[ai] = l0 + 0.01, l1 - 0.01
        lo[ui], hi[ui] = c[ui] - s, c[ui] + s
        lo[vi], hi[vi] = c[vi] - s, c[vi] + s
        out.append(box(lo, hi, faces, rot=(axis, r * _sign_axis_rot(axis), c)))
    return out


def spokes(axis, c, length, width, l0, l1, tex, count=8):
    """`count` bars through the centre (count=8 -> 16 blade tips), e.g. fan blades / stator vanes"""
    ui, vi = _plane(axis)
    ai = AX[axis]
    combos = [(0, 0), (0, 22.5), (0, 45), (0, -22.5), (90, 0), (90, 22.5), (90, -22.5), (0, -45)]
    if count == 4:
        combos = [(0, 0), (90, 0), (0, 45), (0, -45)]
    elif count == 2:
        combos = [(0, 0), (90, 0)]
    out = []
    for base, r in combos[:count]:
        lo, hi = [0, 0, 0], [0, 0, 0]
        lo[ai], hi[ai] = l0, l1
        if base == 0:
            lo[ui], hi[ui] = c[ui] - length / 2, c[ui] + length / 2
            lo[vi], hi[vi] = c[vi] - width / 2, c[vi] + width / 2
        else:
            lo[vi], hi[vi] = c[vi] - length / 2, c[vi] + length / 2
            lo[ui], hi[ui] = c[ui] - width / 2, c[ui] + width / 2
        out.append(box(lo, hi, tex, rot=(axis, r * _sign_axis_rot(axis), c)))
    return out


def model_json(elements, textures, ns='createaerodyne', particle=None, ambient=True):
    used = sorted({f['texture'][1:] for e in elements for f in e['faces'].values()})
    tx = {k: '%s:blocks/%s' % (ns, textures.get(k, k)) for k in used}
    tx['particle'] = tx.get(particle or used[0], '%s:blocks/%s' % (ns, particle or used[0]))
    out = {'parent': 'block/block', 'textures': tx, 'elements': elements}
    if not ambient:
        out['ambientocclusion'] = False
    return out
