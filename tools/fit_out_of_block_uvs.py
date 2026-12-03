"""Faces of an element that sticks out of the 0..16 block get vanilla's automatic uv, which then reads outside the
sprite (neighbouring atlas textures bleed in, e.g. purple on red chairs). Give those faces an explicit uv, shifted
back into 0..16 (same size, clamped if larger)."""
import json, sys, glob

def fit(a, b):
    lo, hi = min(a, b), max(a, b)
    if hi - lo >= 16: return (0, 16) if a <= b else (16, 0)
    if lo < 0: hi -= lo; lo = 0
    if hi > 16: lo -= hi - 16; hi = 16
    return (lo, hi) if a <= b else (hi, lo)

def auto_uv(f, t, face):
    x0, y0, z0 = f; x1, y1, z1 = t
    u = {'north': (16 - x1, 16 - x0), 'south': (x0, x1), 'west': (z0, z1), 'east': (16 - z1, 16 - z0),
         'up': (x0, x1), 'down': (x0, x1)}[face]
    v = {'up': (z0, z1), 'down': (16 - z1, 16 - z0)}.get(face, (16 - y1, 16 - y0))
    return u, v

def fix_element(e):
    if all(0 <= c <= 16 for c in e['from'] + e['to']): return False
    changed = False
    for face, d in e.get('faces', {}).items():
        if 'uv' in d: continue
        (u0, u1), (v0, v1) = auto_uv(e['from'], e['to'], face)
        (u0, u1), (v0, v1) = fit(u0, u1), fit(v0, v1)
        d['uv'] = [round(u0, 4), round(v0, 4), round(u1, 4), round(v1, 4)]
        changed = True
    return changed

if __name__ == '__main__':
    n = 0
    for p in sys.argv[1:]:
        for fn in glob.glob(p, recursive=True):
            m = json.load(open(fn))
            if any([fix_element(e) for e in m.get('elements', [])]):
                json.dump(m, open(fn, 'w'), indent=2); n += 1
    print('fixed', n)
