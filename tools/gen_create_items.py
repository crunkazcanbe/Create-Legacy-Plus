#!/usr/bin/env python3
"""Item textures for Create Legacy+ drawn from scratch (Create's textures are All Rights Reserved), in the palette of
the port's existing items (andesite_alloy.png, ingot_brass.png). Append new gen_* functions at the end.
Writes src/main/resources/assets/create/textures/item/<name>.png"""
import os, sys
from PIL import Image

OUT = os.path.join(sys.argv[1] if len(sys.argv) > 1 else '.', 'src/main/resources/assets/create/textures/item')
os.makedirs(OUT, exist_ok=True)

# palettes sampled from our own andesite_alloy.png / ingot_brass.png
ANDESITE = [(44, 54, 53, 255), (74, 85, 81, 255), (94, 105, 99, 255), (169, 175, 161, 255), (201, 202, 186, 255)]
BRASS = [(127, 73, 51, 255), (173, 98, 69, 255), (204, 118, 81, 255), (251, 204, 104, 255), (255, 235, 148, 255)]
WOOL = [(150, 140, 128, 255), (196, 188, 174, 255), (226, 220, 206, 255), (246, 242, 232, 255)]
WOOL_LIGHT = [(168, 162, 150, 255), (212, 208, 196, 255), (236, 234, 226, 255), (252, 252, 248, 255)]


def rod(img, y, metal):
    """a horizontal metal rod with knobbed ends, rows y..y+2"""
    dark, mid, base, hi, top = metal
    for x in range(1, 15):
        img.putpixel((x, y), hi if x % 5 else top)
        img.putpixel((x, y + 1), base)
        img.putpixel((x, y + 2), dark)
    for x in (0, 15):
        img.putpixel((x, y), mid); img.putpixel((x, y + 1), base); img.putpixel((x, y + 2), dark)


def mesh(img, y0, y1, wool):
    """woven cloth: a crosshatch weave that sags a pixel in the middle"""
    shadow, low, base, hi = wool
    for x in range(2, 14):
        sag = 1 if 5 <= x <= 10 else 0
        for y in range(y0, y1 + 1 + sag):
            weave = (x + y) % 4 == 0 or (x - y) % 4 == 0
            c = hi if (x * 3 + y) % 7 == 0 else base
            if weave: c = low
            if x in (2, 13) or y == y1 + sag: c = shadow
            img.putpixel((x, y), c)


def gen_filter(name, metal, wool):
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    mesh(img, 4, 11, wool)
    rod(img, 1, metal)
    rod(img, 12, metal)
    img.save(os.path.join(OUT, name + '.png'))


gen_filter('filter', ANDESITE, WOOL)
gen_filter('attribute_filter', BRASS, WOOL_LIGHT)
print('wrote filter.png, attribute_filter.png to', OUT)


# ---------------------------------------------------------------- 12-02: Create 6 compat crushed ores (modded metals)
CRUSHED_METALS = {   # name -> (dark, mid, base, hi, top) of the metal flecks
    'aluminum': [(96, 108, 124, 255), (140, 152, 168, 255), (180, 192, 206, 255), (214, 224, 234, 255), (244, 248, 252, 255)],
    'lead': [(40, 40, 64, 255), (62, 62, 96, 255), (86, 86, 128, 255), (118, 118, 164, 255), (156, 156, 200, 255)],
    'nickel': [(112, 104, 68, 255), (156, 148, 100, 255), (196, 188, 136, 255), (226, 220, 170, 255), (246, 242, 206, 255)],
    'osmium': [(58, 84, 104, 255), (88, 120, 142, 255), (124, 158, 180, 255), (166, 196, 214, 255), (210, 230, 240, 255)],
    'platinum': [(78, 118, 128, 255), (118, 168, 178, 255), (160, 212, 220, 255), (204, 240, 244, 255), (240, 255, 255, 255)],
    'quicksilver': [(92, 20, 26, 255), (146, 34, 40, 255), (196, 58, 62, 255), (228, 108, 104, 255), (250, 170, 160, 255)],
    'silver': [(110, 118, 128, 255), (156, 164, 174, 255), (196, 204, 212, 255), (226, 232, 238, 255), (252, 252, 255, 255)],
    'tin': [(92, 104, 112, 255), (132, 146, 154, 255), (170, 184, 192, 255), (206, 218, 224, 255), (236, 244, 248, 255)],
    'uranium': [(38, 78, 28, 255), (62, 120, 44, 255), (92, 164, 62, 255), (138, 206, 92, 255), (190, 240, 140, 255)],
}
ROCK = [(40, 40, 44, 255), (66, 66, 70, 255), (92, 92, 96, 255), (122, 122, 124, 255), (150, 150, 150, 255)]


def gen_crushed(name, metal, seed):
    """a little pile of 5 broken metal-rich chunks (shaded top-left lit) with grey rock specks, like the other crushed ores"""
    import random
    from PIL import ImageDraw
    r = random.Random(seed)
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    chunks = [(4, 10, 3.4), (11, 10, 3.4), (7, 7, 3.6), (8, 12, 2.6), (12, 6.5, 2.2)]
    for cx, cy, rad in chunks:
        pts = []
        import math
        for i in range(7):
            a = i / 7 * 2 * math.pi + r.uniform(-0.3, 0.3)
            k = rad * r.uniform(0.75, 1.1)
            pts.append((cx + math.cos(a) * k, cy + math.sin(a) * k))
        d.polygon(pts, fill=metal[2], outline=metal[0])
        for y in range(16):
            for x in range(16):
                p = img.getpixel((x, y))
                if p[3] == 0 or p == metal[0]:
                    continue
                dx, dy = x - cx, y - cy
                if dx * dx + dy * dy > rad * rad * 1.3:
                    continue
                lit = -(dx + dy) / (rad * 1.4)
                c = metal[4] if lit > 0.6 else metal[3] if lit > 0.25 else metal[1] if lit < -0.45 else metal[2]
                if r.random() < 0.16:                      # bits of rock still stuck to it
                    c = ROCK[3] if lit > 0 else ROCK[1]
                img.putpixel((x, y), c)
    img.save(os.path.join(OUT, 'crushed_%s.png' % name))


for i, (n, pal) in enumerate(sorted(CRUSHED_METALS.items())):
    gen_crushed(n, pal, 1200 + i)
print('wrote crushed_<metal>.png for', ', '.join(sorted(CRUSHED_METALS)))
