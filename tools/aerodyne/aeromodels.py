"""Create: Aerodyne Propulsion - our own block models (original geometry, Create-style brass / copper / andesite).
Every function returns a list of vanilla 1.12 model elements. Convention: jets blow their exhaust to NORTH (-z);
rocket engine + solid booster blow DOWN (-y); RCS pod sits on its base (FACING up); controller faces SOUTH to the pilot.
Moving parts are separate models (suffix _rotor / _gimbal / _plume), spun or tilted by the TESR in game."""
from geom import box, ring, cyl, spokes

C = (8, 8, 8)


# ------------------------------------------------------------------ Brass Turbojet (1 block)
def turbojet():
    e = []
    e += cyl('z', C, 5.6, 3, 12, 'brass_plain')                                   # body
    e += ring('z', C, 6.2, 0.8, 5.5, 6.8, 'copper_band', end_tex='copper_band')   # bands
    e += ring('z', C, 6.2, 0.8, 9.0, 10.3, 'copper_band', end_tex='copper_band')
    e += ring('z', C, 7.0, 1.3, 12, 16, 'copper_plate', end_tex='brass_plain', inner_tex='steel_dark')  # intake lip
    e += cyl('z', C, 5.8, 12.2, 12.6, 'steel_dark')                               # intake back wall
    e += ring('z', C, 5.2, 0.9, 0.2, 3.2, 'nozzle_heat', inner_tex='nozzle_inner', end_tex='nozzle_heat')  # nozzle
    e += cyl('z', C, 4.0, 1.4, 1.8, 'glow_core')                                  # hot core seen in the nozzle
    e.append(box((3.5, 13.6, 4), (12.5, 16, 11.5), {'*': 'mount_plate', 'down': 'steel_dark'}))          # mounting saddle
    e.append(box((6.6, 12.2, 5), (9.4, 13.8, 10.5), 'steel_dark'))                                      # pylon
    e.append(box((12.6, 6.5, 6), (14.6, 8.5, 11), 'pipe'))                                              # fuel line
    e.append(box((12.2, 6.0, 10.5), (15.2, 9.0, 11.5), 'brass_plain'))                                  # flange
    e.append(box((13.8, 7.2, 5.0), (15.6, 12.5, 6.4), 'pipe'))                                          # riser to saddle
    e.append(box((1.4, 6.8, 7.0), (2.8, 9.2, 9.6), 'redstone_port'))                                    # igniter box
    return e


def turbojet_rotor():
    e = []
    e += spokes('z', C, 10.4, 1.5, 13.4, 14.2, 'fan_blade', count=8)
    e += cyl('z', C, 2.0, 13.0, 15.0, 'spinner', end_tex='spinner')
    e += cyl('z', C, 1.2, 15.0, 16.2, 'spinner', n=8, end_tex='spinner')
    return e


# ------------------------------------------------------------------ Aerodyne Turbofan (3-4 block line)
FAN_A = 13.0     # nacelle apothem: 26 px wide, overhangs the block by 5 px each side


def fan_intake():
    e = []
    e += ring('z', C, FAN_A, 1.6, 0, 13.5, 'copper_plate', inner_tex='steel_dark')
    e += ring('z', C, FAN_A + 0.7, 2.6, 13.5, 16, 'brass_plain', end_tex='brass_plain', inner_tex='brass_plain')  # lip
    e += cyl('z', C, FAN_A - 1.5, 1.0, 1.6, 'steel_dark')                          # back wall
    e += spokes('z', C, 2 * (FAN_A - 1.6), 0.9, 3.0, 4.4, 'andesite_casing', count=4)   # stator struts
    e += cyl('z', C, 3.6, 1.6, 8.0, 'brass_plain', end_tex='brass_plain')            # hub
    e.append(box((-3.6, 3.0, 9.0), (-2.6, 13.0, 11.6), 'steel_dark'))                   # inner acoustic liners
    return e


def fan_intake_rotor():
    e = []
    e += spokes('z', C, 2 * (FAN_A - 2.0), 2.6, 9.0, 10.0, 'fan_blade', count=8)
    e += cyl('z', C, 3.4, 8.0, 11.5, 'spinner', end_tex='spinner')
    e += cyl('z', C, 2.4, 11.5, 13.5, 'spinner', end_tex='spinner')
    e += cyl('z', C, 1.2, 13.5, 14.8, 'spinner', n=8, end_tex='spinner')
    return e


def fan_core():
    e = []
    e += ring('z', C, FAN_A, 1.8, 0, 16, 'copper_plate', end_tex='copper_plate')
    e += cyl('z', C, FAN_A - 1.6, 0.4, 15.6, 'steel_dark')
    e += ring('z', C, FAN_A + 0.6, 0.8, 1.0, 3.0, 'copper_band', end_tex='brass_plain')
    e += ring('z', C, FAN_A + 0.6, 0.8, 13.0, 15.0, 'copper_band', end_tex='brass_plain')
    # access panels, gauges, vents, fuel manifold
    e.append(box((-5.8, 3.0, 4.0), (-4.6, 13.0, 12.0), {'*': 'andesite_casing', 'west': 'vent'}))
    e.append(box((20.6, 3.0, 4.0), (21.8, 13.0, 12.0), {'*': 'andesite_casing', 'east': 'vent'}))
    e.append(box((3.0, 20.4, 3.5), (13.0, 21.8, 12.5), 'mount_plate'))                  # pylon plate
    e.append(box((6.0, 21.8, 5.0), (10.0, 26.0, 11.0), {'*': 'steel_dark', 'up': 'mount_plate'}))  # pylon
    e.append(box((15.5, 18.6, 5.5), (18.5, 20.6, 10.5), {'*': 'brass_plain', 'up': 'gauge'}))     # gauge pod
    e.append(box((-3.0, -6.4, 2.0), (19.0, -4.6, 4.0), 'pipe'))                          # fuel manifold
    e.append(box((-3.0, -6.4, 12.0), (19.0, -4.6, 14.0), 'pipe'))
    e.append(box((6.5, -7.0, 1.0), (9.5, -4.2, 15.0), {'*': 'pipe', 'down': 'brass_plain'}))      # inlet spine
    e.append(box((6.0, -7.6, 7.0), (10.0, -6.6, 9.0), 'redstone_port'))
    return e


def fan_vector_nozzle():
    """static half: tail cowl + gimbal yoke with pivot pins and two actuator rams"""
    e = []
    e += ring('z', C, FAN_A, 1.8, 11.0, 16, 'copper_plate', end_tex='brass_plain')
    e += cyl('z', C, FAN_A - 1.6, 15.2, 15.8, 'steel_dark')
    e.append(box((-6.0, 6.0, 4.0), (-4.0, 10.0, 12.0), 'brass_casing'))                 # yoke arms
    e.append(box((20.0, 6.0, 4.0), (22.0, 10.0, 12.0), 'brass_casing'))
    e += cyl('x', (8, 8, 6.5), 1.6, -6.6, -3.4, 'steel_dark', n=8, end_tex='brass_plain')   # pivot pins
    e += cyl('x', (8, 8, 6.5), 1.6, 19.4, 22.6, 'steel_dark', n=8, end_tex='brass_plain')
    e.append(box((6.8, 19.5, 7.0), (9.2, 21.5, 14.5), 'steel_dark'))                    # actuator rams
    e.append(box((6.8, -5.5, 7.0), (9.2, -3.5, 14.5), 'steel_dark'))
    e.append(box((7.3, 19.8, 2.0), (8.7, 21.2, 7.0), 'brass_plain'))                    # ram pistons
    e.append(box((7.3, -5.2, 2.0), (8.7, -3.8, 7.0), 'brass_plain'))
    return e


def fan_vector_nozzle_gimbal():
    e = []
    e += ring('z', C, 11.0, 1.4, 4.0, 11.0, 'nozzle_heat', inner_tex='nozzle_inner', end_tex='brass_plain')
    e += ring('z', C, 9.6, 1.2, -2.0, 4.0, 'nozzle_heat', inner_tex='nozzle_inner', end_tex='nozzle_heat')
    e += ring('z', C, 11.6, 0.6, 9.0, 10.5, 'copper_band', end_tex='copper_band')       # gimbal collar
    e += cyl('z', C, 6.0, 6.0, 7.0, 'glow_core')                                        # turbine glow
    e += cyl('z', C, 2.6, 7.0, 10.5, 'steel_dark', end_tex='nozzle_inner')              # tail cone
    return e


def fan_afterburner():
    e = []
    e += ring('z', C, FAN_A, 1.8, 10.0, 16, 'copper_plate', end_tex='brass_plain')
    e += ring('z', C, 11.6, 1.4, 3.0, 10.0, 'nozzle_heat', inner_tex='nozzle_inner', end_tex='nozzle_heat')
    e += ring('z', C, 12.2, 0.6, 7.0, 8.4, 'brass_plain', end_tex='brass_plain')        # actuation ring
    e += ring('z', C, 6.4, 0.8, 11.0, 12.0, 'glow_core', n=16)                          # flame holder (V-gutter)
    e += ring('z', C, 3.4, 0.8, 11.0, 12.0, 'glow_core', n=8)
    e += spokes('z', C, 18.0, 0.8, 12.0, 12.8, 'steel_dark', count=4)                   # spray bars
    e += cyl('z', C, FAN_A - 1.6, 15.0, 15.6, 'nozzle_inner')
    return e


def fan_afterburner_petals():
    """the variable-area petals (TESR opens them with the afterburner)"""
    e = []
    e += ring('z', C, 11.0, 1.0, -3.0, 3.2, 'nozzle_heat', inner_tex='nozzle_inner', end_tex='nozzle_heat', width_scale=0.92)
    return e


# ------------------------------------------------------------------ RCS thruster pod
def rcs():
    e = []
    e.append(box((1.5, 0, 1.5), (14.5, 2.5, 14.5), {'*': 'andesite_casing', 'up': 'mount_plate'}))
    e += cyl('y', C, 4.6, 2.5, 10.5, 'brass_plain', n=8, end_tex='brass_casing')
    e += ring('y', C, 5.1, 0.7, 4.0, 5.0, 'copper_band', n=8, end_tex='copper_band')
    e += cyl('y', (8, 11.5, 8), 3.6, 10.5, 12.0, 'copper_plate', n=8, end_tex='copper_plate')
    e += cyl('y', (8, 12.5, 8), 2.0, 12.0, 13.4, 'brass_plain', n=8, end_tex='glow_blue')   # status lamp cap
    for d in ('n', 's', 'w', 'e'):
        e += _rcs_nozzle(d)
    return e


def _rcs_nozzle(d):
    # neck 2x2 -> bell 3x3 -> lip 4x4, centred at y=7.5 on each side
    y0 = 7.5
    parts = [(4.6, 6.2, 1.0, 'steel_dark'), (6.2, 7.6, 1.5, 'nozzle_heat'), (7.6, 8.6, 2.1, 'nozzle_heat')]
    out = []
    for (r0, r1, h, tx) in parts:
        f = {'*': tx}
        if d in ('n', 's'):
            s = -1 if d == 'n' else 1
            z0, z1 = 8 + s * r0, 8 + s * r1
            f['north' if d == 'n' else 'south'] = 'nozzle_inner'
            out.append(box((8 - h, y0 - h, min(z0, z1)), (8 + h, y0 + h, max(z0, z1)), f))
        else:
            s = -1 if d == 'w' else 1
            x0, x1 = 8 + s * r0, 8 + s * r1
            f['west' if d == 'w' else 'east'] = 'nozzle_inner'
            out.append(box((min(x0, x1), y0 - h, 8 - h), (max(x0, x1), y0 + h, 8 + h), f))
    return out


# ------------------------------------------------------------------ Arc Beam Thruster (FE)
def beam():
    e = []
    e.append(box((2.0, 2.0, 9.0), (14.0, 14.0, 16.0), {'*': 'andesite_casing', 'south': 'redstone_port'}))
    e += ring('z', C, 6.6, 1.6, 6.0, 8.0, 'copper_band', end_tex='copper_plate', inner_tex='glow_blue')
    e += ring('z', C, 5.8, 1.4, 3.0, 4.6, 'copper_band', end_tex='copper_plate', inner_tex='glow_blue')
    e += ring('z', C, 4.6, 0.6, 3.0, 9.0, 'glow_blue')                                  # plasma liner
    e += cyl('z', C, 2.4, 0.6, 9.0, 'brass_plain', end_tex='brass_casing')              # emitter spine
    e += cyl('z', C, 3.2, -0.6, 0.6, 'glass_blue', end_tex='glass_blue')                # focusing lens
    for (x, y) in ((1.0, 1.0), (13.0, 1.0), (1.0, 13.0), (13.0, 13.0)):                  # capacitor posts
        e.append(box((x, y, 3.5), (x + 2, y + 2, 9.0), {'*': 'glow_blue', 'north': 'brass_plain'}))
    return e


# ------------------------------------------------------------------ Bell Rocket Engine (exhaust DOWN)
def rocket_mount():
    e = []
    e.append(box((0.5, 13.5, 0.5), (15.5, 16.0, 15.5), {'*': 'mount_plate', 'down': 'steel_dark'}))
    e += ring('y', C, 6.9, 1.0, 12.4, 13.6, 'steel_dark', end_tex='brass_plain')       # gimbal ring
    e += cyl('y', (3.0, 10.5, 12.0), 1.6, 9.0, 13.5, 'copper_plate', n=8, end_tex='brass_plain')   # turbopump
    e += cyl('x', (3.0, 9.6, 12.0), 1.8, 1.4, 5.0, 'brass_plain', n=8, end_tex='spinner')
    e.append(box((11.5, 9.5, 2.0), (14.5, 13.5, 5.0), {'*': 'brass_casing', 'down': 'redstone_port'}))  # valve box
    return e


def rocket_gimbal():
    e = []
    e += cyl('y', C, 5.2, 11.0, 12.6, 'brass_plain', end_tex='brass_casing')           # injector dome
    e += cyl('y', C, 4.2, 5.0, 11.0, 'copper_plate', end_tex='copper_plate')           # chamber
    e += ring('y', C, 4.6, 0.5, 7.5, 8.5, 'copper_band', end_tex='copper_band')
    e += cyl('y', C, 3.0, 2.5, 5.0, 'copper_plate', end_tex='copper_plate')            # throat
    bell = [(3.6, 0.5, 2.5), (4.8, -1.5, 0.5), (6.0, -3.5, -1.5), (7.2, -6.0, -3.5), (8.4, -8.5, -6.0),
            (9.6, -11.5, -8.5), (10.8, -14.5, -11.5)]
    for (a, y0, y1) in bell:
        e += ring('y', C, a, 1.0, y0, y1, 'nozzle_heat', inner_tex='nozzle_inner', end_tex='nozzle_heat')
    e += ring('y', C, 11.4, 0.8, -15.8, -14.2, 'brass_plain', end_tex='brass_plain')    # lip stiffener
    e += cyl('y', C, 3.0, 1.0, 1.6, 'glow_core')                                       # throat glow
    for x0 in (2.2, 12.6):                                                             # regen-cooling lines
        e.append(box((x0, -9.0, 7.4), (x0 + 1.2, 8.0, 8.6), 'pipe'))
    return e


# ------------------------------------------------------------------ Solid Booster (stack: nose / casing / nozzle)
def booster_casing():
    e = []
    e += cyl('y', C, 7.0, 0, 16, 'booster_paint', end_tex='nozzle_inner')
    e += ring('y', C, 7.5, 0.8, 0, 1.6, 'brass_plain', end_tex='brass_plain')
    e += ring('y', C, 7.5, 0.8, 14.4, 16, 'brass_plain', end_tex='brass_plain')
    e.append(box((14.4, 3.0, 6.5), (15.4, 13.0, 9.5), 'steel_dark'))                    # raceway
    return e


def booster_nozzle():
    e = []
    e += cyl('y', C, 7.0, 6.0, 16, 'booster_paint', end_tex='nozzle_inner')
    e += ring('y', C, 7.5, 0.8, 14.4, 16, 'brass_plain', end_tex='brass_plain')
    e += ring('y', C, 7.4, 1.6, 3.0, 6.0, 'steel_dark', end_tex='steel_dark')           # aft skirt
    e += ring('y', C, 4.0, 1.0, 0.0, 3.0, 'nozzle_heat', inner_tex='nozzle_inner', end_tex='nozzle_heat')
    e += ring('y', C, 5.2, 1.0, -3.0, 0.0, 'nozzle_heat', inner_tex='nozzle_inner', end_tex='nozzle_heat')
    e += cyl('y', C, 3.0, 2.0, 2.6, 'glow_core')
    for (lo, hi) in (((14.6, 2.0, 7.4), (21.0, 12.0, 8.6)), ((-5.0, 2.0, 7.4), (1.4, 12.0, 8.6)),
                     ((7.4, 2.0, 14.6), (8.6, 12.0, 21.0)), ((7.4, 2.0, -5.0), (8.6, 12.0, 1.4))):
        e.append(box(lo, hi, {'*': 'booster_paint', 'up': 'brass_plain'}))               # fins
    return e


def booster_nose():
    e = []
    for (a, y0, y1) in ((7.0, 0, 5), (6.2, 5, 8.5), (5.2, 8.5, 11.5), (4.0, 11.5, 13.8), (2.6, 13.8, 15.4)):
        e += cyl('y', C, a, y0, y1, 'booster_paint', end_tex='booster_paint')
    e += ring('y', C, 7.5, 0.8, 0, 1.6, 'brass_plain', end_tex='brass_plain')
    e += cyl('y', C, 1.2, 15.4, 17.5, 'brass_plain', n=8, end_tex='brass_plain')
    return e


# ------------------------------------------------------------------ Pressurized Fuel Tank
def fuel_tank():
    e = []
    for (x, z) in ((0, 0), (14, 0), (0, 14), (14, 14)):
        e.append(box((x, 0, z), (x + 2, 16, z + 2), 'andesite_casing'))                  # frame posts
    e.append(box((0, 0, 0), (16, 1.5, 16), {'*': 'andesite_casing', 'up': 'steel_dark'}))
    e.append(box((0, 14.5, 0), (16, 16, 16), {'*': 'andesite_casing', 'down': 'steel_dark'}))
    e += cyl('y', C, 6.8, 1.5, 14.5, 'tank_side', end_tex='copper_plate')
    e += ring('y', C, 7.2, 0.6, 3.5, 5.0, 'brass_plain', end_tex='brass_plain')
    e += ring('y', C, 7.2, 0.6, 11.0, 12.5, 'brass_plain', end_tex='brass_plain')
    e.append(box((6.0, 7.0, -0.2), (10.0, 11.0, 1.2), {'*': 'brass_plain', 'north': 'gauge'}))   # gauge on front
    e.append(box((7.0, 16.0, 7.0), (9.0, 17.6, 9.0), 'pipe'))                              # filler valve
    e.append(box((5.6, 17.6, 7.4), (10.4, 18.4, 8.6), 'redstone_port'))
    return e


# ------------------------------------------------------------------ Flight Controller (throttle desk)
def controller_lever():
    """one throttle handle (TESR part, pivot (3.9, 9.5, 11.3), upright; the renderer leans it by the throttle)"""
    x = 3.4
    return [box((x, 9.5, 10.8), (x + 1.0, 14.0, 11.8), 'brass_plain'),
            box((x - 0.3, 13.6, 10.0), (x + 1.3, 15.2, 11.6), 'knob_red')]


def controller_stick():
    """flight stick (TESR part, pivot (11.5, 8, 11.5) on the boot; the renderer tilts it by pitch / roll)"""
    return [box((11.0, 8.0, 11.0), (12.0, 13.0, 12.0), 'steel_dark'),
            box((10.6, 12.6, 10.6), (12.4, 14.8, 12.4), 'rubber')]


def controller_button():
    """afterburner button on the stick top (TESR part, presses in while Ctrl is held)"""
    return [box((11.2, 14.8, 11.2), (11.8, 15.3, 11.8), 'knob_red')]


def controller(full=False):
    e = []
    e.append(box((1, 0, 1), (15, 7, 15), {'*': 'andesite_casing', 'up': 'steel_dark'}))
    e.append(box((0.5, 0, 0.5), (15.5, 1.5, 15.5), 'brass_casing'))
    # sloped console (tilted toward the pilot standing south)
    e.append(box((2, 6.5, 3), (14, 8.0, 13), {'*': 'brass_casing', 'up': 'steel_dark'}, rot=('x', 22.5, (8, 7, 8))))
    e.append(box((3, 8.0, 4.0), (8.5, 8.4, 8.0), {'*': 'glass_blue', 'up': 'glow_blue'}, rot=('x', 22.5, (8, 7, 8))))   # screen
    e.append(box((9.5, 8.0, 4.0), (13.0, 8.6, 7.5), {'*': 'brass_plain', 'up': 'gauge'}, rot=('x', 22.5, (8, 7, 8))))   # gauge
    # throttle quadrant: two levers + afterburner gate
    e.append(box((2.5, 7.0, 9.5), (7.5, 9.5, 13.5), {'*': 'steel_dark', 'up': 'rubber'}))
    # flight stick boot
    e.append(box((10.0, 7.0, 10.0), (13.0, 8.0, 13.0), 'rubber'))
    # the levers, stick and button move: TESR parts (controller_*); the item model shows them at rest
    if full:
        for x in (3.4, 5.6):
            e.append(box((x, 9.5, 10.8), (x + 1.0, 14.0, 11.8), 'brass_plain', rot=('x', -22.5, (x + 0.5, 9.5, 11.3))))
            e.append(box((x - 0.3, 13.6, 10.0), (x + 1.3, 15.2, 11.6), 'knob_red', rot=('x', -22.5, (x + 0.5, 9.5, 11.3))))
        e += controller_stick() + controller_button()
    # redstone ports on the sides
    for lo, hi in (((0.4, 2.5, 5.5), (1.0, 5.5, 10.5)), ((15.0, 2.5, 5.5), (15.6, 5.5, 10.5)),
                   ((5.5, 2.5, 0.4), (10.5, 5.5, 1.0))):
        e.append(box(lo, hi, 'redstone_port'))
    return e


# ------------------------------------------------------------------ Air Liquefier (shaft from below, makes LOX)
def liquefier():
    e = []
    e.append(box((0, 0, 0), (16, 4, 16), {'*': 'andesite_casing', 'up': 'steel_dark'}))
    e.append(box((1, 12, 1), (15, 16, 15), {'*': 'andesite_casing', 'down': 'steel_dark', 'up': 'vent'}))
    e += cyl('y', C, 4.6, 4, 12, 'frost_glass', end_tex='frost_glass')                 # frosted cold column
    e += cyl('y', C, 2.4, 4.2, 11.8, 'glow_lox', n=8)
    for y0 in (5.0, 7.4, 9.8):
        e += ring('y', C, 5.6, 1.0, y0, y0 + 1.2, 'copper_band', end_tex='copper_plate')  # cooling coils
    for (x, z) in ((1.0, 1.0), (13.0, 1.0), (1.0, 13.0), (13.0, 13.0)):
        e.append(box((x, 4, z), (x + 2, 12, z + 2), 'steel_dark'))                         # frame posts
    e.append(box((14.5, 6.0, 6.5), (16.0, 9.0, 9.5), {'*': 'pipe', 'east': 'brass_plain'}))   # outlet
    return e


# ------------------------------------------------------------------ plumes (TESR, additive glow; preview only here)
def plume_z(length=24, a0=4.5, a1=1.0, tex='plume'):
    """cone of exhaust from z=0 toward -z, built from 4 shrinking segments"""
    e = []
    n = 4
    for i in range(n):
        t0, t1 = i / n, (i + 1) / n
        a = a0 + (a1 - a0) * (t0 + t1) / 2
        e += cyl('z', C, a, -length * t1, -length * t0, tex, n=8, end_tex=None)
    return e


MODELS = {
    'turbojet': turbojet, 'turbojet_rotor': turbojet_rotor,
    'turbofan_intake': fan_intake, 'turbofan_intake_rotor': fan_intake_rotor, 'turbofan_core': fan_core,
    'vector_nozzle': fan_vector_nozzle, 'vector_nozzle_gimbal': fan_vector_nozzle_gimbal,
    'afterburner': fan_afterburner, 'afterburner_petals': fan_afterburner_petals,
    'rcs_thruster': rcs, 'beam_thruster': beam,
    'rocket_engine': rocket_mount, 'rocket_engine_gimbal': rocket_gimbal,
    'booster_casing': booster_casing, 'booster_nozzle': booster_nozzle, 'booster_nose': booster_nose,
    'fuel_tank': fuel_tank, 'flight_controller': controller, 'flight_controller_item': lambda: controller(True),
    'controller_lever': controller_lever, 'controller_stick': controller_stick, 'controller_button': controller_button,
    'air_liquefier': liquefier,
}
