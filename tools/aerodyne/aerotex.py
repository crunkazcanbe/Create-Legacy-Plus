"""Create: Aerodyne Propulsion - our own 16x16 textures, drawn procedurally with PIL in Create Legacy+'s palette.
Nothing traced or copied from any other mod. Palettes match tools/gen_aeronautics.py (andesite / brass / iron)."""
import math
import random

from PIL import Image

ANDESITE = [(70, 74, 72), (104, 108, 104), (130, 135, 132), (154, 164, 157), (176, 186, 178)]
BRASS = [(114, 71, 49), (158, 105, 71), (206, 160, 90), (247, 203, 108), (255, 235, 140)]
COPPER = [(92, 44, 30), (142, 70, 46), (190, 102, 66), (226, 138, 92), (246, 182, 134)]
IRON = [(46, 48, 52), (72, 76, 82), (104, 108, 114), (140, 144, 150), (186, 190, 196)]
SOOT = [(22, 20, 22), (36, 33, 34), (52, 48, 48), (70, 64, 62), (92, 84, 80)]
CREAM = [(150, 144, 130), (190, 184, 168), (218, 212, 196), (236, 232, 220), (250, 248, 240)]
GLOW = [(120, 40, 10), (214, 96, 20), (250, 160, 40), (255, 222, 110), (255, 250, 210)]
ARC = [(20, 40, 90), (40, 110, 200), (80, 190, 250), (170, 240, 255), (240, 255, 255)]


def _img():
    return Image.new('RGBA', (16, 16), (0, 0, 0, 0))


def _lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(len(a)))


def _noise(pal, seed, lo=1, hi=3):
    r = random.Random(seed)
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = pal[r.randint(lo, hi)] + (255,)
    return im


def _soften(im, pal, seed, base=2):
    """mostly the base colour with sparse speckle - Create textures are calm, not noisy"""
    r = random.Random(seed)
    px = im.load()
    for y in range(16):
        for x in range(16):
            v = r.random()
            px[x, y] = (pal[base - 1] if v < 0.06 else pal[base + 1] if v > 0.95 else pal[base]) + (255,)
    return im


def _frame(px, pal, dark=0, light=3):
    for i in range(16):
        px[i, 0] = pal[light] + (255,)
        px[0, i] = pal[light] + (255,)
        px[i, 15] = pal[dark] + (255,)
        px[15, i] = pal[dark] + (255,)


def _rivet(px, x, y, pal):
    px[x, y] = pal[4] + (255,)
    px[x + 1, y] = pal[2] + (255,)
    px[x, y + 1] = pal[2] + (255,)
    px[x + 1, y + 1] = pal[0] + (255,)


def brass_casing():
    im = _soften(_img(), BRASS, 11)
    px = im.load()
    _frame(px, BRASS, 0, 4)
    for i in range(1, 15):
        px[i, 1] = BRASS[3] + (255,)
        px[i, 14] = BRASS[1] + (255,)
    for (x, y) in ((2, 2), (12, 2), (2, 12), (12, 12)):
        _rivet(px, x, y, BRASS)
    for x in range(4, 12):
        px[x, 7] = BRASS[1] + (255,)
        px[x, 8] = BRASS[3] + (255,)
    return im


def brass_plain():
    im = _soften(_img(), BRASS, 12)
    px = im.load()
    for y in range(16):          # soft vertical sheen band
        px[5, y] = BRASS[3] + (255,)
        px[6, y] = BRASS[4] + (255,) if y % 5 else BRASS[3] + (255,)
    return im


def copper_plate():
    im = _soften(_img(), COPPER, 21)
    px = im.load()
    for x in range(16):
        px[x, 0] = COPPER[3] + (255,)
        px[x, 7] = COPPER[1] + (255,)
        px[x, 8] = COPPER[3] + (255,)
        px[x, 15] = COPPER[0] + (255,)
    for x in (1, 6, 11):
        px[x, 3] = COPPER[4] + (255,)
        px[x, 12] = COPPER[4] + (255,)
    for y in range(16):          # verdigris-free sheen streak
        if y not in (0, 7, 8, 15):
            px[(y + 3) % 16, y] = COPPER[3] + (255,)
    return im


def copper_band():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            c = COPPER[1] if y in (0, 15) else COPPER[3] if y in (1, 2) else COPPER[2]
            px[x, y] = c + (255,)
    for x in range(1, 16, 4):
        _rivet(px, x, 6, BRASS)
    return im


def andesite_casing():
    im = _soften(_img(), ANDESITE, 31)
    px = im.load()
    _frame(px, ANDESITE, 0, 4)
    for i in range(1, 15):
        px[i, 1] = ANDESITE[3] + (255,)
        px[1, i] = ANDESITE[3] + (255,)
        px[i, 14] = ANDESITE[1] + (255,)
        px[14, i] = ANDESITE[1] + (255,)
    r = random.Random(32)
    for y in range(3, 13):        # recessed dark iron panel
        for x in range(3, 13):
            px[x, y] = IRON[1 + (r.random() > 0.8)] + (255,)
    for i in range(3, 13):
        px[i, 3] = IRON[0] + (255,)
        px[3, i] = IRON[0] + (255,)
    for (x, y) in ((5, 5), (9, 5), (5, 9), (9, 9)):
        px[x, y] = BRASS[3] + (255,)
    return im


def steel_dark():
    im = _soften(_img(), IRON, 41, base=1)
    px = im.load()
    for x in range(16):
        px[x, 0] = IRON[2] + (255,)
        px[x, 15] = IRON[0] + (255,)
    return im


def nozzle_heat():
    """heat tint: brass-gold at the throat end (v=0) -> straw -> bronze -> purple -> blue at the lip (v=15)"""
    stops = [(222, 186, 110), (196, 140, 76), (156, 92, 70), (112, 70, 118), (66, 82, 150), (58, 70, 112)]
    r = random.Random(51)
    im = _img()
    px = im.load()
    for y in range(16):
        t = y / 15 * (len(stops) - 1)
        i = min(int(t), len(stops) - 2)
        c = _lerp(stops[i], stops[i + 1], t - i)
        for x in range(16):
            k = 0.92 + r.random() * 0.12 if x % 4 else 0.78     # petal seams every 4 px
            px[x, y] = tuple(min(255, int(ch * k)) for ch in c) + (255,)
    return im


def nozzle_inner():
    im = _noise(SOOT, 61, 0, 2)
    px = im.load()
    r = random.Random(62)
    for _ in range(7):
        x, y = r.randrange(16), r.randrange(16)
        px[x, y] = GLOW[r.randint(0, 1)] + (255,)
    return im


def fan_blade():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            c = IRON[4] if x in (0, 1) else IRON[3] if x < 9 else IRON[2]
            if y in (0, 15):
                c = IRON[1]
            px[x, y] = c + (255,)
    return im


def spinner():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            a = math.atan2(y - 7.5, x - 7.5)
            k = (d * 0.9 + a * 2.6) % 3          # spiral stripe so the spin reads
            px[x, y] = (BRASS[3] if k < 1 else BRASS[2] if k < 2 else BRASS[1]) + (255,)
    return im


def glow_core():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            d = min(1.0, math.hypot(x - 7.5, y - 7.5) / 10.6)
            px[x, y] = _lerp(GLOW[4], GLOW[1], d) + (255,)
    return im


def glow_blue():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            d = min(1.0, abs(y - 7.5) / 8)
            px[x, y] = _lerp(ARC[4], ARC[1], d) + (255,)
    return im


def glass_blue():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            edge = x in (0, 15) or y in (0, 15)
            px[x, y] = (200, 236, 255, 230) if edge else (150, 210, 250, 110)
    for i in range(3, 8):
        px[i, 10 - i] = (255, 255, 255, 200)
    return im


def gauge():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d > 7.6:
                c = BRASS[1] + (255,)
            elif d > 6.4:
                c = BRASS[3] + (255,)
            else:
                c = (238, 232, 214, 255)
            px[x, y] = c
    for a in range(0, 360, 30):          # tick marks
        x = 7.5 + math.cos(math.radians(a)) * 5.4
        y = 7.5 + math.sin(math.radians(a)) * 5.4
        px[int(x), int(y)] = (60, 56, 50, 255)
    for i in range(6):                   # needle toward upper right (+ red zone)
        px[8 + i // 2, 7 - i // 2] = (200, 30, 26, 255)
    for x in range(11, 14):
        px[x, 9] = (200, 40, 30, 255)
    px[7, 8] = px[8, 8] = (40, 40, 40, 255)
    return im


def redstone_port():
    im = _soften(_img(), IRON, 71, base=1)
    px = im.load()
    for y in range(4, 12):
        for x in range(4, 12):
            px[x, y] = (150, 20, 16, 255) if x in (4, 11) or y in (4, 11) else (230, 50, 30, 255)
    px[7, 7] = px[8, 8] = (255, 160, 140, 255)
    return im


def booster_paint():
    im = _soften(_img(), CREAM, 81)
    px = im.load()
    for y in range(16):
        for x in range(8):
            if y < 3:
                px[x, y] = (40, 40, 46, 255)   # black roll-pattern block
    for x in range(16):
        px[x, 15] = CREAM[0] + (255,)
    for x in range(2, 16, 5):
        px[x, 13] = IRON[3] + (255,)
    return im


def vent():
    im = _soften(_img(), IRON, 91, base=2)
    px = im.load()
    for y in range(2, 14, 3):
        for x in range(2, 14):
            px[x, y] = IRON[0] + (255,)
            px[x, y + 1] = IRON[1] + (255,)
    _frame(px, IRON, 0, 3)
    return im


def pipe():
    im = _img()
    px = im.load()
    shade = [COPPER[1], COPPER[2], COPPER[3], COPPER[4], COPPER[3], COPPER[2], COPPER[2], COPPER[1]]
    for y in range(16):
        for x in range(16):
            px[x, y] = shade[(x * 8) // 16] + (255,)
    for x in range(16):
        px[x, 0] = px[x, 15] = BRASS[2] + (255,)
    return im


def tank_side():
    im = copper_plate()
    px = im.load()
    for y in range(16):                  # sight glass column with fuel level
        for x in (7, 8):
            px[x, y] = (232, 170, 60, 255) if y > 5 else (150, 205, 235, 255)
        px[6, y] = BRASS[1] + (255,)
        px[9, y] = BRASS[3] + (255,)
    return im


def rubber():
    return _soften(_img(), SOOT, 101, base=2)


def plume():
    """preview / TESR plume: hot white core -> orange -> transparent along v"""
    im = _img()
    px = im.load()
    for y in range(16):
        t = y / 15
        c = _lerp(GLOW[4], GLOW[1], t)
        for x in range(16):
            edge = abs(x - 7.5) / 8
            a = int(235 * (1 - t) ** 1.2 * (1 - edge * 0.6))
            px[x, y] = c + (max(0, a),)
    return im


def plume_blue():
    im = plume()
    px = im.load()
    for y in range(16):
        t = y / 15
        c = _lerp(ARC[4], ARC[1], t)
        for x in range(16):
            px[x, y] = c + (px[x, y][3],)
    return im


def mount_plate():
    im = andesite_casing()
    px = im.load()
    for x in range(3, 13):
        px[x, 7] = BRASS[2] + (255,)
        px[x, 8] = BRASS[1] + (255,)
    return im


def knob_red():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = ((236, 70, 52) if y < 5 else (196, 40, 30) if y < 12 else (130, 22, 18)) + (255,)
    px[3, 2] = px[4, 2] = (255, 190, 170, 255)
    return im


def frost_glass():
    im = _img()
    px = im.load()
    r = random.Random(111)
    for y in range(16):
        for x in range(16):
            v = r.random()
            px[x, y] = (226, 242, 255, 255) if v > 0.85 else (176, 214, 240, 255) if v > 0.3 else (150, 196, 230, 255)
    for x in range(16):
        px[x, 0] = px[x, 15] = (120, 160, 196, 255)
    return im


def glow_lox():
    im = _img()
    px = im.load()
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) / 8
            px[x, y] = _lerp((230, 250, 255), (90, 170, 235), d) + (255,)
    return im


def fluid_frame(color, seed, flow=False):
    """16x(16*n) animated fluid strip in one colour"""
    n = 16 if flow else 8
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16 * n), (0, 0, 0, 0))
    px = im.load()
    for f in range(n):
        for y in range(16):
            for x in range(16):
                w = math.sin((x + f * (2 if flow else 1)) * 0.6 + y * 0.35) * 0.08 + r.random() * 0.05
                px[x, f * 16 + y] = tuple(max(0, min(255, int(c * (0.92 + w)))) for c in color) + (230,)
    return im


def item_icon(kind):
    """32x32? no - 16x16 item sprites in the same palette"""
    im = _img()
    px = im.load()
    if kind == 'turbine_blade':
        for i in range(12):
            for w in range(3):
                x, y = 2 + i, 13 - i + w - 1
                if 0 <= y < 16:
                    px[x, y] = (IRON[4] if w == 0 else IRON[3] if w == 1 else IRON[2]) + (255,)
        for x in range(1, 5):
            for y in range(11, 15):
                px[x, y] = BRASS[2 if (x + y) % 2 else 3] + (255,)
        px[1, 14] = BRASS[0] + (255,)
    elif kind == 'thrust_chamber':
        for y in range(1, 15):
            half = 3 if y < 9 else 3 + (y - 8)
            half = min(half, 7)
            for x in range(8 - half, 8 + half):
                edge = x in (8 - half, 8 + half - 1)
                c = COPPER[1] if edge else COPPER[3] if x < 8 else COPPER[2]
                if y >= 9:
                    c = _lerp((222, 186, 110), (70, 82, 150), (y - 9) / 6) if not edge else (60, 50, 70)
                px[x, y] = c + (255,)
        for x in range(4, 12):
            px[x, 1] = BRASS[3] + (255,)
            px[x, 4] = BRASS[1] + (255,)
        for x in range(6, 10):
            px[x, 14] = GLOW[2] + (255,)
    elif kind == 'solid_propellant_grain':
        for y in range(3, 14):
            for x in range(4, 12):
                d = abs(x - 7.5)
                c = (196, 120, 70) if d < 2 else (150, 84, 52) if d < 3.5 else (110, 60, 40)
                if y in (3, 13):
                    c = (90, 50, 34)
                px[x, y] = c + (255,)
        for y in range(4, 13):
            px[7, y] = px[8, y] = (40, 24, 20, 255)
        px[5, 6] = px[10, 9] = (255, 210, 120, 255)
    return im


def soft(kind):
    """32x32 soft particle sprites (white, alpha falloff) - tinted in code"""
    im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    px = im.load()
    r = random.Random({'smoke': 1, 'flame': 2, 'spark': 3}[kind])
    for y in range(32):
        for x in range(32):
            d = math.hypot(x - 15.5, y - 15.5) / 15.5
            if kind == 'smoke':
                n = 0.85 + r.random() * 0.3
                a = max(0.0, 1 - d) ** 1.6 * n
                c = int(235 + r.random() * 20)
                px[x, y] = (c, c, c, int(min(1, a) * 255))
            elif kind == 'flame':
                a = max(0.0, 1 - d) ** 1.2
                core = max(0.0, 1 - d * 1.8)
                px[x, y] = (255, int(200 + 55 * core), int(140 + 115 * core), int(a * 255))
            else:
                a = max(0.0, 1 - d * 1.6) ** 2
                px[x, y] = (255, 255, 255, int(a * 255))
    return im


ALL = {
    'brass_casing': brass_casing, 'brass_plain': brass_plain, 'copper_plate': copper_plate,
    'copper_band': copper_band, 'andesite_casing': andesite_casing, 'steel_dark': steel_dark,
    'nozzle_heat': nozzle_heat, 'nozzle_inner': nozzle_inner, 'fan_blade': fan_blade, 'spinner': spinner,
    'glow_core': glow_core, 'glow_blue': glow_blue, 'glass_blue': glass_blue, 'gauge': gauge,
    'redstone_port': redstone_port, 'booster_paint': booster_paint, 'vent': vent, 'pipe': pipe,
    'tank_side': tank_side, 'rubber': rubber, 'plume': plume, 'plume_blue': plume_blue, 'mount_plate': mount_plate, 'knob_red': knob_red, 'frost_glass': frost_glass, 'glow_lox': glow_lox,
}
