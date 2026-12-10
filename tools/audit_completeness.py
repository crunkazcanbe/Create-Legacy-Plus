#!/usr/bin/env python3
"""Create 6 vs Create Legacy+ completeness audit.

Modern list = every block/item/entity/fluid lang key in Create-modern's generated en_us.json.
Ours = blockstates + item models + lang keys of this repo, plus an alias table for the
1.12 names our port already used (cogwheel_small, pouf_red, window_oak ...).
Prints TSV: status  kind  modern_name  note    (status = done | partial | missing | skip)
Usage: tools/audit_completeness.py [--summary]
"""
import json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
MODERN = os.path.expanduser('~/mc-mods/Create-modern/src/generated/resources/assets/create/lang/en_us.json')
A = os.path.join(REPO, 'src/main/resources/assets/create')

COLORS = 'white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black'.split()
STONES_NEW = ['tuff', 'calcite', 'dripstone', 'deepslate']               # 1.17+ vanilla stones
WOODS_NEW = ['mangrove', 'cherry', 'bamboo', 'crimson', 'warped']        # 1.16+ woods
CREATE_STONES = ['asurine', 'crimsite', 'limestone', 'ochrum', 'scorchia', 'scoria', 'veridium']

ALIAS = {
    # 12-05: one Minecart Contraption item keeps the cart type (chest / furnace) in NBT; incomplete track = assembly meta 2
    'chest_minecart_contraption': 'minecart_contraption', 'furnace_minecart_contraption': 'minecart_contraption',
    'incomplete_track': 'assembly_incomplete_track',
    'cogwheel': 'cogwheel_small', 'large_cogwheel': 'cogwheel_large', 'mechanical_bearing': 'bearing',
    'windmill_bearing': 'bearing_windmill', 'linear_chassis': 'chassis_linear', 'radial_chassis': 'chassis_radial',
    'secondary_linear_chassis': 'chassis_linear_secondary', 'mechanical_drill': 'drill', 'mechanical_saw': 'saw',
    'mechanical_press': 'press', 'mechanical_mixer': 'mixer', 'mechanical_harvester': 'harvester',
    'mechanical_plough': 'plough', 'mechanical_crafter': 'crafter', 'mechanical_piston_head': 'piston_head',
    'piston_extension_pole': 'piston_pole', 'sticky_mechanical_piston': 'mechanical_piston_sticky',
    'andesite_casing': 'casing_andesite', 'brass_casing': 'casing_brass', 'copper_casing': 'casing_copper',
    'railway_casing': 'casing_train', 'andesite_alloy_block': 'block_andesite_alloy', 'brass_block': 'block_brass',
    'zinc_block': 'block_zinc', 'zinc_ore': 'ore_zinc', 'andesite_funnel': 'funnel_andesite',
    'brass_funnel': 'funnel_brass', 'andesite_belt_funnel': 'funnel_andesite', 'brass_belt_funnel': 'funnel_brass',
    'andesite_door': 'andesite_sliding_door', 'brass_door': 'brass_sliding_door', 'copper_door': 'copper_sliding_door',
    'train_door': 'train_sliding_door', 'controls': 'train_controls', 'lectern_controller': 'lectern',
    'portable_fluid_interface': 'interface_fluid', 'redstone_link': 'redstone_linker', 'powered_latch': 'latch',
    'powered_toggle_latch': 'toggle_latch', 'tiled_glass': 'framed_glass_tiles',
    'horizontal_framed_glass': 'framed_glass_horizontal', 'vertical_framed_glass': 'framed_glass_vertical',
    'industrial_iron_window': 'window_industrial', 'weathered_iron_window': 'window_industrial_rusty',
    'ornate_iron_window': 'window_iron', 'vertical_gearbox': 'gearbox_vertical', 'blaze_cake': 'blazecake',
    'blaze_cake_base': 'blazecake_base', 'empty_blaze_burner': 'blaze_burner_empty', 'golden_sheet': 'gold_sheet',
    'incomplete_precision_mechanism': 'assembly_precision_mechanism', 'sand_paper': 'sandpaper',
    'super_glue': 'superglue', 'crafter_slot_cover': 'crafter_cover', 'unprocessed_obsidian_sheet': 'assembly_plate_obsidian',
    'cardboard_boots': 'boots_cardboard', 'cardboard_chestplate': 'chestplate_cardboard',
    'cardboard_helmet': 'helmet_cardboard', 'cardboard_leggings': 'leggings_cardboard',
    'crushed_raw_iron': 'crushed_iron_ore', 'crushed_raw_gold': 'crushed_gold_ore',
    'crushed_raw_copper': 'crushed_copper_ore', 'crushed_raw_zinc': 'crushed_zinc_ore',
    'honey_bucket': 'honey', 'chocolate_bucket': 'chocolate', 'tea': 'builders_tea', 'potion': 'create_potion',
    'lit_blaze_burner': 'blaze_burner',   # variant=lit / soul_lit of our blaze_burner
    # entities
    'super_glue#entity': 'glue', 'seat#entity': 'pouf', 'carriage_contraption': 'train',
    'gantry_contraption': 'contraption_gantry', 'stationary_contraption': 'contraption_bearing',
    'contraption': 'contraption_bearing', 'orientated_contraption': 'contraption_minecart',
}
INTERNAL = {  # helper blocks Create registers for rendering/physics, not player content
    'copycat_base', 'crushing_wheel_controller', 'fake_track', 'minecart_anchor', 'powered_shaft',
    'water_wheel_structure', 'copper_backtank_placeable', 'netherite_backtank_placeable', 'chain_conveyor_package',
}


def ours():
    names = set()
    for d in ('blockstates', 'models/item'):
        for root in (A, A.replace('/create', '/createaerodyne')):
            p = os.path.join(root, d)
            if os.path.isdir(p):
                names |= {f[:-5] for f in os.listdir(p) if f.endswith('.json')}
    lang = open(os.path.join(A, 'lang/en_us.lang'), encoding='utf-8').read()
    names |= set(re.findall(r'^(?:tile|item|entity|fluid)\.create\.([a-z0-9_]+)', lang, re.M))
    src = os.path.join(REPO, 'src/main/java')
    for root, _, files in os.walk(src):
        for f in files:
            if f.endswith('.java'):
                t = open(os.path.join(root, f), encoding='utf-8', errors='ignore').read()
                names |= set(re.findall(r'\.id\("create:([a-z0-9_]+)"', t))       # entity ids
                names |= set(re.findall(r'new Fluid\("([a-z0-9_]+)"', t))
    return names


def classify(kind, n, have):
    key = n + '#' + kind if (n + '#' + kind) in ALIAS else n
    if n in have:
        return 'done', ''
    if key in ALIAS and ALIAS[key] in have:
        return 'done', 'as ' + ALIAS[key]
    if n in INTERNAL:
        return 'skip', 'internal helper block (render/physics only)'
    if any(s in n for s in STONES_NEW):
        return 'skip', '1.17+ vanilla stone (tuff/calcite/dripstone/deepslate) does not exist in 1.12'
    if any(n.startswith(w + '_') for w in WOODS_NEW):
        return 'skip', '1.16+ wood type does not exist in 1.12'
    if re.match(r'(waxed_)?(exposed|weathered|oxidized)_copper|waxed_copper', n):
        return 'skip', '1.17 copper oxidation/waxing does not exist in 1.12'
    if n in ('raw_zinc', 'raw_zinc_block'):
        return 'skip', '1.17 raw ores; 1.12 ores drop the ore block (crushed zinc covers doubling)'
    for c in COLORS:
        if n.startswith(c + '_'):
            base = n[len(c) + 1:]
            alt = ('silver_' + base) if c == 'light_gray' else None
            if alt and alt in have:
                return 'done', 'as ' + alt
            if base == 'seat' and ('pouf_' + ('silver' if c == 'light_gray' else c.replace('light_blue', 'light'))) in have:
                return 'done', 'as pouf_' + c
            if base == 'sail' and 'sail' in have:
                return 'done', 'sail is BlockColored: dye it in the world (16 colours)'
            if base == 'nixie_tube' and 'nixie_tube' in have:
                return 'done', 'dye a placed nixie tube (whole row recolours), like Create'
            if base in have:
                return 'partial', 'undyed %s exists, dye colours missing' % base
    m = re.match(r'crushed_raw_(\w+)$', n)
    if m and 'crushed_%s_ore' % m.group(1) in have:
        return 'done', 'as crushed_%s_ore (shown when the ore exists)' % m.group(1)
    m = re.match(r'(\w+)_window(_pane)?$', n)
    if m and ('window_' + m.group(1)) in have:
        return 'done', 'as window_' + m.group(1)
    for s in CREATE_STONES + ['andesite', 'granite', 'diorite']:
        if n == s and ('natural_' + s) in have:
            return 'done', 'as natural_' + s
        if n == s + '_pillar' and ('pillar_' + s) in have:
            return 'done', 'as pillar_' + s
        if s in n and (re.match(r'(cut|polished_cut|small|layered)_', n) or n == s + '_pillar'):
            old = {'polished_cut_' + s: 'polished_' + s, 'cut_' + s + '_bricks': 'bricks_' + s}.get(n)
            if old and old in have:
                return 'partial', 'old-style %s exists (Create 0.x palette)' % old
            return 'missing', 'Create 6 stone palette (decorative)'
    return 'missing', ''


def main():
    d = json.load(open(MODERN, encoding='utf-8'))
    rows = []
    for k in sorted(d):
        m = re.match(r'^(block|item|entity|fluid)\.create\.([a-z0-9_]+)$', k)
        if m:
            rows.append((m.group(1), m.group(2)))
    have = ours()
    out = [(classify(k, n, have), k, n) for k, n in rows]
    if '--summary' in sys.argv:
        from collections import Counter
        c = Counter(s for (s, _), _, _ in out)
        print(len(out), dict(c))
        return
    for (s, note), k, n in out:
        print(s, k, n, note, sep='\t')


if __name__ == '__main__':
    main()
