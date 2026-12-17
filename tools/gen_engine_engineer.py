#!/usr/bin/env python3
"""Create: Engine Engineer by R-unic (MIT, code + art; github.com/R-unic/create-engines) -> Create Legacy+ (1.12.2).
Copies the part models / textures / sounds we use into assets/create/**/engines, writes 1.12 blockstates, item models,
lang and JSON recipes. Run from the repo root: python3 tools/gen_engine_engineer.py <create-engines checkout>"""
import json, os, re, shutil, sys
sys.path.insert(0, os.path.dirname(__file__))
from port_create_model import VANILLA

SRC = sys.argv[1]
A_IN = os.path.join(SRC, 'src/main/resources/assets/create_engines')
GEN_IN = os.path.join(SRC, 'src/generated/resources/assets/create_engines')
OUT = 'src/main/resources/assets/create'
LANG = OUT + '/lang/en_us.lang'

# our registry name -> original name
AXIS_TESR = {'engine_crankshaft': 'crankshaft', 'crank_throw': 'crank_throw', 'light_crank_throw': 'light_crank_throw',
             'heavy_crank_throw': 'heavy_crank_throw', 'balanced_crank_throw': 'balanced_crank_throw', 'camshaft': 'camshaft', 'cam_lobe': 'cam_lobe', 'cast_flywheel': 'cast_flywheel'}
AXIS = {'intercooler': 'intercooler'}
FACING = {'cylinder': 'cylinder', 'precision_cylinder': 'precision_cylinder', 'engine_air_intake': 'air_intake',
          'exhaust_outlet': 'exhaust_outlet', 'turbocharger': 'turbocharger', 'engine_starter': 'starter'}
HEADS = {'cylinder_head': 'cylinder_head', 'precision_cylinder_head': 'precision_cylinder_head'}
PIPES = {'intake_manifold': 'intake_manifold', 'exhaust_manifold': 'exhaust_manifold'}
PLAIN = {'reboiler': 'reboiler', 'condenser': 'condenser', 'engine_casing': 'engine_casing', 'engine_battery': 'battery'}
ITEMS = {'engine_piston': 'piston', 'forged_piston': 'forged_piston', 'connecting_rod': 'connecting_rod', 'spark_plug': 'spark_plug',
         'precision_injector': 'precision_injector', 'timing_tool': 'timing_tool', 'split_pin': 'split_pin'}
FLUIDS = {'plant_oil': ('Plant Oil', 'plant_oil'), 'diesel': ('Diesel', 'diesel'), 'gasoline': ('Gasoline', 'gasoline'),
          'kerosene': ('Kerosene', 'kerosene'), 'ethanol': ('Ethanol', 'ethanol'), 'sugar_mash': ('Sugar Mash', 'thick')}
EXTRA_DIRS = ['column_section']
SOUNDS = ['cylinder_fire1', 'cylinder_fire2', 'cylinder_fire3', 'engine_catch', 'engine_stall', 'exhaust_pop1', 'exhaust_pop2']
ROT_FACING = {'down': {'x': 180}, 'east': {'x': 90, 'y': 90}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'up': {}, 'west': {'x': 90, 'y': 270}}
ROT_AXIS = {'x': {'x': 90, 'y': 90}, 'y': {}, 'z': {'x': 90, 'y': 180}}
copied_tex = set()


def tex(t):
    if t.startswith('#'): return t
    ns, _, p = t.partition(':') if ':' in t else ('minecraft', '', t)
    if ns == 'create_engines':
        name = p.split('/', 1)[1]
        src = os.path.join(A_IN, 'textures', p + '.png')
        dst = os.path.join(OUT, 'textures/block/engines', name + '.png')
        if name not in copied_tex and os.path.exists(src):
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copy(src, dst)
            if os.path.exists(src + '.mcmeta'): shutil.copy(src + '.mcmeta', dst + '.mcmeta')
            copied_tex.add(name)
        return 'create:block/engines/' + name
    if ns == 'create':
        if not os.path.exists(os.path.join(OUT, 'textures', p + '.png')): print('MISSING create texture', p)
        return 'create:' + p
    n = p.split('/', 1)[1]
    return 'minecraft:blocks/' + VANILLA.get(n, n)


def mid(m):
    """model id -> ours"""
    if m.startswith('create_engines:block/'): return 'create:block/engines/' + m[len('create_engines:block/'):]
    if m in ('block/block', 'minecraft:block/block'): return 'block/block'
    print('PARENT?', m)
    return m


def copy_models(part):
    d = os.path.join(A_IN, 'models/block', part)
    for f in sorted(os.listdir(d)):
        m = json.load(open(os.path.join(d, f)))
        for k in ('render_type', 'loader', 'children', 'credit'): m.pop(k, None)
        if 'parent' in m: m['parent'] = mid(m['parent'])
        if 'textures' in m: m['textures'] = {k: tex(v) for k, v in m['textures'].items()}
        o = os.path.join(OUT, 'models/block/engines', part, f)
        os.makedirs(os.path.dirname(o), exist_ok=True)
        json.dump(m, open(o, 'w'), separators=(',', ':'))


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    json.dump(obj, open(path, 'w'), indent=1)


def state(name, variants=None, multipart=None):
    write('%s/blockstates/%s.json' % (OUT, name), {'variants': variants} if variants else {'multipart': multipart})


def item_model(name, part, file='item'):
    if not os.path.exists(os.path.join(A_IN, 'models/block', part, file + '.json')): file = 'block'
    write('%s/models/item/%s.json' % (OUT, name), {'parent': 'create:block/engines/%s/%s' % (part, file)})


def gen_blocks():
    for group in (AXIS_TESR, AXIS, FACING, HEADS, PIPES, PLAIN): 
        for part in group.values(): copy_models(part)
    for part in EXTRA_DIRS + ['timing_tool']: copy_models(part)
    for n, p in list(AXIS_TESR.items()) + list(AXIS.items()):
        state(n, {'axis=%s' % a: dict(model='create:engines/%s/block' % p, **r) for a, r in ROT_AXIS.items()}); item_model(n, p)
    for n, p in FACING.items():
        state(n, {'facing=%s' % a: dict(model='create:engines/%s/block' % p, **r) for a, r in ROT_FACING.items()}); item_model(n, p)
    for n, p in HEADS.items():
        v = {}
        for a, r in ROT_FACING.items():
            for inj in ('false', 'true'):
                for plug in ('false', 'true'):
                    m = 'block' + ('_injector' if inj == 'true' else '') + ('_plug' if plug == 'true' else '')
                    v['facing=%s,injector=%s,plug=%s' % (a, inj, plug)] = dict(model='create:engines/%s/%s' % (p, m), **r)
        state(n, v); item_model(n, p)
    for n, p in PIPES.items():
        mp = [{'apply': {'model': 'create:engines/%s/core' % p}}]
        for s in ('down', 'up', 'north', 'south', 'west', 'east'):
            mp.append({'when': {s: 'true'}, 'apply': {'model': 'create:engines/%s/arm_%s' % (p, s)}})
        state(n, multipart=mp); item_model(n, p)
    for n, p in PLAIN.items():
        state(n, {'normal': {'model': 'create:engines/%s/block' % p}}); item_model(n, p)
    state('column_section', {'active=false': {'model': 'create:engines/column_section/block'}, 'active=true': {'model': 'create:engines/column_section/active'}})
    item_model('column_section', 'column_section')
    gi = os.path.join(GEN_IN, 'models/item')
    for n, p in ITEMS.items():
        m = json.load(open(os.path.join(gi, p + '.json')))
        write('%s/models/item/%s.json' % (OUT, n), {'parent': mid(m['parent'])})
    for f, (_, t) in FLUIDS.items():
        for kind, ours in (('still', 'still'), ('flow', 'flowing')):
            s = os.path.join(A_IN, 'textures/block/fluid', '%s_%s.png' % (t, kind)); d = '%s/textures/fluid/%s_%s.png' % (OUT, f, ours)
            shutil.copy(s, d); shutil.copy(s + '.mcmeta', d + '.mcmeta')
        write('%s/blockstates/%s_fluid.json' % (OUT, f), {'forge_marker': 1, 'variants': {'normal': {'model': 'forge:fluid', 'custom': {'fluid': f}}}})


def gen_sounds():
    p = OUT + '/sounds.json'
    cur = json.load(open(p))
    for s in SOUNDS:
        shutil.copy(os.path.join(A_IN, 'sounds', s + '.ogg'), '%s/sounds/engines_%s.ogg' % (OUT, s))
    cur['engines.fire'] = {'category': 'block', 'sounds': ['create:engines_cylinder_fire%d' % i for i in (1, 2, 3)]}
    cur['engines.catch'] = {'category': 'block', 'sounds': ['create:engines_engine_catch']}
    cur['engines.stall'] = {'category': 'block', 'sounds': ['create:engines_engine_stall']}
    cur['engines.pop'] = {'category': 'block', 'sounds': ['create:engines_exhaust_pop1', 'create:engines_exhaust_pop2']}
    json.dump(cur, open(p, 'w'), indent=1)


def gen_lang():
    en = json.load(open(os.path.join(GEN_IN, 'lang/en_us.json')) if os.path.exists(os.path.join(GEN_IN, 'lang/en_us.json')) else open(os.path.join(A_IN, 'lang/en_us.json')))
    L = ['# Create: Engine Engineer (R-unic, MIT) - gen_engine_engineer.py']
    for group in (AXIS_TESR, AXIS, FACING, HEADS, PIPES, PLAIN, {'column_section': 'column_section'}):
        for n, p in group.items():
            L.append('tile.create.%s.name=%s' % (n, en['block.create_engines.' + p]))
            s = en.get('block.create_engines.%s.tooltip.summary' % p)
            if s: L.append('tooltip.create.engines.%s=%s' % (n, s.replace('_', '')))
    for n, p in ITEMS.items():
        L.append('item.create.%s.name=%s' % (n, en['item.create_engines.' + p]))
        s = en.get('item.create_engines.%s.tooltip.summary' % p)
        if s: L.append('tooltip.create.engines.%s=%s' % (n, s.replace('_', '')))
    for f, (name, _) in FLUIDS.items():
        L.append('fluid.create.%s=%s' % (f, name)); L.append('tile.create.%s_fluid.name=%s' % (f, name))
    L.append('itemGroup.create_engines=Create: Engine Engineer')
    java = open('src/main/java/nl/melonstudios/create/engines/EngPonder.java').read()
    for m in re.finditer(r'scene\(r, base, "([a-z_.]+)", b -> \{   // title: ([^\n]+)\n(.*?)\n        \}, ', java, re.S):
        L.append('title.ponder.%s=%s' % (m.group(1), m.group(2)))
        for i, t in enumerate(re.findall(r'b\.addTooltip\([^"]*"([^"]*)"\);', m.group(3))): L.append('tooltip.ponder.%s.%d=%s' % (m.group(1), i, t))
    cur = open(LANG).read()
    head = '\n' + L[0]; block = '\n'.join(L) + '\n'
    if head in cur:
        a = cur.index(head) + 1; nxt = cur.find('\n# ', a + 2)
        cur = cur[:a] + block + (cur[nxt + 1:] if nxt >= 0 else '')
    else: cur = cur.rstrip('\n') + '\n\n' + block
    open(LANG, 'w').write(cur)


ING = 'create:ingredient'
MAP = {'create:iron_sheet': {'type': 'forge:ore_dict', 'ore': 'plateIron'}, 'create:brass_sheet': {'type': 'forge:ore_dict', 'ore': 'plateBrass'},
       'create:copper_sheet': {'type': 'forge:ore_dict', 'ore': 'plateCopper'}, 'create:golden_sheet': {'type': 'forge:ore_dict', 'ore': 'plateGold'},
       'create:brass_ingot': {'type': 'forge:ore_dict', 'ore': 'ingotBrass'}, 'minecraft:copper_ingot': {'type': 'forge:ore_dict', 'ore': 'ingotCopper'},
       'create:zinc_ingot': {'type': 'forge:ore_dict', 'ore': 'ingotZinc'}, 'create:andesite_alloy': {'item': ING, 'data': 15},
       'create:precision_mechanism': {'item': ING, 'data': 14}, 'create:electron_tube': {'item': ING, 'data': 10}, 'create:propeller': {'item': ING, 'data': 7},
       'create:andesite_casing': {'item': 'create:casing', 'data': 0}, 'create:copper_casing': {'item': 'create:casing', 'data': 1},
       'create:brass_casing': {'item': 'create:casing', 'data': 2}, 'create:shaft': {'item': 'create:shaft'}, 'create:cogwheel': {'item': 'create:cogwheel_small'},
       'create:large_cogwheel': {'item': 'create:cogwheel_large'}, 'create:fluid_pipe': {'item': 'create:fluid_pipe'}, 'create:fluid_tank': {'item': 'create:fluid_tank'},
       'create:zinc_block': {'type': 'forge:ore_dict', 'ore': 'blockZinc'}, 'create:basin': {'item': 'create:basin'}, 'create:fuel_injector': {'item': 'create:fuel_injector'},
       'c:ingots/iron': {'type': 'forge:ore_dict', 'ore': 'ingotIron'}, 'c:nuggets/iron': {'type': 'forge:ore_dict', 'ore': 'nuggetIron'},
       'c:ingots/copper': {'type': 'forge:ore_dict', 'ore': 'ingotCopper'}, 'c:dusts/redstone': {'type': 'forge:ore_dict', 'ore': 'dustRedstone'},
       'c:plates/iron': {'type': 'forge:ore_dict', 'ore': 'plateIron'}, 'minecraft:planks': {'type': 'forge:ore_dict', 'ore': 'plankWood'},
       'c:glass_blocks': {'type': 'forge:ore_dict', 'ore': 'blockGlass'}, 'c:glass_blocks/colorless': {'type': 'forge:ore_dict', 'ore': 'blockGlass'},
       'minecraft:iron_bars': {'item': 'minecraft:iron_bars'}, 'minecraft:glass': {'item': 'minecraft:glass'},
       'minecraft:iron_nugget': {'item': 'minecraft:iron_nugget'}, 'minecraft:iron_ingot': {'item': 'minecraft:iron_ingot'},
       'minecraft:iron_block': {'item': 'minecraft:iron_block'}, 'minecraft:redstone': {'item': 'minecraft:redstone'},
       'minecraft:flint': {'item': 'minecraft:flint'}, 'minecraft:gold_nugget': {'item': 'minecraft:gold_nugget'}, 'minecraft:quartz': {'item': 'minecraft:quartz'},
       'minecraft:stick': {'item': 'minecraft:stick'}, 'minecraft:clay_ball': {'item': 'minecraft:clay_ball'}, 'minecraft:paper': {'item': 'minecraft:paper'},
       'minecraft:compass': {'item': 'minecraft:compass'}, 'minecraft:clock': {'item': 'minecraft:clock'}, 'minecraft:bucket': {'item': 'minecraft:bucket'},
       'minecraft:blaze_powder': {'item': 'minecraft:blaze_powder'}, 'minecraft:coal': {'item': 'minecraft:coal'}}


def gen_recipes():
    ours = {}
    for group in (AXIS_TESR, AXIS, FACING, HEADS, PIPES, PLAIN, ITEMS, {'column_section': 'column_section'}):
        for n, p in group.items(): ours['create_engines:' + p] = n
    ours['create_engines:fuel_injector'] = 'fuel_injector'
    rd = os.path.join(SRC, 'src/main/resources/data/create_engines/recipe')
    outdir = OUT + '/recipes/engines'
    shutil.rmtree(outdir, ignore_errors=True); os.makedirs(outdir)

    def ing(i):
        k = i.get('item') or i.get('tag')
        if k in ours: return {'item': 'create:' + ours[k]}
        if k in MAP: return MAP[k]
        raise KeyError(k)
    done, skipped = [], []
    for f in sorted(os.listdir(rd)):
        if not f.endswith('.json'): continue
        r = json.load(open(os.path.join(rd, f)))
        res = r.get('result', {}).get('id')
        if res not in ours or res == 'create_engines:fuel_injector' or r['type'] not in ('minecraft:crafting_shaped', 'minecraft:crafting_shapeless'): continue
        try:
            out = {'type': 'forge:ore_shaped' if 'pattern' in r else 'forge:ore_shapeless', 'result': {'item': 'create:' + ours[res], 'count': r['result'].get('count', 1)}}
            if 'pattern' in r: out['pattern'] = r['pattern']; out['key'] = {k: ing(v) for k, v in r['key'].items()}
            else: out['ingredients'] = [ing(v) for v in r['ingredients']]
            write('%s/%s.json' % (outdir, ours[res]), out); done.append(ours[res])
        except KeyError as e: skipped.append('%s (%s)' % (ours[res], e))
    for n, extra in (('light_crank_throw', {'item': 'minecraft:flint'}), ('heavy_crank_throw', {'item': 'minecraft:iron_block'})):   # theirs: saw-cut / deployed
        write('%s/%s.json' % (outdir, n), {'type': 'forge:ore_shapeless', 'ingredients': [{'item': 'create:crank_throw'}, extra], 'result': {'item': 'create:' + n}})
    print('recipes:', len(done), 'skipped:', skipped, 'no recipe file:', sorted(set(ours.values()) - set(done) - {s.split(' ')[0] for s in skipped}))


gen_blocks(); gen_sounds(); gen_lang(); gen_recipes()
print('textures copied:', len(copied_tex))
