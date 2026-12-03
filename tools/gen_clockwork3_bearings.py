#!/usr/bin/env python3
"""Create: Clockwork group, phase 3 (bearings / physics joints): copter + jury-rigged propeller bearings, phys bearing,
phys piston (+ head), phys gantry carriage, hinge (+ attachment), spinoff bearing. Textures, models, blockstates, item
models, recipes, lang. Clockwork's code is Apache-2.0; its ART is All Rights Reserved, so every texture here is drawn
with PIL in this port's palette and every model is our own geometry, made to read like Clockwork's blocks (a brass
casing with a lilac wanderlite core for the physics joints, iron leaves on a pin for the hinge, a planked rig for the
jury-rigged bearing, an andesite hub with brass bands for the copter).

Run from the repo root:  python3 tools/gen_clockwork3_bearings.py   (after gen_clockwork.py / gen_clockwork2.py)
"""
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_aeronautics as ga  # noqa: E402
import gen_clockwork as gc    # noqa: E402

c4, new, noise, el = ga.c4, ga.new, ga.noise, ga.el
IRON, BRASS, ANDESITE, WOOD = ga.IRON, ga.BRASS, ga.ANDESITE, ga.WOOD
CHAR, LILAC, DARKWOOD = gc.CHAR, gc.LILAC, gc.DARKWOOD
T, save, model, item_model, blockstate, f6, DIR6 = gc.T, gc.save, gc.model, gc.item_model, gc.blockstate, gc.f6, gc.DIR6
it, ore, shaped, face_up, dir_states, bearing_casing = gc.it, gc.ore, gc.shaped, gc.face_up, gc.dir_states, gc.bearing_casing
px, frame, planks_v = gc.px, gc.tex_andesite_frame, gc.planks_v
UP = gc.ITEM_DISPLAY_UP


def brass_frame(d):
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
    d.line((1, 1, 14, 1), fill=c4(BRASS[4]))
    d.line((1, 1, 1, 14), fill=c4(BRASS[3]))
    d.line((1, 14, 14, 14), fill=c4(BRASS[1]))
    d.line((14, 1, 14, 14), fill=c4(BRASS[1]))


def rivets(d, pts, pal=IRON):
    for x, y in pts:
        px(d, x, y, pal[4])
        px(d, x + 1, y + 1, pal[0])


# ================================================================== textures
def tex_props():
    # copter: andesite hub, brass bands, a little rotor emblem on the sides
    side, d = new(c4(ANDESITE[2]))
    frame(d, 1)
    d.rectangle((1, 3, 14, 4), fill=c4(BRASS[2]))
    d.rectangle((1, 11, 14, 12), fill=c4(BRASS[2]))
    d.line((1, 3, 14, 3), fill=c4(BRASS[4]))
    d.line((1, 12, 14, 12), fill=c4(BRASS[0]))
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[2]), outline=c4(BRASS[1]))
    d.line((7, 6, 8, 9), fill=c4(BRASS[3]))
    d.line((6, 8, 9, 7), fill=c4(BRASS[3]))
    noise(side, 3, 301)
    save(side, 'copter_bearing_side')
    back, d = new(c4(ANDESITE[1]))
    frame(d, 1)
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[0]))
    save(back, 'copter_bearing_back')
    front, d = new(c4(CHAR[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(ANDESITE[1]))
    d.ellipse((2, 2, 13, 13), outline=c4(BRASS[2]))
    d.ellipse((6, 6, 9, 9), fill=c4(CHAR[0]))
    save(front, 'copter_bearing_front')
    hub, d = new(c4(BRASS[2]))                          # the tilting top: a brass swash ring round a dark hub
    brass_frame(d)
    d.ellipse((3, 3, 12, 12), fill=c4(BRASS[1]), outline=c4(BRASS[0]))
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[2]), outline=c4(CHAR[0]))
    rivets(d, [(2, 2), (12, 2), (2, 12), (12, 12)], BRASS)
    noise(hub, 3, 302)
    save(hub, 'copter_hub')
    # jury-rigged: planks lashed to an andesite frame with iron straps
    js, d = new(c4(WOOD[2]))
    planks_v(d, WOOD, 0, 0, 15, 15, 303)
    d.rectangle((0, 0, 15, 15), outline=c4(DARKWOOD[1]))
    for y in (3, 12):
        d.line((0, y, 15, y), fill=c4(IRON[1]))
        d.line((0, y + 1, 15, y + 1), fill=c4(IRON[3]))
        rivets(d, [(2, y), (13, y)])
    save(js, 'jury_bearing_side')
    jf, d = new(c4(WOOD[1]))
    planks_v(d, WOOD, 1, 1, 14, 14, 304)
    d.rectangle((0, 0, 15, 15), outline=c4(DARKWOOD[1]))
    d.ellipse((4, 4, 11, 11), fill=c4(ANDESITE[1]), outline=c4(ANDESITE[0]))
    d.ellipse((6, 6, 9, 9), fill=c4(CHAR[0]))
    save(jf, 'jury_bearing_front')
    jb, d = new(c4(WOOD[1]))
    planks_v(d, WOOD, 1, 1, 14, 14, 305)
    d.rectangle((0, 0, 15, 15), outline=c4(DARKWOOD[1]))
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[0]))
    save(jb, 'jury_bearing_back')
    jt, d = new(c4(WOOD[2]))                            # the spinning top: a cross-braced plank disc
    planks_v(d, WOOD, 0, 0, 15, 15, 306)
    d.line((0, 0, 15, 15), fill=c4(DARKWOOD[2]))
    d.line((15, 0, 0, 15), fill=c4(DARKWOOD[2]))
    d.rectangle((6, 6, 9, 9), fill=c4(IRON[2]), outline=c4(IRON[0]))
    save(jt, 'jury_top')
    return [side, hub, js, jt]


def tex_phys():
    # the physics joints: brass casing, a lilac wanderlite window (Clockwork's phys blocks glow purple)
    side, d = new(c4(BRASS[2]))
    brass_frame(d)
    d.rectangle((4, 4, 11, 11), fill=c4(CHAR[1]), outline=c4(BRASS[0]))
    d.rectangle((6, 6, 9, 9), fill=c4(LILAC[1]))
    px(d, 6, 6, LILAC[3])
    px(d, 7, 6, LILAC[2])
    rivets(d, [(2, 2), (12, 2), (2, 12), (12, 12)], BRASS)
    noise(side, 3, 311)
    save(side, 'phys_side')
    back, d = new(c4(BRASS[1]))
    brass_frame(d)
    d.ellipse((5, 5, 10, 10), fill=c4(CHAR[0]))
    save(back, 'phys_back')
    front, d = new(c4(CHAR[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[1]))
    d.ellipse((2, 2, 13, 13), outline=c4(LILAC[0]))
    d.ellipse((5, 5, 10, 10), fill=c4(LILAC[1]), outline=c4(LILAC[0]))
    save(front, 'phys_front')
    plate, d = new(c4(ANDESITE[2]))                     # phys bearing top
    frame(d, 1)
    d.ellipse((2, 2, 13, 13), outline=c4(BRASS[1]))
    d.rectangle((6, 6, 9, 9), fill=c4(LILAC[1]), outline=c4(ANDESITE[0]))
    px(d, 7, 7, LILAC[3])
    noise(plate, 3, 312)
    save(plate, 'phys_bearing_plate')
    ps, d = new(c4(BRASS[2]))                           # piston side: a slot the rod runs in
    brass_frame(d)
    d.rectangle((6, 1, 9, 14), fill=c4(CHAR[1]))
    d.line((7, 2, 7, 13), fill=c4(LILAC[1]))
    d.line((8, 2, 8, 13), fill=c4(LILAC[0]))
    rivets(d, [(2, 3), (2, 11), (12, 3), (12, 11)], BRASS)
    noise(ps, 3, 313)
    save(ps, 'phys_piston_side')
    head, d = new(c4(IRON[2]))                          # piston head face
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.line((1, 1, 14, 1), fill=c4(IRON[4]))
    d.rectangle((4, 4, 11, 11), fill=c4(IRON[3]), outline=c4(IRON[1]))
    d.rectangle((7, 7, 8, 8), fill=c4(LILAC[1]))
    noise(head, 3, 314)
    save(head, 'phys_piston_head')
    hs, d = new(c4(IRON[1]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.line((0, 1, 15, 1), fill=c4(IRON[3]))
    save(hs, 'phys_piston_head_side')
    gs, d = new(c4(BRASS[2]))                           # gantry carriage side: a pinion
    brass_frame(d)
    d.ellipse((3, 3, 12, 12), fill=c4(ANDESITE[2]), outline=c4(ANDESITE[0]))
    for x, y in ((7, 2), (7, 12), (2, 7), (12, 7)):
        d.rectangle((x, y, x + 1, y + 1), fill=c4(ANDESITE[1]))
    d.ellipse((6, 6, 9, 9), fill=c4(LILAC[1]))
    noise(gs, 3, 315)
    save(gs, 'phys_gantry_side')
    gt, d = new(c4(BRASS[2]))
    brass_frame(d)
    d.rectangle((3, 3, 12, 12), fill=c4(ANDESITE[2]), outline=c4(ANDESITE[0]))
    d.rectangle((6, 6, 9, 9), fill=c4(LILAC[1]), outline=c4(LILAC[0]))
    noise(gt, 3, 316)
    save(gt, 'phys_gantry_top')
    return [side, plate, ps, head, gs]


def tex_hinge_spinoff():
    leaf, d = new(c4(IRON[2]))                          # hinge leaf: riveted iron
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[0]))
    d.line((1, 1, 14, 1), fill=c4(IRON[4]))
    d.line((1, 1, 1, 14), fill=c4(IRON[3]))
    rivets(d, [(3, 3), (11, 3), (3, 11), (11, 11)])
    noise(leaf, 4, 321)
    save(leaf, 'hinge_leaf')
    knuckle, d = new(c4(IRON[3]))
    d.rectangle((0, 0, 15, 15), outline=c4(IRON[1]))
    for x in (5, 10):
        d.line((x, 0, x, 15), fill=c4(IRON[0]))
    d.line((0, 1, 15, 1), fill=c4(IRON[4]))
    save(knuckle, 'hinge_knuckle')
    pin, d = new(c4(BRASS[3]))
    d.rectangle((0, 0, 15, 15), outline=c4(BRASS[0]))
    save(pin, 'hinge_pin')
    sp, d = new(c4(ANDESITE[2]))                        # spinoff: andesite casing, zinc turntable ring on the face
    frame(d, 2)
    d.rectangle((5, 5, 10, 10), fill=c4(IRON[2]), outline=c4(IRON[0]))
    noise(sp, 4, 322)
    save(sp, 'spinoff_side')
    sf, d = new(c4(ANDESITE[1]))
    frame(d, 1)
    d.ellipse((1, 1, 14, 14), fill=c4((176, 190, 186)), outline=c4(IRON[1]))
    d.ellipse((4, 4, 11, 11), outline=c4(IRON[1]))
    d.ellipse((6, 6, 9, 9), fill=c4(CHAR[1]))
    for x, y in ((7, 2), (2, 7), (12, 7), (7, 12)):
        px(d, x, y, IRON[0])
    noise(sf, 3, 323)
    save(sf, 'spinoff_face')
    return [leaf, knuckle, sp, sf]


# ================================================================== models
def bearing_states(name, assembled_model=None):
    blockstate(name, {'variants': {('assembled=%s,facing=%s' % (a, f)):
                                   dict({'model': 'create:clockwork/' + (assembled_model if a == 'true' and assembled_model else name)}, **r)
                                   for f, r in DIR6.items() for a in ('false', 'true')}})


def gen_models():
    # ---------------- copter + jury-rigged propeller bearings (casing + a render-only spinning top)
    for name, side, front, back, top, ttex in (
            ('copter_bearing', 'copter_bearing_side', 'copter_bearing_front', 'copter_bearing_back', 'copter_bearing_top', 'copter_hub'),
            ('juryrigged_propeller_bearing', 'jury_bearing_side', 'jury_bearing_front', 'jury_bearing_back', 'juryrigged_propeller_bearing_top', 'jury_top')):
        tx = {'particle': T(side), 'front': T(front), 'back': T(back), 'side_e': T(side), 'side_w': T(side), 'side_u': T(side), 'side_d': T(side)}
        model(name, {'textures': tx, 'elements': bearing_casing(tx)})
        bearing_states(name)
        ptx = {'particle': T(ttex), 'plate': T(ttex), 'pside': T(side)}
        if name == 'copter_bearing':                    # a swash ring + hub boss
            pels = [el([1, 1, 2], [15, 15, 4], f6(n='#plate', all_='#pside')),
                    el([4, 4, 0], [12, 12, 2], f6(n='#plate', all_='#pside'))]
        else:                                           # a plank disc with two cross braces
            pels = [el([0, 0, 1], [16, 16, 4], f6(n='#plate', all_='#pside')),
                    el([7, -1, 0], [9, 17, 1], f6(all_='#pside')), el([-1, 7, 0], [17, 9, 1], f6(all_='#pside'))]
        model(top, {'textures': ptx, 'elements': pels})
        blockstate(top, dir_states('create:clockwork/' + top))
        item_model(name, {'parent': 'block/block', 'textures': dict(tx, **ptx), 'elements': face_up(bearing_casing(tx) + pels), 'display': UP})

    # ---------------- phys bearing / phys piston: casing z 4..16, plate (rotor side) z 0..4
    ptx = {'particle': T('phys_side'), 'front': T('phys_front'), 'back': T('phys_back'), 'side_e': T('phys_side'), 'side_w': T('phys_side'),
           'side_u': T('phys_side'), 'side_d': T('phys_side'), 'plate': T('phys_bearing_plate'), 'stud': T('andesite_stud')}
    casing = bearing_casing(ptx)
    plate = [el([0, 0, 0], [16, 16, 3.5], f6(n='#plate', all_='#stud')), el([5, 5, 3.5], [11, 11, 4], f6(all_='#stud'))]
    model('phys_bearing', {'textures': ptx, 'elements': casing + plate})
    model('phys_bearing_assembled', {'textures': ptx, 'elements': casing})
    bearing_states('phys_bearing', 'phys_bearing_assembled')
    model('phys_bearing_top', {'textures': ptx, 'elements': plate})
    blockstate('phys_bearing_top', dir_states('create:clockwork/phys_bearing_top'))
    item_model('phys_bearing', {'parent': 'block/block', 'textures': ptx, 'elements': face_up(casing + plate), 'display': UP})

    stx = dict(ptx, side_e=T('phys_piston_side'), side_w=T('phys_piston_side'), side_u=T('phys_piston_side'), side_d=T('phys_piston_side'),
               particle=T('phys_piston_side'), head=T('phys_piston_head'), hside=T('phys_piston_head_side'))
    pcasing = bearing_casing(stx)
    head = [el([0, 0, 0], [16, 16, 4], f6(n='#head', s='#head', all_='#hside'))]
    model('phys_piston', {'textures': stx, 'elements': pcasing + head})
    model('phys_piston_assembled', {'textures': stx, 'elements': pcasing})
    bearing_states('phys_piston', 'phys_piston_assembled')
    model('phys_piston_head', {'textures': stx, 'elements': head + [el([6, 6, 4], [10, 10, 5], f6(all_='#hside'))]})
    blockstate('phys_piston_head', dir_states('create:clockwork/phys_piston_head'))
    item_model('phys_piston', {'parent': 'block/block', 'textures': stx, 'elements': face_up(pcasing + head), 'display': UP})

    # ---------------- phys gantry carriage (facing north = away from the shaft at z = 16)
    gtx = {'particle': T('phys_gantry_side'), 'side': T('phys_gantry_side'), 'top': T('phys_gantry_top'), 'back': T('phys_back')}
    gels = [el([0, 0, 0], [16, 16, 12], f6(n='#top', s='#back', all_='#side')),
            el([2, 2, 12], [14, 14, 16], f6(s='#back', all_='#side'))]
    model('phys_gantry', {'textures': gtx, 'elements': gels})
    blockstate('phys_gantry', dir_states('create:clockwork/phys_gantry'))
    item_model('phys_gantry', {'parent': 'block/block', 'textures': gtx, 'elements': face_up(gels), 'display': UP})

    # ---------------- hinge: back leaf (z 13..16) + knuckle on the pin through the block centre (pin along x; alt: along y)
    htx = {'particle': T('hinge_leaf'), 'leaf': T('hinge_leaf'), 'knuckle': T('hinge_knuckle'), 'pin': T('hinge_pin')}

    def hinge_els(axis):
        if axis == 'x':
            k = [el([0, 6, 6], [5, 10, 10], f6(all_='#knuckle')), el([11, 6, 6], [16, 10, 10], f6(all_='#knuckle')),
                 el([5, 6.5, 6.5], [11, 9.5, 9.5], f6(all_='#pin')),
                 el([0, 6, 10], [5, 10, 13], f6(all_='#leaf')), el([11, 6, 10], [16, 10, 13], f6(all_='#leaf'))]
        else:
            k = [el([6, 0, 6], [10, 5, 10], f6(all_='#knuckle')), el([6, 11, 6], [10, 16, 10], f6(all_='#knuckle')),
                 el([6.5, 5, 6.5], [9.5, 11, 9.5], f6(all_='#pin')),
                 el([6, 0, 10], [10, 5, 13], f6(all_='#leaf')), el([6, 11, 10], [10, 16, 13], f6(all_='#leaf'))]
        return [el([0, 0, 13], [16, 16, 16], f6(all_='#leaf'))] + k
    model('hinge', {'textures': htx, 'elements': hinge_els('x')})
    model('hinge_alt', {'textures': htx, 'elements': hinge_els('y')})
    blockstate('hinge', {'variants': {('alt=%s,facing=%s' % (a, f)): dict({'model': 'create:clockwork/hinge' + ('_alt' if a == 'true' else '')}, **r)
                                      for f, r in DIR6.items() for a in ('false', 'true')}})
    # the attachment (rotor side, the hinge's own place): the middle knuckle + front leaf in the front quarter
    model('hinge_attachment', {'textures': htx, 'elements': [el([0, 0, 0], [16, 16, 3], f6(all_='#leaf')),
                                                             el([5.5, 5.5, 3], [10.5, 10.5, 4], f6(all_='#knuckle'))]})
    blockstate('hinge_attachment', dir_states('create:clockwork/hinge_attachment'))
    item_model('hinge', {'parent': 'block/block', 'textures': htx, 'elements': face_up(hinge_els('x')), 'display': UP})

    # ---------------- spinoff bearing: casing + a turntable ring on its face
    sptx = {'particle': T('spinoff_side'), 'side': T('spinoff_side'), 'face': T('spinoff_face'), 'stud': T('andesite_stud')}
    sels = [el([0, 0, 3], [16, 16, 16], f6(n='#face', s='#side', all_='#side')),
            el([1, 1, 0], [15, 15, 3], f6(n='#face', all_='#stud'))]
    model('spinoff_bearing', {'textures': sptx, 'elements': sels})
    blockstate('spinoff_bearing', dir_states('create:clockwork/spinoff_bearing'))
    item_model('spinoff_bearing', {'parent': 'block/block', 'textures': sptx, 'elements': face_up(sels), 'display': UP})


# ================================================================== recipes (Clockwork's, with this port's items)
def gen_recipes():
    ING = lambda i: it('create:ingredient', i)
    ANDESITE_ALLOY, MECH, ZINC_NUGGET, IRON_SHEET = ING(15), ING(14), ING(20), ING(24)
    BRASS_CASING, ANDESITE_CASING = it('create:casing', 2), it('create:casing', 0)
    # Clockwork: a universal shaft; ours: a plain shaft
    shaped('copter_bearing', ['ASA', 'NBN', 'IJI'], {'A': ANDESITE_ALLOY, 'S': ore('slabWood'), 'N': ore('nuggetIron'),
                                                     'B': it('create:brass_propeller_bearing'), 'I': ore('ingotIron'), 'J': it('create:shaft')},
           'copter_bearing')
    shaped('juryrigged_propeller_bearing', ['W', 'A', 'E'], {'W': ore('slabWood'), 'A': it('create:cogwheel_small'), 'E': it('create:bearing')},
           'juryrigged_propeller_bearing')
    # Clockwork's wanderlite matrix -> a precision mechanism (no wanderlite here), like our gimbal bearing
    shaped('phys_bearing', ['T', 'M', 'C'], {'T': it('create:turntable'), 'M': MECH, 'C': BRASS_CASING}, 'phys_bearing')
    shaped('phys_piston', ['T', 'M', 'C'], {'T': it('create:mechanical_piston'), 'M': MECH, 'C': BRASS_CASING}, 'phys_piston')
    shaped('phys_gantry', ['T', 'M', 'C'], {'T': it('create:gantry_carriage'), 'M': MECH, 'C': BRASS_CASING}, 'phys_gantry')
    shaped('hinge', ['I I', 'ASA', 'I I'], {'I': ore('ingotIron'), 'A': ANDESITE_ALLOY, 'S': it('create:shaft')}, 'hinge', 2)
    shaped('spinoff_bearing', [' T ', 'NSN', ' C '], {'T': it('create:turntable'), 'N': ZINC_NUGGET, 'S': IRON_SHEET, 'C': ANDESITE_CASING},
           'spinoff_bearing', 2)


# ================================================================== lang
LANG_LINES = [
    'tile.create.copter_bearing.name=Copter Bearing',
    'tile.create.juryrigged_propeller_bearing.name=Jury-rigged Propeller Bearing',
    'tile.create.phys_bearing.name=Phys Bearing',
    'tile.create.phys_piston.name=Physical Mechanical Piston',
    'tile.create.phys_piston_head.name=Physical Piston Head',
    'tile.create.phys_gantry.name=Physical Gantry Carriage',
    'tile.create.hinge.name=Hinge',
    'tile.create.hinge_attachment.name=Hinge Attachment',
    'tile.create.spinoff_bearing.name=Spinoff Bearing',
    'tile.create.phys_bearing_top.name=Phys Bearing Top',
    'tile.create.copter_bearing_top.name=Copter Bearing Top',
    'tile.create.juryrigged_propeller_bearing_top.name=Jury-rigged Propeller Bearing Top',
    'create.clockwork.copter_status=Copter Bearing: rotor tilted %s deg (aiming %s deg), redstone offset %s%%',
    'create.clockwork.phys_bearing_mode.locked=Phys Bearing: LOCKED - a stiff motor: holds its angle, turns with the shaft',
    'create.clockwork.phys_bearing_mode.unlocked=Phys Bearing: UNLOCKED - spins at the shaft\'s speed, swings free when it stops',
    'create.clockwork.phys_bearing_mode.follow_angle=Phys Bearing: FOLLOW ANGLE - rigid at the angle the shaft has turned it to',
    'create.clockwork.phys_bearing_status=Phys Bearing: %s, %s RPM, rotor %s, angle %s deg',
    'create.clockwork.phys_bearing_assembled=Phys Bearing assembled: the blocks on its face turn on it (wrench a side: mode)',
    'create.clockwork.phys_bearing_aligning=Phys Bearing: turning back to 0 deg, then disassembling',
    'create.clockwork.phys_piston_status=Phys Piston: %s RPM, head %s, out %s of %s blocks, %s',
    'create.clockwork.phys_piston_assembled=Phys Piston assembled: turn the shaft to push / pull, redstone lets it slide',
    'create.clockwork.phys_piston_disassembled=Phys Piston disassembled',
    'create.clockwork.phys_gantry_status=Phys Gantry: assembled %s, at %s (shaft %s..%s), %s',
    'create.clockwork.phys_gantry_assembled=Phys Gantry assembled: it rides the gantry shaft (wrench: locked / free)',
    'create.clockwork.phys_gantry_disassembled=Phys Gantry put back on the shaft',
    'create.clockwork.phys_gantry_no_shaft=Put it on a Gantry Shaft (facing away from it, the shaft running across)',
    'create.clockwork.phys_gantry_locked=Phys Gantry: LOCKED - the shaft holds and drives it',
    'create.clockwork.phys_gantry_free=Phys Gantry: FREE - it slides along the shaft under load',
    'create.clockwork.hinge_status=Hinge: rotor %s, angle %s deg, limits -%s / +%s deg',
    'create.clockwork.hinge_limits=Hinge limits: -%s / +%s deg (180 both = free)',
    'create.clockwork.hinge_axis=Hinge pin now along %s',
    'create.clockwork.hinge_assembled=Hinge assembled: the blocks on its face swing on the pin',
    'create.clockwork.hinge_disassembled=Hinge disassembled',
    'create.clockwork.hinge_neutral=Return the hinge to its straight position before disassembling',
    'create.clockwork.spinoff_status=Spinoff Bearing: %s',
]


def gen_lang():
    marker = '# Create: Clockwork group, phase 3 bearings'
    lines = ['', marker + ' (physics joints; our own text)'] + LANG_LINES
    with open(gc.LANG) as f:
        cur = f.read()
    if marker in cur:
        start = cur.index('\n' + marker)
        rest = cur[start + 1:]
        nxt = rest.find('\n# ', 1)
        cur = cur[:start].rstrip('\n') + ('\n' + rest[nxt + 1:] if nxt >= 0 else '\n')
    with open(gc.LANG, 'w') as f:
        f.write(cur.rstrip('\n') + '\n' + '\n'.join(lines) + '\n')


def main():
    imgs = tex_props() + tex_phys() + tex_hinge_spinoff()
    gen_models()
    gen_recipes()
    gen_lang()
    out = Image.new('RGBA', (len(imgs) * 72 + 8, 80), (30, 30, 34, 255))
    for i, im in enumerate(imgs):
        out.paste(im.resize((64, 64), Image.NEAREST), (8 + i * 72, 8))
    out.save(os.path.expanduser('~/mc-mods/research/clockwork3-bearings-textures.png'))


if __name__ == '__main__':
    main()
