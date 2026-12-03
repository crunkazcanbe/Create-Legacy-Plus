"""Small software renderer for vanilla block-model JSON (cuboids + one-axis element rotation), orthographic, z-buffer,
nearest texel sampling, Minecraft-like directional shading, emissive 'glow*' textures, translucent second pass.
Used for concept sheets without touching the (shared) Blockbench window."""
import math

import numpy as np
from PIL import Image


def rotm(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == 'x':
        return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
    if axis == 'y':
        return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


# face -> (corner picker, normal); corners ordered TL, TR, BR, BL in texture space
def _face_corners(f, t, d):
    x0, y0, z0 = f
    x1, y1, z1 = t
    if d == 'north':
        return [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)], (0, 0, -1)
    if d == 'south':
        return [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)], (0, 0, 1)
    if d == 'west':
        return [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)], (-1, 0, 0)
    if d == 'east':
        return [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)], (1, 0, 0)
    if d == 'up':
        return [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], (0, 1, 0)
    return [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)], (0, -1, 0)


def faces_of(elements, textures, xform=None, offset=(0, 0, 0)):
    """-> list of (pts[4,3] world, normal[3], texname, uv[4]) after element rotation, part xform, offset"""
    out = []
    for e in elements:
        R = np.eye(3)
        org = np.zeros(3)
        if 'rotation' in e:
            r = e['rotation']
            R = rotm(r['axis'], r['angle'])
            org = np.array(r['origin'], float)
        for d, fd in e['faces'].items():
            pts, n = _face_corners(e['from'], e['to'], d)
            P = (np.array(pts, float) - org) @ R.T + org
            N = R @ np.array(n, float)
            if xform is not None:
                M, piv = xform
                P = (P - piv) @ M.T + piv
                N = M @ N
            P = P + np.array(offset, float)
            out.append((P, N, fd['texture'][1:], fd['uv']))
    return out


LIGHT = np.array([0.35, 1.0, 0.55])
LIGHT = LIGHT / np.linalg.norm(LIGHT)


def render(faces, texmap, yaw=35, pitch=28, size=640, ss=2, bg=None, margin=0.08, scale=None, center=None):
    W = size * ss
    V = rotm('x', pitch) @ rotm('y', yaw)
    allp = np.concatenate([f[0] for f in faces]) @ V.T
    if center is None:
        lo, hi = allp.min(0), allp.max(0)
        center = (lo + hi) / 2
        ext = max(hi[0] - lo[0], hi[1] - lo[1])
    else:
        center = np.array(center) @ V.T
        ext = None
    if scale is None:
        scale = W * (1 - 2 * margin) / ext
    else:
        scale *= ss
    color = np.zeros((W, W, 3), float)
    if bg is not None:
        color[:] = np.array(bg.resize((W, W)).convert('RGB'), float) / 255
    zbuf = np.full((W, W), -1e9)
    trans = []
    for P, N, tex, uv in faces:
        img = texmap[tex]
        Pv = P @ V.T
        sx = (Pv[:, 0] - center[0]) * scale + W / 2
        sy = W / 2 - (Pv[:, 1] - center[1]) * scale
        sz = Pv[:, 2]
        n = N / (np.linalg.norm(N) + 1e-9)
        glow = tex.startswith('glow') or tex.startswith('plume')
        shade = 1.0 if glow else 0.52 + 0.40 * max(0.0, float(n @ LIGHT)) + 0.08 * n[1]
        u0, v0, u1, v1 = uv
        tuv = np.array([[u0, v0], [u1, v0], [u1, v1], [u0, v1]], float)
        item = (sx, sy, sz, img, tuv, shade, glow)
        if tex in ('glass_blue', 'plume', 'plume_blue'):
            trans.append((float(sz.mean()), item))
        else:
            _raster(color, zbuf, item, W, blend=False)
    for _, item in sorted(trans, key=lambda t: t[0]):
        _raster(color, zbuf, item, W, blend=True)
    im = Image.fromarray((np.clip(color, 0, 1) * 255).astype(np.uint8))
    return im.resize((size, size), Image.LANCZOS)


def _raster(color, zbuf, item, W, blend):
    sx, sy, sz, img, tuv, shade, glow = item
    for tri in ((0, 1, 2), (0, 2, 3)):
        xs, ys, zs = sx[list(tri)], sy[list(tri)], sz[list(tri)]
        uvs = tuv[list(tri)]
        x0, x1 = int(max(0, math.floor(xs.min()))), int(min(W - 1, math.ceil(xs.max())))
        y0, y1 = int(max(0, math.floor(ys.min()))), int(min(W - 1, math.ceil(ys.max())))
        if x1 < x0 or y1 < y0:
            continue
        den = (ys[1] - ys[2]) * (xs[0] - xs[2]) + (xs[2] - xs[1]) * (ys[0] - ys[2])
        if abs(den) < 1e-9:
            continue
        gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        w0 = ((ys[1] - ys[2]) * (gx - xs[2]) + (xs[2] - xs[1]) * (gy - ys[2])) / den
        w1 = ((ys[2] - ys[0]) * (gx - xs[2]) + (xs[0] - xs[2]) * (gy - ys[2])) / den
        w2 = 1 - w0 - w1
        m = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
        if not m.any():
            continue
        z = w0 * zs[0] + w1 * zs[1] + w2 * zs[2]
        zb = zbuf[y0:y1 + 1, x0:x1 + 1]
        m &= z > zb + 1e-4
        if not m.any():
            continue
        u = w0 * uvs[0, 0] + w1 * uvs[1, 0] + w2 * uvs[2, 0]
        v = w0 * uvs[0, 1] + w1 * uvs[1, 1] + w2 * uvs[2, 1]
        tx = np.clip((u / 16 * img.shape[1]).astype(int), 0, img.shape[1] - 1)
        ty = np.clip((v / 16 * img.shape[0]).astype(int), 0, img.shape[0] - 1)
        texel = img[ty, tx]
        a = texel[..., 3]
        rgb = texel[..., :3] * shade
        cb = color[y0:y1 + 1, x0:x1 + 1]
        if blend:
            mm = m & (a > 0.02)
            aa = a[..., None]
            if glow:
                cb[mm] = np.clip(cb[mm] + rgb[mm] * aa[mm] * 0.16, 0, 1)        # additive glow (many layers overlap)
            else:
                cb[mm] = cb[mm] * (1 - aa[mm]) + rgb[mm] * aa[mm]
        else:
            mm = m & (a > 0.5)
            cb[mm] = rgb[mm]
            zb[mm] = z[mm]
