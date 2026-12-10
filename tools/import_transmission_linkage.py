#!/usr/bin/env python3
"""Transmission & Linkage port (Create Aeronautics add-on by enxv233, github userenxv/aeronautics-utility-objects,
CC BY-NC 4.0): copies its block textures + Blockbench models into create:block/aeronautics/tl/ (namespace rewritten,
NeoForge-only keys dropped), writes our blockstates / item models / recipes / lang and the licence NOTICE.
The licence allows this with credit and only for non-commercial use - Create Legacy+ is free; never sell it.

Run:  python3 tools/import_transmission_linkage.py  (source clone in ~/mc-mods/research/aero-utility-src)
"""
import json
import os
import shutil

import gen_aeronautics as g

SRC = os.path.expanduser('~/mc-mods/research/aero-utility-src/src/main/resources/assets/aeronautics_utility_objects')
ROOT = g.ROOT
NS = 'aeronautics_utility_objects:'
TL = 'create:block/aeronautics/tl/'
UPR = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'east': {'x': 90, 'y': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}}
DROP = ('format_version', 'credit', 'render_type', 'texture_size', 'loader', 'groups', 'display')


def rewrite(v):
    if isinstance(v, str):
        if v.startswith(NS + 'block/'):
            return TL + v[len(NS + 'block/'):]
        if v.startswith(NS + 'item/'):
            return TL + 'item_' + v[len(NS + 'item/'):]
        if v.startswith(NS):
            return TL + v[len(NS):]
        if v == 'minecraft:block/block':
            return 'block/block'
        return v
    if isinstance(v, dict):
        return {k: rewrite(x) for k, x in v.items() if k not in DROP}
    if isinstance(v, list):
        return [rewrite(x) for x in v]
    return v


def model_in(rel):
    with open(os.path.join(SRC, 'models', rel)) as f:
        return json.load(f)


def model_out(name, obj):
    g.save_json(obj, os.path.join(ROOT, 'models', 'block', 'aeronautics', 'tl', name + '.json'))


def main():
    os.makedirs(os.path.join(ROOT, 'textures', 'block', 'aeronautics', 'tl'), exist_ok=True)
    for t in os.listdir(os.path.join(SRC, 'textures', 'block')):
        if t.endswith('.png'):
            shutil.copy(os.path.join(SRC, 'textures', 'block', t), os.path.join(ROOT, 'textures', 'block', 'aeronautics', 'tl', t))
    for rel, name in (('1.json', '1'), ('block/hydraulic_connection_head.json', 'hydraulic_connection_head'),
                      ('block/control_block.json', 'control_block'), ('block/control_block_powered.json', 'control_block_powered'),
                      ('block/control_block_rolled.json', 'control_block_rolled'), ('block/control_block_powered_rolled.json', 'control_block_powered_rolled'),
                      ('block/control_block_item_shaft.json', 'control_block_item_shaft'),
                      ('block/hydraulic_rod.json', 'hydraulic_rod'), ('block/creative_hydraulic_rod.json', 'creative_hydraulic_rod'),
                      ('block/brass_universal_joint.json', 'brass_universal_joint'),
                      ('block/damping_stress_bearing_body.json', 'damping_stress_bearing_body'), ('block/damping_stress_bearing_head.json', 'damping_stress_bearing_head'), ('block/universal_joint_link_core.json', 'universal_joint_link_core'),
                      ('block/hydraulic_hinge_sleeve.json', 'hydraulic_hinge_sleeve'), ('block/universal_joint_link_core0.json', 'universal_joint_link_core0'),
                      ('block/universal_joint_link_sleeve.json', 'universal_joint_link_sleeve'), ('block/brass_universal_jointhead.json', 'brass_universal_jointhead'),
                      ('block/universal_joint_link_core0_a1.json', 'universal_joint_link_core0_a1'),
                      ('item/hydraulic_rod.json', 'item_hydraulic_rod'), ('item/universal_joint_rod.json', 'item_universal_joint_rod'),
                      ('item/universal_joint_rod2.json', 'item_universal_joint_rod2'), ('item/creative_hydraulic_rod.json', 'item_creative_hydraulic_rod')):
        m = rewrite(model_in(rel))
        if name.startswith('item_') and 'parent' in m and m['parent'] == 'block/block':
            m['parent'] = 'block/block'
        model_out(name, m)
    # control block items: body + shaft in one (the NeoForge composite loader is gone in 1.12)
    body, shaft = model_in('block/control_block.json'), model_in('block/control_block_item_shaft.json')
    merged = rewrite(body)
    merged['textures'].update(rewrite(shaft).get('textures', {}))
    merged['elements'] = merged['elements'] + rewrite(shaft)['elements']
    model_out('control_block_item', merged)

    st = os.path.join(ROOT, 'blockstates')
    def bs(name, variants):
        g.save_json({'variants': variants}, os.path.join(st, name + '.json'))
    bs('pneumatic_connection_head', {'facing=' + f: dict({'model': 'create:aeronautics/tl/hydraulic_connection_head'}, **r) for f, r in UPR.items()})
    # the spinning yoke (upstream's brass head partial) turns with the head's shaft, so it follows the head's facing
    bs('universal_joint_yoke_part', {'facing=' + f: dict({'model': 'create:aeronautics/tl/brass_universal_jointhead'}, **r) for f, r in UPR.items()})
    bs('universal_joint_head', {'facing=' + f: dict({'model': 'create:aeronautics/tl/brass_universal_joint'}, **r) for f, r in UPR.items()})
    with open(os.path.join(SRC, 'blockstates', 'hydraulic_regulator.json')) as f:
        reg = json.load(f)['variants']
    bs('pneumatic_regulator', {k: {kk: (vv.replace(NS + 'block/', 'create:aeronautics/tl/') if isinstance(vv, str) else vv) for kk, vv in v.items()}
                               for k, v in reg.items()})
    body, head = rewrite(model_in('block/damping_stress_bearing_body.json')), rewrite(model_in('block/damping_stress_bearing_head.json'))
    body['elements'] = body['elements'] + head['elements']
    model_out('damping_stress_bearing_full', body)
    opp = {'up': 'down', 'down': 'up', 'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}
    # the plate (model top) faces the swivel bearing behind it; the output shaft leaves the base side
    bs('kinetic_conversion_bearing', {'facing=' + f: dict({'model': 'create:aeronautics/tl/damping_stress_bearing_full'}, **UPR[opp[f]]) for f in UPR})
    for part, mdl in (('pneumatic_rod_part', 'hydraulic_rod'), ('creative_pneumatic_rod_part', 'creative_hydraulic_rod'),
                      ('universal_joint_link_part', 'universal_joint_link_core'), ('pneumatic_rod_sleeve_part', 'hydraulic_hinge_sleeve'),
                      ('linkage_thin_core_part', 'universal_joint_link_core0'), ('universal_joint_sleeve_part', 'universal_joint_link_sleeve'),
                      ('andesite_joint_link_part', 'universal_joint_link_core0_a1')):
        bs(part, {'facing=' + f: {'model': 'create:aeronautics/tl/' + mdl} for f in UPR})
    for item, parent in (('pneumatic_connection_head', 'hydraulic_connection_head'), ('universal_joint_head', 'brass_universal_joint'),
                         ('pneumatic_regulator', 'control_block_item'), ('kinetic_conversion_bearing', 'damping_stress_bearing_full'), ('pneumatic_rod', 'item_hydraulic_rod'),
                         ('creative_pneumatic_rod', 'item_creative_hydraulic_rod'), ('brass_universal_joint_rod', 'item_universal_joint_rod'),
                         ('andesite_universal_joint_rod', 'item_universal_joint_rod2')):
        g.item_model(item, {'parent': 'create:block/aeronautics/tl/' + parent})

    def ing(n):
        return {'item': 'create:ingredient', 'data': n}
    R = {'type': 'minecraft:crafting_shaped'}
    g.recipe('pneumatic_connection_head', dict(R, pattern=[' c ', 'ipi', ' b '], key={'c': {'item': 'create:chute'}, 'i': ing(24), 'p': ing(14), 'b': {'item': 'create:casing', 'data': 2}},
                                                result={'item': 'create:pneumatic_connection_head'}))
    g.recipe('pneumatic_regulator', dict(R, pattern=['bcb', 'epe', 'bfb'], key={'b': {'item': 'create:casing', 'data': 2}, 'c': {'item': 'create:chute'}, 'e': ing(10),
                                                                                 'p': ing(14), 'f': {'item': 'create:encased_fan'}}, result={'item': 'create:pneumatic_regulator'}))
    g.recipe('pneumatic_rod', dict(R, pattern=[' s ', 'bpb', ' t '], key={'s': {'item': 'create:shaft'}, 'b': ing(23), 'p': {'item': 'create:fluid_pipe'}, 't': {'item': 'create:fluid_tank'}},
                                   result={'item': 'create:pneumatic_rod'}))
    g.recipe('universal_joint_head', dict(R, pattern=[' s ', 'dpd', ' b '], key={'s': {'item': 'create:shaft'}, 'd': {'item': 'minecraft:slime_ball'}, 'p': ing(14), 'b': {'item': 'create:casing', 'data': 2}},
                                          result={'item': 'create:universal_joint_head'}))
    g.recipe('brass_universal_joint_rod', dict(R, pattern=[' s ', 'bpb', ' s '], key={'s': {'item': 'create:shaft'}, 'b': ing(23), 'p': {'item': 'create:aero_spring'}},
                                               result={'item': 'create:brass_universal_joint_rod'}))
    g.recipe('andesite_universal_joint_rod', dict(R, pattern=[' s ', 'apa', ' s '], key={'s': {'item': 'create:shaft'}, 'a': ing(15), 'p': {'item': 'create:aero_spring'}},
                                                  result={'item': 'create:andesite_universal_joint_rod'}))

    g.recipe('kinetic_conversion_bearing', dict(R, pattern=[' c ', 'cpc', ' c '], key={'c': ing(22), 'p': {'item': 'create:swivel_bearing'}},
                                                result={'item': 'create:kinetic_conversion_bearing'}))
    lang = [
        'tile.create.kinetic_conversion_bearing.name=Kinetic Conversion Bearing',
        'create.linkage.converter_status=Kinetic Conversion Bearing: swivel behind it %s, putting out %s RPM (the rotor\'s real spin)',
        'tile.create.pneumatic_connection_head.name=Pneumatic Connection Head',
        'tile.create.pneumatic_regulator.name=Pneumatic Regulator',
        'tile.create.universal_joint_head.name=Universal Joint Head',
        'item.create.pneumatic_rod.name=Pneumatic Rod',
        'item.create.creative_pneumatic_rod.name=Creative Pneumatic Rod',
        'item.create.brass_universal_joint_rod.name=Brass Universal Joint Rod',
        'item.create.andesite_universal_joint_rod.name=Andesite Universal Joint Rod',
        'create.linkage.rod_tip.1=Right-click two Pneumatic Heads to link them (they hold the linked length)',
        'create.linkage.rod_tip.2=Creative: a very stiff pneumatic link',
        'create.linkage.rod_tip.3=Right-click two Universal Joint Heads: elastic short link that passes rotation',
        'create.linkage.rod_tip.4=Right-click two Universal Joint Heads: reaches far, breaks past 2.5 blocks of strain',
        'create.linkage.picked=First head selected - right-click the other head with the rod',
        'create.linkage.linked=Link created (%s blocks)',
        'create.linkage.unlinked=Link removed',
        'create.linkage.same_type=Use the same kind of head at both ends (pneumatic rods: pneumatic heads, joint rods: joint heads)',
        'create.linkage.same_structure=Both ends are on the same structure - one end must be on another ship or in the world',
        'create.linkage.too_far=Too far away to link',
        'create.linkage.pneumatic_status=Pneumatic rod: %s blocks now, expected %s (wrench-scroll), return force %s/5 (click), stretch resistance %s/5 (sneak + wrench-scroll), %s',
        'create.linkage.regulator_status=Pneumatic Regulator: stroke %s blocks at redstone 15 (wrench-scroll), shaft %s RPM, redstone %s',
        'create.linkage.joint_status=Universal Joint Head: link %s, %s RPM, %s',
    ]
    marker = '# Transmission & Linkage port (enxv233, CC BY-NC 4.0)'
    with open(g.LANG) as f:
        cur = f.read()
    if marker in cur:
        start = cur.index('\n' + marker)
        end = cur.find('\n# ', start + 1)
        cur = cur[:start] + (cur[end:] if end >= 0 else '\n')
    with open(g.LANG, 'w') as f:
        f.write(cur.rstrip('\n') + '\n\n' + marker + '\n' + '\n'.join(lang) + '\n')

    notice = os.path.join(ROOT, '..', '..', 'META-INF', 'transmission_linkage', 'NOTICE.txt')
    os.makedirs(os.path.dirname(notice), exist_ok=True)
    with open(notice, 'w') as f:
        f.write('Pneumatic Connection Head, Pneumatic Regulator, Pneumatic / Creative Pneumatic Rod, Universal Joint Head, the\n'
                'Brass / Andesite Universal Joint Rods and the Kinetic Conversion Bearing are ported from "Create Aeronautics: Transmission & Linkage" by enxv233\n'
                '(https://github.com/userenxv/aeronautics-utility-objects), licensed CC BY-NC 4.0\n'
                '(https://creativecommons.org/licenses/by-nc/4.0/). Its textures and models are used with credit (namespace\n'
                'changed, assets/create/textures|models/block/aeronautics/tl); the code is our own 1.12 rewrite for Valkyrien\n'
                'Skies. NON-COMMERCIAL: this part of Create Legacy+ may not be sold or used commercially.\n')


if __name__ == '__main__':
    main()
