#!/usr/bin/env python3
"""Going Nuclear port assets: our OWN art (the original mod is All Rights Reserved; nothing of it is copied).
Drawn after its look in gameplay footage: grey concrete reactor casing, framed glass with diagonal glints, glowing
cyan fuel rods, dark graphite, brass lattice stacks, dark steel turbine casing with brass plates, brass-rimmed fan.
Writes textures, blockstates, models, lang and recipes. Run from the repo root: python3 tools/gen_going_nuclear.py"""
import json, os, random, re, math
from PIL import Image, ImageDraw

A = 'src/main/resources/assets/create'
TB, TI = A + '/textures/block/nuclear', A + '/textures/item/nuclear'
R = random.Random(1209)


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=1)


def shade(c, d):
    return tuple(max(0, min(255, v + d)) for v in c[:3]) + ((c[3],) if len(c) > 3 else (255,))


def noisy(base, amp, size=16):
    im = Image.new('RGBA', (size, size))
    for x in range(size):
        for y in range(size):
            im.putpixel((x, y), shade(base, R.randint(-amp, amp)))
    return im


def border(im, col, w=1):
    d = ImageDraw.Draw(im)
    s = im.size[0]
    for i in range(w):
        d.rectangle([i, i, s - 1 - i, s - 1 - i], outline=col)
    return im


CONCRETE, DARK = (112, 108, 102), (70, 66, 62)
BRASS, BRASS_D, BRASS_L = (196, 150, 64), (140, 100, 40), (236, 200, 110)
STEEL, STEEL_D = (60, 66, 74), (38, 42, 48)


def casing():
    im = noisy(CONCRETE, 7)
    border(im, DARK)
    d = ImageDraw.Draw(im)
    d.line([1, 8, 14, 8], fill=shade(CONCRETE, -14))           # panel seam
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):           # bolts
        im.putpixel((x, y), shade(CONCRETE, 28)); im.putpixel((x + 1 if x < 8 else x - 1, y), shade(CONCRETE, -20))
    return im


def glass():
    im = Image.new('RGBA', (16, 16), (175, 220, 240, 38))
    for k in (2, 9):                                            # faint diagonal glints
        for i in range(16):
            x, y = i, k + 7 - i
            if 0 <= y < 16:
                im.putpixel((x, y), (240, 250, 255, 95 if k == 2 else 70))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(46, 34, 22, 170))   # thin mullions between panes
    return im


def channel(lit):
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=STEEL_D + (255,))
    d.rectangle([1, 1, 14, 14], outline=STEEL + (255,))
    d.rectangle([0, 0, 15, 1], fill=STEEL + (255,)); d.rectangle([0, 14, 15, 15], fill=STEEL + (255,))
    rod = (70, 225, 255) if lit else (62, 110, 124)
    for x in (3, 6, 9, 12):
        for y in range(2, 14):
            c = (200, 255, 255) if (lit and y % 4 == 1) else rod
            im.putpixel((x, y), c); im.putpixel((x + 1, y), shade(c, -40 if not lit else -25))
        if lit:
            for y in range(3, 13, 3):
                im.putpixel((x, y), (235, 255, 255, 255))
    for x in (2, 5, 8, 11, 14):                                 # spacer grid
        im.putpixel((x, 5), STEEL + (255,)); im.putpixel((x, 10), STEEL + (255,))
    return im


def graphite():
    im = noisy((44, 44, 48), 4)
    d = ImageDraw.Draw(im)
    for y in (0, 8):
        d.line([0, y, 15, y], fill=(24, 24, 28))
    for x, y0 in ((0, 0), (8, 0), (4, 8), (12, 8)):
        d.line([x, y0, x, y0 + 7], fill=(24, 24, 28))
    for x, y in ((2, 2), (10, 3), (6, 11), (13, 12)):
        im.putpixel((x, y), (80, 80, 88))
    return im


def rod_drive_top():
    im = noisy((120, 124, 128), 5)
    border(im, STEEL_D)
    d = ImageDraw.Draw(im)
    for i in range(16):
        for j in range(16):
            r = math.hypot(i - 7.5, j - 7.5)
            if 5 <= r <= 6.6:
                im.putpixel((i, j), (230, 190, 40) if ((i + j) // 2) % 2 else (40, 36, 30))
            elif r < 3.2:
                im.putpixel((i, j), (70, 74, 80) if r > 2 else (40, 44, 48))
    return im


def rod_drive_side():
    im = casing()
    d = ImageDraw.Draw(im)
    d.rectangle([6, 1, 9, 14], fill=STEEL_D)
    d.line([7, 2, 7, 13], fill=(110, 116, 124))
    return im


def controller_front():
    im = casing()
    d = ImageDraw.Draw(im)
    d.rectangle([2, 2, 13, 11], fill=(30, 22, 14))
    d.rectangle([3, 3, 12, 10], fill=(10, 24, 14))
    for x in range(3, 13):                                       # green trace on the CRT
        y = int(7 + 2 * math.sin(x * 0.9))
        im.putpixel((x, y), (90, 255, 120))
    im.putpixel((11, 4), (230, 60, 40)); im.putpixel((9, 4), (90, 255, 120))
    d.rectangle([3, 12, 12, 13], fill=BRASS_D)
    return im


def nozzle(mode):
    band = [(60, 120, 230), (220, 70, 50), (230, 200, 60), (235, 235, 235)][mode]
    im = casing()
    for i in range(16):
        for j in range(16):
            r = math.hypot(i - 7.5, j - 7.5)
            if r <= 6.8:
                im.putpixel((i, j), BRASS if r > 5.6 else band if r > 4.2 else STEEL if r > 3 else (24, 26, 30))
            if 5.6 < r <= 6.8 and (i + j) % 5 == 0:
                im.putpixel((i, j), BRASS_D)
    return im


def wood(base=(92, 62, 38)):
    im = noisy(base, 6)
    for y in (4, 9, 13):
        for x in range(16):
            im.putpixel((x, y), shade(base, -18))
    border(im, (56, 38, 22))
    ImageDraw.Draw(im).line([1, 1, 14, 1], fill=BRASS)
    return im


def desk_top():
    im = noisy((176, 150, 104), 5)
    border(im, BRASS_D)
    d = ImageDraw.Draw(im)
    for i, c in enumerate([(70, 200, 80), (220, 60, 40), (60, 120, 230), (230, 200, 60)]):
        d.rectangle([2 + i * 3, 3, 3 + i * 3, 4], fill=c)
    d.rectangle([2, 7, 13, 12], fill=(40, 34, 26))
    for x in range(3, 13, 2):
        d.rectangle([x, 8, x, 11], fill=(150, 150, 150))
    return im


def desk_screen():
    im = Image.new('RGBA', (16, 16), (34, 26, 18, 255))
    d = ImageDraw.Draw(im)
    d.rectangle([1, 1, 14, 14], fill=(8, 22, 12))
    for x in range(2, 14):
        im.putpixel((x, int(8 + 3 * math.sin(x * 0.8))), (90, 255, 120))
        im.putpixel((x, int(5 + math.sin(x * 1.7))), (60, 200, 255))
    d.rectangle([2, 12, 13, 13], fill=(30, 80, 40))
    return im


def lattice():
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            im.putpixel((x, y), shade(BRASS, -10 if (x + y) % 3 == 0 else 10))
    return im


def turbine_casing():
    im = noisy(STEEL, 4)
    border(im, STEEL_D)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 1, 14, 1], fill=shade(STEEL, 18))
    d.rectangle([4, 4, 11, 11], fill=BRASS_D)
    d.rectangle([5, 5, 10, 10], fill=BRASS)
    d.line([5, 5, 10, 5], fill=BRASS_L)
    return im


def turbine_hub():
    im = noisy((150, 156, 164), 6)
    border(im, STEEL_D)
    d = ImageDraw.Draw(im)
    d.ellipse([4, 4, 11, 11], fill=BRASS, outline=BRASS_D)
    return im


def turbine_fan():
    S = 96
    im = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    c = (S - 1) / 2
    for x in range(S):
        for y in range(S):
            dx, dy = x - c, y - c
            r = math.hypot(dx, dy)
            a = math.atan2(dy, dx)
            if r > 47.5:
                continue
            if r > 43:
                col = BRASS_L if r < 44.2 else BRASS if r < 46.5 else BRASS_D
            elif r > 41:
                col = (40, 40, 44)
            elif r < 7:
                col = BRASS if r < 5.5 else BRASS_D
            else:
                ph = (a + r * 0.035) * 18 / (2 * math.pi) % 1    # 18 swept blades
                col = (200, 206, 214) if ph < 0.42 else (150, 156, 166) if ph < 0.55 else (34, 36, 40)
                col = shade(col, int(-18 * (r / 41)))
            im.putpixel((x, y), tuple(col[:3]) + (255,))
    return im


def corium():
    im = noisy((40, 30, 26), 8)
    for _ in range(18):
        x, y = R.randint(0, 15), R.randint(0, 15)
        im.putpixel((x, y), (255, R.randint(100, 170), 30))
        if x < 15:
            im.putpixel((x + 1, y), (200, 70, 20))
    return im


def rod_item(spent):
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    clad, fuel = ((96, 96, 92), (110, 80, 50)) if spent else ((176, 182, 190), (120, 240, 120))
    for i in range(2, 14):
        x, y = i, 15 - i
        for k in (-1, 0, 1):
            im.putpixel((x + k if 0 <= x + k < 16 else x, y), shade(clad, -30 * abs(k)) if k else clad)
        if 4 <= i <= 11 and i % 2 == 0:
            im.putpixel((x, y), fuel)
    im.putpixel((1, 14), BRASS); im.putpixel((14, 1), BRASS)
    return im


def steam(flow):
    im = Image.new('RGBA', (16, 32 if flow else 16))
    for x in range(16):
        for y in range(im.size[1]):
            v = 225 + R.randint(-18, 18)
            im.putpixel((x, y), (v, v, v + 4, 255))
    return im


def gen_textures():
    T = {'reactor_casing': casing(), 'reactor_glass': glass(), 'fuel_channel': channel(False), 'fuel_channel_lit': channel(True),
         'graphite_moderator': graphite(), 'rod_drive_top': rod_drive_top(), 'rod_drive_side': rod_drive_side(),
         'controller_front': controller_front(), 'desk_wood': wood(), 'desk_top': desk_top(), 'desk_screen': desk_screen(),
         'stack_lattice': lattice(), 'turbine_casing': turbine_casing(), 'turbine_hub': turbine_hub()}
    for m in range(4):
        T['nozzle_%d' % m] = nozzle(m)
    for k, v in T.items():
        save(v, '%s/%s.png' % (TB, k))
    save(turbine_fan(), TB + '/turbine_fan.png')
    save(rod_item(False), TI + '/uranium_fuel_rod.png'); save(rod_item(True), TI + '/depleted_fuel_rod.png')
    save(steam(False), A + '/textures/fluid/steam_still.png'); save(steam(True), A + '/textures/fluid/steam_flowing.png')
    with open(A + '/textures/fluid/steam_flowing.png.mcmeta', 'w') as f:
        json.dump({'animation': {'frametime': 4}}, f)


def t(n):
    return 'create:block/nuclear/' + n


MB = A + '/models/block/nuclear'


def model(name, obj):
    write('%s/%s.json' % (MB, name), obj)


def simple(block, tex=None, item=True):
    model(block, {'parent': 'block/cube_all', 'textures': {'all': t(tex or block)}})
    write('%s/blockstates/%s.json' % (A, block), {'variants': {'normal': {'model': 'create:nuclear/' + block}}})
    if item:
        write('%s/models/item/%s.json' % (A, block), {'parent': 'create:block/nuclear/' + block})


def gen_models():
    simple('fission_reactor_casing', 'reactor_casing'); simple('fission_reactor_glass', 'reactor_glass'); simple('graphite_moderator'); simple('steam_turbine_casing', 'turbine_casing')
    for lit in (False, True):
        tex = 'fuel_channel_lit' if lit else 'fuel_channel'
        model(tex, {'parent': 'block/cube_all', 'textures': {'all': t(tex)}})
    write(A + '/blockstates/reactor_fuel_channel.json', {'variants': {'lit=false': {'model': 'create:nuclear/fuel_channel'}, 'lit=true': {'model': 'create:nuclear/fuel_channel_lit'}}})
    write(A + '/models/item/reactor_fuel_channel.json', {'parent': 'create:block/nuclear/fuel_channel_lit'})
    model('control_rod_drive', {'parent': 'block/cube_bottom_top', 'textures': {'top': t('rod_drive_top'), 'side': t('rod_drive_side'), 'bottom': t('reactor_casing')}})
    write(A + '/blockstates/control_rod_drive.json', {'variants': {'normal': {'model': 'create:nuclear/control_rod_drive'}}})
    write(A + '/models/item/control_rod_drive.json', {'parent': 'create:block/nuclear/control_rod_drive'})
    model('reactor_controller', {'parent': 'block/orientable', 'textures': {'front': t('controller_front'), 'side': t('reactor_casing'), 'top': t('reactor_casing')}})
    rot = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
    write(A + '/blockstates/reactor_controller.json', {'variants': {'facing=' + f: {'model': 'create:nuclear/reactor_controller', 'y': y} for f, y in rot.items()}})
    write(A + '/models/item/reactor_controller.json', {'parent': 'create:block/nuclear/reactor_controller'})
    v = {}
    for m in range(4):
        model('reactor_nozzle_%d' % m, {'parent': 'block/orientable', 'textures': {'front': t('nozzle_%d' % m), 'side': t('reactor_casing'), 'top': t('reactor_casing')}})
        for f, y in rot.items():
            v['facing=%s,mode=%d' % (f, m)] = {'model': 'create:nuclear/reactor_nozzle_%d' % m, 'y': y}
        v['facing=up,mode=%d' % m] = {'model': 'create:nuclear/reactor_nozzle_%d' % m, 'x': 270}
        v['facing=down,mode=%d' % m] = {'model': 'create:nuclear/reactor_nozzle_%d' % m, 'x': 90}
    write(A + '/blockstates/reactor_nozzle.json', {'variants': v})
    write(A + '/models/item/reactor_nozzle.json', {'parent': 'create:block/nuclear/reactor_nozzle_0'})
    W, TOP, SCR = '#wood', '#top', '#screen'
    def box(fr, to, tex, faces=('north', 'south', 'east', 'west', 'up', 'down'), special=None):
        return {'from': fr, 'to': to, 'faces': {f: {'texture': (special or {}).get(f, tex)} for f in faces}}
    model('reactor_control_desk', {'parent': 'block/block', 'textures': {'particle': t('desk_wood'), 'wood': t('desk_wood'), 'top': t('desk_top'), 'screen': t('desk_screen')},
        'elements': [box([0, 0, 1], [16, 9, 16], W, special={'up': TOP}),
                     box([1, 9, 10], [15, 10, 15], W),
                     box([2, 10, 11], [14, 15, 14], W, special={'north': SCR})]})
    write(A + '/blockstates/reactor_control_desk.json', {'variants': {'facing=' + f: {'model': 'create:nuclear/reactor_control_desk', 'y': y} for f, y in rot.items()}})
    write(A + '/models/item/reactor_control_desk.json', {'parent': 'create:block/nuclear/reactor_control_desk'})
    L = '#l'
    els = [box([x, 0, z], [x + 2, 16, z + 2], L) for x in (3, 11) for z in (3, 11)]
    for y in (1, 7, 13):
        els += [box([3, y, 3], [13, y + 2, 4], L), box([3, y, 12], [13, y + 2, 13], L), box([3, y, 4], [4, y + 2, 12], L), box([12, y, 4], [13, y + 2, 12], L)]
    els += [box([5, 3, 3.5], [11, 4, 4.5], L), box([5, 9, 12.5], [11, 10, 13.5], L)]
    model('reactor_stack', {'parent': 'block/block', 'textures': {'particle': t('stack_lattice'), 'l': t('stack_lattice')}, 'elements': els})
    write(A + '/blockstates/reactor_stack.json', {'variants': {'normal': {'model': 'create:nuclear/reactor_stack'}}})
    write(A + '/models/item/reactor_stack.json', {'parent': 'create:block/nuclear/reactor_stack'})
    model('steam_turbine', {'parent': 'block/cube_column', 'textures': {'end': t('turbine_hub'), 'side': t('turbine_casing')}})
    write(A + '/blockstates/steam_turbine.json', {'variants': {'axis=y': {'model': 'create:nuclear/steam_turbine'}, 'axis=z': {'model': 'create:nuclear/steam_turbine', 'x': 90},
                                                              'axis=x': {'model': 'create:nuclear/steam_turbine', 'x': 90, 'y': 90}}})
    write(A + '/models/item/steam_turbine.json', {'parent': 'create:block/nuclear/steam_turbine'})
    for i in ('uranium_fuel_rod', 'depleted_fuel_rod'):
        write('%s/models/item/%s.json' % (A, i), {'parent': 'item/generated', 'textures': {'layer0': 'create:item/nuclear/' + i}})


NAMES = {'fission_reactor_casing': 'Fission Reactor Casing', 'fission_reactor_glass': 'Fission Reactor Glass', 'reactor_fuel_channel': 'Fuel Channel', 'graphite_moderator': 'Graphite Moderator',
         'control_rod_drive': 'Control Rod Drive', 'reactor_controller': 'Reactor Controller', 'reactor_nozzle': 'Reactor Nozzle',
         'reactor_control_desk': 'Control Desk', 'reactor_stack': 'Reactor Stack', 'steam_turbine': 'Steam Turbine',
         'steam_turbine_casing': 'Steam Turbine Casing'}


def gen_lang():
    path = A + '/lang/en_us.lang'
    L = ['# Create: Going Nuclear (Ordektif; own code + art, ARR original) - gen_going_nuclear.py']
    for k, v in NAMES.items():
        L.append('tile.create.%s.name=%s' % (k, v))
    L += ['item.create.uranium_fuel_rod.name=Uranium Fuel Rod', 'item.create.depleted_fuel_rod.name=Depleted Fuel Rod',
          'fluid.create.steam=Steam', 'itemGroup.create_nuclear=Create: Going Nuclear']
    java = open('src/main/java/nl/melonstudios/create/nuclear/NucPonder.java').read()
    for m in re.finditer(r'scene\(r, base, "([a-z_.]+)", b -> \{   // title: ([^\n]+)\n(.*?)\n        \}, ', java, re.S):
        L.append('title.ponder.%s=%s' % (m.group(1), m.group(2)))
        for i, s in enumerate(re.findall(r'b\.addTooltip\([^"]*"([^"]*)"\);', m.group(3))):
            L.append('tooltip.ponder.%s.%d=%s' % (m.group(1), i, s))
    cur = open(path).read()
    head = '\n' + L[0]; block = '\n'.join(L) + '\n'
    if head in cur:
        a = cur.index(head) + 1; nxt = cur.find('\n# ', a + 2)
        cur = cur[:a] + block + (cur[nxt + 1:] if nxt >= 0 else '')
    else:
        cur = cur.rstrip('\n') + '\n\n' + block
    open(path, 'w').write(cur)


O = lambda ore: {'type': 'forge:ore_dict', 'ore': ore}
I = lambda item, data=None: dict({'item': item}, **({'data': data} if data is not None else {}))


def shaped(name, pattern, key, count=1):
    write('%s/recipes/nuclear/%s.json' % (A, name), {'type': 'forge:ore_shaped', 'result': {'item': 'create:' + name, 'count': count}, 'pattern': pattern, 'key': key})


def gen_recipes():
    shaped('fission_reactor_casing', ['SPS', 'P P', 'SPS'], {'S': I('minecraft:stonebrick', 0), 'P': O('plateIron')}, 8)
    shaped('fission_reactor_glass', [' C ', 'CGC', ' C '], {'C': I('create:fission_reactor_casing'), 'G': O('blockGlass')}, 4)
    shaped('reactor_fuel_channel', ['PGP', 'P P', 'PGP'], {'P': O('plateIron'), 'G': O('paneGlass')}, 2)
    shaped('graphite_moderator', ['CC', 'CC'], {'C': I('minecraft:coal', 0)}, 1)
    shaped('control_rod_drive', [' M ', 'PCP', ' R '], {'M': I('create:ingredient', 14), 'P': O('plateIron'), 'C': I('create:fission_reactor_casing'), 'R': I('minecraft:piston', 0)})
    shaped('reactor_controller', ['ETE', 'RCR'], {'E': I('create:ingredient', 10), 'T': O('paneGlass'), 'R': O('dustRedstone'), 'C': I('create:fission_reactor_casing')})
    shaped('reactor_nozzle', ['P', 'C'], {'P': I('create:fluid_pipe'), 'C': I('create:fission_reactor_casing')}, 2)
    shaped('reactor_control_desk', ['ETE', 'BCB', 'WWW'], {'E': I('create:ingredient', 10), 'T': O('paneGlass'), 'B': O('plateBrass'), 'C': I('minecraft:comparator', 0), 'W': O('plankWood')})
    shaped('reactor_stack', ['B B', 'BIB', 'B B'], {'B': O('ingotBrass'), 'I': I('minecraft:iron_bars', 0)}, 4)
    shaped('steam_turbine', ['PFP', 'SCS', 'PFP'], {'P': O('plateIron'), 'F': I('create:ingredient', 7), 'S': I('create:shaft'), 'C': I('create:casing', 2)})
    shaped('steam_turbine_casing', ['IBI', 'B B', 'IBI'], {'I': O('plateIron'), 'B': O('plateBrass')}, 8)
    shaped('uranium_fuel_rod', ['PUP', 'PUP', 'PUP'], {'P': O('plateIron'), 'U': O('ingotUranium')})


gen_textures(); gen_models(); gen_lang(); gen_recipes()
print('ok')
