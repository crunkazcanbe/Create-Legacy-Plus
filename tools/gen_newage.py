#!/usr/bin/env python3
"""Create: New Age group (nl.melonstudios.create.newage): textures, models, blockstates, item models, recipes, lang.

Based on Create: New Age by Antarctic Gardens (BSD-3-Clause, https://gitlab.com/antarcticgardens/create-new-age).
Unlike the Loconautics group, New Age's whole repo (code AND assets) is BSD-3, so the art is reused as-is and only
converted to 1.12 formats: namespace create_new_age -> create (block textures/models under .../newage/), 1.21 blockstate
"" variants -> "normal", OBJ coil gets a forge blockstate, 1.21-only recipe items get 1.12 stand-ins.

Run from the repo root:  python3 tools/gen_newage.py   (needs ~/mc-mods/research/ext/create-new-age)
"""
import json
import os
import re
import shutil

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'create')
UP = os.path.expanduser('~/mc-mods/research/ext/create-new-age')
UPC = os.path.join(UP, 'common/src/main/resources/assets/create_new_age')
UPG = os.path.join(UP, 'neoforge/src/generated/resources/assets/create_new_age')
UPR = os.path.join(UP, 'neoforge/src/generated/resources/data/create_new_age/recipe')


def remap(s):
    """texture / parent refs inside model json"""
    s = s.replace('create_new_age:block/', 'create:block/newage/')
    s = s.replace('create_new_age:item/', 'create:item/newage/')
    s = s.replace('create_new_age:street_light/', 'create:block/newage/street_light/')
    s = s.replace('minecraft:block/', 'block/').replace('minecraft:item/', 'item/')
    return s


def state_ref(s):
    """blockstate model refs are relative to models/block/"""
    if s.startswith('create_new_age:block/'):
        return 'create:newage/' + s[len('create_new_age:block/'):]
    if s.startswith('create_new_age:'):
        return 'create:newage/' + s[len('create_new_age:'):]
    return s


def fix_model(d):
    d.pop('render_type', None)
    d.pop('format_version', None)
    d.pop('texture_size', None)
    d.pop('loader', None)
    for e in d.get('elements', []):
        e.pop('name', None)
        e.pop('light_emission', None)
        e.pop('color', None)
        e.pop('forge_data', None)
        r = e.get('rotation')
        if r and r.get('angle', 0) == 0:
            e.pop('rotation')
    return d


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        if isinstance(obj, str):
            f.write(obj)
        else:
            json.dump(obj, f, indent=2)
            f.write('\n')


def copy_tree(src, dst):
    for base, _, files in os.walk(src):
        for fn in files:
            rel = os.path.relpath(os.path.join(base, fn), src)
            os.makedirs(os.path.dirname(os.path.join(dst, rel)), exist_ok=True)
            shutil.copyfile(os.path.join(base, fn), os.path.join(dst, rel))


def textures():
    copy_tree(os.path.join(UPC, 'textures/block'), os.path.join(ROOT, 'textures/block/newage'))
    copy_tree(os.path.join(UPC, 'textures/item'), os.path.join(ROOT, 'textures/item/newage'))
    copy_tree(os.path.join(UPC, 'textures/wire'), os.path.join(ROOT, 'textures/newage_wire'))
    copy_tree(os.path.join(UPC, 'textures/mob_effect'), os.path.join(ROOT, 'textures/newage_effect'))
    os.makedirs(os.path.join(ROOT, 'sounds/newage'), exist_ok=True)
    shutil.copyfile(os.path.join(UPC, 'sounds/geiger_counter.ogg'), os.path.join(ROOT, 'sounds/newage/geiger_counter.ogg'))


def models():
    out = os.path.join(ROOT, 'models/block/newage')
    for src in (os.path.join(UPC, 'models/block'), os.path.join(UPG, 'models/block'), os.path.join(UPG, 'models/street_light')):
        for base, _, files in os.walk(src):
            for fn in files:
                p = os.path.join(base, fn)
                rel = os.path.relpath(p, src)
                if src.endswith('street_light'):
                    rel = os.path.join('street_light', rel)
                if fn.endswith('.json'):
                    d = json.loads(remap(open(p).read()))
                    if 'model' in d and str(d.get('model', '')).endswith('.obj'):
                        continue   # OBJ wrapper: the forge blockstate loads the .obj itself
                    write(os.path.join(out, rel), fix_model(d))
                elif fn.endswith('.obj'):
                    write(os.path.join(out, rel), open(p).read())
                elif fn.endswith('.mtl'):   # 1.12 OBJLoader: point the material straight at the texture
                    write(os.path.join(out, rel), re.sub(r'map_Kd #0', 'map_Kd create:block/newage/generator_coil', open(p).read()))
    # item models
    for fn in os.listdir(os.path.join(UPG, 'models/item')):
        name = fn[:-5]
        if name == 'generator_coil':
            continue   # comes from the forge blockstate's inventory variant
        d = json.loads(remap(open(os.path.join(UPG, 'models/item', fn)).read()))
        write(os.path.join(ROOT, 'models/item', fn), fix_model(d))
    # the brushes' rotor partial (render-only state of NARender)
    write(os.path.join(ROOT, 'blockstates/newage_render.json'), {'variants': {
        'part=brush_coil': {'model': 'create:newage/carbon_brushes/coil'},
        'part=wire': {'model': 'create:newage/copper_wire_block'}}})


def blockstates():
    for fn in os.listdir(os.path.join(UPG, 'blockstates')):
        name = fn[:-5]
        d = json.load(open(os.path.join(UPG, 'blockstates', fn)))
        if name == 'generator_coil':
            continue
        if name == 'street_light':   # we keep light_level only (no connector mode on the light)
            pass

        def fix_apply(a):
            a = dict(a)
            a['model'] = state_ref(a['model'])
            for k in ('x', 'y'):
                if k in a:
                    a[k] = a[k] % 360
                    if a[k] == 0:
                        del a[k]
            return a

        if 'variants' in d:
            v = {}
            for k, a in d['variants'].items():
                key = 'normal' if k == '' else k
                v[key] = [fix_apply(x) for x in a] if isinstance(a, list) else fix_apply(a)
            d = {'variants': v}
        else:
            for part in d['multipart']:
                part['apply'] = fix_apply(part['apply'])
        write(os.path.join(ROOT, 'blockstates', fn), d)
    # generator coil: OBJ via forge blockstate (1.12 OBJLoader, domain "create" is registered by ClientProxy)
    write(os.path.join(ROOT, 'blockstates/generator_coil.json'), {
        'forge_marker': 1,
        'defaults': {'model': 'create:newage/generator_coil/generator_coil.obj', 'custom': {'flip-v': True}},
        'variants': {
            'axis': {'x': {'x': 90, 'y': 90}, 'y': {}, 'z': {'x': 90, 'y': 180}},
            'inventory': [{'transform': {
                'gui': {'rotation': [{'x': 30}, {'y': 225}], 'scale': 0.65},
                'ground': {'translation': [0, 0.1875, 0], 'scale': 0.5},
                'fixed': {'scale': 1.0},
                'thirdperson_righthand': {'rotation': [{'x': 75}, {'y': 45}], 'translation': [0, 0.15625, 0], 'scale': 0.55},
                'thirdperson_lefthand': {'rotation': [{'x': 75}, {'y': 45}], 'translation': [0, 0.15625, 0], 'scale': 0.55},
                'firstperson_righthand': {'rotation': [{'y': 45}], 'scale': 0.4},
                'firstperson_lefthand': {'rotation': [{'y': 225}], 'scale': 0.4}}}]}})


# ---------------------------------------------------------------------------------------------------------- recipes
TAGS = {
    'c:glass_blocks/colorless': 'blockGlassColorless', 'c:ingots/iron': 'ingotIron', 'c:ingots/gold': 'ingotGold',
    'c:ingots/copper': 'ingotCopper', 'c:nuggets/gold': 'nuggetGold', 'c:nuggets/iron': 'nuggetIron',
    'c:nuggets/copper': 'nuggetCopper', 'c:nuggets/zinc': 'nuggetZinc', 'c:plates/copper': 'plateCopper',
    'c:plates/iron': 'plateIron', 'c:plates/gold': 'plateGold', 'c:storage_blocks/redstone': 'blockRedstone',
    'c:storage_blocks/copper': 'blockCopper', 'c:gems/diamond': 'gemDiamond', 'c:stones': 'stone',
    'c:dusts/redstone': 'dustRedstone', 'c:storage_blocks/gold': 'blockGold',
}
ITEMS = {
    'create:andesite_alloy': {'item': 'create:ingredient', 'data': 15},
    'create:andesite_casing': {'item': 'create:casing', 'data': 0},
    'create:brass_casing': {'item': 'create:casing', 'data': 2},
    'create:andesite_alloy_block': {'item': 'create:metal', 'data': 0},
    'create:empty_blaze_burner': {'item': 'create:blaze_burner', 'data': 0},
    'create:andesite_funnel': {'item': 'create:funnel_andesite'},
    'create:brass_funnel': {'item': 'create:funnel_brass'},
    'create:shaft': {'item': 'create:shaft'},
    # 1.21-only vanilla items -> 1.12 stand-ins (see research/create-new-age-port.md)
    'minecraft:lightning_rod': {'type': 'forge:ore_dict', 'ore': 'ingotCopper'},
    'minecraft:netherite_scrap': {'type': 'forge:ore_dict', 'ore': 'dustObsidian'},
    'minecraft:terracotta': {'type': 'forge:ore_dict', 'ore': 'terracotta'},
    'minecraft:coal': {'item': 'minecraft:coal', 'data': 32767},
}
# 5-wide mechanical crafting recipes squeezed into 3x3 (our mechanical crafter runs vanilla 3x3 recipes)
MECH = {
    'reinforced_motor': (['DPD', 'CRS', 'DPD'], 1),
    'advanced_motor_extension': (['SSS', 'CMD', 'SSS'], 1),
    'reactor_rod': (['CPC', 'GFG', 'CPC'], 1),
}


def ing(j):
    if 'tag' in j:
        return {'type': 'forge:ore_dict', 'ore': TAGS[j['tag']]}
    i = j['item']
    if i in ITEMS:
        return dict(ITEMS[i])
    if i.startswith('create_new_age:'):
        return {'item': 'create:' + i.split(':', 1)[1]}
    return {'item': i}


def result(r):
    i = r['id']
    out = dict(ITEMS[i]) if i in ITEMS else {'item': i.replace('create_new_age:', 'create:')}
    if r.get('count', 1) != 1:
        out['count'] = r['count']
    return out


def recipes():
    out = os.path.join(ROOT, 'recipes/newage')
    if os.path.isdir(out):
        shutil.rmtree(out)
    for kind in ('shaped', 'shapeless', 'mechanical_crafting'):
        for fn in os.listdir(os.path.join(UPR, kind)):
            d = json.load(open(os.path.join(UPR, kind, fn)))
            name = fn[:-5]
            if kind == 'shapeless':
                r = {'type': 'minecraft:crafting_shapeless', 'ingredients': [ing(x) for x in d['ingredients']], 'result': result(d['result'])}
                if name == 'basic_energiser':   # casing + lightning rod (3 copper) -> casing + 3 copper ingots
                    r['ingredients'] = [ing({'item': 'create:andesite_casing'})] + [{'type': 'forge:ore_dict', 'ore': 'ingotCopper'}] * 3
            else:
                pattern = d['pattern']
                res = result(d['result'])
                if kind == 'mechanical_crafting':
                    pattern, cnt = MECH[name]
                    res.pop('count', None)
                used = set(''.join(pattern)) - {' '}
                r = {'type': 'minecraft:crafting_shaped', 'pattern': pattern,
                     'key': {k: ing(v) for k, v in d['key'].items() if k in used}, 'result': res}
            write(os.path.join(out, name + '.json'), r)
    # CNA item_application (industrial iron block + zinc) -> also plain crafting, like this port's other casings
    write(os.path.join(out, 'heat_casing.json'), {'type': 'minecraft:crafting_shapeless', 'ingredients': [
        {'item': 'create:industrial_iron_block'}, {'type': 'forge:ore_dict', 'ore': 'ingotZinc'}], 'result': {'item': 'create:heat_casing'}})


# ---------------------------------------------------------------------------------------------------------- lang
def lang():
    up = json.load(open(os.path.join(UPG, 'lang/en_us.json')))
    lines = ['', '# ---- Create: New Age group (based on Create: New Age by Antarctic Gardens, BSD-3-Clause)']
    for k, v in sorted(up.items()):
        if 'ponder' in k or k.startswith('emi.') or 'monkey' in k:
            continue
        v = v.replace('˚T', '°T')
        m = re.match(r'block\.create_new_age\.(.+)', k)
        if m:
            lines.append('tile.create.%s.name=%s' % (m.group(1), v)); continue
        m = re.match(r'item\.create_new_age\.wire\.message\.(.+)', k)
        if m:
            lines.append('create.newage.wire.%s=%s' % (m.group(1), v.replace('%d', '%s'))); continue
        m = re.match(r'item\.create_new_age\.(.+)', k)
        if m:
            lines.append('item.create.%s.name=%s' % (m.group(1), v)); continue
        m = re.match(r'create\.tooltip\.create_new_age\.(.+)', k)
        if m:
            lines.append('create.newage.%s=%s' % (m.group(1), v)); continue
        if k == 'effect.create_new_age.radiation_poisoning':
            lines.append('effect.create.radiation_poisoning=%s' % v); continue
        if k == 'category.create_new_age.energising':
            lines.append('recipe.create.energising=%s' % v); continue
        if k == 'recipe.assembly.energising':
            lines.append('sequence.energising=%s' % v); continue
        if k == 'tooltip.create_new_age.motor_extension':
            lines.append('create.newage.motor_extension=%s' % v); continue
        if k == 'create_new_age.subtitle.geiger_counter':
            lines.append('subtitle.create.newage.geiger_counter=%s' % v); continue
    lines += [
        'create.newage.connector_mode.wrench=Wrench to toggle Pull mode',
        'create.newage.motor.needs_power=Runs while powered by redstone',
        'create.newage.motor.needs_no_power=Stops while powered by redstone',
        'create.newage.speed_setting=Speed setting: %s RPM (hold right-click and drag)',
        'create.newage.multiplier_setting=Multiplier: %s%% (hold right-click and drag)',
        'create.newage.light_setting=Light level: %s (hold right-click and drag)',
        'create.newage.charging=Charging: ',
        'create.newage.energising=Energising: ',
        'itemGroup.create_newage=Create: New Age',
    ]
    path = os.path.join(ROOT, 'lang/en_us.lang')
    text = open(path, encoding='utf-8').read()
    marker = '\n# ---- Create: New Age group'
    if marker in text:
        text = text[:text.index(marker)].rstrip('\n') + '\n'
    with open(path, 'w', encoding='utf-8') as f:
        f.write(text.rstrip('\n') + '\n' + '\n'.join(lines) + '\n')


def licence():
    os.makedirs(os.path.join(ROOT, '..', '..', 'licenses'), exist_ok=True)
    shutil.copyfile(os.path.join(UP, 'LICENSE'), os.path.join(ROOT, '..', '..', 'licenses', 'create-new-age-LICENSE.txt'))


def sounds():
    path = os.path.join(ROOT, 'sounds.json')
    d = json.load(open(path))
    d['newage.geiger_counter'] = {'category': 'players', 'subtitle': 'subtitle.create.newage.geiger_counter',
                                  'sounds': [{'name': 'create:newage/geiger_counter'}]}
    write(path, d)


if __name__ == '__main__':
    textures()
    models()
    blockstates()
    recipes()
    lang()
    sounds()
    licence()
    print('ok')
