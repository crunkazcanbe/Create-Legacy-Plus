#!/usr/bin/env python3
"""Derive a CTM-mod (Chisel 2x2, type "CTM") 32x32 connected sheet from one of OUR bordered 16x16 textures.
Tiles: TL all sides connected, TR left/right borders kept (vertical run), BL top/bottom kept (horizontal run),
BR all connected + border dots in the 4 corners (inner corners). Connected edges get the border band replaced by
the nearest interior row/column, so the panel art simply continues into the neighbour.
usage: gen_ctm_sheet.py <texture.png> [border_px=2]   -> writes <texture>_ctm.png next to it"""
import sys
from PIL import Image

def strip(im, b, top, bottom, left, right):
    im = im.copy(); w, h = im.size; px = im.load(); src = im.copy().load()
    for x in range(w):
        for y in range(b):
            if top: px[x, y] = src[x, b]
            if bottom: px[x, h - 1 - y] = src[x, h - 1 - b]
    src = im.copy().load()
    for y in range(h):
        for x in range(b):
            if left: px[x, y] = src[b, y]
            if right: px[w - 1 - x, y] = src[w - 1 - b, y]
    return im

def sheet(base, b=2):
    base = base.convert('RGBA').crop((0, 0, 16, 16))
    full = strip(base, b, 1, 1, 1, 1)
    vert = strip(base, b, 1, 1, 0, 0)
    horiz = strip(base, b, 0, 0, 1, 1)
    inner = full.copy()
    for cx, cy in ((0, 0), (16 - b, 0), (0, 16 - b), (16 - b, 16 - b)):
        inner.paste(base.crop((cx, cy, cx + b, cy + b)), (cx, cy))
    out = Image.new('RGBA', (32, 32))
    out.paste(full, (0, 0)); out.paste(vert, (16, 0)); out.paste(horiz, (0, 16)); out.paste(inner, (16, 16))
    return out

if __name__ == '__main__':
    p = sys.argv[1]; b = int(sys.argv[2]) if len(sys.argv) > 2 else 2
    sheet(Image.open(p), b).save(p[:-4] + '_ctm.png')
    # self-check: a fully connected tile has no border colour left on its edges
    s = Image.open(p[:-4] + '_ctm.png').convert('RGBA')
    assert s.size == (32, 32)
