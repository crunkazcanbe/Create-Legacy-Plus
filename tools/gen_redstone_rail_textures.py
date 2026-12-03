#!/usr/bin/env python3
"""Block/item art for the Smart Observer, Threshold Switch, Redstone Contact, Controller Rail, Cart Assembler and
Minecart Coupling of Create Legacy+. Drawn from scratch with PIL (Create's own textures are All Rights Reserved), in the
palette of our port's existing brass_casing / andesite_casing textures.
Run from the repo root:  python3 tools/gen_redstone_rail_textures.py"""
import os
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'create', 'textures')
BLOCK, ITEM = os.path.join(ROOT, 'block'), os.path.join(ROOT, 'item')
os.makedirs(BLOCK, exist_ok=True)
os.makedirs(ITEM, exist_ok=True)

# palette from our brass_casing.png / andesite_casing.png
BR_HI, BR, BR_MID, BR_LO, BR_DARK = (255, 235, 140, 255), (247, 203, 108, 255), (206, 160, 90, 255), (158, 105, 71, 255), (114, 71, 49, 255)
WD_HI, WD, WD_B, WD_LO, WD_DARK = (112, 82, 46, 255), (90, 68, 36, 255), (85, 58, 31, 255), (68, 43, 21, 255), (48, 30, 14, 255)
ST_HI, ST, ST_MID, ST_LO, ST_DARK = (154, 164, 157, 255), (130, 135, 132, 255), (112, 117, 112, 255), (96, 99, 95, 255), (80, 83, 81, 255)
INK = (40, 30, 26, 255)
RS_OFF, RS_OFF_HI, RS_ON, RS_ON_HI = (74, 16, 12, 255), (104, 24, 18, 255), (214, 36, 24, 255), (255, 110, 80, 255)
IRON, IRON_HI, IRON_LO = (150, 150, 150, 255), (205, 205, 205, 255), (96, 96, 96, 255)
CLEAR = (0, 0, 0, 0)


def new(): return Image.new('RGBA', (16, 16), CLEAR)


def rect(d, x0, y0, x1, y1, c): d.rectangle((x0, y0, x1, y1), fill=c)


def px(d, x, y, c): d.point((x, y), fill=c)


def save(img, name, folder=BLOCK): img.save(os.path.join(folder, name + '.png'))


def stone(d, x0, y0, x1, y1):
    """speckled andesite fill"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            n = (x * 7 + y * 11) % 9
            px(d, x, y, ST_HI if n == 0 else ST_MID if n in (3, 6) else ST)


def wood(d, x0, y0, x1, y1):
    """horizontal planks"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px(d, x, y, WD_LO if (y - y0) % 4 == 3 else (WD_B if (x + y * 3) % 7 == 0 else WD))


def brass_band(d, y0, y1, rivets=True):
    rect(d, 0, y0, 15, y1, BR)
    rect(d, 0, y0, 15, y0, BR_HI)
    rect(d, 0, y1, 15, y1, BR_LO)
    if rivets:
        for x in (2, 13):
            px(d, x, (y0 + y1) // 2, BR_DARK); px(d, x + 1, (y0 + y1) // 2, BR_MID)


def frame(d, c_hi, c, c_lo):
    """1px bevelled outline of the whole face"""
    rect(d, 0, 0, 15, 0, c_hi); rect(d, 0, 0, 0, 15, c_hi)
    rect(d, 0, 15, 15, 15, c_lo); rect(d, 15, 0, 15, 15, c_lo)


# ---------------- Smart Observer (content_observer) ----------------
def observer_front(powered):
    img = new(); d = ImageDraw.Draw(img)
    stone(d, 0, 0, 15, 15)
    brass_band(d, 0, 4)
    frame(d, ST_HI, ST, ST_DARK)
    rect(d, 3, 7, 12, 12, INK)                     # the lens housing
    rect(d, 4, 8, 11, 11, RS_ON if powered else (34, 34, 38, 255))
    for x in (5, 9):                               # two eyes
        rect(d, x, 9, x + 1, 10, RS_ON_HI if powered else (70, 70, 78, 255))
    rect(d, 4, 13, 11, 13, ST_LO)
    return img


def observer_side(powered):
    img = new(); d = ImageDraw.Draw(img)
    stone(d, 0, 0, 15, 15)
    brass_band(d, 0, 4)
    frame(d, ST_HI, ST, ST_DARK)
    rect(d, 3, 7, 12, 9, INK)                      # redstone strip
    rect(d, 4, 8, 11, 8, RS_ON if powered else RS_OFF)
    rect(d, 2, 12, 13, 12, ST_LO)
    return img


def observer_back():
    """the filter face: brass plate with a sunk slot"""
    img = new(); d = ImageDraw.Draw(img)
    rect(d, 0, 0, 15, 15, BR)
    frame(d, BR_HI, BR, BR_LO)
    rect(d, 1, 1, 14, 1, BR_HI)
    rect(d, 4, 4, 11, 11, BR_LO); rect(d, 5, 5, 11, 11, BR_MID); rect(d, 5, 5, 10, 10, BR_DARK)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        px(d, x, y, BR_DARK)
    return img


def observer_top():
    img = new(); d = ImageDraw.Draw(img)
    stone(d, 0, 0, 15, 15)
    frame(d, ST_HI, ST, ST_DARK)
    rect(d, 0, 0, 15, 1, BR); rect(d, 0, 0, 15, 0, BR_HI)
    rect(d, 0, 14, 15, 15, BR); rect(d, 0, 15, 15, 15, BR_LO)
    rect(d, 6, 6, 9, 9, ST_LO); rect(d, 7, 7, 8, 8, ST_DARK)
    return img


# ---------------- Threshold Switch (stockpile_switch) ----------------
def switch_front(level):
    """display face: brass frame, five-segment fill meter from the bottom"""
    img = new(); d = ImageDraw.Draw(img)
    wood(d, 0, 0, 15, 15)
    rect(d, 0, 0, 15, 2, BR); rect(d, 0, 0, 15, 0, BR_HI); rect(d, 0, 2, 15, 2, BR_LO)
    frame(d, BR_HI, BR, WD_DARK)
    rect(d, 4, 4, 11, 14, INK)                     # meter
    for seg in range(5):
        y1 = 13 - seg * 2
        lit = seg < level
        rect(d, 5, y1, 10, y1, (230, 188, 72, 255) if lit else (60, 44, 30, 255))
        if lit: px(d, 5, y1, BR_HI)
    return img


def switch_side():
    img = new(); d = ImageDraw.Draw(img)
    wood(d, 0, 3, 15, 15)
    brass_band(d, 0, 2, rivets=False)
    frame(d, BR_HI, BR, WD_DARK)
    rect(d, 6, 7, 9, 10, BR_LO); rect(d, 7, 8, 8, 9, BR)    # a small brass plate
    return img


def switch_back():
    """the face mounted against the container"""
    img = new(); d = ImageDraw.Draw(img)
    wood(d, 0, 0, 15, 15)
    frame(d, BR_HI, BR, WD_DARK)
    rect(d, 3, 3, 12, 12, WD_DARK); rect(d, 4, 4, 11, 11, WD_LO)
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        px(d, x, y, BR)
    return img


# ---------------- Redstone Contact ----------------
def contact_front():
    img = new(); d = ImageDraw.Draw(img)
    stone(d, 0, 0, 15, 15)
    frame(d, ST_HI, ST, ST_DARK)
    rect(d, 2, 2, 13, 13, ST_DARK)
    rect(d, 3, 3, 12, 12, RS_OFF); rect(d, 3, 3, 12, 3, RS_OFF_HI)
    rect(d, 5, 5, 10, 10, IRON); rect(d, 5, 5, 10, 5, IRON_HI); rect(d, 5, 10, 10, 10, IRON_LO)
    return img


def contact_side(powered):
    img = new(); d = ImageDraw.Draw(img)
    stone(d, 0, 0, 15, 15)
    frame(d, ST_HI, ST, ST_DARK)
    rect(d, 1, 1, 14, 4, ST_DARK)                  # strip next to the contact face
    rect(d, 2, 2, 13, 3, RS_ON if powered else RS_OFF)
    if powered: rect(d, 2, 2, 13, 2, RS_ON_HI)
    rect(d, 3, 9, 12, 9, ST_LO)
    return img


def contact_back():
    img = new(); d = ImageDraw.Draw(img)
    stone(d, 0, 0, 15, 15)
    frame(d, ST_HI, ST, ST_DARK)
    for k in range(3, 13):                         # diagonal cross brace
        px(d, k, k, ST_LO); px(d, 15 - k, k, ST_LO)
    return img


# ---------------- Controller Rail ----------------
def rail_base(d, rail=IRON, rail_hi=IRON_HI, rail_lo=IRON_LO):
    for y in range(0, 16, 3):                      # ties
        rect(d, 1, y, 14, y + 1, WD); rect(d, 1, y + 1, 14, y + 1, WD_LO)
    for x in (2, 13):                              # rails
        rect(d, x - 1, 0, x, 15, rail); rect(d, x - 1, 0, x - 1, 15, rail_hi); rect(d, x, 0, x, 15, rail_lo)


CHEVRONS = [(4, 3), (4, 9)]


def chevron(d, top, c, edge):
    """an upward chevron 8 wide starting at row top"""
    for k in range(4):
        px(d, 7 - k, top + k, c); px(d, 8 + k, top + k, c)
        px(d, 7 - k, top + k + 1, edge); px(d, 8 + k, top + k + 1, edge)


def controller_rail():
    img = new(); d = ImageDraw.Draw(img)
    rail_base(d, BR, BR_HI, BR_LO)                 # brass rails (Create's controller rail is gold-railed)
    rect(d, 4, 2, 11, 14, INK)
    for _, top in CHEVRONS:
        chevron(d, top, (60, 20, 16, 255), (30, 10, 8, 255))
    return img


def controller_rail_tint():
    """greyscale chevrons, tinted by the rail's redstone power"""
    img = new(); d = ImageDraw.Draw(img)
    for _, top in CHEVRONS:
        chevron(d, top, (255, 255, 255, 255), (170, 170, 170, 255))
    return img


# ---------------- Cart Assembler ----------------
def assembler_side(powered):
    """outside of a side wall (the wall is 12px high: rows 4..15 are used by the model)"""
    img = new(); d = ImageDraw.Draw(img)
    wood(d, 0, 4, 15, 15)
    rect(d, 0, 4, 15, 5, ST); rect(d, 0, 4, 15, 4, ST_HI)
    rect(d, 0, 14, 15, 15, ST_LO); rect(d, 0, 15, 15, 15, ST_DARK)
    for x in (0, 15):
        rect(d, x, 4, x, 15, ST_MID)
    rect(d, 5, 8, 10, 11, INK); rect(d, 6, 9, 9, 10, RS_ON if powered else RS_OFF)
    if powered: rect(d, 6, 9, 9, 9, RS_ON_HI)
    return img


def assembler_top():
    """top of the walls + the bottom plate, front arrow pointing north (up)"""
    img = new(); d = ImageDraw.Draw(img)
    stone(d, 0, 0, 15, 15)
    for x0 in (0, 14):
        rect(d, x0, 0, x0 + 1, 15, ST_HI)
        rect(d, x0 + (1 if x0 else 0), 0, x0 + (1 if x0 else 0), 15, ST_MID)
    rect(d, 2, 0, 13, 15, WD_LO)
    for k in range(3):                             # front arrow on the walls
        for x0 in (0, 14):
            px(d, x0 + (0 if x0 else 1), 3 + k, BR_LO)
    return img


def assembler_inner():
    img = new(); d = ImageDraw.Draw(img)
    wood(d, 0, 0, 15, 15)
    rect(d, 0, 0, 15, 0, WD_DARK)
    return img


# ---------------- Minecart Coupling (item) ----------------
def coupling_item():
    img = new(); d = ImageDraw.Draw(img)
    for k in range(3, 13):                         # diagonal iron bar
        px(d, k, 15 - k, IRON_LO); px(d, k + 1, 15 - k, IRON); px(d, k, 14 - k, IRON_HI)
    for cx, cy in ((3, 12), (12, 3)):              # brass clamps with a hole
        rect(d, cx - 2, cy - 2, cx + 2, cy + 2, BR_LO)
        rect(d, cx - 2, cy - 2, cx + 1, cy + 1, BR)
        px(d, cx - 2, cy - 2, BR_HI)
        px(d, cx, cy, INK)
    return img


if __name__ == '__main__':
    save(observer_front(False), 'content_observer_front'); save(observer_front(True), 'content_observer_front_powered')
    save(observer_side(False), 'content_observer_side'); save(observer_side(True), 'content_observer_side_powered')
    save(observer_back(), 'content_observer_back'); save(observer_top(), 'content_observer_top')
    for lv in range(6):
        save(switch_front(lv), 'stockpile_switch_front_%d' % lv)
    save(switch_side(), 'stockpile_switch_side'); save(switch_back(), 'stockpile_switch_back')
    save(contact_front(), 'redstone_contact_front'); save(contact_back(), 'redstone_contact_back')
    save(contact_side(False), 'redstone_contact_side'); save(contact_side(True), 'redstone_contact_side_powered')
    save(controller_rail(), 'controller_rail'); save(controller_rail_tint(), 'controller_rail_tint')
    save(assembler_side(False), 'cart_assembler_side'); save(assembler_side(True), 'cart_assembler_side_powered')
    save(assembler_top(), 'cart_assembler_top'); save(assembler_inner(), 'cart_assembler_inner')
    save(coupling_item(), 'minecart_coupling', ITEM)
    print('wrote redstone/rail textures to', ROOT)
