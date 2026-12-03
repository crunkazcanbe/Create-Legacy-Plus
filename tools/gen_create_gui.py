#!/usr/bin/env python3
"""Create-style GUI art for Create Legacy+ - drawn from scratch (Create's own textures are All Rights Reserved), laid out
at the same coordinates as Create's AllGuiTextures so the screens use Create's exact geometry.
Writes src/main/resources/assets/create/textures/gui/{sequencer,widgets,icons}.png"""
import os, sys
from PIL import Image, ImageDraw

OUT = os.path.join(sys.argv[1] if len(sys.argv) > 1 else '.', 'src/main/resources/assets/create/textures/gui')
os.makedirs(OUT, exist_ok=True)

# ---- palette (colours sampled from Create's look; art is ours) ----
OUTLINE = (40, 24, 12, 255)
BRASS_HI, BRASS, BRASS_LO, BRASS_END = (250, 222, 150, 255), (228, 183, 99, 255), (190, 140, 66, 255), (89, 36, 36, 255)
BROWN_A, BROWN_B, BROWN_EDGE = (68, 43, 21, 255), (58, 36, 17, 255), (94, 62, 33, 255)
SLOT_DARK, SLOT_EDGE = (46, 28, 12, 255), (84, 55, 28, 255)
G_HI, G, G_MID, G_LO, G_WHITE = (172, 172, 172, 255), (142, 142, 142, 255), (124, 124, 124, 255), (92, 92, 92, 255), (232, 232, 232, 255)
F_BASE, F_HI, F_LO = (198, 198, 198, 255), (238, 238, 238, 255), (140, 140, 140, 255)
RAIL, RAIL_HI = (150, 150, 150, 255), (205, 205, 205, 255)
WHITE = (255, 255, 255, 255)
CLEAR = (0, 0, 0, 0)


def px(d, x, y, c): d.point((x, y), fill=c)


def rect(d, x0, y0, x1, y1, c): d.rectangle((x0, y0, x1, y1), fill=c)


def brown_board(d, x0, y0, x1, y1):
    """speckled dark-brown board"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px(d, x, y, BROWN_B if ((x * 7 + y * 13) % 5 == 0 or (x + y) % 7 == 0) else BROWN_A)


def grey_box(d, x0, y0, x1, y1, tip=False):
    """raised grey label box (Create's scroll-input plate); tip = arrow notch on the left"""
    rect(d, x0, y0, x1, y1, G)
    rect(d, x0, y0, x1, y0 + 1, G_LO)            # top shadow line
    rect(d, x0, y0 + 2, x1, y0 + 3, G_HI)        # light band
    rect(d, x0, y1 - 2, x1, y1 - 1, G_MID)
    rect(d, x0, y1, x1, y1, G_WHITE)             # white bottom edge
    rect(d, x1, y0 + 2, x1, y1, G_WHITE)         # white right edge
    if tip:
        my = (y0 + y1) // 2
        for k in range(3):                       # arrow notch pointing left
            px(d, x0 - 1 - k, my - (2 - k), G_LO); px(d, x0 - 1 - k, my + (2 - k), G_WHITE)
            for yy in range(my - (2 - k) + 1, my + (2 - k)):
                px(d, x0 - 1 - k, yy, G)


def empty_slot(d, x0, y0, x1, y1):
    rect(d, x0, y0, x1, y1, SLOT_EDGE)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, SLOT_DARK)


def notch(d, x, y0, y1):
    """little gap marks joining two plates"""
    for y in (y0 + 3, y0 + 4, y1 - 4, y1 - 3):
        px(d, x, y, WHITE)


def rail(d, x, y0, y1):
    rect(d, x, y0, x, y1, RAIL); rect(d, x + 1, y0, x + 1, y1, RAIL_HI); rect(d, x - 1, y0, x - 1, y1, G_LO)


# ---- marker icons on the rail (centre cx, cy) ----
def mark_arrow(d, cx, cy):
    for k in range(4):
        rect(d, cx - 3 + k, cy - 2 + k, cx + 3 - k, cy - 2 + k, RAIL_HI if k == 0 else RAIL)
    px(d, cx, cy + 2, G_LO)


def mark_clock(d, cx, cy):
    d.ellipse((cx - 3, cy - 3, cx + 3, cy + 3), outline=RAIL_HI, fill=G_LO)
    rect(d, cx, cy - 2, cx, cy, WHITE); rect(d, cx, cy, cx + 1, cy, WHITE)


def mark_end(d, cx, cy):
    rect(d, cx - 3, cy - 1, cx + 3, cy + 1, RAIL_HI); rect(d, cx - 3, cy + 1, cx + 3, cy + 1, G_LO)


def mark_await(d, cx, cy):
    for k in range(4):
        rect(d, cx - k, cy - 3 + k, cx + k, cy - 3 + k, (120, 20, 20, 255) if k else RAIL_HI)
        rect(d, cx - k, cy + 3 - k, cx + k, cy + 3 - k, (90, 10, 10, 255) if k else RAIL_HI)
    px(d, cx, cy, (190, 40, 40, 255))


def seq_row(img, y, kind):
    """one 162x22 instruction strip at (0, y): kind = instruction | delay | end | empty | await"""
    d = ImageDraw.Draw(img)
    brown_board(d, 0, y, 161, y + 21)
    rect(d, 0, y, 0, y + 21, OUTLINE)
    rail(d, 15, y, y + 21)
    by0, by1 = y + 4, y + 21
    plates = {'instruction': (True, True, True), 'delay': (True, True, False), 'end': (True, False, False),
              'empty': (False, False, False), 'await': (True, False, False)}[kind]
    boxes = [(30, 85), (88, 115), (118, 145)]
    for (x0, x1), on in zip(boxes, plates):
        if on: grey_box(d, x0, by0, x1, by1, tip=(x0 == 30))
        else: empty_slot(d, x0, by0, x1, by1)
    if plates[0] and plates[1]: notch(d, 86, by0, by1); notch(d, 87, by0, by1)
    if plates[1] and plates[2]: notch(d, 116, by0, by1); notch(d, 117, by0, by1)
    cy = (by0 + by1) // 2
    {'instruction': mark_arrow, 'delay': mark_clock, 'end': mark_end, 'await': mark_await}.get(kind, lambda *a: None)(d, 15, cy)


def gen_sequencer():
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 173, 161
    # board (rows are drawn over it by the screen) + outline
    rect(d, 0, 0, W - 9, H - 30, OUTLINE)
    brown_board(d, 1, 14, W - 10, H - 31)
    rail(d, 15, 14, H - 31)
    # brass title bar
    rect(d, 0, 0, W - 9, 13, OUTLINE)
    rect(d, 1, 1, W - 10, 12, BRASS); rect(d, 1, 1, W - 10, 1, BRASS_HI); rect(d, 1, 12, W - 10, 12, BRASS_LO)
    rect(d, W - 11, 1, W - 10, 12, BRASS_END)
    # footer: light grey bar with the confirm button socket and the arrow tab on the right
    fy0, fy1 = H - 30, H - 1
    rect(d, 0, fy0, W - 9, fy1, OUTLINE)
    rect(d, 1, fy0 + 1, W - 10, fy1 - 1, F_BASE)
    rect(d, 1, fy0 + 1, W - 10, fy0 + 1, F_HI); rect(d, 1, fy0 + 1, 1, fy1 - 1, F_HI)
    rect(d, 1, fy1 - 1, W - 10, fy1 - 1, F_LO)
    rect(d, W - 37, fy0 + 2, W - 37, fy1 - 2, F_LO); rect(d, W - 36, fy0 + 2, W - 36, fy1 - 2, F_HI)   # divider
    for k in range(8):                                                                              # arrow tab
        rect(d, W - 9, fy0 + 7 + k, W - 9 + k, fy0 + 7 + k, F_BASE)
        rect(d, W - 9, fy0 + 22 - k, W - 9 + k, fy0 + 22 - k, F_BASE)
        px(d, W - 9 + k, fy0 + 7 + k, OUTLINE); px(d, W - 9 + k, fy0 + 22 - k, OUTLINE)
    px(d, W - 1, fy0 + 15, OUTLINE)
    # instruction strips at Create's coordinates
    for y, kind in ((16, 'instruction'), (60, 'delay'), (82, 'end'), (104, 'empty'), (162, 'await')):
        if y != 16: seq_row(img, y, kind)
    # y=16 strip doubles as the first row of the board: draw it into a free slot instead of over the panel
    tmp = Image.new('RGBA', (162, 22), CLEAR); seq_row(tmp, 0, 'instruction')
    img.paste(tmp, (0, 184))          # SEQUENCER_INSTRUCTION read from (0,184) by our code
    img.save(os.path.join(OUT, 'sequencer.png'))


# ---- buttons (18x18, Create's IconButton states) + indicator bars ----
def button(d, x, y, base, hi, lo, stripes=False):
    rect(d, x, y, x + 17, y + 17, OUTLINE)
    rect(d, x + 1, y + 1, x + 16, y + 16, base)
    rect(d, x + 1, y + 1, x + 16, y + 1, hi); rect(d, x + 1, y + 1, x + 1, y + 16, hi)
    rect(d, x + 1, y + 16, x + 16, y + 16, lo); rect(d, x + 16, y + 1, x + 16, y + 16, lo)
    if stripes:
        for k in range(-16, 16, 4):
            for t in range(16):
                xx, yy = x + 1 + t, y + 1 + t - k
                if y + 1 <= yy <= y + 16: px(d, xx, yy, lo)


def gen_widgets():
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    button(d, 0, 0, (139, 139, 139, 255), (190, 190, 190, 255), (85, 85, 85, 255))            # BUTTON
    button(d, 18, 0, (128, 138, 196, 255), (176, 186, 236, 255), (78, 86, 140, 255))          # BUTTON_HOVER
    button(d, 36, 0, (164, 176, 232, 255), (204, 214, 250, 255), (110, 120, 180, 255))        # BUTTON_DOWN
    button(d, 54, 0, (70, 84, 120, 255), (110, 124, 160, 255), (44, 54, 84, 255), True)       # BUTTON_LOCKED
    button(d, 72, 0, (46, 140, 92, 255), (96, 196, 140, 255), (26, 90, 56, 255))              # BUTTON_GREEN
    bars = [((40, 40, 40, 255), (90, 90, 90, 255)), ((235, 235, 235, 255), (160, 160, 160, 255)),
            ((110, 200, 40, 255), (60, 140, 20, 255)), ((240, 200, 40, 255), (170, 120, 20, 255)),
            ((200, 60, 30, 255), (130, 30, 10, 255))]
    for i, (a, b) in enumerate(bars):                                                          # indicator bars 18x6
        rect(d, i * 18, 18, i * 18 + 17, 23, OUTLINE)
        rect(d, i * 18 + 1, 19, i * 18 + 16, 21, a); rect(d, i * 18 + 1, 22, i * 18 + 16, 22, b)
    img.save(os.path.join(OUT, 'widgets.png'))


# ---- icons: 16x16 white pixel glyphs in a 16-wide grid (index = row*16 + col) ----
ICONS = {
    'confirm': ["................", "................", "................", "................",
                "............##..", "...........###..", "..........###...", "..##.....###....",
                "..###...###.....", "...###.###......", "....#####.......", ".....###........",
                "......#.........", "................", "................", "................"],
    'add': ["................", "................", "................", ".......##.......",
            ".......##.......", ".......##.......", ".......##.......", "...##########...",
            "...##########...", ".......##.......", ".......##.......", ".......##.......",
            ".......##.......", "................", "................", "................"],
    'trash': ["................", "................", "......####......", "...##########...",
              "................", "....########....", "....#.#..#.#....", "....#.#..#.#....",
              "....#.#..#.#....", "....#.#..#.#....", "....#.#..#.#....", "....#.#..#.#....",
              "....########....", "................", "................", "................"],
    'left': ["................", "................", "................", ".........##.....",
             "........##......", ".......##.......", "......##........", ".....##.........",
             "......##........", ".......##.......", "........##......", ".........##.....",
             "................", "................", "................", "................"],
    'right': ["................", "................", "................", ".....##.........",
              "......##........", ".......##.......", "........##......", ".........##.....",
              "........##......", ".......##.......", "......##........", ".....##.........",
              "................", "................", "................", "................"],
    'up': ["................", "................", "................", "................",
           ".......##.......", "......####......", ".....##..##.....", "....##....##....",
           "...##......##...", "................", "................", "................",
           "................", "................", "................", "................"],
    'down': ["................", "................", "................", "................",
             "................", "................", "...##......##...", "....##....##....",
             ".....##..##.....", "......####......", ".......##.......", "................",
             "................", "................", "................", "................"],
    'play': ["................", "................", "....##..........", "....####........",
             "....######......", "....########....", "....##########..", "....##########..",
             "....########....", "....######......", "....####........", "....##..........",
             "................", "................", "................", "................"],
    'pause': ["................", "................", "....###..###....", "....###..###....",
              "....###..###....", "....###..###....", "....###..###....", "....###..###....",
              "....###..###....", "....###..###....", "....###..###....", "....###..###....",
              "................", "................", "................", "................"],
    'cycle': ["................", "................", "......####......", "....##....##.#..",
              "...#........###.", "...#.......####.", "..#.............", "..#.............",
              ".............#..", ".............#..", ".####.......#...", ".###........#...",
              "..#.##....##....", "......####......", "................", "................"],
    'close': ["................", "................", "................", "...##......##...",
              "....##....##....", ".....##..##.....", "......####......", ".......##.......",
              "......####......", ".....##..##.....", "....##....##....", "...##......##...",
              "................", "................", "................", "................"],
    'duplicate': ["................", "................", ".....########...", ".....#......#...",
                  "..########..#...", "..#......#..#...", "..#......#..#...", "..#......#..#...",
                  "..#......#..#...", "..#......####...", "..#......#......", "..########......",
                  "................", "................", "................", "................"],
}
ICON_ORDER = ['confirm', 'add', 'trash', 'left', 'right', 'up', 'down', 'play', 'pause', 'cycle', 'close', 'duplicate',
              'priority_very_high', 'priority_low', 'flip',
              'whitelist', 'blacklist', 'respect_nbt', 'ignore_nbt', 'whitelist_or', 'whitelist_and', 'whitelist_not',
              'add_inverted', 'move_gauge', '3x3']
# schedule screen icons (Create's I_PRIORITY_VERY_HIGH = reset progress, I_PRIORITY_LOW = skip stop); own pixels
ICONS['priority_very_high'] = ["................", "................", "...##########...", "...##########...",
                               "................", ".......##.......", "......####......", ".....##..##.....",
                               "....##....##....", ".......##.......", "......####......", ".....##..##.....",
                               "....##....##....", "................", "................", "................"]
ICONS['priority_low'] = ["................", "................", "................", "................",
                         "................", "................", "....##....##....", ".....##..##.....",
                         "......####......", ".......##.......", "................", "................",
                         "................", "................", "................", "................"]

# Create's I_FLIP (invert signal): two opposed arrows, own pixels
ICONS['flip'] = ["................", "................", ".........#......", ".........##.....",
                 "..###########...", "..###########...", ".........##.....", ".........#......",
                 "......#.........", ".....##.........", "...###########..", "...###########..",
                 ".....##.........", "......#.........", "................", "................"]


# filter screen icons (Create's I_WHITELIST/I_BLACKLIST/I_RESPECT_NBT/I_IGNORE_NBT/I_WHITELIST_OR/_AND/_NOT and
# I_ADD_INVERTED_ATTRIBUTE); own pixels
ICONS['whitelist'] = ["................", "................", "..###########...", "..#.........#...",
                      "..#.......#.#...", "..#......##.#...", "..#.....##..#...", "..#.#..##...#...",
                      "..#.####....#...", "..#..##.....#...", "..#.........#...", "..###########...",
                      "................", "................", "................", "................"]
ICONS['blacklist'] = ["................", "................", "..###########...", "..#.........#...",
                      "..#.##...##.#...", "..#..##.##..#...", "..#...###...#...", "..#...###...#...",
                      "..#..##.##..#...", "..#.##...##.#...", "..#.........#...", "..###########...",
                      "................", "................", "................", "................"]
ICONS['respect_nbt'] = ["................", "................", "....##....##....", "...#........#...",
                        "...#..#..#..#...", "...#........#...", "..#..........#..", "...#..#..#..#...",
                        "...#........#...", "...#........#...", "....##....##....", "................",
                        "................", "................", "................", "................"]
ICONS['ignore_nbt'] = ["................", "................", "....##....###...", "...#.......##...",
                       "...#..#..###....", "...#.....##.#...", "..#.....##...#..", "...#..###..#....",
                       "...#..##....#...", "...#.##.....#...", "....##....##....", "...##...........",
                       "................", "................", "................", "................"]
ICONS['whitelist_or'] = ["................", "................", "................", "######..######..",
                         "#....#..#....#..", "#...##..#....#..", "#..##.#.#....#..", "##.#..#.#....#..",
                         "#.##..#.#....#..", "#....#..#....#..", "######..######..", "................",
                         "................", "................", "................", "................"]
ICONS['whitelist_and'] = ["................", "................", "................", "######..######..",
                          "#....#..#....#..", "#...##..#...##..", "#..##.#.#..##.#.", "##.#..#.##.#..#.",
                          "#.##..#.#.##..#.", "#....#..#....#..", "######..######..", "................",
                          "................", "................", "................", "................"]
ICONS['whitelist_not'] = ["................", "................", "................", "######..######..",
                          "#....#..#....#..", "#.#.##..#.#.##..", "#..#.#..#..#.#..", "#.#.##..#.#.##..",
                          "#....#..#....#..", "#....#..#....#..", "######..######..", "................",
                          "................", "................", "................", "................"]
ICONS['add_inverted'] = ["................", "................", "................", "....##.....##...",
                         "....##.....##...", "....##.....##...", "##########.##...", "##########.##...",
                         "....##.....##...", "....##..........", "....##.....##...", "...........##...",
                         "................", "................", "................", "................"]

# factory gauge screen (Create's I_MOVE_GAUGE, I_3x3); own pixels
ICONS['move_gauge'] = ["................", ".......#........", "......###.......", ".......#........",
                       "....#######.....", "....#.....#.....", "..#.#.###.#.#...", ".####.#.#.####..",
                       "..#.#.###.#.#...", "....#.....#.....", "....#######.....", ".......#........",
                       "......###.......", ".......#........", "................", "................"]
ICONS['3x3'] = ["................", "................", "..###.###.###...", "..#.#.#.#.#.#...",
                "..###.###.###...", "................", "..###.###.###...", "..#.#.#.#.#.#...",
                "..###.###.###...", "................", "..###.###.###...", "..#.#.#.#.#.#...",
                "..###.###.###...", "................", "................", "................"]


def gen_icons():
    img = Image.new('RGBA', (256, 256), CLEAR)
    for i, name in enumerate(ICON_ORDER):
        rows = ICONS[name]
        assert len(rows) == 16 and all(len(r) == 16 for r in rows), name
        ox, oy = (i % 16) * 16, (i // 16) * 16
        for y, r in enumerate(rows):
            for x, ch in enumerate(r):
                if ch == '#':
                    img.putpixel((ox + x, oy + y), WHITE)
                    if x + 1 < 16 and r[x + 1] == '.' and y + 1 < 16 and rows[y + 1][x + 1] == '.':
                        img.putpixel((ox + x + 1, oy + y + 1), (40, 40, 40, 160))   # Create's soft drop shadow
    img.save(os.path.join(OUT, 'icons.png'))
    with open(os.path.join(OUT, 'icons.txt'), 'w') as f:
        f.write('\n'.join('%d %s' % (i, n) for i, n in enumerate(ICON_ORDER)) + '\n')



# ---- Stock Keeper request screen (stock_keeper.png) at Create's STOCK_KEEPER_* coordinates; own art ----
SK_INK = (0, 0, 0, 255)
SK_CREAM_HI, SK_CREAM, SK_CREAM_MID, SK_CREAM_LO = (250, 247, 236, 255), (236, 217, 189, 255), (206, 189, 166, 255), (180, 148, 113, 255)
SK_STONE_HI, SK_STONE, SK_STONE_B, SK_STONE_LO = (156, 163, 158, 255), (131, 136, 133, 255), (141, 144, 141, 255), (66, 70, 68, 255)
SK_WOOD, SK_WOOD_B, SK_WOOD_LINE, SK_WOOD_DARK, SK_WOOD_EDGE = (136, 91, 76, 255), (128, 85, 72, 255), (112, 74, 63, 255), (95, 61, 56, 255), (74, 45, 49, 255)
SK_SHELF, SK_SHELF_B, SK_SHELF_HI, SK_SHELF_EDGE = (113, 82, 47, 255), (106, 77, 44, 255), (148, 113, 69, 255), (62, 40, 19, 255)
SK_CELL, SK_CELL_TOP = (182, 147, 112, 255), (147, 103, 82, 255)
SK_TAG, SK_TAG_LO = (248, 247, 236, 255), (236, 216, 188, 255)
SK_BTN, SK_BTN_HI, SK_BTN_LO = (172, 172, 172, 255), (248, 247, 236, 255), (104, 104, 104, 255)


def sk_stone(d, x0, y0, x1, y1):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px(d, x, y, SK_STONE_B if ((x * 5 + y * 3) % 11 < 3 or (x * y) % 13 == 1) else SK_STONE)


def sk_wood(d, x0, y0, x1, y1, a=SK_WOOD, b=SK_WOOD_B):
    """horizontal-grain planks"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px(d, x, y, b if ((x // 9 + y * 3) % 7 == 0 and (x + y) % 3) else a)


def sk_side_frames(d, y0, y1):
    """stone pillars left (24..32) and right (223..231) + the dark wood rim, rows y0..y1"""
    for xs in ((24, 32), (223, 231)):
        x0, x1 = xs
        rect(d, x0, y0, x0, y1, SK_INK); rect(d, x1, y0, x1, y1, SK_INK)
        sk_stone(d, x0 + 1, y0, x1 - 1, y1)
        rect(d, x0 + 1, y0, x0 + 1, y1, SK_STONE_HI); rect(d, x1 - 1, y0, x1 - 1, y1, SK_STONE_LO)
    sk_wood(d, 33, y0, 222, y1)
    rect(d, 33, y0, 35, y1, (140, 93, 75, 255)); rect(d, 220, y0, 222, y1, (140, 93, 75, 255))
    rect(d, 36, y0, 36, y1, SK_WOOD_LINE); rect(d, 219, y0, 219, y1, SK_WOOD_LINE)


def sk_ribbon(d, x0, y0, x1, y1):
    """cream title ribbon with shading"""
    rect(d, x0, y0, x1, y1, SK_INK)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, SK_CREAM)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y0 + 1, SK_CREAM_HI)
    rect(d, x0 + 1, y1 - 2, x1 - 1, y1 - 1, SK_CREAM_MID)
    rect(d, x0 + 1, y1 - 1, x1 - 1, y1 - 1, SK_CREAM_LO)


def sk_tail(d, x0, x1, y0, y1, left):
    """folded ribbon tail with a V notch on the outer side"""
    rect(d, x0, y0, x1, y1, SK_INK)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, SK_CREAM_MID)
    rect(d, x0 + 1, y1 - 2, x1 - 1, y1 - 1, SK_CREAM_LO)
    my = (y0 + y1) // 2
    for k in range(3):
        xx = x0 + k if left else x1 - k
        rect(d, xx, my - 2 + k, xx, my + 2 - k, CLEAR)
        px(d, xx + (1 if left else -1), my - 2 + k, SK_INK); px(d, xx + (1 if left else -1), my + 2 - k, SK_INK)


def sk_magnifier(d, x, y):
    d.ellipse((x + 3, y, x + 11, y + 8), fill=(60, 120, 118, 255), outline=(230, 230, 230, 255))
    px(d, x + 5, y + 2, (190, 230, 225, 255)); px(d, x + 6, y + 2, (190, 230, 225, 255)); px(d, x + 5, y + 3, (190, 230, 225, 255))
    for k in range(4):
        px(d, x + 3 - k, y + 8 + k, (170, 112, 66, 255)); px(d, x + 2 - k, y + 8 + k, (120, 74, 44, 255))


def sk_search(d, x0, y0, w, h):
    x1, y1 = x0 + w - 1, y0 + h - 1
    rect(d, x0 + 1, y0, x1 - 1, y1, SK_WOOD_DARK); rect(d, x0, y0 + 1, x1, y1 - 1, SK_WOOD_DARK)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, (122, 81, 68, 255))
    rect(d, x0 + 2, y0 + 2, x1 - 2, y0 + 2, (108, 70, 60, 255))
    rect(d, x0 + 2, y1, x1 - 2, y1, (176, 140, 106, 255))
    for rx in (x0 + 3, x1 - 3):
        px(d, rx, y0 + 8, SK_WOOD_EDGE); px(d, rx, y0 + 9, (100, 64, 55, 255))
    sk_magnifier(d, x0 + 9, y0 + 3)


def sk_digit_font():
    # 3x6 glyphs, drawn into 5x8 cells with a dark outline (NUMBERS strip at 48,176)
    return {
        '0': ["###", "#.#", "#.#", "#.#", "#.#", "###"], '1': [".#.", "##.", ".#.", ".#.", ".#.", "###"],
        '2': ["###", "..#", "###", "#..", "#..", "###"], '3': ["###", "..#", ".##", "..#", "..#", "###"],
        '4': ["#.#", "#.#", "###", "..#", "..#", "..#"], '5': ["###", "#..", "###", "..#", "..#", "###"],
        '6': ["###", "#..", "###", "#.#", "#.#", "###"], '7': ["###", "..#", "..#", ".#.", ".#.", ".#."],
        '8': ["###", "#.#", "###", "#.#", "#.#", "###"], '9': ["###", "#.#", "###", "..#", "..#", "###"],
        '.': ["#"] and [".", ".", ".", ".", ".", "#"],
        'k': ["#..", "#.#", "##.", "#.#", "#.#", "#.#"],
        'm': ["#.#.#", "#####", "#.#.#", "#.#.#", "#.#.#", "#.#.#"],
        '+': [".......", ".##.##.", "#..#..#", "#..#..#", ".##.##.", "......."],
    }


def sk_glyph(img, ox, oy, rows):
    h, w = len(rows), len(rows[0])
    on = lambda x, y: 0 <= y < h and 0 <= x < w and rows[y][x] == '#'
    for y in range(-1, h + 1):
        for x in range(-1, w + 1):
            if on(x, y): img.putpixel((ox + 1 + x, oy + 1 + y), (252, 252, 244, 255))
            elif any(on(x + a, y + b) for a in (-1, 0, 1) for b in (-1, 0, 1)):
                img.putpixel((ox + 1 + x, oy + 1 + y), (54, 34, 34, 255))


def gen_stock_keeper():
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    # HEADER (0,0,256,36): ribbon + frame top + search pill
    sk_side_frames(d, 15, 35)
    rect(d, 33, 16, 222, 16, SK_WOOD_DARK)
    sk_tail(d, 16, 25, 4, 19, True); sk_tail(d, 230, 239, 4, 19, False)
    sk_ribbon(d, 22, 0, 233, 16)
    sk_search(d, 57, 17, 142, 18)
    # BODY (0,48,256,20) - the request BG slice (37,48,182,20) is its inner wood
    sk_side_frames(d, 48, 67)
    # FOOTER (0,80,256,80)
    sk_side_frames(d, 80, 159)
    rect(d, 32, 81, 223, 139, SK_SHELF_EDGE)
    sk_wood(d, 33, 82, 222, 138, SK_SHELF, SK_SHELF_B)
    rect(d, 33, 81, 222, 81, SK_SHELF_HI)
    # order shelf: 9 cells of 20px at x 37.. (orderY = window bottom - 72)
    rect(d, 28, 84, 227, 110, SK_INK)
    for x0, x1 in ((29, 35), (220, 226)):
        rect(d, x0, 85, x1, 109, SK_CREAM_LO); rect(d, x0, 85, x1, 85, SK_CREAM_MID); rect(d, x0, 109, x1, 109, (140, 93, 75, 255))
    rect(d, 36, 85, 219, 109, SK_WOOD_DARK)
    for k in range(9):
        cx = 37 + 20 * k
        rect(d, cx + 1, 86, cx + 20, 106, SK_WOOD_EDGE)   # item sits at u cx+3, v 89 (itemsX + 1, orderY + 1)
        rect(d, cx + 3, 88, cx + 18, 105, SK_CELL)
        rect(d, cx + 3, 88, cx + 18, 88, SK_CELL_TOP)
        rect(d, cx + 3, 88, cx + 3, 105, SK_CELL_TOP)
    rect(d, 36, 107, 219, 109, (140, 93, 75, 255)); rect(d, 36, 107, 219, 107, (162, 124, 96, 255))
    for dx in (124, 132): rect(d, dx, 112, dx + 1, 112, (162, 124, 96, 255))
    # address tag (x+27, bottom-36 is the text box) with its string
    rect(d, 36, 118, 154, 137, SK_INK)
    rect(d, 37, 119, 153, 136, SK_TAG); rect(d, 37, 133, 153, 135, SK_TAG_LO); rect(d, 37, 119, 153, 119, (255, 255, 250, 255))
    for k in range(5):        # pointed tag end
        rect(d, 31 + k, 127 - k, 36, 127 + k, SK_TAG); px(d, 30 + k, 127 - k, SK_INK); px(d, 30 + k, 127 + k, SK_INK)
    px(d, 30, 127, SK_INK)
    d.ellipse((34, 125, 37, 128), fill=SK_WOOD_EDGE)
    loop = [(35, 127), (30, 131), (24, 133), (20, 130), (19, 125), (21, 120), (25, 117), (27, 114), (25, 112), (21, 113)]
    d.line(loop, fill=SK_WOOD_EDGE, width=3)          # string looped through the tag hole
    d.line(loop, fill=(160, 108, 82, 255), width=1)
    # send button (u 160..239, v 118..137) with arrow point
    def arrow_button(ox, oy, fill, hi, lo):
        rect(d, ox, oy, ox + 70, oy + 19, SK_INK)
        rect(d, ox + 1, oy + 1, ox + 70, oy + 18, fill)
        rect(d, ox + 1, oy + 1, ox + 70, oy + 1, hi); rect(d, ox + 1, oy + 1, ox + 1, oy + 18, hi)
        rect(d, ox + 2, oy + 17, ox + 70, oy + 18, lo)
        for k in range(10):
            rect(d, ox + 71 + k - 1, oy + k, ox + 71 + k - 1, oy + 19 - k, SK_INK)
            if k < 9: rect(d, ox + 70 + k - 1, oy + k + 1, ox + 70 + k - 1, oy + 18 - k, fill)
            px(d, ox + 70 + k - 1, oy + k + 1, hi if k < 9 else SK_INK)
            if k < 8: px(d, ox + 70 + k - 1, oy + 18 - k, lo)
    arrow_button(160, 118, SK_BTN, SK_BTN_HI, SK_BTN_LO)
    rect(d, 24, 138, 231, 158, SK_INK); sk_stone(d, 25, 138, 230, 158)
    rect(d, 25, 138, 230, 138, SK_STONE_LO); rect(d, 25, 139, 25, 158, SK_STONE_HI); rect(d, 230, 139, 230, 158, SK_STONE_LO)
    rect(d, 24, 159, 231, 159, SK_INK)
    # restore the inner rim on the shelf rows of the footer so the shelf reads as on top
    # SEND_HOVER (55,200,80,20): brighter button
    arrow_button(55, 200, (206, 214, 228, 255), (255, 255, 255, 255), (120, 128, 150, 255))
    # SLOT (32,200,18,18): recessed stock slot
    rect(d, 32, 200, 49, 217, (118, 78, 66, 255)); rect(d, 32, 200, 49, 200, (104, 68, 58, 255)); rect(d, 32, 200, 32, 217, (104, 68, 58, 255))
    rect(d, 33, 217, 49, 217, (146, 102, 84, 255)); rect(d, 49, 201, 49, 217, (146, 102, 84, 255))
    # NUMBERS (48,176): digits 0-9 at 6px stride, '.' @60 (w3), 'k' @64, 'm' @70 (w7), '+'(infinite) @84 (w9)
    font = sk_digit_font()
    for i in range(10): sk_glyph(img, 48 + i * 6, 176, font[str(i)])
    sk_glyph(img, 60 + 48 - 0, 176, ["#"] * 0 + [".", ".", ".", ".", ".", "#"])
    sk_glyph(img, 48 + 64, 176, font['k'])
    sk_glyph(img, 48 + 70, 176, font['m'])
    sk_glyph(img, 48 + 84, 176, font['+'])
    # SCROLL thumb pieces (219,192): top 5x4, pad 5x1, mid 5x9, bottom 5x5
    for y in range(192, 212):
        rect(d, 219, y, 223, y, SK_INK)
        if 192 < y < 211: rect(d, 220, y, 222, y, SK_CREAM_MID)
    rect(d, 220, 193, 222, 193, SK_CREAM_HI); rect(d, 220, 210, 222, 210, SK_CREAM_LO)
    for gy in (199, 201, 203): rect(d, 220, gy, 222, gy, SK_CREAM_LO)
    # BANNER L/M/R (64/73/75, 228, 16 tall): "Request Sent!" ribbon
    sk_tail(d, 64, 71, 228, 243, True)
    rect(d, 73, 228, 73, 243, SK_INK); rect(d, 73, 229, 73, 242, SK_CREAM); px(d, 73, 229, SK_CREAM_HI); rect(d, 73, 241, 73, 242, SK_CREAM_LO)
    sk_tail(d, 75, 82, 228, 243, False)
    for xx in (71, 75):
        rect(d, xx, 229, xx, 242, SK_CREAM); px(d, xx, 228, SK_INK); px(d, xx, 243, SK_INK)
    img.save(os.path.join(OUT, 'stock_keeper.png'))


# ---- Train Schedule (schedule.png + schedule_2.png) at Create's SCHEDULE_* / SCHEDULE_EDITOR coordinates; own art ----
S_INK = (20, 20, 24, 255)
S_BOARD_A, S_BOARD_B = (60, 60, 66, 255), (52, 52, 58, 255)
S_FRAME_LO, S_FRAME_HI = (34, 34, 38, 255), (104, 104, 112, 255)
S_CARD_DARK, S_CARD_MED, S_CARD_LIGHT = (50, 50, 56, 255), (82, 82, 90, 255), (114, 114, 122, 255)
S_SOCK, S_SOCK_LO, S_SOCK_HI = (114, 114, 120, 255), (72, 72, 78, 255), (236, 236, 236, 255)
S_CH, S_CH_HI, S_CH_LO, S_CH_EDGE, S_CH_WHITE = (138, 138, 146, 255), (166, 166, 174, 255), (112, 112, 120, 255), (58, 58, 64, 255), (214, 214, 220, 255)
S_RAIL_D = [(104, 76, 42, 255), (146, 108, 58, 255), (104, 76, 42, 255)]
S_RAIL_L = [BRASS_LO, BRASS_HI, BRASS_LO]


def s_board(d, x0, y0, x1, y1):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px(d, x, y, S_BOARD_B if (x + y) % 2 == 0 and (x // 2 + y) % 3 else S_BOARD_A)


def s_bar(d, x0, y0, x1, y1):
    """light grey title/footer bar with outline"""
    rect(d, x0, y0, x1, y1, S_INK)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, F_BASE)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y0 + 1, F_HI); rect(d, x0 + 1, y0 + 1, x0 + 1, y1 - 1, F_HI)
    rect(d, x0 + 1, y1 - 1, x1 - 1, y1 - 1, F_LO); rect(d, x1 - 1, y0 + 2, x1 - 1, y1 - 1, F_LO)


def s_socket(d, x, y, w=18, h=18, fill=S_SOCK):
    rect(d, x, y, x + w - 1, y + h - 1, fill)
    rect(d, x, y, x + w - 1, y, S_SOCK_LO); rect(d, x, y, x, y + h - 1, S_SOCK_LO)
    rect(d, x + 1, y + h - 1, x + w - 1, y + h - 1, S_SOCK_HI); rect(d, x + w - 1, y + 1, x + w - 1, y + h - 1, S_SOCK_HI)


def s_chip_col(d, x, y, h=16, fill=S_CH):
    """one column of a condition chip / data box, h tall"""
    rect(d, x, y, x, y + h - 1, fill)
    px(d, x, y, S_CH_EDGE); px(d, x, y + 1, S_CH_HI); px(d, x, y + 2, S_CH_HI)
    px(d, x, y + h - 3, S_CH_LO); px(d, x, y + h - 2, S_CH_LO); px(d, x, y + h - 1, S_CH_WHITE)


def s_notch(d, x, y, h=16):
    """3-wide arrow notch pointing left (cols x..x+2) + the chip's dark left edge at x+3"""
    my = y + h // 2
    for k in range(3):
        top, bot = my - 1 - k, my + k
        rect(d, x + k, top, x + k, bot, S_CH)
        px(d, x + k, top, S_CH_EDGE); px(d, x + k, bot, S_CH_WHITE)
    rect(d, x + 3, y, x + 3, y + h - 1, S_CH_EDGE); px(d, x + 3, y + h - 1, S_CH_WHITE)
    rect(d, x + 3, my - 3, x + 3, my + 2, S_CH)


def s_strip(d, x, y, h, cols=S_RAIL_L, keep=lambda yy: True):
    for yy in range(y, y + h):
        if keep(yy - y):
            for k in range(3): px(d, x + k, yy, cols[k])


def s_plus(d, cx, cy, c, r=2):
    rect(d, cx - r, cy, cx + r, cy, c); rect(d, cx, cy - r, cx, cy + r, c)


def gen_schedule():
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    # SCHEDULE window 256x226: title bar, board (x 14..237, y 15..189), footer with two sockets + arrow tab
    s_bar(d, 13, 0, 238, 14)
    rect(d, 13, 14, 238, 190, S_INK)
    s_board(d, 15, 16, 236, 188)
    rect(d, 14, 15, 237, 15, S_FRAME_LO); rect(d, 14, 15, 14, 189, S_FRAME_LO)
    rect(d, 15, 189, 237, 189, S_FRAME_HI); rect(d, 237, 16, 237, 189, S_FRAME_HI)
    s_bar(d, 13, 190, 238, 220)
    rect(d, 208, 192, 208, 218, F_LO); rect(d, 209, 192, 209, 218, F_HI)
    s_socket(d, 21, 196); s_socket(d, 214, 196)
    for k in range(8):                                  # arrow tab beside the confirm button
        rect(d, 238, 197 + k, 238 + k, 197 + k, F_BASE); rect(d, 238, 212 - k, 238 + k, 212 - k, F_BASE)
        px(d, 239 + k, 197 + k, S_INK); px(d, 239 + k, 212 - k, S_INK)
    rect(d, 246, 204, 246, 205, S_INK)
    # 1px card colours, rail strips
    px(d, 5, 233, S_CARD_DARK); px(d, 6, 233, S_CARD_MED); px(d, 7, 233, S_CARD_LIGHT)
    s_strip(d, 5, 235, 1, S_RAIL_D); s_strip(d, 5, 237, 1, S_RAIL_L)
    # strip markers 11x16 (rail at x+4..x+6)
    s_strip(d, 5, 239, 16)                                                          # WAIT: clock
    d.ellipse((1, 242, 11, 252), fill=BRASS, outline=BRASS_END)
    rect(d, 6, 244, 6, 247, BRASS_END); rect(d, 6, 247, 8, 247, BRASS_END); px(d, 4, 244, BRASS_HI)
    s_strip(d, 16, 239, 16)                                                         # TRAVEL: station diamond
    for k in range(5):
        rect(d, 17 - k + 0, 242 + k, 17 + k, 242 + k, BRASS); rect(d, 17 - k, 250 - k, 17 + k, 250 - k, BRASS)
        px(d, 17 - k, 242 + k, BRASS_END); px(d, 17 + k, 242 + k, BRASS_END); px(d, 17 - k, 250 - k, BRASS_END); px(d, 17 + k, 250 - k, BRASS_END)
    px(d, 17, 246, BRASS_END); px(d, 16, 245, BRASS_HI)
    s_strip(d, 27, 239, 16, keep=lambda yy: (yy // 2) % 2 == 0)                    # DOTTED
    s_strip(d, 38, 239, 8)                                                          # END: rail stops in a buffer bar
    rect(d, 35, 247, 43, 249, BRASS); rect(d, 35, 247, 43, 247, BRASS_HI); rect(d, 35, 250, 43, 250, BRASS_END)
    px(d, 35, 247, BRASS_END); px(d, 43, 247, BRASS_END)
    s_strip(d, 213, 239, 16)                                                        # ACTION: square
    rect(d, 211, 244, 217, 250, BRASS_END); rect(d, 212, 245, 216, 249, BRASS); px(d, 212, 245, BRASS_HI)
    # card buttons 12x12 (drawn on the light header / right of the card)
    arrow = ["....##....", "...####...", "..######..", ".########.", "##########", "...####...", "...####...", "...####..."]
    for y, r in enumerate(arrow):
        for x, ch in enumerate(r):
            if ch == '#':
                px(d, 52 + x, 231 + y + 1, (92, 92, 100, 255)); px(d, 66 + x, 241 - y - 1 + 0, (92, 92, 100, 255))
    for k in range(8):                                                              # REMOVE: X
        for t in (0, 1):
            px(d, 53 + k + t, 245 + k, (46, 46, 52, 255)); px(d, 60 - k + t, 245 + k, (46, 46, 52, 255))
    s_socket(d, 66, 244, 10, 10, (72, 72, 80, 255))                                 # DUPLICATE: two cards
    rect(d, 68, 246, 73, 247, S_CH_HI); rect(d, 68, 250, 73, 251, S_CH_HI)
    # CARD_NEW 16x16
    rect(d, 79, 239, 94, 254, S_INK); rect(d, 80, 240, 93, 253, S_CARD_MED)
    rect(d, 80, 240, 93, 240, S_CARD_LIGHT); rect(d, 80, 240, 80, 253, S_CARD_LIGHT); rect(d, 81, 253, 93, 253, S_CARD_DARK)
    rect(d, 86, 243, 87, 250, S_INK); rect(d, 83, 246, 90, 247, S_INK)
    # condition chip pieces (16 tall)
    s_notch(d, 96, 239)                                                             # CONDITION_NEW 19x16
    for x in range(100, 114): s_chip_col(d, x, 239)
    rect(d, 114, 239, 114, 254, S_CH_WHITE)
    rect(d, 104, 246, 109, 247, S_CH_WHITE); rect(d, 106, 244, 107, 249, S_CH_WHITE)
    s_notch(d, 116, 239); s_chip_col(d, 120, 239); s_chip_col(d, 121, 239)          # LEFT 6x16
    s_chip_col(d, 123, 239)                                                         # MIDDLE 1x16
    for x in range(125, 143): s_chip_col(d, x, 239)                                 # ITEM 18x16: slot in a chip
    rect(d, 126, 240, 141, 253, (100, 100, 108, 255)); rect(d, 126, 240, 141, 240, S_CH_EDGE); rect(d, 126, 240, 126, 253, S_CH_EDGE)
    rect(d, 127, 253, 141, 253, S_CH_HI); rect(d, 141, 241, 141, 253, S_CH_HI)
    s_chip_col(d, 144, 239); rect(d, 145, 239, 145, 254, S_CH_WHITE); px(d, 145, 239, S_CH_EDGE)   # RIGHT 2x16
    rect(d, 147, 239, 147, 254, S_CH_EDGE); px(d, 147, 254, S_CH_WHITE); s_chip_col(d, 148, 239)   # LEFT_CLEAN 2x16
    rect(d, 151, 245, 158, 254, S_CH_EDGE); rect(d, 150, 246, 159, 253, S_CH_EDGE)  # APPEND 10x10
    rect(d, 151, 246, 158, 253, S_CH); rect(d, 151, 246, 158, 246, S_CH_HI); rect(d, 151, 253, 158, 253, S_CH_LO)
    s_plus(d, 154, 249, S_CH_WHITE); s_plus(d, 155, 249, S_CH_WHITE)
    for k in range(4):                                                              # SCROLL_LEFT / RIGHT 4x8
        rect(d, 161 + k, 250 - k, 161 + k, 251 + k, S_CH_HI); rect(d, 169 - k, 250 - k, 169 - k, 251 + k, S_CH_HI)
    for x0 in (171, 178):                                                           # POINTER_OFFSCREEN: two blocks
        rect(d, x0, 244, x0 + 5, 249, S_INK); rect(d, x0 + 1, 245, x0 + 4, 248, (238, 238, 238, 255))
        rect(d, x0 + 3, 247, x0 + 4, 248, (150, 150, 156, 255))
    rect(d, 185, 244, 198, 249, S_INK); rect(d, 186, 245, 198, 248, (238, 238, 238, 255))   # POINTER: arrow
    rect(d, 186, 247, 198, 248, (170, 170, 176, 255))
    for k in range(8):
        rect(d, 197 + k, 239 + k, 197 + k, 254 - k, S_INK)
        if k < 7:
            rect(d, 197 + k, 240 + k, 197 + k, 253 - k, (238, 238, 238, 255))
            rect(d, 197 + k, 247, 197 + k, 253 - k, (170, 170, 176, 255))
    img.save(os.path.join(OUT, 'schedule.png'))

    # schedule_2.png: SCHEDULE_EDITOR 256x89 (drawn at left-2, top+40), INACTIVE_SLOT, DATA_AREA pieces (our y 112)
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    s_bar(d, 3, 0, 252, 14)
    rect(d, 4, 14, 251, 74, S_INK)
    s_board(d, 5, 15, 37, 73); s_board(d, 219, 15, 250, 73)
    rect(d, 38, 15, 218, 73, S_CARD_MED)
    rect(d, 38, 15, 38, 73, S_FRAME_HI); rect(d, 218, 15, 218, 73, S_FRAME_LO)
    rect(d, 39, 15, 217, 15, S_CARD_LIGHT); rect(d, 39, 73, 217, 73, S_CARD_DARK)
    rect(d, 57, 24, 200, 40, S_CH_EDGE)                                             # type selector (scroll input)
    for x in range(58, 200): s_chip_col(d, x, 24, 17)
    rect(d, 200, 25, 200, 40, S_CH_WHITE)
    s_socket(d, 55, 47, 18, 18, S_CH)                                               # item slot
    rect(d, 79, 47, 200, 47, S_CARD_DARK); rect(d, 79, 64, 200, 64, S_CARD_LIGHT)    # data line rails
    for x in (80, 199): px(d, x, 49, S_CARD_LIGHT); px(d, x, 62, S_CARD_LIGHT)
    s_bar(d, 3, 74, 252, 88)
    s_socket(d, 0, 91, 18, 18, (70, 70, 78, 255))                                   # INACTIVE_SLOT
    # DATA_AREA (18 tall): START (0,112,2) MIDDLE (3,112,1) END (5,112,2) SPEECH (8,112,5)
    rect(d, 0, 112, 0, 129, S_CH_EDGE); px(d, 0, 129, S_CH_WHITE); s_chip_col(d, 1, 112, 18)
    s_chip_col(d, 3, 112, 18)
    s_chip_col(d, 5, 112, 18); rect(d, 6, 112, 6, 129, S_CH_WHITE); px(d, 6, 112, S_CH_EDGE)
    s_notch(d, 8, 112, 18); s_chip_col(d, 12, 112, 18)
    img.save(os.path.join(OUT, 'schedule_2.png'))


# ---- Ponder screen icons (ponder.png, 16x16 glyphs in a 16-wide grid; index = CreateGui.P_*) ----
# Our own pixels; layout/meaning follows Ponder's PonderGuiTextures (MIT code), never its art.
PONDER_ICONS = {
    'identify': ["................", "................", "....#####.......", "...##...##......",
                 "..##.....##.....", "..#..##...#.....", "..#.#.....#.....", "..#.......#.....",
                 "..##.....##.....", "...##...###.....", "....#####.###...", "...........###..",
                 "............###.", ".............##.", "................", "................"],
    'replay': ["................", "................", "......#####.....", "....##.....##...",
               "...#.........#..", "..#...........#.", "..#...........#.", "#####.........#.",
               ".###..........#.", "..#..........#..", "..............#.", "...#.........#..",
               "....##.....##...", "......#####.....", "................", "................"],
    'slow': ["................", "................", "................", "........####....",
             ".......#....#...", "......#..##..#..", "......#.#..#.#..", "..#...#.#.#..#..",
             "..#...#..##..#..", "...#..#.....#...", "...##..#####....", "..############..",
             ".##############.", "................", "................", "................"],
}
PONDER_ORDER = ['identify', 'left', 'close', 'right', 'replay', 'slow']   # append only


def gen_ponder():
    img = Image.new('RGBA', (256, 256), CLEAR)
    for i, name in enumerate(PONDER_ORDER):
        rows = PONDER_ICONS.get(name) or ICONS[name]
        assert len(rows) == 16 and all(len(r) == 16 for r in rows), name
        ox, oy = (i % 16) * 16, (i // 16) * 16
        for y, r in enumerate(rows):
            for x, ch in enumerate(r):
                if ch == '#':
                    img.putpixel((ox + x, oy + y), (238, 238, 238, 255))
                    if x + 1 < 16 and r[x + 1] == '.' and y + 1 < 16 and rows[y + 1][x + 1] == '.':
                        img.putpixel((ox + x + 1, oy + y + 1), (20, 20, 30, 170))
    img.save(os.path.join(OUT, 'ponder.png'))



gen_sequencer(); gen_widgets(); gen_icons()
gen_stock_keeper()
gen_ponder()
gen_schedule()
print('wrote sequencer.png, widgets.png, icons.png to', OUT)


# ---- Threshold Switch screen (threshold_switch.png) at Create's THRESHOLD_SWITCH* coordinates; own art ----
def gen_threshold_switch():
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 182, 103                       # THRESHOLD_SWITCH window
    BW = W - 9                            # body width; the arrow tab pokes out on the right of the footer
    rect(d, 0, 0, BW - 1, 13, OUTLINE)    # brass title bar
    rect(d, 1, 1, BW - 2, 12, BRASS); rect(d, 1, 1, BW - 2, 1, BRASS_HI); rect(d, 1, 12, BW - 2, 12, BRASS_LO)
    rect(d, BW - 3, 1, BW - 2, 12, BRASS_END)
    rect(d, 0, 14, BW - 1, 73, OUTLINE)   # brown board
    brown_board(d, 1, 15, BW - 2, 72)
    for ty in (22, 46):                   # the two torch sockets (Create draws the torches at x+23)
        rect(d, 22, ty, 39, ty + 17, G_LO); rect(d, 23, ty + 1, 39, ty + 17, G_WHITE); rect(d, 23, ty + 1, 38, ty + 16, G)
    fy0, fy1 = 74, H - 1                  # light grey footer: target item slot, flip + confirm go on top of it
    rect(d, 0, fy0, BW - 1, fy1, OUTLINE)
    rect(d, 1, fy0 + 1, BW - 2, fy1 - 1, F_BASE)
    rect(d, 1, fy0 + 1, BW - 2, fy0 + 1, F_HI); rect(d, 1, fy0 + 1, 1, fy1 - 1, F_HI)
    rect(d, 1, fy1 - 1, BW - 2, fy1 - 1, F_LO)
    rect(d, BW - 37, fy0 + 2, BW - 37, fy1 - 2, F_LO); rect(d, BW - 36, fy0 + 2, BW - 36, fy1 - 2, F_HI)
    rect(d, 12, 79, 29, 96, F_LO); rect(d, 13, 80, 29, 96, F_HI); rect(d, 13, 80, 28, 95, G)        # item slot
    for k in range(8):                    # arrow tab
        rect(d, BW, fy0 + 7 + k, BW + k, fy0 + 7 + k, F_BASE)
        rect(d, BW, fy0 + 22 - k, BW + k, fy0 + 22 - k, F_BASE)
        px(d, BW + k, fy0 + 7 + k, OUTLINE); px(d, BW + k, fy0 + 22 - k, OUTLINE)
    px(d, BW + 8, fy0 + 15, OUTLINE)
    # THRESHOLD_SWITCH_ITEMCOUNT_INPUTS (0,105,115,22): value plate + unit plate; MISC_INPUTS (0,129): one long plate
    for y, plates in ((105, ((3, 52), (56, 108))), (129, ((3, 108),))):
        for i, (x0, x1) in enumerate(plates):
            rect(d, x0 - 1, y + 1, x1 + 1, y + 20, OUTLINE)
            grey_box(d, x0, y + 2, x1, y + 19, tip=(i == 0))
        mx, my = plates[-1][1] - 2, y + 10        # up/down scroll mark on the right end
        rect(d, mx - 1, my - 3, mx + 1, my - 3, G_WHITE); rect(d, mx - 2, my - 2, mx + 2, my - 2, G_WHITE)
        rect(d, mx - 2, my + 2, mx + 2, my + 2, G_LO); rect(d, mx - 1, my + 3, mx + 1, my + 3, G_LO)
    # THRESHOLD_SWITCH_CURRENT_STATE (0,153,24,24): brass frame around the active torch
    rect(d, 0, 153, 23, 176, OUTLINE); rect(d, 1, 154, 22, 175, BRASS); rect(d, 1, 154, 22, 154, BRASS_HI)
    rect(d, 1, 175, 22, 175, BRASS_LO); rect(d, 3, 156, 20, 173, CLEAR)
    rect(d, 2, 155, 21, 155, BRASS_HI); rect(d, 2, 174, 21, 174, BRASS_LO)
    img.save(os.path.join(OUT, 'threshold_switch.png'))


gen_threshold_switch()


# ---- Linked Controller / Filter / Attribute Filter screens + Create's player-inventory panel (own art) ----
LC_BOARD_A, LC_BOARD_B, LC_BOARD_EDGE = (62, 62, 66, 255), (54, 54, 58, 255), (92, 92, 98, 255)
TAUPE_A, TAUPE_B, TAUPE_EDGE = (146, 130, 112, 255), (134, 118, 101, 255), (172, 158, 140, 255)
TEAL_GREY, TEAL_HI, TEAL_LO = (128, 140, 138, 255), (160, 172, 170, 255), (96, 106, 104, 255)
SLOT_FILL, SLOT_TL, SLOT_BR = (139, 139, 139, 255), (55, 55, 55, 255), (232, 232, 232, 255)
PANEL, PANEL_HI, PANEL_LO = (198, 198, 198, 255), (238, 238, 238, 255), (120, 120, 120, 255)


def g_checker(d, x0, y0, x1, y1, a, b):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px(d, x, y, b if (x + y) % 2 else a)


def g_title(d, x0, x1, y0=0, y1=13, kind='brass'):
    rect(d, x0, y0, x1, y1, OUTLINE)
    if kind == 'brass':
        rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, BRASS); rect(d, x0 + 1, y0 + 1, x1 - 1, y0 + 1, BRASS_HI)
        rect(d, x0 + 1, y1 - 1, x1 - 1, y1 - 1, BRASS_LO); rect(d, x1 - 2, y0 + 1, x1 - 1, y1 - 1, BRASS_END)
    else:
        rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, TEAL_GREY); rect(d, x0 + 1, y0 + 1, x1 - 1, y0 + 1, TEAL_HI)
        rect(d, x0 + 1, y1 - 1, x1 - 1, y1 - 1, TEAL_LO); rect(d, x1 - 2, y0 + 1, x1 - 1, y1 - 1, (70, 78, 76, 255))


def g_board(d, x0, y0, x1, y1, a, b, edge):
    rect(d, x0, y0, x1, y1, OUTLINE)
    g_checker(d, x0 + 1, y0, x1 - 1, y1, a, b)
    rect(d, x0 + 1, y0, x0 + 1, y1, edge); rect(d, x1 - 1, y0, x1 - 1, y1, OUTLINE)


def g_footer(d, W, y0, y1, divider_x):
    """light grey bar with a divider before the confirm socket and Create's arrow tab on the right"""
    rect(d, 0, y0, W - 9, y1, OUTLINE)
    rect(d, 1, y0 + 1, W - 10, y1 - 1, F_BASE)
    rect(d, 1, y0 + 1, W - 10, y0 + 1, F_HI); rect(d, 1, y0 + 1, 1, y1 - 1, F_HI)
    rect(d, 1, y1 - 1, W - 10, y1 - 1, F_LO)
    rect(d, divider_x, y0 + 2, divider_x, y1 - 2, F_LO); rect(d, divider_x + 1, y0 + 2, divider_x + 1, y1 - 2, F_HI)
    mid = (y0 + y1) // 2
    for k in range(8):
        rect(d, W - 9, mid - 7 + k, W - 9 + k, mid - 7 + k, F_BASE)
        rect(d, W - 9, mid + 7 - k, W - 9 + k, mid + 7 - k, F_BASE)
        px(d, W - 9 + k, mid - 7 + k, OUTLINE); px(d, W - 9 + k, mid + 7 - k, OUTLINE)
    px(d, W - 1, mid, OUTLINE)


def g_slot(d, x, y):
    """18x18 slot frame around an item drawn at (x, y)"""
    rect(d, x - 1, y - 1, x + 16, y + 16, SLOT_FILL)
    rect(d, x - 1, y - 1, x + 16, y - 1, SLOT_TL); rect(d, x - 1, y - 1, x - 1, y + 16, SLOT_TL)
    rect(d, x - 1, y + 16, x + 16, y + 16, SLOT_BR); rect(d, x + 16, y - 1, x + 16, y + 16, SLOT_BR)


def g_socket(d, x, y, w=18, h=18):
    """dark recess behind an icon button"""
    rect(d, x - 1, y - 1, x + w, y + h, F_LO); rect(d, x, y, x + w - 1, y + h - 1, (110, 110, 110, 255))


def gen_linked_controller():
    """Create's LINKED_CONTROLLER (179x109): brass bar, dark board with 6 key columns of 2 slots, footer"""
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 179, 109
    g_title(d, 0, W - 9)
    g_board(d, 0, 14, W - 9, 78, LC_BOARD_A, LC_BOARD_B, LC_BOARD_EDGE)
    rect(d, 107, 17, 107, 75, LC_BOARD_EDGE); rect(d, 108, 17, 108, 75, OUTLINE)     # WASD | jump+sneak divider
    x = 12
    for col in range(6):
        rect(d, x - 1, 20, x + 16, 30, (40, 40, 44, 255))                            # key cap the screen labels
        rect(d, x, 21, x + 15, 29, (196, 196, 190, 255)); rect(d, x, 21, x + 15, 21, (236, 236, 228, 255))
        rect(d, x, 29, x + 15, 29, (150, 150, 144, 255))
        for row in range(2):
            g_slot(d, x, 34 + row * 18)
        rect(d, x + 3, 51, x + 12, 51, (180, 60, 45, 255))                           # red link mark between the pair
        x += 24
        if col == 3:
            x += 11
    g_footer(d, W, 79, H - 1, W - 37)
    g_socket(d, 117, 85); g_socket(d, 146, 85)
    img.save(os.path.join(OUT, 'linked_controller.png'))


def gen_filters():
    """Create's FILTER (0,0 214x99) and ATTRIBUTE_FILTER (0,99 241x85)"""
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    # --- list filter ---
    W, H = 214, 99
    g_title(d, 0, W - 9, kind='grey')
    g_board(d, 0, 14, W - 9, 68, TAUPE_A, TAUPE_B, TAUPE_EDGE)
    rect(d, 21, 23, 184, 61, OUTLINE)                                               # frame round the 2x9 grid
    for row in range(2):
        for col in range(9):
            g_slot(d, 23 + col * 18, 25 + row * 18)
    g_footer(d, W, 69, H - 1, W - 37)
    for bx in (18, 36, 60, 78, 152, 181):
        g_socket(d, bx, 75)
    # --- attribute filter ---
    W, H, V = 241, 85, 99
    g_title(d, 0, W - 9, V, V + 13)
    g_board(d, 0, V + 14, W - 9, V + 54, TAUPE_A, TAUPE_B, TAUPE_EDGE)
    g_slot(d, 16, V + 27)
    grey_box(d, 39, V + 26, 175, V + 43, tip=True)                                 # attribute selector plate
    g_socket(d, 182, V + 26); g_socket(d, 200, V + 26)
    g_footer(d, W, V + 55, V + H - 1, W - 37)
    g_slot(d, 16, V + 62)
    for bx in (38, 56, 74, 179, 208):
        g_socket(d, bx, V + 61)
    img.save(os.path.join(OUT, 'filters.png'))


def gen_player_inventory():
    """Create's PLAYER_INVENTORY (176x108): slots at (8, 18) + row*18, hotbar at y 76"""
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 176, 100
    rect(d, 1, 0, W - 2, H - 1, OUTLINE); rect(d, 0, 1, W - 1, H - 2, OUTLINE)
    rect(d, 1, 1, W - 2, H - 2, PANEL)
    rect(d, 2, 1, W - 3, 2, PANEL_HI); rect(d, 1, 2, 2, H - 3, PANEL_HI)
    rect(d, 2, H - 3, W - 3, H - 2, PANEL_LO); rect(d, W - 3, 2, W - 2, H - 3, PANEL_LO)
    for row in range(3):
        for col in range(9):
            g_slot(d, 8 + col * 18, 18 + row * 18)
    rect(d, 7, 73, 168, 73, PANEL_LO)                                               # hotbar separator
    for col in range(9):
        g_slot(d, 8 + col * 18, 76)
    for k in range(5):                                                              # little notch under the panel
        rect(d, 80 + k, H - 1 + k, 95 - k, H - 1 + k, PANEL if k else PANEL_LO)
        px(d, 79 + k, H - 1 + k, OUTLINE); px(d, 96 - k, H - 1 + k, OUTLINE)
    img.save(os.path.join(OUT, 'player_inventory.png'))


gen_linked_controller()
gen_filters()
gen_player_inventory()


# ---- Schematics group: Schematic Table, Schematic prompt / edit, Schematicannon (own art at Create's AllGuiTextures
# sizes: SCHEMATIC_TABLE 214x85, SCHEMATIC_PROMPT 213x79, SCHEMATIC 192x123, SCHEMATICANNON_TOP 213x42 + _BOTTOM 213x99)
# and schematic_icons.png (Create's I_TOOL_* / schematicannon option icons, own pixels) ----
SC_BLUE, SC_BLUE_HI, SC_BLUE_LO = (84, 128, 200, 255), (150, 190, 240, 255), (44, 76, 136, 255)
SC_TRACK = (40, 34, 30, 255)


def sc_track(d, x, y, w, h):
    """dark recessed track a progress bar fills"""
    rect(d, x - 1, y - 1, x + w, y + h, OUTLINE)
    rect(d, x, y, x + w - 1, y + h - 1, SC_TRACK)
    rect(d, x, y + h - 1, x + w - 1, y + h - 1, (64, 54, 46, 255))


def sc_bar(d, x, y, w, h, base, hi, lo):
    rect(d, x, y, x + w - 1, y + h - 1, base)
    rect(d, x, y, x + w - 1, y + 1, hi)
    rect(d, x, y + h - 2, x + w - 1, y + h - 1, lo)
    for k in range(x + 3, x + w - 1, 6):
        rect(d, k, y + 3, k, y + h - 4, hi)


def gen_schematics():
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    # --- SCHEMATIC_TABLE (0,0 214x85) ---
    W, H = 214, 85
    g_title(d, 0, W - 9)
    g_board(d, 0, 14, W - 9, 48, BROWN_A, BROWN_B, BROWN_EDGE)
    g_socket(d, 20, 23)
    grey_box(d, 45, 23, 183, 40, tip=True)
    g_socket(d, 188, 23)
    g_footer(d, W, 49, H - 1, W - 60)
    g_slot(d, 21, 59); g_slot(d, 166, 59)
    g_socket(d, 44, 58)
    sc_track(d, 70, 59, 84, 16)
    # --- SCHEMATIC_TABLE_PROGRESS (0,88 84x16) ---
    sc_bar(d, 0, 88, 84, 16, SC_BLUE, SC_BLUE_HI, SC_BLUE_LO)
    # --- SCHEMATIC_PROMPT (0,106 213x79) ---
    V, W, H = 106, 213, 79
    g_title(d, 0, W - 9, V, V + 13)
    g_board(d, 0, V + 14, W - 9, V + 46, BROWN_A, BROWN_B, BROWN_EDGE)
    g_slot(d, 22, V + 24)
    rect(d, 46, V + 23, 183, V + 37, OUTLINE); rect(d, 47, V + 24, 182, V + 36, (24, 20, 16, 255))   # name field
    g_footer(d, W, V + 47, V + H - 1, W - 60)
    g_socket(d, 7, V + 53); g_socket(d, 158, V + 53)
    img.save(os.path.join(OUT, 'schematics.png'))

    # --- Schematicannon sheet ---
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W = 213
    g_board(d, 0, 0, W - 9, 41, LC_BOARD_A, LC_BOARD_B, LC_BOARD_EDGE)        # TOP (0,0 213x42): fuel + checklist printer
    rect(d, 0, 0, W - 9, 0, OUTLINE)
    g_slot(d, 15, 19); sc_track(d, 36, 19, 47, 16)
    g_slot(d, 112, 19); g_slot(d, 134, 19); sc_track(d, 154, 20, 16, 14); g_slot(d, 174, 19)
    for k in range(4):                                                         # arrow book -> list
        px(d, 152 - k, 26 - k, BRASS_HI); px(d, 152 - k, 26 + k, BRASS_HI)
    g_board(d, 0, 42, W - 9, 104, TAUPE_A, TAUPE_B, TAUPE_EDGE)              # BOTTOM (0,42 213x99)
    rect(d, 40, 50, 166, 61, (52, 52, 58, 255))                                # status line plate
    g_slot(d, 15, 65); g_slot(d, 171, 65)
    sc_track(d, 44, 64, 114, 16)
    for bx in (75, 93, 111):
        rect(d, bx - 1, 78, bx + 18, 84, OUTLINE)                              # indicator recess
        g_socket(d, bx, 85)
    g_footer(d, W, 105, 140, W - 37)
    for bx in (8, 33, 51, 69, 87, 111, 135, 159, 180):
        g_socket(d, bx, 111)
    sc_bar(d, 0, 144, 114, 16, (110, 200, 40, 255), (170, 236, 110, 255), (60, 140, 20, 255))   # PROGRESS
    sc_bar(d, 116, 144, 16, 14, (238, 232, 214, 255), (255, 255, 250, 255), (190, 180, 160, 255))  # CHECKLIST
    for k in range(26):                                                        # HIGHLIGHT (134,144 26x26)
        for t in range(2):
            a = (255, 236, 140, 230 - t * 90)
            px(d, 134 + k, 144 + t, a); px(d, 134 + k, 169 - t, a); px(d, 134 + t, 144 + k, a); px(d, 159 - t, 144 + k, a)
    sc_bar(d, 0, 162, 47, 16, (120, 120, 120, 255), (180, 180, 180, 255), (70, 70, 70, 255))        # FUEL
    sc_bar(d, 48, 162, 47, 16, (150, 70, 200, 255), (210, 140, 250, 255), (90, 30, 130, 255))       # FUEL_CREATIVE
    g_title(d, 0, 204 - 8, 180, 194)                                          # TITLE (0,180 205x15)
    img.save(os.path.join(OUT, 'schematics_2.png'))

    # --- SCHEMATIC edit screen (schematic_edit.png 0,0 192x123) ---
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 192, 123
    g_title(d, 0, W - 9)
    g_board(d, 0, 14, W - 9, 89, BROWN_A, BROWN_B, BROWN_EDGE)
    for fx in (48, 88, 128):
        rect(d, fx - 1, 23, fx + 36, 37, OUTLINE); rect(d, fx, 24, fx + 35, 36, (24, 20, 16, 255))
    grey_box(d, 45, 43, 162, 60, tip=True)
    grey_box(d, 45, 65, 162, 82, tip=True)
    g_footer(d, W, 90, H - 1, W - 37)
    g_socket(d, W - 33, H - 26)
    img.save(os.path.join(OUT, 'schematic_edit.png'))


SC_ICONS = [
    # 0 deploy: a box dropping onto a target
    ["................", "......####......", "......#..#......", "......####......", ".......##.......", "......####......",
     ".......##.......", "................", "..##........##..", "..#..........#..", "................", "......####......",
     "................", "..#..........#..", "..##........##..", "................"],
    # 1 move xz: four arrows
    ["................", ".......##.......", "......####......", ".....######.....", ".......##.......", "..#....##....#..",
     ".##....##....##.", "###############.", "###############.", ".##....##....##.", "..#....##....#..", ".......##.......",
     ".....######.....", "......####......", ".......##.......", "................"],
    # 2 move y: up and down arrows
    ["................", ".......##.......", "......####......", ".....######.....", "....########....", ".......##.......",
     ".......##.......", ".......##.......", ".......##.......", ".......##.......", ".......##.......", "....########....",
     ".....######.....", "......####......", ".......##.......", "................"],
    # 3 rotate: circular arrow round an axis
    ["................", ".....######.....", "...##......##...", "..#..........#..", ".#............#.", ".#.....##.....#.",
     ".#.....##......#", "#......##.....###", "#......##......#.", ".#.....##.......", ".#.....##.......", "..#..........#..",
     "...##......##...", ".....######.....", "................", "................"],
    # 4 mirror: two triangles facing a line
    ["................", ".......#........", ".......#........", ".#.....#.....#..", ".##....#....##..", ".###...#...###..",
     ".####..#..####..", ".#####.#.#####..", ".####..#..####..", ".###...#...###..", ".##....#....##..", ".#.....#.....#..",
     ".......#........", ".......#........", "................", "................"],
    None,  # 5 print = the kit's confirm tick
    # 6 don't replace: solid block with a shield bar
    ["................", "................", "..##########....", "..##########....", "..##########....", "..##########....",
     "..##########....", "..##########....", "..##########....", "..##########....", "..##########....", "..##########....",
     "................", "..##########....", "................", "................"],
    # 7 replace solid with solid
    ["................", "................", ".####.....####..", ".####.....####..", ".####..#..####..", ".####.##..####..",
     ".#############..", ".####.##..####..", ".####..#..####..", ".####.....####..", "................", "................",
     "................", "................", "................", "................"],
    # 8 replace solid with any
    ["................", "................", ".####.....####..", ".#..#.....####..", ".#..#..#..####..", ".#..#.##..####..",
     ".#..##########..", ".#..#.##..####..", ".####..#..####..", "..........####..", "................", "................",
     "................", "................", "................", "................"],
    # 9 replace solid with empty
    ["................", "................", ".#.#......####..", "..........####..", ".#.....#..####..", "......##..####..",
     ".#############..", "......##..####..", ".#.#...#..####..", "..........####..", "................", "................",
     "................", "................", "................", "................"],
    # 10 skip missing: arrow hopping over a gap
    ["................", "................", "....######......", "...#......#.....", "..#........#.#..", "..#.........##..",
     "..#........###..", "................", "####....######..", "#..#....#....#..", "#..#....#....#..", "####....######..",
     "................", "................", "................", "................"],
    # 11 protect block entities: chest with a lock
    ["................", "................", "..############..", "..#..........#..", "..#..........#..", "..############..",
     "..#....##....#..", "..#...#..#...#..", "..#...####...#..", "..#...####...#..", "..#..........#..", "..############..",
     "................", "................", "................", "................"],
    # 12 stop
    ["................", "................", "................", "....########....", "....########....", "....########....",
     "....########....", "....########....", "....########....", "....########....", "....########....", "................",
     "................", "................", "................", "................"],
    # 13 placement settings: sliders
    ["................", "................", "..#.....#.......", "..#.....#.......", "..#....###......", "..#....###......",
     ".###....#.......", ".###....#.....#.", "..#.....#....###", "..#.....#....###", "..#.....#.....#.", "..#.....#.....#.",
     "................", "................", "................", "................"],
    # 14 open folder
    ["................", "................", "..#####.........", ".#.....#####....", ".#.........#....", ".#.#########....",
     ".#.#.......#....", ".##.......#.....", ".#........#.....", ".##########.....", "................", "................",
     "................", "................", "................", "................"],
    None,  # 15 refresh = the kit's cycle arrows
    # 16 creative: a star
    ["................", ".......##.......", ".......##.......", "......####......", "......####......", "##############..",
     ".############...", "..##########....", "...########.....", "...########.....", "..####..####....", "..###....###....",
     ".##........##...", "................", "................", "................"],
]
SC_ICONS[5] = ICONS['confirm']
SC_ICONS[15] = ICONS['cycle']


def gen_schematic_icons():
    img = Image.new('RGBA', (256, 256), CLEAR)
    for i, rows in enumerate(SC_ICONS):
        rows = [r[:16].ljust(16, '.') for r in rows]
        ox, oy = (i % 16) * 16, (i // 16) * 16
        for y, r in enumerate(rows):
            for x, ch in enumerate(r):
                if ch != '#':
                    continue
                img.putpixel((ox + x, oy + y), WHITE)
                if x + 1 < 16 and r[x + 1] == '.' and y + 1 < 16 and rows[y + 1][x + 1] == '.':
                    img.putpixel((ox + x + 1, oy + y + 1), (40, 40, 40, 160))
    img.save(os.path.join(OUT, 'schematic_icons.png'))


gen_schematics()
gen_schematic_icons()


# ---- Equipment group (Create Legacy+ 11-30): toolbox, toolbelt radial, wand of symmetry, crafting blueprint,
# clipboard. Own pixel art at Create's AllGuiTextures sizes (TOOLBOX 188x171, WAND_OF_SYMMETRY 188x101,
# BLUEPRINT 179x109, CLIPBOARD 256x256), each in its own sheet at (0, 0). ----
EQ_WOOD_A, EQ_WOOD_B, EQ_WOOD_EDGE = (120, 78, 44, 255), (108, 69, 38, 255), (150, 104, 62, 255)
EQ_BLUE_A, EQ_BLUE_B, EQ_BLUE_EDGE, EQ_BLUE_LINE = (46, 86, 150, 255), (42, 80, 140, 255), (88, 130, 196, 255), (120, 160, 220, 255)
EQ_PAPER, EQ_PAPER_LINE, EQ_PAPER_EDGE = (246, 240, 222, 255), (214, 206, 184, 255), (196, 186, 160, 255)


def eq_round_panel(d, x0, y0, x1, y1, a, b, edge):
    """outlined checker panel with clipped corners"""
    g_board(d, x0, y0, x1, y1, a, b, edge)
    rect(d, x0 + 1, y1, x1 - 1, y1, OUTLINE)
    for (cx, cy) in ((x0, y0), (x1, y0), (x0, y1), (x1, y1)):
        px(d, cx, cy, CLEAR)


def gen_toolbox():
    """Create's TOOLBOX (188x171): brass title, wooden case, 8 compartments round a handle, confirm at (155, 147)"""
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 188, 171
    g_title(d, 0, W - 1)
    eq_round_panel(d, 0, 14, W - 1, 146, EQ_WOOD_A, EQ_WOOD_B, EQ_WOOD_EDGE)
    for y in range(20, 141, 6):                       # plank seams
        rect(d, 3, y, W - 4, y, EQ_WOOD_B)
    # inner tray the compartments sit in
    rect(d, 36, 24, 146, 130, OUTLINE)
    rect(d, 37, 25, 145, 129, (92, 58, 31, 255))
    rect(d, 37, 25, 145, 25, (70, 44, 22, 255))
    # handle across the middle
    rect(d, 70, 74, 112, 81, OUTLINE)
    rect(d, 71, 75, 111, 80, BRASS)
    rect(d, 71, 75, 111, 75, BRASS_HI)
    rect(d, 71, 80, 111, 80, BRASS_LO)
    for hx in (66, 112):
        rect(d, hx, 70, hx + 4, 85, OUTLINE)
        rect(d, hx + 1, 71, hx + 3, 84, (150, 150, 150, 255))
    for (sx, sy) in ((49, 37), (82, 31), (115, 37), (121, 70), (115, 103), (82, 109), (49, 103), (43, 70)):
        rect(d, sx - 3, sy - 3, sx + 18, sy + 18, OUTLINE)
        rect(d, sx - 2, sy - 2, sx + 17, sy + 17, (64, 40, 20, 255))
        g_slot(d, sx, sy)
    # footer beside the inventory panel, with the confirm socket
    rect(d, 146, 147, W - 1, H - 1, OUTLINE)
    rect(d, 147, 147, W - 2, H - 2, F_BASE)
    rect(d, 147, 147, W - 2, 147, F_HI)
    rect(d, 147, H - 2, W - 2, H - 2, F_LO)
    g_socket(d, 155, 147 + 3 - 3)
    img.save(os.path.join(OUT, 'toolbox.png'))


TB_ICONS = {
    'deposit': ["................", "................", "......####......", ".....#....#.....", "..############..",
                "..#..........#..", "..#....##....#..", "..#...####...#..", "..#..######..#..", "..#....##....#..",
                "..#....##....#..", "..############..", "................", "................", "................",
                "................"],
    'disable': ["................", "................", ".....######.....", "....#......#....", "...#......##....",
                "..#......##.#...", "..#.....##..#...", "..#....##...#...", "..#...##....#...", "..#..##.....#...",
                "...###.....#....", "....#......#....", ".....######.....", "................", "................",
                "................"],
    'unequip': ["................", "................", "....#######.....", "...#.......#....", "...#.......##...",
                "...#......####..", "...#.......##...", "...#............", "............#...", "...##.......#...",
                "..####......#...", "...##.......#...", "....#.......#...", ".....#######....", "................",
                "................"],
}


def gen_toolbelt():
    """Create's TOOLBELT_* radial slots: slot (0,0 22x22), highlight (24,0 24x24), empty (48,0), inactive (72,0);
    icons 16x16 at y 24: deposit (0), disable (16), unequip (32)"""
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)

    def ring(x, y, s, fill, edge, hi):
        rect(d, x + 1, y, x + s - 2, y + s - 1, edge); rect(d, x, y + 1, x + s - 1, y + s - 2, edge)
        rect(d, x + 1, y + 1, x + s - 2, y + s - 2, fill)
        rect(d, x + 2, y + 1, x + s - 3, y + 1, hi)

    ring(0, 0, 22, (60, 60, 64, 210), OUTLINE, (110, 110, 116, 230))
    rect(d, 25, 0, 46, 0, BRASS_HI); rect(d, 24, 1, 47, 22, BRASS); rect(d, 25, 23, 46, 23, BRASS_LO)
    rect(d, 26, 2, 45, 21, CLEAR)
    ring(48, 0, 22, (40, 40, 44, 110), (30, 30, 34, 160), (60, 60, 66, 140))
    ring(72, 0, 22, (70, 40, 40, 190), OUTLINE, (110, 70, 70, 210))
    for i, name in enumerate(('deposit', 'disable', 'unequip')):
        rows = TB_ICONS[name]
        for y, r in enumerate(rows):
            for x, ch in enumerate(r):
                if ch == '#':
                    img.putpixel((i * 16 + x, 24 + y), WHITE)
                    if x + 1 < 16 and r[x + 1] == '.' and y + 1 < 16 and rows[y + 1][x + 1] == '.':
                        img.putpixel((i * 16 + x + 1, 24 + y + 1), (40, 40, 40, 160))
    img.save(os.path.join(OUT, 'toolbelt.png'))


def gen_symmetry_wand():
    """Create's WAND_OF_SYMMETRY (188x101): title, preview window left, two selector plates at x 45, confirm (155, 77)"""
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 188, 101
    g_title(d, 0, W - 1)
    eq_round_panel(d, 0, 14, W - 1, 70, LC_BOARD_A, LC_BOARD_B, LC_BOARD_EDGE)
    rect(d, 8, 19, 38, 61, OUTLINE)                   # mirror preview window
    rect(d, 9, 20, 37, 60, (28, 34, 46, 255))
    for k in range(9, 38, 4):
        px(d, k, 59, (60, 70, 90, 255))
    for y0 in (21, 43):
        grey_box(d, 45, y0, 153, y0 + 17, tip=True)
    g_footer(d, W, 71, H - 1, W - 37)
    g_socket(d, 155, 77)
    img.save(os.path.join(OUT, 'symmetry_wand.png'))


def gen_blueprint():
    """Create's BLUEPRINT (179x109): blueprint-blue board, 3x3 grid at (29, 21), result (123, 40), secondary (135, 57)"""
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 179, 109
    g_title(d, 0, W - 9, kind='grey')
    eq_round_panel(d, 0, 14, W - 9, 78, EQ_BLUE_A, EQ_BLUE_B, EQ_BLUE_EDGE)
    for x in range(8, W - 12, 8):                     # drafting grid lines
        rect(d, x, 16, x, 76, EQ_BLUE_B)
    for y in range(20, 76, 8):
        rect(d, 3, y, W - 12, y, EQ_BLUE_B)
    rect(d, 26, 18, 84, 76, EQ_BLUE_LINE)
    rect(d, 27, 19, 83, 75, EQ_BLUE_A)
    for r in range(3):
        for c in range(3):
            g_slot(d, 29 + c * 18, 21 + r * 18)
    # arrow to the result
    rect(d, 92, 46, 110, 49, EQ_BLUE_LINE)
    for k in range(6):
        rect(d, 110 + k, 42 + k, 110 + k, 53 - k, EQ_BLUE_LINE)
    rect(d, 119, 36, 142, 59, EQ_BLUE_LINE)
    rect(d, 120, 37, 141, 58, EQ_BLUE_A)
    g_slot(d, 123, 40)
    g_slot(d, 135, 57)
    g_footer(d, W, 79, H - 1, W - 37)
    g_socket(d, 117, 85); g_socket(d, 146, 85)
    img.save(os.path.join(OUT, 'blueprint.png'))


def gen_clipboard():
    """Create's CLIPBOARD sheet (256x256): the board 166x206 at (0,0) with paper (12..153, 24..193),
    checkbox sprites 8x8 at (0,210) unchecked and (10,210) checked"""
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 166, 206
    rect(d, 2, 6, W - 3, H - 1, OUTLINE); rect(d, 0, 8, W - 1, H - 3, OUTLINE)
    g_checker(d, 2, 8, W - 3, H - 3, EQ_WOOD_A, EQ_WOOD_B)
    rect(d, 2, 8, W - 3, 8, EQ_WOOD_EDGE); rect(d, 2, 8, 2, H - 3, EQ_WOOD_EDGE)
    rect(d, 2, H - 3, W - 3, H - 3, (80, 50, 26, 255))
    # paper with a shadow and ruled lines
    rect(d, 13, 25, 154, 194, (70, 46, 24, 255))
    rect(d, 11, 23, 152, 192, EQ_PAPER_EDGE)
    rect(d, 12, 24, 151, 191, EQ_PAPER)
    for y in range(38, 190, 12):
        rect(d, 16, y, 147, y, EQ_PAPER_LINE)
    # metal clip
    rect(d, 58, 0, 107, 15, OUTLINE)
    rect(d, 59, 1, 106, 14, (168, 168, 172, 255))
    rect(d, 59, 1, 106, 2, (222, 222, 226, 255))
    rect(d, 59, 13, 106, 14, (110, 110, 116, 255))
    rect(d, 76, 4, 89, 8, OUTLINE); rect(d, 77, 5, 88, 7, (60, 60, 64, 255))
    # checkboxes
    for i, checked in enumerate((False, True)):
        x = i * 10
        rect(d, x, 210, x + 7, 217, (90, 80, 64, 255))
        rect(d, x + 1, 211, x + 6, 216, EQ_PAPER)
        if checked:
            for (cx, cy) in ((1, 4), (2, 5), (3, 6), (4, 5), (5, 4), (6, 3), (6, 2), (2, 4), (3, 5), (5, 3)):
                px(d, x + cx, 210 + cy, (40, 130, 60, 255))
    img.save(os.path.join(OUT, 'clipboard.png'))


gen_toolbox()
gen_toolbelt()
gen_symmetry_wand()
gen_blueprint()
gen_clipboard()


# ---- Legacy+ completion group (her ask 11-30): Redstone Requester / Factory Gauge order screens (legacyplus.png
# 0,0 and 0,100, 200x98), the small text window (0,200 200x54) and the Handheld Worldshaper (worldshaper.png 200x118) ----
def gen_legacyplus():
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 200, 98
    for v, gauge in ((0, False), (100, True)):
        g_title(d, 0, W - 1, v, v + 13)
        g_board(d, 0, v + 14, W - 1, v + H - 1, LC_BOARD_A, LC_BOARD_B, LC_BOARD_EDGE)
        rect(d, 0, v + H - 1, W - 1, v + H - 1, OUTLINE)
        rect(d, 17, v + 25, 182, v + 45, OUTLINE)                                  # frame round the order row
        for i in range(9):
            g_slot(d, 20 + i * 18, v + 28)
        if gauge:
            g_slot(d, 20, v + 70)                                                  # target item
            rect(d, 44, v + 76, 92, v + 77, LC_BOARD_EDGE)                         # arrow to the address
            for k in range(3):
                px(d, 92 + k, v + 75 + k - 1 if k < 2 else v + 76, LC_BOARD_EDGE)
        ax = 104 if gauge else 46
        grey_box(d, ax - 3, v + 69, 190, v + 84, tip=True)
    # text window
    W, H, V = 200, 54, 200
    g_title(d, 0, W - 1, V, V + 13)
    g_board(d, 0, V + 14, W - 1, V + H - 1, LC_BOARD_A, LC_BOARD_B, LC_BOARD_EDGE)
    rect(d, 0, V + H - 1, W - 1, V + H - 1, OUTLINE)
    for k in range(2):
        grey_box(d, 83, V + 16 + k * 17, 192, V + 30 + k * 17, tip=True)
    img.save(os.path.join(OUT, 'legacyplus.png'))


def gen_worldshaper():
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    W, H = 200, 118
    g_title(d, 0, W - 1, 0, 13)
    g_board(d, 0, 14, W - 1, H - 1, LC_BOARD_A, LC_BOARD_B, LC_BOARD_EDGE)
    rect(d, 0, H - 1, W - 1, H - 1, OUTLINE)
    grey_box(d, 70, 18, 190, 33, tip=True)
    for i in range(3):
        grey_box(d, 70 + i * 41, 38, 107 + i * 41, 53, tip=i == 0)
    grey_box(d, 70, 58, 190, 73, tip=True)
    grey_box(d, 70, 78, 190, 93, tip=True)
    rect(d, 6, 98, W - 7, 98, LC_BOARD_EDGE)
    img.save(os.path.join(OUT, 'worldshaper.png'))


gen_legacyplus()
gen_worldshaper()


# ---- Factory Gauge screen (factory_gauge.png) at Create's FACTORY_GAUGE_RECIPE (32,0 192x96), _RESTOCK (32,112 192x40),
# _BOTTOM (32,176 200x64) coordinates; slot frame for the link icon at (0,0). Own art: slate title, plank board,
# a cardboard box holding the 3x3 recipe, the address on a paper tag on a string, Create-style footer.
FG_SLATE, FG_SLATE_HI, FG_SLATE_LO = (96, 126, 152, 255), (132, 160, 184, 255), (70, 94, 116, 255)
FG_WOOD_A, FG_WOOD_B, FG_WOOD_SEAM = (124, 84, 58, 255), (114, 76, 52, 255), (92, 60, 40, 255)
FG_CARD, FG_CARD_HI, FG_CARD_LO, FG_CARD_IN = (204, 164, 116, 255), (230, 196, 150, 255), (160, 120, 80, 255), (182, 142, 98, 255)
FG_TAG, FG_TAG_LO = (246, 242, 228, 255), (206, 198, 176, 255)


def fg_wood(d, x0, y0, x1, y1):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            c = FG_WOOD_SEAM if (y - y0) % 8 == 7 else (FG_WOOD_B if (x * 3 + (y // 8) * 11) % 13 < 2 else FG_WOOD_A)
            px(d, x, y, c)
    rect(d, x0, y0, x0, y1, OUTLINE); rect(d, x1, y0, x1, y1, OUTLINE)


def fg_title(d, x0, y0, x1, y1):
    rect(d, x0, y0, x1, y1, OUTLINE)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, FG_SLATE)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y0 + 1, FG_SLATE_HI)
    rect(d, x0 + 1, y1 - 1, x1 - 1, y1 - 1, FG_SLATE_LO)


def fg_cell(d, x, y):
    """recessed cardboard cell round an item drawn at (x, y)"""
    rect(d, x - 1, y - 1, x + 16, y + 16, FG_CARD_LO)
    rect(d, x, y, x + 16, y + 16, FG_CARD_IN)
    rect(d, x, y + 16, x + 16, y + 16, FG_CARD_HI); rect(d, x + 16, y, x + 16, y + 16, FG_CARD_HI)


def fg_box(d, x0, y0, x1, y1):
    """open cardboard box: flaps left/right, a lip at the bottom"""
    rect(d, x0, y0, x1, y1, OUTLINE)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, FG_CARD)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y0 + 1, FG_CARD_HI)
    rect(d, x0 + 1, y1 - 1, x1 - 1, y1 - 1, FG_CARD_LO)
    for fx in (x0 - 6, x1 + 1):                                      # side flaps
        rect(d, fx, y0 - 2, fx + 5, y1 - 6, OUTLINE)
        rect(d, fx + 1, y0 - 1, fx + 4, y1 - 7, FG_CARD_HI)
        rect(d, fx + 4 if fx < x0 else fx + 1, y0 - 1, fx + 4 if fx < x0 else fx + 1, y1 - 7, FG_CARD_LO)
    rect(d, x0 + 8, y1 - 3, x0 + 9, y1 - 2, FG_CARD_LO); rect(d, x0 + 13, y1 - 3, x0 + 14, y1 - 2, FG_CARD_LO)


def gen_factory_gauge():
    import math
    img = Image.new('RGBA', (256, 256), CLEAR)
    d = ImageDraw.Draw(img)
    g_slot(d, 1, 1)                                                  # link icon frame at (0,0) 18x18
    X = 32
    # --- recipe board 192x96 ---
    fg_title(d, X, 0, X + 191, 13)
    fg_wood(d, X, 14, X + 191, 95)
    fg_box(d, X + 62, 22, X + 133, 92)
    for r in range(3):
        for c in range(3):
            fg_cell(d, X + 68 + c * 20, 28 + r * 20)
    rect(d, X + 140, 54, X + 147, 57, (84, 54, 36, 255))             # arrow to the output
    for k in range(5):
        rect(d, X + 148 + k, 51 + k, X + 148 + k, 61 - k, (84, 54, 36, 255))
    g_slot(d, X + 160, 48)
    grey_box(d, X + 5, 26, X + 26, 41)                               # target amount plate
    # --- restock board 192x40 (the recipe title strip is drawn above it) ---
    fg_wood(d, X, 112, X + 191, 151)
    fg_box(d, X + 82, 112 + 6, X + 105, 112 + 35)
    fg_cell(d, X + 88, 112 + 12)
    grey_box(d, X + 5, 112 + 12, X + 26, 112 + 27)
    # --- bottom 200x64: address tag + footer ---
    Y = 176
    fg_wood(d, X, Y, X + 191, Y + 33)
    for k in range(10):                                              # string from a nail to the tag
        px(d, X + 10 + k, Y + 6 + (k * k) // 12, (140, 110, 80, 255))
        px(d, X + 10 + k, Y + 7 + (k * k) // 12, (96, 70, 50, 255))
    rect(d, X + 9, Y + 5, X + 10, Y + 6, (60, 60, 64, 255))
    rect(d, X + 30, Y + 9, X + 168, Y + 25, OUTLINE)
    rect(d, X + 31, Y + 10, X + 167, Y + 24, FG_TAG)
    rect(d, X + 31, Y + 24, X + 167, Y + 24, FG_TAG_LO)
    for k in range(4):                                               # tag's cut corner + eyelet
        rect(d, X + 30 - k, Y + 13 + k, X + 30 - k, Y + 21 - k, FG_TAG if k else OUTLINE)
        px(d, X + 30 - k, Y + 13 + k, OUTLINE); px(d, X + 30 - k, Y + 21 - k, OUTLINE)
    rect(d, X + 31, Y + 16, X + 32, Y + 17, (140, 110, 80, 255))
    foot = Image.new('RGBA', (200, 32), CLEAR)                       # g_footer draws from x 0: draw it aside, then place it
    g_footer(ImageDraw.Draw(foot), 200, 0, 31, 140)
    img.alpha_composite(foot, (X, Y + 32))
    g_slot(d, X + 68, Y + 40)                                         # open promises
    for a in range(12):                                              # little clock before it
        px(d, X + 58 + int(round(3.5 * math.cos(a * math.pi / 6))), Y + 47 + int(round(3.5 * math.sin(a * math.pi / 6))), (120, 120, 120, 255))
    rect(d, X + 58, Y + 45, X + 58, Y + 47, (120, 120, 120, 255)); rect(d, X + 58, Y + 47, X + 60, Y + 47, (120, 120, 120, 255))
    grey_box(d, X + 97, Y + 40, X + 124, Y + 55, tip=True)            # promise expiry input
    g_socket(d, X + 200 - 55, Y + 64 - 25); g_socket(d, X + 200 - 33, Y + 64 - 25)
    img.save(os.path.join(OUT, 'factory_gauge.png'))


gen_factory_gauge()
