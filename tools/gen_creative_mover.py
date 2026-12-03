#!/usr/bin/env python3
"""Creative Mover wand art for Create Legacy+ (our own drawing, palette of gen_equipment_art.py): a dark rod with brass
bands holding a small glowing creative-purple block, with move arrows around it.
Run from the repo root: python3 tools/gen_creative_mover.py"""
import os, sys
from PIL import Image

ROOT = os.path.join(sys.argv[1] if len(sys.argv) > 1 else '.', 'src/main/resources/assets/create/textures/item')
NETH = [(24, 20, 24, 255), (44, 38, 44, 255), (66, 58, 64, 255), (94, 84, 90, 255), (128, 118, 124, 255)]
BRASS = [(127, 73, 51, 255), (173, 98, 69, 255), (204, 118, 81, 255), (251, 204, 104, 255), (255, 235, 148, 255)]
CREATIVE = [(58, 22, 78, 255), (98, 40, 128, 255), (150, 70, 186, 255), (204, 128, 232, 255), (246, 206, 255, 255)]
OUT = (30, 18, 10, 255)

im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
def put(x, y, c):
    if 0 <= x < 16 and 0 <= y < 16: im.putpixel((x, y), c)
def fill(x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1): put(x, y, c)

for i in range(9):                                   # rod, handle bottom-left
    x, y = 1 + i, 14 - i
    put(x, y, NETH[2]); put(x + 1, y, NETH[3]); put(x, y + 1, NETH[1])
for i in (0, 1):                                     # grip
    put(1 + i, 14 - i, BRASS[1]); put(2 + i, 14 - i, BRASS[2])
for i in (4, 7):                                     # brass bands
    put(1 + i, 14 - i, BRASS[2]); put(2 + i, 14 - i, BRASS[3])
# floating block, top-right: top face light, left face mid, right face dark
fill(9, 1, 14, 2, CREATIVE[3]); put(10, 1, CREATIVE[4]); put(11, 1, CREATIVE[4])
fill(9, 3, 11, 6, CREATIVE[2]); fill(12, 3, 14, 6, CREATIVE[1])
put(10, 4, CREATIVE[3]); put(13, 5, CREATIVE[0])
for x in range(9, 15): put(x, 0, OUT); put(x, 7, OUT)
for y in range(1, 7): put(8, y, OUT); put(15, y, OUT)
# move arrows (glow)
for (x, y) in ((6, 1), (5, 2), (6, 2), (7, 2), (6, 3)): put(x, y, CREATIVE[4])
for (x, y) in ((12, 9), (11, 10), (12, 10), (13, 10), (12, 11)): put(x, y, CREATIVE[3])
put(6, 2, (255, 255, 255, 255)); put(12, 10, CREATIVE[4])
im.save(os.path.join(ROOT, 'creative_mover.png'))
