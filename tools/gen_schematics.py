#!/usr/bin/env python3
"""Schematics group textures for Create Legacy+, drawn from scratch (Create's textures are All Rights Reserved), in the
port's own palettes (andesite_alloy / ingot_brass / schedule.png greys). GUI sheets live in gen_create_gui.py.
Writes item/{empty_schematic,schematic,schematic_and_quill}.png, block/schematic_table_top.png, special/checkered.png"""
import os, sys
from PIL import Image

ROOT = os.path.join(sys.argv[1] if len(sys.argv) > 1 else '.', 'src/main/resources/assets/create/textures')
CLEAR = (0, 0, 0, 0)
# blueprint paper (own blues) + wood from the port's spruce-ish browns
PAPER = [(38, 70, 128, 255), (58, 98, 168, 255), (84, 128, 200, 255), (124, 166, 226, 255), (196, 220, 248, 255)]
LINE = (226, 238, 255, 255)
WOOD = [(58, 38, 20, 255), (86, 58, 32, 255), (112, 78, 44, 255), (138, 100, 58, 255)]
FEATHER = [(150, 150, 150, 255), (205, 205, 205, 255), (240, 240, 240, 255)]
INK = (30, 30, 36, 255)


def save(img, rel):
    p = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def paper(img, drawing):
    """a blueprint sheet with rolled top and bottom edges"""
    dark, mid, base, hi, top = PAPER
    for y in range(2, 14):
        for x in range(2, 14):
            c = base
            if x in (2, 13): c = mid
            img.putpixel((x, y), c)
    for x in range(1, 15):                       # rolls: a lit tube above, a shaded one below
        img.putpixel((x, 1), hi); img.putpixel((x, 2), top if x % 4 else hi); img.putpixel((x, 3), mid)
        img.putpixel((x, 12), hi); img.putpixel((x, 13), mid); img.putpixel((x, 14), dark)
    for y in (1, 2, 3, 12, 13, 14):
        img.putpixel((0, y), dark); img.putpixel((15, y), dark)
    if drawing:
        for x in range(4, 12):                   # a little white-line building plan
            img.putpixel((x, 5), LINE); img.putpixel((x, 10), LINE)
        for y in range(5, 11):
            img.putpixel((4, y), LINE); img.putpixel((11, y), LINE)
        for y in range(7, 11):
            img.putpixel((7, y), LINE)
        img.putpixel((8, 7), LINE); img.putpixel((9, 7), LINE)
        for k in range(3):
            img.putpixel((5 + k, 8 - k), hi if k else LINE)


def gen_items():
    for name, drawing in (('empty_schematic', False), ('schematic', True)):
        img = Image.new('RGBA', (16, 16), CLEAR)
        paper(img, drawing)
        save(img, 'item/%s.png' % name)
    img = Image.new('RGBA', (16, 16), CLEAR)
    paper(img, False)
    shadow, mid, hi = FEATHER
    for k in range(10):                          # quill: shaft from bottom-left nib up to the top-right
        x, y = 4 + k, 13 - k
        img.putpixel((x, y), INK if k < 2 else mid)
        if 2 <= k <= 8:
            img.putpixel((x + 1, y), hi); img.putpixel((x, y - 1), hi if k % 2 else shadow)
            if k >= 4: img.putpixel((x + 1, y - 1), shadow)
    img.putpixel((3, 14), INK)
    save(img, 'item/schematic_and_quill.png')


def gen_table_top():
    """drafting board: wooden frame round a gridded blueprint"""
    img = Image.new('RGBA', (16, 16), CLEAR)
    dark, mid, base, hi = WOOD
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                img.putpixel((x, y), dark if (x + y) % 5 == 0 else mid)
            elif x in (1, 14) or y in (1, 14):
                img.putpixel((x, y), hi if y == 1 else base)
            else:
                grid = x % 4 == 2 or y % 4 == 2
                img.putpixel((x, y), PAPER[3] if grid else PAPER[2])
    for x in range(4, 11):
        img.putpixel((x, 5), LINE); img.putpixel((x, 11), LINE)
    for y in range(5, 12):
        img.putpixel((4, y), LINE); img.putpixel((10, y), LINE)
    save(img, 'block/schematic_table_top.png')


def gen_checkered():
    """Create's AllSpecialTextures.CHECKERED idea: white 2x2 checks over clear, tinted at draw time"""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for y in range(16):
        for x in range(16):
            on = ((x // 2) + (y // 2)) % 2 == 0
            edge = x == 0 or y == 0 or x == 15 or y == 15
            img.putpixel((x, y), (255, 255, 255, 255 if edge else (150 if on else 60)))
    save(img, 'special/checkered.png')


gen_items()
gen_table_top()
gen_checkered()
print('wrote schematics textures to', ROOT)
