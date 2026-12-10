#!/usr/bin/env python3
"""Create: Aerodyne Propulsion - the 3x3x5 AIRLINER TURBOFAN: models, textures, blockstates, sounds.

Look: modelled after the public screenshots of AeroEngine (modrinth `aeroengine`, ARR) and real CFM56-class airliner
engines (Sbeev's A320 video as visual reference) - big dark nacelle with a polished inlet lip, ~22-blade fan around a
white swirl spinner, translating thrust-reverser sleeve with cascades, core cowl + exhaust plug. Every element, pixel
and sound here is our own (procedural geometry + PIL + numpy); nothing of AeroEngine's was downloaded or traced.

Engine space: axis along z, exhaust to NORTH (-z), z'=0 at the tail end of the 5-block structure, z'=80 at the inlet.
The controller block is the middle slice (z' 32..48) at the centre of the 3x3 cross-section; parts are split so each
model stays inside the 1.12 element limits (-16..32) and the TESR translates them by OZ[part] px.

Writes only its own files (never the lang file / other Aerodyne assets). Run: python3 tools/aerodyne/gen_airliner.py [--sounds]
"""
import json
import math
import os
import random
import shutil
import subprocess
import sys
import tempfile
import wave

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from geom import box, ring, cyl, spokes, model_json  # noqa: E402
from PIL import Image  # noqa: E402

NS = 'createaerodyne'
ROOT = os.path.normpath(os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', NS))

C = (8, 8, 0)
R_NAC = 23.4          # nacelle apothem (47 px across the 48 px structure)
R_FAN = 19.6          # fan tip radius / inlet inner wall
# part -> z offset (px) the TESR adds; model z = z' - 32 - OZ
OZ = {'al_front': 16, 'al_mid': 0, 'al_tail': -26, 'al_sleeve': 0, 'al_cascade': 0, 'al_blade': 16, 'al_spinner': 16, 'al_glow': -26}


def save_json(obj, *rel):
    p = os.path.join(ROOT, *rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f:
        json.dump(obj, f, indent=1)


class Builder:
    """engine-space shapes -> 1.12 elements of one part (z shifted, optionally scaled about the axis for the item)"""

    def __init__(self, oz, scale=1.0, cz=0.0):
        self.oz, self.s, self.cz, self.e = oz, scale, cz, []

    def z(self, zp):
        return (zp - 32 - self.oz) * self.s + self.cz

    def ring(self, a, t, z0, z1, tex, end=None, inner=None, n=16):
        self.e += ring('z', C, a * self.s, t * self.s, self.z(z0), self.z(z1), tex, n=n, end_tex=end, inner_tex=inner)

    def cyl(self, a, z0, z1, tex, end=None, n=16):
        self.e += cyl('z', C, a * self.s, self.z(z0), self.z(z1), tex, n=n, end_tex=end)

    def box(self, x0, y0, z0, x1, y1, z1, tex, rot=None):
        s = self.s
        f = (8 + (x0 - 8) * s, 8 + (y0 - 8) * s, self.z(z0))
        t = (8 + (x1 - 8) * s, 8 + (y1 - 8) * s, self.z(z1))
        if rot:
            ax, ang, (ox, oy, ozp) = rot
            rot = (ax, ang, (8 + (ox - 8) * s, 8 + (oy - 8) * s, self.z(ozp)))
        self.e.append(box(f, t, tex, rot=rot))


# ------------------------------------------------------------------ geometry
def front(b):
    """inlet lip, fan cowl, fan case interior, fan frame behind the blades"""
    b.ring(R_NAC - 1.2, 2.4, 78.8, 80, 'al_lip', end='al_lip', inner='al_lip')           # rounded leading edge
    b.ring(R_NAC - 0.3, 3.6, 74, 78.8, 'al_lip', end='al_lip', inner='al_lip')            # polished inlet lip
    b.ring(R_NAC, R_NAC - R_FAN, 46, 74, 'al_cowl', end='al_cowl', inner='al_inner')      # fan cowl (doors)
    b.ring(R_NAC + 0.25, 0.6, 57, 58, 'al_seam', end='al_seam')                           # cowl door seam
    b.ring(R_FAN + 0.2, 1.0, 44, 74, 'al_inner', end='al_inner', inner='al_liner')        # acoustic liner
    b.cyl(R_FAN, 56.5, 57.5, 'al_inner', end='al_fanface')                                # dark back wall
    b.ring(10.5, 1.4, 57.5, 61, 'al_core', end='al_core', inner='al_inner')               # booster splitter lip
    b.e += spokes('z', C, 2 * (R_FAN - 0.4) * b.s, 1.1 * b.s, b.z(58), b.z(60), 'al_vane', count=8)   # outlet guide vanes
    # the fan cowl's lower accessory bulge (gearbox fairing, like on the real thing)
    b.box(4, -15.9, 50, 12, -14.4, 70, 'al_cowl')


def mid(b):
    """fixed structure under the reverser sleeve: cascade ring + the pylon fairing root"""
    b.ring(R_NAC - 0.6, 3.0, 40, 46, 'al_cowl', end='al_cowl', inner='al_inner')         # fixed ring ahead of the sleeve
    b.ring(R_NAC - 2.4, 1.2, 22, 40, 'al_inner', end='al_inner')                          # inner duct wall (bypass)
    b.ring(11.6, 1.2, 18, 46, 'al_core', end='al_core')                                   # core cowl (inner)
    b.box(6.5, 30.6, 20, 9.5, 32.0, 46, 'al_pylon')                                       # upper bifurcation / pylon root


def cascade(b):
    b.ring(R_NAC - 1.2, 1.6, 30, 40, 'al_cascade', end='al_inner')                        # cascade vanes (shown when the sleeve slides aft)


def sleeve(b):
    b.ring(R_NAC, 2.4, 24, 40, 'al_sleeve', end='al_sleeve', inner='al_inner')            # translating sleeve
    b.ring(R_NAC - 1.0, 2.0, 20, 24, 'al_sleeve', end='al_sleeve', inner='al_inner')      # fan-nozzle trailing edge


def tail(b):
    b.ring(11.2, 1.6, 6, 18, 'al_core', end='al_core', inner='al_inner')                  # core cowl aft
    b.ring(10.0, 1.4, 2, 6, 'al_hot', end='al_hot', inner='al_inner')                     # core nozzle (heat-tinted)
    b.cyl(9.0, 7.0, 8.0, 'al_inner')                                                      # turbine face
    b.cyl(6.4, -2, 8, 'al_plug')                                                          # exhaust plug
    b.cyl(4.6, -6, -2, 'al_plug', end='al_plug')
    b.cyl(2.4, -9, -6, 'al_plug', end='al_plug', n=8)
    b.box(7, 16.4, 10, 9, 24.6, 18, 'al_pylon')                                           # aft pylon fairing (to the top shell)


def glow(b):
    b.cyl(8.6, 6.5, 7.0, 'al_glow')                                                       # hot turbine glow (full-bright in the TESR)


def spinner(b):
    for (r, z0, z1) in ((7.2, 61, 64), (6.2, 64, 67), (5.0, 67, 69.5), (3.6, 69.5, 71.5), (2.1, 71.5, 73), (0.9, 73, 74)):
        b.cyl(r, z0, z1, 'al_spinner', end='al_spinner', n=16 if r > 2 else 8)


def blade(b):
    """one fan blade pointing up (+y); the TESR draws 22 of them around the axis. Root steep, tip flatter = twist"""
    b.box(6.6, 15.0, 64.0, 9.4, 23.0, 65.6, 'al_blade', rot=('y', 45, (8, 19, 64.8)))
    b.box(6.0, 23.0, 64.4, 10.0, 8 + R_FAN - 0.3, 65.2, 'al_blade', rot=('y', 22.5, (8, 24, 64.8)))


PARTS = {'al_front': front, 'al_mid': mid, 'al_cascade': cascade, 'al_sleeve': sleeve, 'al_tail': tail,
         'al_spinner': spinner, 'al_blade': blade, 'al_glow': glow}


def item_model():
    """the whole engine at 1/3.4 scale inside one block (inventory / hand), fan blades as static spokes"""
    s = 1 / 3.4
    b = Builder(0, s, cz=8 - (40 - 32) * s)
    for fn in (front, mid, cascade, sleeve, tail, spinner):
        fn(b)
    b.e += spokes('z', C, 2 * (R_FAN - 0.6) * s, 2.6 * s, b.z(64), b.z(65.6), 'al_blade', count=8)
    return b.e


def pylon():
    """Engine Pylon (FACING = engine axis, model along z): strut from inside the nacelle top (-1) up into the block
    above (+23: meets a 3 px wing slab centred in that block, hides inside a full block). 3 blocks long, swept ends."""
    e = []
    e.append(box((6, -1, -12), (10, 12, 28), {'*': 'al_pylon', 'up': 'al_pylon'}))                 # lower strut
    e.append(box((5, 12, -14), (11, 18, 30), 'al_pylon'))                                         # upper box
    e.append(box((4, 18, -15), (12, 23, 31), {'*': 'al_pylon', 'up': 'al_mount'}))               # wing attach plate
    e.append(box((6.4, -1, 28), (9.6, 8, 31), 'al_pylon'))                                       # fore fairing steps
    e.append(box((6.8, -1, -15), (9.2, 6, -12), 'al_pylon'))                                      # aft fairing step
    e.append(box((7.2, 4, 10), (8.8, 16.5, 11.2), 'al_seam'))                                     # fuel / bleed line
    e.append(box((4.6, 18.2, 6), (5.0, 22, 10), 'al_seam'))                                       # attach fitting
    e.append(box((11.0, 18.2, 6), (11.4, 22, 10), 'al_seam'))
    return e


# ------------------------------------------------------------------ textures (16x16, our own)
def _img():
    return Image.new('RGBA', (16, 16), (0, 0, 0, 255))


def _shade(c, d):
    return tuple(max(0, min(255, v + d)) for v in c[:3]) + (255,)


def _base(col, seed, amp=5):
    r = random.Random(seed)
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = _shade(col, r.randint(-amp, amp))
    return im, px


def tex_cowl():       # graphite nacelle paint with panel seams + flush rivets (AeroEngine-like dark cowl)
    im, px = _base((58, 61, 66), 1, 3)
    for x in range(16):
        px[x, 0] = _shade((58, 61, 66), 16)
        px[x, 8] = _shade((58, 61, 66), -14)
        px[x, 9] = _shade((58, 61, 66), 8)
    for y in range(16):
        px[0, y] = _shade((58, 61, 66), 10)
    for x in (3, 7, 11, 15):
        px[x, 2] = _shade((58, 61, 66), 22)
        px[x, 13] = _shade((58, 61, 66), 22)
    for y in range(16):                       # soft top-light gradient
        for x in range(16):
            px[x, y] = _shade(px[x, y], int(6 - y * 0.6))
    return im


def tex_sleeve():     # lighter grey reverser sleeve (two-tone nacelle like the gallery engines)
    im, px = _base((128, 133, 139), 2, 3)
    for x in range(16):
        px[x, 0] = _shade((128, 133, 139), 18)
        px[x, 15] = _shade((128, 133, 139), -22)
    for x in range(0, 16, 4):
        px[x, 5] = _shade((128, 133, 139), 20)
    for y in range(16):
        px[15, y] = _shade((128, 133, 139), -14)
    return im


def tex_lip():        # polished aluminium inlet lip
    im, px = _base((190, 195, 201), 3, 4)
    for y in range(16):
        for x in range(16):
            px[x, y] = _shade(px[x, y], int(18 * math.sin((x + y * 0.5) / 3.2)))
    return im


def tex_inner():      # dark duct interior
    im, px = _base((30, 31, 34), 4, 3)
    return im


def tex_liner():      # perforated acoustic liner
    im, px = _base((40, 41, 45), 5, 2)
    for y in range(1, 16, 3):
        for x in range((y // 3) % 2, 16, 3):
            px[x, y] = (22, 22, 25, 255)
    return im


def tex_fanface():    # back wall seen through the blades: dark with the core inlet ring
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = (24 + (x * y) % 3, 25, 28, 255)
    return im


def tex_blade():      # titanium fan blade: bright with a darker leading edge + root
    im, px = _base((176, 181, 188), 6, 4)
    for y in range(16):
        px[0, y] = (120, 124, 130, 255)
        px[1, y] = (150, 154, 160, 255)
        px[15, y] = (205, 209, 214, 255)
    for x in range(16):
        px[x, 15] = (96, 98, 104, 255)
    return im


def tex_vane():
    im, px = _base((84, 87, 93), 7, 3)
    return im


def tex_spinner():    # white spinner with the black swirl (start / ice warning mark)
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            on = (x + y) % 16 in (6, 7, 8, 9)
            c = (24, 24, 26) if on else (236 - y, 236 - y, 232 - y)
            px[x, y] = c + (255,)
    return im


def tex_core():       # core cowl: satin steel
    im, px = _base((112, 110, 106), 8, 4)
    for x in range(16):
        px[x, 4] = _shade((112, 110, 106), -18)
        px[x, 12] = _shade((112, 110, 106), -18)
    return im


def tex_hot():        # heat-tinted core nozzle (bronze to blue)
    im = _img()
    px = im.load()
    r = random.Random(9)
    for y in range(16):
        for x in range(16):
            t = y / 15
            c = (int(150 - 60 * t), int(110 - 40 * t), int(80 + 30 * t))
            px[x, y] = _shade(c, r.randint(-6, 6))
    return im


def tex_plug():
    im, px = _base((78, 72, 66), 10, 5)
    for y in range(16):
        for x in range(16):
            px[x, y] = _shade(px[x, y], int(-y * 1.2))
    return im


def tex_cascade():    # cascade vanes: dark slots between bright slats
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = ((150, 152, 156) if x % 4 == 0 or y % 5 == 0 else (24, 25, 28)) + (255,)
    return im


def tex_pylon():
    im, px = _base((150, 154, 160), 11, 3)
    for y in range(16):
        px[0, y] = _shade((150, 154, 160), 14)
        px[15, y] = _shade((150, 154, 160), -18)
    for x in range(2, 16, 5):
        px[x, 7] = _shade((150, 154, 160), -20)
    return im


def tex_mount():
    im, px = _base((100, 104, 110), 12, 3)
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13), (7, 7)):
        px[x, y] = (200, 204, 210, 255)
        px[x + 1, y + 1] = (50, 52, 56, 255)
    return im


def tex_seam():
    im, px = _base((40, 42, 46), 13, 2)
    return im


def tex_glow():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) / 8
            px[x, y] = (255, int(200 - 120 * d), int(120 - 100 * d), 255)
    return im


TEXTURES = {'al_cowl': tex_cowl, 'al_sleeve': tex_sleeve, 'al_lip': tex_lip, 'al_inner': tex_inner, 'al_liner': tex_liner,
            'al_fanface': tex_fanface, 'al_blade': tex_blade, 'al_vane': tex_vane, 'al_spinner': tex_spinner,
            'al_core': tex_core, 'al_hot': tex_hot, 'al_plug': tex_plug, 'al_cascade': tex_cascade, 'al_pylon': tex_pylon,
            'al_mount': tex_mount, 'al_seam': tex_seam, 'al_glow': tex_glow}


# ------------------------------------------------------------------ sounds (numpy synthesis, our own)
def synth():
    import numpy as np
    sr = 44100
    rng = np.random.default_rng(31)

    def lp(x, fc):     # one-pole-like low pass in the frequency domain (numpy only; circular = loops cleanly)
        f = np.fft.rfftfreq(len(x), 1 / sr)
        return np.fft.irfft(np.fft.rfft(x) / np.sqrt(1 + (f / fc) ** 2), len(x))

    def norm(x, peak=0.85):
        return x / (np.max(np.abs(x)) + 1e-9) * peak

    def loopify(x, fade=0.3):
        n = int(fade * sr)
        out = x[n:].copy()
        out[-n:] = x[-n:] * np.linspace(1, 0, n) + x[:n] * np.linspace(0, 1, n)
        return out

    out = {}
    T = np.arange(int(4.3 * sr)) / sr
    n = len(T)
    # high-bypass turbofan: deep broadband roar + fan "buzz-saw" tone (blade-pass ~ 22 blades) + faint core whine
    roar = lp(rng.standard_normal(n), 380) * 1.4 + lp(rng.standard_normal(n), 1600) * 0.35
    bpf = 2 * np.pi * 410 * T + 0.6 * np.sin(2 * np.pi * 0.7 * T)
    buzz = (np.sin(bpf) * 0.16 + np.sin(2 * bpf) * 0.07 + np.sin(3 * bpf) * 0.03) * (1 + 0.15 * np.sin(2 * np.pi * 2.3 * T))
    whine = np.sin(2 * np.pi * 2650 * T) * 0.035 + np.sin(2 * np.pi * 5300 * T) * 0.012
    out['airliner_loop'] = loopify(norm(roar + buzz + whine))
    # start: starter air whine climbing, light-off rumble at ~45 %, settles at idle
    S = np.arange(int(6.0 * sr)) / sr
    f = 260 + 1900 * (1 - np.exp(-S / 2.0))
    ph = 2 * np.pi * np.cumsum(f) / sr
    lit = np.clip((S - 2.6) * 1.5, 0, 1)
    out['airliner_start'] = norm(np.sin(ph) * 0.22 + np.sin(2 * ph) * 0.06 + lp(rng.standard_normal(len(S)), 300) * (0.25 + 1.1 * lit)
                                 + lp(rng.standard_normal(len(S)), 2500) * 0.12 * lit) * np.clip(S * 3, 0, 1) * np.clip((6.0 - S) * 2, 0, 1)
    # reverser: deep roar with flutter, used on top of the loop while the cascades are open
    R = np.arange(int(3.2 * sr)) / sr
    out['airliner_reverse'] = loopify(norm(lp(rng.standard_normal(len(R)), 220) * 1.6 * (1 + 0.25 * np.sin(2 * np.pi * 9 * R))
                                          + lp(rng.standard_normal(len(R)), 1200) * 0.4))

    sdir = os.path.join(ROOT, 'sounds')
    os.makedirs(sdir, exist_ok=True)
    tmp = tempfile.mkdtemp()
    for name, x in out.items():
        wav = os.path.join(tmp, name + '.wav')
        with wave.open(wav, 'w') as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(sr)
            w.writeframes((np.clip(x, -1, 1) * 32000).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '4',
                        os.path.join(sdir, name + '.ogg')], check=True)
    shutil.rmtree(tmp)


def main():
    tdir = os.path.join(ROOT, 'textures', 'blocks')
    for name, fn in TEXTURES.items():
        fn().save(os.path.join(tdir, name + '.png'))
    for name, fn in PARTS.items():
        b = Builder(OZ[name])
        fn(b)
        save_json(model_json(b.e, {}, ambient=name != 'al_glow'), 'models', 'block', name + '.json')
    save_json(model_json(item_model(), {}, particle='al_cowl'), 'models', 'block', 'airliner_turbofan_item.json')
    save_json(model_json(pylon(), {}, particle='al_pylon'), 'models', 'block', 'engine_pylon.json')
    save_json(model_json([box((0, 0, 0), (16, 16, 16), 'al_cowl')], {}), 'models', 'block', 'nacelle_shell.json')
    save_json({'variants': {'part=' + k: {'model': '%s:%s' % (NS, k)} for k in PARTS}}, 'blockstates', 'airliner_part.json')
    # controller + shells are drawn by the TESR only (empty block model, particle = cowl)
    save_json({'textures': {'particle': NS + ':blocks/al_cowl'}, 'elements': []}, 'models', 'block', 'airliner_empty.json')
    save_json({'variants': {'facing=' + d: {'model': NS + ':airliner_empty'} for d in ('north', 'south', 'east', 'west', 'up', 'down')}},
              'blockstates', 'airliner_turbofan.json')
    save_json({'variants': {'normal': {'model': NS + ':airliner_empty'}}}, 'blockstates', 'nacelle_shell.json')
    save_json({'variants': {'facing=north': {'model': NS + ':engine_pylon'}, 'facing=south': {'model': NS + ':engine_pylon', 'y': 180},
                            'facing=east': {'model': NS + ':engine_pylon', 'y': 90}, 'facing=west': {'model': NS + ':engine_pylon', 'y': 270}}},
              'blockstates', 'engine_pylon.json')
    big = {'gui': {'rotation': [30, 225, 0], 'translation': [0, 0, 0], 'scale': [0.9, 0.9, 0.9]},
           'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.5, 0.5, 0.5]},
           'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.9, 0.9, 0.9]},
           'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.5, 0.5, 0.5]},
           'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [0.6, 0.6, 0.6]},
           'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, 0, 0], 'scale': [0.6, 0.6, 0.6]}}
    save_json({'parent': NS + ':block/airliner_turbofan_item', 'display': big}, 'models', 'item', 'airliner_turbofan.json')
    pyd = dict(big)
    pyd['gui'] = {'rotation': [30, 225, 0], 'translation': [0, -2, 0], 'scale': [0.45, 0.45, 0.45]}
    save_json({'parent': NS + ':block/engine_pylon', 'display': pyd}, 'models', 'item', 'engine_pylon.json')
    # sounds.json: merge our three events in, keep everything else
    sp = os.path.join(ROOT, 'sounds.json')
    sj = json.load(open(sp)) if os.path.exists(sp) else {}
    for k in ('airliner_loop', 'airliner_start', 'airliner_reverse'):
        sj[k] = {'category': 'block', 'sounds': [{'name': NS + ':' + k, 'stream': False}]}
    save_json(sj, 'sounds.json')
    if '--sounds' in sys.argv:
        synth()
    print('airliner assets written to', ROOT)


if __name__ == '__main__':
    main()
