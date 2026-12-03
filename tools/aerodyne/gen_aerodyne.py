#!/usr/bin/env python3
"""Create: Aerodyne Propulsion (nl.melonstudios.create.aerodyne, modid createaerodyne) - every asset:
textures (tools/aerodyne/aerotex.py, our own, PIL), block + item models (aeromodels.py, vanilla 1.12 cuboids),
blockstates, lang, recipes, sounds.json and our own synthesised .ogg sounds (numpy + ffmpeg/libvorbis).
Nothing is copied from AeroEngine / Gadgets & Gizmos / Aphelion (all ARR) - only their public feature ideas.

Run from anywhere:  python3 tools/aerodyne/gen_aerodyne.py [--sounds]
"""
import json
import math
import os
import shutil
import subprocess
import sys
import tempfile
import wave

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import aerotex  # noqa: E402
import aeromodels as M  # noqa: E402
from geom import cyl, model_json  # noqa: E402

NS = 'createaerodyne'
ROOT = os.path.normpath(os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', NS))


def save_json(obj, *rel):
    p = os.path.join(ROOT, *rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def plume(axis, a0, a1, length, tex='plume', n=5):
    e = []
    for i in range(n):
        t0, t1 = i / n, (i + 1) / n
        a = a0 + (a1 - a0) * (t0 + t1) / 2
        e += cyl(axis, (8, 8, 8), a, -length * t1, -length * t0, tex, n=8)
    return e


# plumes are 16 px long (vanilla models must stay inside -16..32); the TESR stretches them (AdClient.Draw.LEN)
PLUMES = {'plume_jet': lambda: plume('z', 4.6, 1.2, 16), 'plume_fan': lambda: plume('z', 9.0, 2.5, 16),
          'plume_rocket': lambda: plume('y', 9.5, 3.0, 16), 'plume_beam': lambda: plume('z', 2.2, 1.6, 16, 'plume_blue'),
          'plume_rcs': lambda: plume('z', 1.6, 0.4, 6)}

# block -> (model, base orientation)   base: N = exhaust/front north, D = exhaust down, U = sits on its base (FACING up),
# H = horizontal forward north, '-' = no facing
BLOCKS = {
    'brass_turbojet': ('turbojet', 'N'), 'turbofan_intake': ('turbofan_intake', 'N'), 'turbofan_core': ('turbofan_core', 'N'),
    'vectoring_nozzle': ('vector_nozzle', 'N'), 'afterburner_nozzle': ('afterburner', 'N'),
    'bell_rocket_engine': ('rocket_engine', 'D'), 'arc_beam_thruster': ('beam_thruster', 'N'), 'rcs_thruster': ('rcs_thruster', 'U'),
    'booster_nose_cone': ('booster_nose', 'D'), 'booster_casing': ('booster_casing', 'D'), 'booster_nozzle': ('booster_nozzle', 'D'),
    'pressurized_fuel_tank': ('fuel_tank', '-'), 'flight_controller': ('flight_controller', 'H'), 'air_liquefier': ('air_liquefier', 'U'),
}
BIG = {'turbofan_intake', 'turbofan_core', 'vectoring_nozzle', 'afterburner_nozzle', 'bell_rocket_engine'}
PARTS = {'jet_rotor': 'turbojet_rotor', 'fan_rotor': 'turbofan_intake_rotor', 'vector_gimbal': 'vector_nozzle_gimbal',
         'ab_petals': 'afterburner_petals', 'rocket_gimbal': 'rocket_engine_gimbal', 'plume_jet': 'plume_jet',
         'plume_fan': 'plume_fan', 'plume_rocket': 'plume_rocket', 'plume_beam': 'plume_beam', 'plume_rcs': 'plume_rcs',
         'controller_lever': 'controller_lever', 'controller_stick': 'controller_stick', 'controller_button': 'controller_button'}

DIRS = ['down', 'up', 'north', 'south', 'west', 'east']
_XR = {'up': 'north', 'north': 'down', 'down': 'south', 'south': 'up', 'west': 'west', 'east': 'east'}   # blockstate x=90
_YR = {'north': 'east', 'east': 'south', 'south': 'west', 'west': 'north', 'up': 'up', 'down': 'down'}   # blockstate y=90


def rot_for(base, target):
    for x in (0, 90, 180, 270):
        for y in (0, 90, 180, 270):
            d = base
            for _ in range(x // 90):
                d = _XR[d]
            for _ in range(y // 90):
                d = _YR[d]
            if d == target:
                return x, y
    raise ValueError((base, target))


def blockstates():
    for name, (model, base) in BLOCKS.items():
        ref = '%s:%s' % (NS, model)
        if base == '-':
            save_json({'variants': {'normal': {'model': ref}}}, 'blockstates', name + '.json')
            continue
        variants = {}
        if base == 'H':
            for d, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
                variants['facing=' + d] = dict({'model': ref}, **({'y': y} if y else {}))
        else:
            b = {'N': 'north', 'D': 'down', 'U': 'up'}[base]
            for d in DIRS:
                x, y = rot_for(b, d)
                v = {'model': ref}
                if x:
                    v['x'] = x
                if y:
                    v['y'] = y
                variants['facing=' + d] = v
        save_json({'variants': variants}, 'blockstates', name + '.json')
    save_json({'variants': {'part=' + k: {'model': '%s:%s' % (NS, v)} for k, v in PARTS.items()}}, 'blockstates', 'render_part.json')


def models():
    for name, fn in M.MODELS.items():
        save_json(model_json(fn(), {}), 'models', 'block', name + '.json')
    for name, fn in PLUMES.items():
        save_json(model_json(fn(), {}, ambient=False), 'models', 'block', name + '.json')
    for name, (model, base) in BLOCKS.items():
        obj = {'parent': '%s:block/%s' % (NS, model + ('_item' if name == 'flight_controller' else ''))}   # block model has no levers / stick (TESR)
        if name in BIG:
            obj['display'] = {
                'gui': {'rotation': [30, 225, 0], 'translation': [0, 0, 0], 'scale': [0.42, 0.42, 0.42]},
                'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.18, 0.18, 0.18]},
                'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.35, 0.35, 0.35]},
                'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.25, 0.25, 0.25]},
                'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [0.3, 0.3, 0.3]},
                'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, 0, 0], 'scale': [0.3, 0.3, 0.3]}}
        save_json(obj, 'models', 'item', name + '.json')
    for it in ('turbine_blade', 'thrust_chamber', 'solid_propellant_grain'):
        save_json({'parent': 'item/generated', 'textures': {'layer0': '%s:items/%s' % (NS, it)}}, 'models', 'item', it + '.json')


def textures():
    tdir = os.path.join(ROOT, 'textures', 'blocks')
    os.makedirs(os.path.join(tdir, 'fluid'), exist_ok=True)
    for name, fn in aerotex.ALL.items():
        fn().save(os.path.join(tdir, name + '.png'))
    for fl, col, seed in (('kerosene', (232, 196, 104), 5), ('liquid_oxygen', (160, 214, 255), 6)):
        aerotex.fluid_frame(col, seed).save(os.path.join(tdir, 'fluid', fl + '_still.png'))
        aerotex.fluid_frame(col, seed + 10, flow=True).save(os.path.join(tdir, 'fluid', fl + '_flow.png'))
        for kind in ('still', 'flow'):
            with open(os.path.join(tdir, 'fluid', '%s_%s.png.mcmeta' % (fl, kind)), 'w') as f:
                json.dump({'animation': {'frametime': 3 if kind == 'still' else 2}}, f)
    pdir = os.path.join(ROOT, 'textures', 'particle')
    os.makedirs(pdir, exist_ok=True)
    for k in ('smoke', 'flame', 'spark'):
        aerotex.soft(k).save(os.path.join(pdir, 'soft_' + k + '.png'))
    idir = os.path.join(ROOT, 'textures', 'items')
    os.makedirs(idir, exist_ok=True)
    for it in ('turbine_blade', 'thrust_chamber', 'solid_propellant_grain'):
        aerotex.item_icon(it).save(os.path.join(idir, it + '.png'))


# ------------------------------------------------------------------ recipes (Create Legacy+ items)
def ing(meta):
    return {'item': 'create:ingredient', 'data': meta}


STURDY, TUBE, MECH, ALLOY, CU_INGOT, BRASS_INGOT, CU_SHEET, BRASS_SHEET, IRON_SHEET, BLAZECAKE, PROPELLER = 6, 10, 14, 15, 16, 18, 22, 23, 24, 31, 7
CASING_ANDESITE = {'item': 'create:casing', 'data': 0}
CASING_COPPER = {'item': 'create:casing', 'data': 1}
CASING_BRASS = {'item': 'create:casing', 'data': 2}


def shaped(name, pattern, key, count=1):
    save_json({'type': 'minecraft:crafting_shaped', 'pattern': pattern, 'key': key,
               'result': {'item': '%s:%s' % (NS, name), 'count': count}}, 'recipes', name + '.json')


def own(n):
    return {'item': '%s:%s' % (NS, n)}


def recipes():
    shaped('turbine_blade', ['BIB'], {'B': ing(BRASS_SHEET), 'I': ing(IRON_SHEET)}, 4)
    shaped('thrust_chamber', ['CSC', 'CBC', ' C '], {'C': ing(CU_SHEET), 'S': ing(STURDY), 'B': ing(BLAZECAKE)})
    shaped('solid_propellant_grain', ['GBG', 'GCG'], {'G': {'item': 'minecraft:gunpowder'}, 'B': {'item': 'minecraft:blaze_powder'},
                                                     'C': {'item': 'minecraft:coal', 'data': 32767}}, 4)
    shaped('brass_turbojet', ['STC', 'TBT', 'SHS'], {'S': ing(CU_SHEET), 'T': own('turbine_blade'), 'C': ing(TUBE), 'B': CASING_BRASS,
                                                     'H': own('thrust_chamber')})
    shaped('turbofan_intake', ['TPT', 'TKT', 'S S'], {'T': own('turbine_blade'), 'P': ing(PROPELLER), 'K': CASING_COPPER, 'S': ing(CU_SHEET)})
    shaped('turbofan_core', ['SMS', 'TKT', 'SHS'], {'S': ing(CU_SHEET), 'M': ing(MECH), 'T': own('turbine_blade'), 'K': CASING_COPPER,
                                                    'H': own('thrust_chamber')})
    shaped('vectoring_nozzle', ['BMB', 'C C', 'SCS'], {'B': ing(BRASS_SHEET), 'M': ing(MECH), 'C': ing(CU_SHEET), 'S': ing(STURDY)})
    shaped('afterburner_nozzle', ['BHB', 'C C', 'SKS'], {'B': ing(BRASS_SHEET), 'H': own('thrust_chamber'), 'C': ing(CU_SHEET), 'S': ing(STURDY),
                                                         'K': ing(BLAZECAKE)})
    shaped('bell_rocket_engine', ['AMA', 'HKH', 'S S'], {'A': ing(ALLOY), 'M': ing(MECH), 'H': own('thrust_chamber'), 'K': CASING_COPPER,
                                                         'S': ing(STURDY)})
    shaped('arc_beam_thruster', ['CTC', 'TGT', 'CKC'], {'C': ing(CU_SHEET), 'T': ing(TUBE), 'G': {'item': 'create:ingredient', 'data': 4},
                                                        'K': CASING_ANDESITE})
    shaped('rcs_thruster', ['BPB', 'PKP', ' A '], {'B': ing(BRASS_SHEET), 'P': {'item': 'create:fluid_pipe'}, 'K': CASING_ANDESITE,
                                                   'A': {'item': 'create:shaft'}})
    shaped('booster_casing', ['I I', 'IAI', 'I I'], {'I': ing(IRON_SHEET), 'A': ing(ALLOY)})
    shaped('booster_nozzle', [' C ', 'IHI'], {'C': own('booster_casing'), 'I': ing(IRON_SHEET), 'H': own('thrust_chamber')})
    shaped('booster_nose_cone', [' I ', 'IAI'], {'I': ing(IRON_SHEET), 'A': ing(ALLOY)})
    shaped('pressurized_fuel_tank', ['SBS', 'STS', 'SBS'], {'S': ing(CU_SHEET), 'B': ing(BRASS_INGOT), 'T': {'item': 'create:fluid_tank'}})
    shaped('flight_controller', ['LGL', 'MTM', 'AKA'], {'L': {'item': 'minecraft:lever'}, 'G': {'item': 'minecraft:glass_pane'},
                                                        'M': ing(MECH), 'T': ing(TUBE), 'A': ing(ALLOY), 'K': CASING_ANDESITE})
    shaped('air_liquefier', ['SIS', 'FTF', 'SKS'], {'S': ing(CU_SHEET), 'I': {'item': 'minecraft:packed_ice'}, 'F': {'item': 'create:encased_fan'},
                                                   'T': {'item': 'create:fluid_tank'}, 'K': CASING_COPPER})


# ------------------------------------------------------------------ lang
LANG = '''itemGroup.createaerodyne=Create: Aerodyne Propulsion
tile.createaerodyne.brass_turbojet.name=Brass Turbojet
tile.createaerodyne.turbofan_intake.name=Aerodyne Turbofan Intake
tile.createaerodyne.turbofan_core.name=Aerodyne Turbofan Core
tile.createaerodyne.vectoring_nozzle.name=Vectoring Nozzle
tile.createaerodyne.afterburner_nozzle.name=Afterburner Nozzle
tile.createaerodyne.bell_rocket_engine.name=Bell Rocket Engine
tile.createaerodyne.arc_beam_thruster.name=Arc Beam Thruster
tile.createaerodyne.rcs_thruster.name=RCS Thruster Pod
tile.createaerodyne.booster_nose_cone.name=Booster Nose Cone
tile.createaerodyne.booster_casing.name=Solid Booster Casing
tile.createaerodyne.booster_nozzle.name=Solid Booster Nozzle
tile.createaerodyne.pressurized_fuel_tank.name=Pressurized Fuel Tank
tile.createaerodyne.flight_controller.name=Aerodyne Flight Controller
tile.createaerodyne.air_liquefier.name=Air Liquefier
tile.createaerodyne.render_part.name=Aerodyne Render Part
item.createaerodyne.turbine_blade.name=Turbine Blade
item.createaerodyne.thrust_chamber.name=Thrust Chamber
item.createaerodyne.solid_propellant_grain.name=Solid Propellant Grain
fluid.createaerodyne.kerosene=Kerosene
fluid.createaerodyne.liquid_oxygen=Liquid Oxygen
createaerodyne.status.turbojet=Turbojet: throttle %1$s%%, %2$s kN | fuel %3$s mB %4$s | heat %6$s%%
createaerodyne.status.vector=Turbofan (%7$s cores, %8$s): throttle %1$s%%, %2$s kN | fuel %3$s mB %4$s | gimbal %9$s / %10$s deg
createaerodyne.status.afterburner=Afterburning Turbofan (%7$s cores, %8$s): throttle %1$s%%, %2$s kN | fuel %3$s mB %4$s | heat %6$s%%
createaerodyne.status.rocket=Bell Rocket: throttle %1$s%%, %2$s kN | fuel %3$s mB %4$s, oxidizer %5$s mB | heat %6$s%% | gimbal %9$s / %10$s deg
createaerodyne.status.beam=Arc Beam: power %1$s%%, %2$s kN | %3$s FE stored
createaerodyne.status.fan_part=Turbofan part (no nozzle found): fuel %1$s mB %2$s
createaerodyne.status.booster_casing=Booster Casing: %1$s / %2$s grains
createaerodyne.status.booster_nozzle=Booster: %3$s casings, %4$s burning (%5$s)
createaerodyne.status.tank=Fuel Tank: %1$s mB %2$s | group %3$s / %4$s mB
createaerodyne.status.controller=Flight Controller: throttle %1$s%% | lever %2$s | stability assist %3$s | pilot %4$s
createaerodyne.status.rcs=RCS Pod: %1$s rpm, %2$s nozzles firing
createaerodyne.status.liquefier=Air Liquefier: %1$s rpm | %2$s mB liquid oxygen
createaerodyne.controller.taken=You have the controls: W/S throttle, Space/X climb/sink (lift engines hold altitude), Ctrl afterburner (+Space = fast climb), A/D yaw, Shift to leave
createaerodyne.controller.lever=Throttle lever: %1$s / 15
createaerodyne.controller.sas_on=Stability assist ON
createaerodyne.controller.sas_off=Stability assist OFF
title.ponder.createaerodyne.brass_turbojet=Flying on a Brass Turbojet
tooltip.ponder.createaerodyne.brass_turbojet.0=The exhaust points at you when you place it, so it pushes the way you were looking (sneak to place it against the clicked face)
tooltip.ponder.createaerodyne.brass_turbojet.1=Fuel: buckets, Create pipes, or any Pressurized Fuel Tank touching it (the whole joined tank group drains)
tooltip.ponder.createaerodyne.brass_turbojet.2=Redstone into any face sets the throttle; a Flight Controller or Physics Helm on the same ship overrides it
tooltip.ponder.createaerodyne.brass_turbojet.3=Pull the throttle below zero (S on a controller) and the reversers open: 40%% thrust backwards
title.ponder.createaerodyne.vectoring_nozzle=Building an Aerodyne Turbofan
tooltip.ponder.createaerodyne.vectoring_nozzle.0=Start with the Intake: its fan spins with the engine
tooltip.ponder.createaerodyne.vectoring_nozzle.1=Add 1 to 3 Cores: each one holds fuel and adds 70 kN
tooltip.ponder.createaerodyne.vectoring_nozzle.2=Finish with a Vectoring Nozzle - the line forms and lights up
tooltip.ponder.createaerodyne.vectoring_nozzle.3=Redstone on a side of the nozzle swings the exhaust toward that side (strength = angle, up to 20 degrees)
tooltip.ponder.createaerodyne.vectoring_nozzle.4=Top and bottom tilt it up and down; a Flight Controller steers every nozzle on the ship for you
tooltip.ponder.createaerodyne.vectoring_nozzle.5=Or end the line with an Afterburner Nozzle: Ctrl or side redstone lights it for 1.6x thrust (3x fuel, it overheats)
title.ponder.createaerodyne.bell_rocket_engine=Lighting a Bell Rocket Engine
tooltip.ponder.createaerodyne.bell_rocket_engine.0=Needs fuel AND an oxidizer (Liquid Oxygen) - or a premixed rocket fuel; touching tanks feed both
tooltip.ponder.createaerodyne.bell_rocket_engine.1=Ignition takes two seconds of sparks
tooltip.ponder.createaerodyne.bell_rocket_engine.2=Then 400 kN - enough to throw a small ship straight up
tooltip.ponder.createaerodyne.bell_rocket_engine.3=The bell gimbals 15 degrees: redstone on its sides or a Flight Controller's stability assist keeps the rocket upright
title.ponder.createaerodyne.booster_casing=Stacking Solid Boosters
tooltip.ponder.createaerodyne.booster_casing.0=Nozzle at the bottom, any number of Casings, a Nose Cone on top
tooltip.ponder.createaerodyne.booster_casing.1=Right-click each Casing with Solid Propellant Grain (16 per casing, 2 seconds each)
tooltip.ponder.createaerodyne.booster_casing.2=Any redstone pulse - or a controller at full throttle - lights it. It cannot be stopped!
title.ponder.createaerodyne.flight_controller=Flying with the Flight Controller
tooltip.ponder.createaerodyne.flight_controller.0=Place it facing the nose of your ship, then assemble the ship and right-click it to sit down
tooltip.ponder.createaerodyne.flight_controller.1=W/S move the throttle and it stays there; below zero opens the reversers. Ctrl = afterburners
tooltip.ponder.createaerodyne.flight_controller.2=Space/X climb and sink: engines that push upward (lift jets, rockets) hold your altitude by themselves. A/D yaw: every gimbal and RCS pod works out its own share
tooltip.ponder.createaerodyne.flight_controller.3=Stability assist damps spin and keeps the deck level (sneak-click with a compass to toggle). Sneak-click empty-handed sets the lever 0/5/10/15
createaerodyne.rocket.bell_blocked=Bell Rocket Engine: the block below the exhaust must stay free - the bell hangs there
createaerodyne.hud.title=Flight Controller
createaerodyne.ponder.none=No Ponder scenes for %1$s
'''


def lang():
    p = os.path.join(ROOT, 'lang', 'en_us.lang')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f:
        f.write(LANG)


# ------------------------------------------------------------------ sounds (synthesised, our own)
SOUNDS = ['jet_loop', 'fan_loop', 'afterburner_loop', 'rocket_loop', 'beam_loop', 'rcs_puff', 'ignite', 'spool_down', 'booster_loop']


def sounds_json():
    save_json({n: {'category': 'block', 'subtitle': '%s.subtitle.%s' % (NS, n),
                   'sounds': [{'name': '%s:%s' % (NS, n), 'stream': False}]} for n in SOUNDS}, 'sounds.json')
    with open(os.path.join(ROOT, 'lang', 'en_us.lang'), 'a') as f:
        for n, t in (('jet_loop', 'Turbojet whines'), ('fan_loop', 'Turbofan roars'), ('afterburner_loop', 'Afterburner thunders'),
                     ('rocket_loop', 'Rocket engine roars'), ('beam_loop', 'Arc beam hums'), ('rcs_puff', 'RCS thruster puffs'),
                     ('ignite', 'Engine ignites'), ('spool_down', 'Engine spools down'), ('booster_loop', 'Solid booster roars')):
            f.write('%s.subtitle.%s=%s\n' % (NS, n, t))


def synth():
    import numpy as np
    sr = 44100
    rng = np.random.default_rng(7)

    def noise(n):
        return rng.standard_normal(n)

    def lowpass(x, a):
        y = np.empty_like(x)
        acc = 0.0
        for i in range(len(x)):
            acc += a * (x[i] - acc)
            y[i] = acc
        return y

    def lp(x, cutoff):
        # one-pole low pass via cumulative trick (fast enough with numpy loop-free exponential filter)
        a = 1 - math.exp(-2 * math.pi * cutoff / sr)
        from scipy.signal import lfilter  # noqa
        return lfilter([a], [1, a - 1], x)

    try:
        import scipy  # noqa
        filt = lp
    except ImportError:
        def filt(x, cutoff):
            return lowpass(x, 1 - math.exp(-2 * math.pi * cutoff / sr))

    def loopify(x, fade=0.25):
        n = int(fade * sr)
        a = x[:n] * np.linspace(0, 1, n)
        b = x[-n:] * np.linspace(1, 0, n)
        out = x[n:].copy()
        out[-n:] = b + a
        return out

    def norm(x, peak=0.8):
        return x / (np.max(np.abs(x)) + 1e-9) * peak

    def t(sec):
        return np.arange(int(sec * sr)) / sr

    out = {}
    T = t(3.25)
    roar = filt(noise(len(T)), 900)
    hiss = filt(noise(len(T)), 6000) - filt(noise(len(T)), 1500) * 0.5
    whine = np.sin(2 * np.pi * 1850 * T + 0.3 * np.sin(2 * np.pi * 3 * T)) * 0.18 + np.sin(2 * np.pi * 3700 * T) * 0.05
    out['jet_loop'] = loopify(norm(roar * 0.6 + hiss * 0.35 + whine))
    hum = np.sin(2 * np.pi * 120 * T) * 0.25 + np.sin(2 * np.pi * 240 * T) * 0.12
    out['fan_loop'] = loopify(norm(filt(noise(len(T)), 500) * 0.9 + hiss * 0.15 + hum + np.sin(2 * np.pi * 920 * T) * 0.06))
    crackle = (rng.random(len(T)) > 0.9985).astype(float) * rng.standard_normal(len(T)) * 3
    crackle = filt(crackle, 3000)
    out['afterburner_loop'] = loopify(norm(filt(noise(len(T)), 260) * 1.3 + roar * 0.5 + crackle * 0.6))
    out['rocket_loop'] = loopify(norm(filt(noise(len(T)), 180) * 1.5 + filt(noise(len(T)), 1200) * 0.5 + crackle * 0.9))
    out['booster_loop'] = loopify(norm(filt(noise(len(T)), 140) * 1.6 + filt(noise(len(T)), 2500) * 0.4 + crackle * 1.2))
    buzz = np.sign(np.sin(2 * np.pi * 110 * T)) * 0.12 + np.sin(2 * np.pi * 220 * T) * 0.2 + np.sin(2 * np.pi * 1320 * T) * 0.05
    out['beam_loop'] = loopify(norm(filt(buzz, 2500) + filt(noise(len(T)), 4000) * 0.08))
    P = t(0.35)
    env = np.exp(-P * 14)
    out['rcs_puff'] = norm((filt(noise(len(P)), 5000) - filt(noise(len(P)), 800)) * env)
    I = t(2.0)
    click = np.zeros(len(I))
    for k in range(6):
        i0 = int((0.05 + k * 0.09) * sr)
        click[i0:i0 + 200] += rng.standard_normal(200) * np.exp(-np.arange(200) / 30)
    whoosh = filt(noise(len(I)), 400) * np.clip((I - 0.55) * 2.5, 0, 1) * np.exp(-np.clip(I - 1.2, 0, None) * 3)
    out['ignite'] = norm(click * 0.8 + whoosh * 1.2)
    D = t(2.5)
    f = 1800 * np.exp(-D * 1.2) + 200
    ph = 2 * np.pi * np.cumsum(f) / sr
    out['spool_down'] = norm((np.sin(ph) * 0.25 + filt(noise(len(D)), 700) * 0.6) * np.exp(-D * 1.3))

    sdir = os.path.join(ROOT, 'sounds')
    os.makedirs(sdir, exist_ok=True)
    tmp = tempfile.mkdtemp()
    for name, x in out.items():
        wav = os.path.join(tmp, name + '.wav')
        with wave.open(wav, 'w') as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(sr)
            w.writeframes((np.clip(x, -1, 1) * 32000).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '4',
                        os.path.join(sdir, name + '.ogg')], check=True)
    shutil.rmtree(tmp)


def main():
    textures()
    models()
    blockstates()
    recipes()
    lang()
    sounds_json()
    if '--sounds' in sys.argv:
        synth()
    print('assets written to', ROOT)


if __name__ == '__main__':
    main()
