#!/usr/bin/env python3
"""Loconautics bogey building (indev.472) -> Create Legacy+: OUR OWN item art (upstream art is ARR), item models, recipes.
Greyscale 16x16 icons, tinted in game per colour (BogeyPieces.tint). Run from the repo root."""
import json, os
from PIL import Image, ImageDraw

A = 'src/main/resources/assets/create'
DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'silver', 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'black']
COLORS = DYES + ['andesite', 'brass', 'copper', 'industrial', 'zinc']
DYE_ORE = {d: 'dye' + ''.join(w.capitalize() for w in ('light_gray' if d == 'silver' else d).split('_')) for d in DYES}
PIECES = ['coupling_rods', 'piston_set', 'valve_motion', 'piston_frame', 'bogey_chassis']
HI, MID, LO, DK = (235, 235, 235, 255), (190, 190, 190, 255), (140, 140, 140, 255), (80, 80, 80, 255)

def icon(name, draw_fn):
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0)); d = ImageDraw.Draw(im); draw_fn(d)
    os.makedirs(A + '/textures/item/loconautics', exist_ok=True); im.save(A + f'/textures/item/loconautics/{name}.png')

def rods(d):      # two coupling rods with big-end bosses
    for y in (5, 10):
        d.rectangle([2, y, 13, y + 1], fill=MID); d.line([2, y, 13, y], fill=HI)
        for x in (2, 12): d.rectangle([x - 1, y - 1, x + 1, y + 2], fill=LO); d.point([x, y], fill=DK)
def pistons(d):   # cylinder with rod and crosshead
    d.rectangle([1, 4, 8, 11], fill=MID); d.line([1, 4, 8, 4], fill=HI); d.rectangle([1, 11, 8, 11], fill=LO)
    d.rectangle([2, 5, 2, 10], fill=LO); d.rectangle([9, 7, 13, 8], fill=HI); d.rectangle([13, 6, 15, 9], fill=LO)
def valve(d):     # Walschaerts-ish link and rods
    d.line([1, 12, 8, 6], fill=MID, width=2); d.line([8, 6, 14, 6], fill=HI); d.rectangle([7, 3, 9, 9], outline=LO)
    d.line([8, 9, 12, 13], fill=MID); d.point([[1, 12], [14, 6], [12, 13]], fill=DK)
def frame(d):     # saddle plate with two webs
    d.rectangle([1, 10, 14, 12], fill=MID); d.line([1, 10, 14, 10], fill=HI)
    for x in (2, 12): d.rectangle([x, 4, x + 1, 10], fill=LO)
    d.rectangle([4, 6, 11, 7], fill=MID)
def chassis(d):   # side frame plate with axle-box cut-outs
    d.rectangle([0, 4, 15, 10], fill=MID); d.line([0, 4, 15, 4], fill=HI); d.line([0, 10, 15, 10], fill=LO)
    for x in (3, 9): d.rectangle([x, 8, x + 3, 11], fill=(0, 0, 0, 0)); d.rectangle([x, 7, x + 3, 7], fill=LO)
def wheel(d):     # spoked driving wheel
    d.ellipse([1, 1, 14, 14], outline=LO, width=2); d.ellipse([2, 2, 13, 13], outline=HI)
    for a, b in [((7, 3), (8, 12)), ((3, 7), (12, 8)), ((4, 4), (11, 11)), ((11, 4), (4, 11))]: d.line([a, b], fill=MID)
    d.ellipse([6, 6, 9, 9], fill=LO); d.point([10, 9], fill=HI)

for n, f in [('coupling_rods', rods), ('piston_set', pistons), ('valve_motion', valve), ('piston_frame', frame), ('bogey_chassis', chassis), ('train_wheel', wheel)]:
    icon(n, f)

def model(name, tex):
    json.dump({'parent': 'item/generated', 'textures': {'layer0': 'create:item/loconautics/' + tex}}, open(A + f'/models/item/{name}.json', 'w'), indent=1)
for c in COLORS:
    for p in PIECES: model(f'{c}_{p}', p)
    if c != 'industrial': model(f'{c}_train_wheel', 'train_wheel')

R = A + '/recipes/loconautics_pieces'; os.makedirs(R, exist_ok=True)
ROD, SHEET = {'type': 'forge:ore_dict', 'ore': 'rodIndustrialIron'}, {'item': 'create:industrial_iron_sheet'}
SHAPES = {'bogey_chassis': ['SSS', 'RR ', 'SSS'], 'coupling_rods': ['R', 'S', 'R'], 'piston_frame': ['SRS', 'SS '],
          'piston_set': ['SRS', 'S  '], 'valve_motion': ['RSR', 'SS ']}   # upstream patterns, short rows padded for 1.12
for p, pat in SHAPES.items():
    json.dump({'type': 'forge:ore_shaped', 'pattern': pat, 'key': {'R': ROD, 'S': SHEET}, 'result': {'item': f'create:industrial_{p}'}}, open(f'{R}/industrial_{p}.json', 'w'), indent=1)
for d in DYES:
    for p in PIECES + ['train_wheel']:
        base = 'create:train_wheel' if p == 'train_wheel' else f'create:industrial_{p}'
        json.dump({'type': 'forge:ore_shapeless', 'ingredients': [{'item': base}, {'type': 'forge:ore_dict', 'ore': DYE_ORE[d]}],
                   'result': {'item': f'create:{d}_{p}'}}, open(f'{R}/{d}_{p}_with_dye.json', 'w'), indent=1)
print('ok')
