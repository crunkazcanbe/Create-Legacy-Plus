#!/usr/bin/env python3
"""Create Propulsion port -> Create: Aerodyne Propulsion assets (1.12.2).

Copies the REAL Create Propulsion art (old MIT repo first, Create Propulsion: Simulated CC BY-NC-SA 4.0 for what the
old one lacks), converts 1.20/1.21 models to 1.12 (texture paths, parents, stripped keys), writes blockstates, item
models, recipes, sounds.json entries, lang lines and the licence files.

  python3 tools/aerodyne/gen_propulsion.py            (from the repo root)
Sources: ~/mc-mods/research/src-propulsion/{old,repo}
"""
import json
import os
import re
import shutil
import sys

HOME = os.path.expanduser("~")
OLD = HOME + "/mc-mods/research/src-propulsion/old"
NEW = HOME + "/mc-mods/research/src-propulsion/repo"
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = ROOT + "/src/main/resources"
A = RES + "/assets/createaerodyne"
OLD_A = OLD + "/src/main/resources/assets/createpropulsion"
NEW_A = NEW + "/src/main/resources/assets/createpropulsion"

TEX_FIX = {
    "create:block/cogwheel_axis": "create:block/axis",
    "create:block/copycat_base": "create:block/andesite_casing",
    "minecraft:block/blast_furnace_top": "minecraft:blocks/furnace_top",
    "minecraft:block/campfire_fire": "minecraft:blocks/fire_layer_0",
    "block/dark_oak_planks": "minecraft:blocks/planks_big_oak",
    "create:block/railway_casing": "create:block/brass_casing",
}
PARENT_FIX = {"create:block/large_wheels": "block/block", "minecraft:block/block": "block/block",
              "minecraft:block/cube": "block/cube", "minecraft:item/generated": "item/generated"}
DROP_KEYS = ("render_type", "loader", "format_version", "credit", "texture_size", "groups", "gui_light")


def ref(s):
    """createpropulsion:block/x -> createaerodyne:block/propulsion/x (models and textures alike)"""
    if s in TEX_FIX:
        return TEX_FIX[s]
    if s in PARENT_FIX:
        return PARENT_FIX[s]
    if s.startswith("createpropulsion:block/"):
        return "createaerodyne:block/propulsion/" + s[len("createpropulsion:block/"):]
    if s.startswith("createpropulsion:partial/"):
        return "createaerodyne:block/propulsion/partial/" + s[len("createpropulsion:partial/"):]
    if s.startswith("createpropulsion:item/"):
        return "createaerodyne:item/propulsion/" + s[len("createpropulsion:item/"):]
    return s


def convert(src, dst):
    d = json.load(open(src))
    for k in DROP_KEYS:
        d.pop(k, None)
    if "parent" in d:
        d["parent"] = ref(d["parent"])
    if "textures" in d:
        d["textures"] = {k: (v if v.startswith("#") else ref(v)) for k, v in d["textures"].items()}
    for e in d.get("elements", []):
        e.pop("name", None)
        e.pop("color", None)
        r = e.get("rotation")
        if r is not None:
            r.pop("rescale", None) if r.get("rescale") is False else None
            assert r.get("angle", 0) in (0, 22.5, -22.5, 45, -45), (src, r)
        for k in ("from", "to"):
            assert all(-16 <= v <= 32 for v in e[k]), (src, e[k])
        for f in e.get("faces", {}).values():
            f.pop("tintindex", None) if False else None
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    json.dump(d, open(dst, "w"), indent=1)
    return d


def copy_models(base, names):
    for n in names:
        sub, name = n.split("/")
        src = base + "/models/" + n + ".json"
        out = A + "/models/block/propulsion/" + ("partial/" if sub == "partial" else "") + name + ".json"
        convert(src, out)


def copy_tex(base, rel, dst_rel=None):
    src = base + "/textures/" + rel
    dst = A + "/textures/" + (dst_rel or rel.replace("block/", "block/propulsion/", 1).replace("item/", "item/propulsion/", 1))
    if os.path.isdir(src):
        shutil.copytree(src, dst, dirs_exist_ok=True)
    else:
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copy(src, dst)
        if os.path.exists(src + ".mcmeta"):
            shutil.copy(src + ".mcmeta", dst + ".mcmeta")


# ------------------------------------------------------------------ blockstates
# Propulsion's own rotations for its "facing" (front) = model default north
ROT = {"north": {}, "south": {"y": 180}, "west": {"y": 270}, "east": {"y": 90}, "up": {"x": 270}, "down": {"x": 90}}
OPP = {"north": "south", "south": "north", "west": "east", "east": "west", "up": "down", "down": "up"}
FACES = ["north", "south", "west", "east", "up", "down"]
HFACES = ["north", "south", "west", "east"]


def v(model, **rot):
    d = {"model": "createaerodyne:propulsion/" + model}
    d.update(rot)
    return d


def bs(name, variants):
    os.makedirs(A + "/blockstates", exist_ok=True)
    json.dump({"variants": variants}, open(A + "/blockstates/" + name + ".json", "w"), indent=1)


def bs_forge(name, data):
    data = dict(data)
    data["forge_marker"] = 1
    json.dump(data, open(A + "/blockstates/" + name + ".json", "w"), indent=1)


UPROT = {"up": {}, "down": {"x": 180}, "north": {"x": 90}, "south": {"x": 90, "y": 180}, "east": {"x": 90, "y": 90},
         "west": {"x": 90, "y": 270}}


def exhaust_states(model, mode="south"):
    """our FACING = exhaust side. mode = where the model's own exhaust points: south (thruster), north (ion), up (RCS)"""
    out = {}
    for f in FACES:
        rot = ROT[OPP[f]] if mode == "south" else ROT[f] if mode == "north" else UPROT[f]
        out["facing=" + f] = v(model, **rot)
    return out


def rotate_y_east_to_south(d):
    """turn a model whose exhaust points east so it points south (exact 90 deg element rotation, faces + uvs)"""
    remap = {"east": "south", "south": "west", "west": "north", "north": "east", "up": "up", "down": "down"}
    for e in d["elements"]:
        (x1, y1, z1), (x2, y2, z2) = e["from"], e["to"]
        xs = sorted([16 - z1, 16 - z2]); zs = sorted([x1, x2])
        e["from"], e["to"] = [xs[0], y1, zs[0]], [xs[1], y2, zs[1]]
        r = e.get("rotation")
        if r:
            ox, oy, oz = r["origin"]
            r["origin"] = [16 - oz, oy, ox]
            if r["axis"] == "x":
                r["axis"] = "z"
            elif r["axis"] == "z":
                r["axis"], r["angle"] = "x", -r["angle"]
        faces = {}
        for k, f in e.get("faces", {}).items():
            if k in ("up", "down"):
                f["rotation"] = (f.get("rotation", 0) + (270 if k == "up" else 90)) % 360
            faces[remap[k]] = f
        e["faces"] = faces
    return d


def front_states(model_off, model_on=None):
    out = {}
    for f in FACES:
        if model_on is None:
            out["facing=" + f] = v(model_off, **ROT[f])
        else:
            out["facing=%s,powered=false" % f] = v(model_off, **ROT[f])
            out["facing=%s,powered=true" % f] = v(model_on, **ROT[f])
    return out


def item_model(name, parent):
    os.makedirs(A + "/models/item", exist_ok=True)
    json.dump({"parent": parent}, open(A + "/models/item/" + name + ".json", "w"), indent=1)


def item_gen(name, tex):
    os.makedirs(A + "/models/item", exist_ok=True)
    json.dump({"parent": "item/generated", "textures": {"layer0": tex}}, open(A + "/models/item/" + name + ".json", "w"), indent=1)


COLORS = ["white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "silver", "cyan", "purple", "blue",
          "brown", "green", "red", "black"]
TEXCOL = {"silver": "light_gray"}


def main():
    if not os.path.isdir(OLD_A) or not os.path.isdir(NEW_A):
        sys.exit("clone the Propulsion sources first (see the docstring)")
    # ---------------- textures (MIT old repo; CC BY-NC-SA new repo only for what the old lacks)
    for t in ["thruster.png", "creative_thruster.png", "ion_thruster.png", "hot_air_burner.png", "hot_air_burner_front.png",
              "hot_air_burner_front_on.png", "hot_air_pump.png", "cogwheel.png", "envelope", "enveloped_shaft", "magnet_off.png",
              "magnet_on.png", "optical_sensor.png", "optical_sensor_powered.png", "inline_optical_sensor.png",
              "inline_optical_sensor_powered.png", "tilt_adapter.png", "tilt_adapter_screw_overlay.png",
              "tilt_adapter_side_overlay.png", "wing.png", "tempered_wing.png", "liquid_burner.png", "solid_burner_front.png",
              "solid_burner_front_on.png", "solid_burner_side.png", "solid_burner_top.png", "stirling.png", "reaction_wheel.png",
              "lodestone_tracker.png", "lodestone_overlay.png"]:
        copy_tex(OLD_A, "block/" + t)
    for t in ["vector_thruster.png", "liquid_vector_thruster.png", "creative_vector_thruster.png", "rcs.png",
              "solid_fuel_thruster_open.png", "solid_fuel_thruster_closed.png"]:
        copy_tex(NEW_A, "block/" + t)
    for t in ["optical_lens.png"]:
        copy_tex(OLD_A, "item/" + t)

    # ---------------- models (MIT)
    copy_models(OLD_A, ["block/thruster", "block/creative_thruster", "block/creative_thruster_full", "block/ion_thruster",
                        "block/hot_air_burner_body", "block/hot_air_burner_body_on", "block/hot_air_burner_full",
                        "block/hot_air_pump_full", "block/enveloped_shaft_template",
                        "block/redstone_magnet_base", "block/redstone_magnet_off", "block/redstone_magnet_on",
                        "block/optical_sensor_base", "block/optical_sensor_off", "block/optical_sensor_on",
                        "block/inline_optical_sensor_base", "block/inline_optical_sensor_off", "block/inline_optical_sensor_on",
                        "block/tilt_adapter_base", "block/tilt_adapter_full", "block/wing", "block/tempered_wing",
                        "block/liquid_burner_full", "block/solid_burner", "block/solid_burner_on", "block/stirling_full",
                        "block/reaction_wheel_full", "block/lodestone_tracker", "partial/creative_thruster_bracket"])
    # ---------------- models (CC BY-NC-SA 4.0, Create Propulsion: Simulated)
    copy_models(NEW_A, ["block/vector_thruster", "block/liquid_vector_thruster", "block/creative_vector_thruster",
                        "partial/vector_thruster_body", "partial/vector_thruster_moving_assembly",
                        "partial/liquid_vector_thruster_body", "partial/liquid_vector_thruster_moving_assembly",
                        "partial/creative_vector_thruster_body", "partial/creative_vector_thruster_moving_assembly",
                        "block/rcs_thruster", "block/single_rcs_thruster", "block/solid_fuel_thruster",
                        "block/solid_fuel_thruster_placed"])

    # lit hot air burner = the full model (with its lever) + the flame planes of body_on
    full = json.load(open(A + "/models/block/propulsion/hot_air_burner_full.json"))
    body = json.load(open(A + "/models/block/propulsion/hot_air_burner_body.json"))
    on = json.load(open(A + "/models/block/propulsion/hot_air_burner_body_on.json"))
    known = {json.dumps([e["from"], e["to"]]) for e in body["elements"]}
    extra = [e for e in on.get("elements", []) if json.dumps([e["from"], e["to"]]) not in known]
    lit = {"textures": dict(full["textures"]), "elements": full["elements"] + extra}
    lit["textures"].update(on.get("textures", {}))
    json.dump(lit, open(A + "/models/block/propulsion/hot_air_burner_full_on.json", "w"), indent=1)

    # envelopes: plain cubes
    for c in COLORS:
        tc = TEXCOL.get(c, c)
        tex = "createaerodyne:block/propulsion/envelope/" + ("envelope" if c == "white" else "envelope_" + tc)
        json.dump({"parent": "block/cube_all", "textures": {"all": tex}},
                  open(A + "/models/block/propulsion/envelope_%s.json" % c, "w"), indent=1)
    sh = json.load(open(A + "/models/block/propulsion/enveloped_shaft_template.json"))
    sh["textures"] = {"0": "createaerodyne:block/propulsion/enveloped_shaft/enveloped_shaft",
                      "particle": "createaerodyne:block/propulsion/enveloped_shaft/enveloped_shaft"}
    json.dump(sh, open(A + "/models/block/propulsion/enveloped_shaft.json", "w"), indent=1)

    # ---------------- blockstates
    bs("prop_thruster", exhaust_states("thruster"))
    bs("prop_creative_thruster", exhaust_states("creative_thruster_full"))
    bs("prop_ion_thruster", exhaust_states("ion_thruster", "north"))
    bs("prop_vector_thruster", exhaust_states("vector_thruster_body_static"))
    sf = rotate_y_east_to_south(json.load(open(A + "/models/block/propulsion/solid_fuel_thruster.json")))
    json.dump(sf, open(A + "/models/block/propulsion/solid_fuel_thruster_s.json", "w"), indent=1)
    bs("prop_solid_fuel_thruster", exhaust_states("solid_fuel_thruster_s"))
    bs("prop_single_rcs_thruster", exhaust_states("single_rcs_thruster", "up"))
    bs("prop_rcs_thruster", exhaust_states("rcs_thruster", "up"))
    bs("prop_redstone_magnet", front_states("redstone_magnet_off", "redstone_magnet_on"))
    bs("prop_optical_sensor", front_states("optical_sensor_off", "optical_sensor_on"))
    bs("prop_inline_optical_sensor", front_states("inline_optical_sensor_off", "inline_optical_sensor_on"))
    bs("prop_lodestone_tracker", {"normal": v("lodestone_tracker")})
    burner = {}
    for f in HFACES:
        burner["facing=%s,lit=false" % f] = v("hot_air_burner_full", **ROT[f])
        burner["facing=%s,lit=true" % f] = v("hot_air_burner_full_on", **ROT[f])
    bs("prop_hot_air_burner", burner)
    bs("prop_hot_air_pump", {"lit=false": v("hot_air_pump_full"), "lit=true": v("hot_air_pump_full")})
    bs("prop_envelope", {"color=" + c: v("envelope_" + c) for c in COLORS})
    axis = {"axis=z": v("enveloped_shaft"), "axis=x": v("enveloped_shaft", y=90), "axis=y": v("enveloped_shaft", x=90)}
    bs("prop_enveloped_shaft", axis)
    bs("prop_tilt_adapter", {"axis=z": v("tilt_adapter_base"), "axis=x": v("tilt_adapter_base", y=90),
                             "axis=y": v("tilt_adapter_base", x=90)})
    for w in ["wing", "tempered_wing"]:
        bs_forge("prop_" + w, {"defaults": {"model": "createaerodyne:propulsion/" + w},
                               "variants": {"axis": {"y": {}, "z": {"x": 90}, "x": {"x": 90, "y": 90}},
                                            "n": {"true": {}, "false": {}}, "s": {"true": {}, "false": {}},
                                            "e": {"true": {}, "false": {}}, "w": {"true": {}, "false": {}},
                                            "inventory": [{}]}})
    lb = {}
    for f in HFACES:
        lb["facing=%s,lit=false" % f] = v("liquid_burner_full", **ROT[f])
        lb["facing=%s,lit=true" % f] = v("liquid_burner_full", **ROT[f])
    bs("prop_liquid_burner", lb)
    sb = {}
    for f in HFACES:
        sb["facing=%s,lit=false" % f] = v("solid_burner", **ROT[f])
        sb["facing=%s,lit=true" % f] = v("solid_burner_on", **ROT[f])
    bs("prop_solid_burner", sb)
    st = {}
    for f in HFACES:
        st["facing=" + f] = v("stirling_full", **ROT[OPP[f]])
    st["facing=up"] = st["facing=north"]   # placed horizontal only; up/down only exist as states
    st["facing=down"] = st["facing=north"]
    bs("prop_stirling_engine", st)
    bs("prop_reaction_wheel", {"axis=z": v("reaction_wheel_full"), "axis=x": v("reaction_wheel_full", y=90),
                               "axis=y": v("reaction_wheel_full", x=90)})

    # vector thruster: the static body; the moving nozzle (partial) is drawn by the TESR
    vb = json.load(open(A + "/models/block/propulsion/partial/vector_thruster_body.json"))
    json.dump(vb, open(A + "/models/block/propulsion/vector_thruster_body_static.json", "w"), indent=1)
    mv = json.load(open(A + "/models/block/propulsion/partial/vector_thruster_moving_assembly.json"))
    body_boxes = {json.dumps([e["from"], e["to"]]) for e in vb["elements"]}
    mv["elements"] = [e for e in mv["elements"] if json.dumps([e["from"], e["to"]]) not in body_boxes]
    json.dump(mv, open(A + "/models/block/propulsion/partial/vector_thruster_nozzle.json", "w"), indent=1)

    # ---------------- item models
    for name, parent in [("prop_thruster", "thruster"), ("prop_creative_thruster", "creative_thruster_full"),
                         ("prop_ion_thruster", "ion_thruster"), ("prop_vector_thruster", "vector_thruster"),
                         ("prop_solid_fuel_thruster", "solid_fuel_thruster_s"), ("prop_single_rcs_thruster", "single_rcs_thruster"),
                         ("prop_rcs_thruster", "rcs_thruster"), ("prop_redstone_magnet", "redstone_magnet_off"),
                         ("prop_optical_sensor", "optical_sensor_off"), ("prop_inline_optical_sensor", "inline_optical_sensor_off"),
                         ("prop_hot_air_burner", "hot_air_burner_full"), ("prop_hot_air_pump", "hot_air_pump_full"),
                         ("prop_enveloped_shaft", "enveloped_shaft"), ("prop_tilt_adapter", "tilt_adapter_full"),
                         ("prop_wing", "wing"), ("prop_tempered_wing", "tempered_wing"),
                         ("prop_liquid_burner", "liquid_burner_full"), ("prop_solid_burner", "solid_burner"),
                         ("prop_stirling_engine", "stirling_full"), ("prop_reaction_wheel", "reaction_wheel_full"),
                         ("prop_lodestone_tracker", "lodestone_tracker")]:
        item_model(name, "createaerodyne:block/propulsion/" + parent)
    for c in COLORS:   # one item model per envelope colour (meta-based, registered in PropClient)
        item_model("prop_envelope_" + c, "createaerodyne:block/propulsion/envelope_" + c)
    item_gen("prop_optical_lens", "createaerodyne:item/propulsion/optical_lens")

    # ---------------- sounds
    os.makedirs(A + "/sounds/propulsion", exist_ok=True)
    shutil.copy(OLD_A + "/sounds/thruster_loop.ogg", A + "/sounds/propulsion/thruster_loop.ogg")   # MIT
    shutil.copy(NEW_A + "/sounds/ion_thruster_loop.ogg", A + "/sounds/propulsion/ion_thruster_loop.ogg")   # CC BY-NC-SA
    shutil.copy(NEW_A + "/sounds/rcs_loop.ogg", A + "/sounds/propulsion/rcs_loop.ogg")   # CC BY-NC-SA
    sj = json.load(open(A + "/sounds.json"))
    for n in ["thruster_loop", "ion_thruster_loop", "rcs_loop"]:
        sj["prop_" + n] = {"category": "block", "subtitle": "createaerodyne.subtitle.prop_" + n,
                           "sounds": [{"name": "createaerodyne:propulsion/" + n, "stream": False}]}
    json.dump(sj, open(A + "/sounds.json", "w"), indent=2)

    # ---------------- recipes
    R = A + "/recipes"
    I = lambda m: {"item": "create:ingredient", "data": m}
    CAS = lambda m: {"item": "create:casing", "data": m}

    def shaped(name, pattern, key, count=1, result=None):
        json.dump({"type": "minecraft:crafting_shaped", "pattern": pattern, "key": key,
                   "result": result or {"item": "createaerodyne:" + name, "count": count}},
                  open(R + "/" + name + ".json", "w"), indent=2)

    shaped("prop_thruster", ["IPI", "ICI", "INI"], {"I": I(24), "P": {"item": "create:fluid_pipe"}, "C": I(14), "N": I(22)})
    shaped("prop_creative_thruster", ["TBT"], {"T": {"item": "createaerodyne:prop_thruster"}, "B": {"item": "minecraft:command_block"}})
    shaped("prop_ion_thruster", ["CEC", "GTG", "CRC"], {"C": I(22), "E": I(10), "G": {"item": "minecraft:glass"},
                                                       "T": {"item": "createaerodyne:prop_thruster"}, "R": {"item": "minecraft:redstone_block"}})
    shaped("prop_vector_thruster", [" M ", "MTM"], {"M": I(14), "T": {"item": "createaerodyne:prop_thruster"}})
    shaped("prop_solid_fuel_thruster", ["IHI", "IKI", "I I"], {"I": I(24), "H": {"item": "minecraft:hopper"}, "K": I(31)})
    shaped("prop_single_rcs_thruster", ["B", "P"], {"B": I(23), "P": {"item": "create:fluid_pipe"}}, count=2)
    shaped("prop_rcs_thruster", [" S ", "SAS", " S "], {"S": {"item": "createaerodyne:prop_single_rcs_thruster"}, "A": CAS(0)})
    shaped("prop_redstone_magnet", ["III", "RCR", "III"], {"I": {"item": "minecraft:iron_ingot"}, "R": {"item": "minecraft:redstone"}, "C": I(22)})
    shaped("prop_optical_lens", [" G ", "GQG", " G "], {"G": {"item": "minecraft:glass_pane"}, "Q": {"item": "minecraft:quartz"}}, count=2)
    shaped("prop_optical_sensor", ["L", "B", "R"], {"L": {"item": "createaerodyne:prop_optical_lens"}, "B": CAS(2), "R": {"item": "minecraft:redstone"}})
    shaped("prop_inline_optical_sensor", ["L", "S", "R"], {"L": {"item": "createaerodyne:prop_optical_lens"}, "S": I(23), "R": {"item": "minecraft:redstone"}})
    shaped("prop_hot_air_burner", ["I I", "IFI", "ICI"], {"I": I(24), "F": {"item": "minecraft:flint_and_steel"}, "C": I(22)})
    shaped("prop_hot_air_pump", ["W", "A", "C"], {"W": {"type": "forge:ore_dict", "ore": "wool"}, "A": CAS(0), "C": {"item": "create:cogwheel_small"}})
    shaped("prop_envelope", ["WWW", "WSW", "WWW"], {"W": {"type": "forge:ore_dict", "ore": "wool"}, "S": {"item": "minecraft:string"}}, count=8,
           result={"item": "createaerodyne:prop_envelope", "data": 0, "count": 8})
    shaped("prop_enveloped_shaft", ["E", "S"], {"E": {"item": "createaerodyne:prop_envelope", "data": 0}, "S": {"item": "create:shaft"}})
    shaped("prop_tilt_adapter", ["SMS"], {"S": {"item": "create:shaft"}, "M": I(14)})
    shaped("prop_wing", ["SSS", "AAA"], {"S": {"item": "minecraft:stick"}, "A": I(15)}, count=4)
    shaped("prop_tempered_wing", ["III", "WWW"], {"I": I(24), "W": {"item": "createaerodyne:prop_wing"}}, count=3)
    shaped("prop_liquid_burner", ["IPI", "IFI", "III"], {"I": I(24), "P": {"item": "create:fluid_pipe"}, "F": {"item": "minecraft:flint_and_steel"}})
    shaped("prop_solid_burner", ["III", "IFI", "BBB"], {"I": I(24), "F": {"item": "minecraft:furnace"}, "B": {"item": "minecraft:brick_block"}})
    shaped("prop_stirling_engine", [" S ", "CPC", "CCC"], {"S": {"item": "create:shaft"}, "C": I(22), "P": {"item": "minecraft:piston"}})
    shaped("prop_reaction_wheel", ["ISI", "SFS", "ISI"], {"I": I(24), "S": {"item": "create:shaft"}, "F": {"item": "minecraft:iron_block"}})
    shaped("prop_lodestone_tracker", [" C ", "BRB"], {"C": {"item": "minecraft:compass"}, "B": CAS(2), "R": {"item": "minecraft:redstone"}})
    for i, c in enumerate(COLORS):   # dye white envelopes
        if i == 0:
            continue
        json.dump({"type": "minecraft:crafting_shapeless",
                   "ingredients": [{"item": "createaerodyne:prop_envelope", "data": 0}, {"item": "minecraft:dye", "data": 15 - i}],
                   "result": {"item": "createaerodyne:prop_envelope", "data": i}},
                  open(R + "/prop_envelope_%s.json" % c, "w"), indent=2)

    # ---------------- lang
    lang = A + "/lang/en_us.lang"
    txt = open(lang).read()
    txt = re.sub(r"\n# --- Create Propulsion port.*", "", txt, flags=re.S).rstrip("\n") + "\n"
    names = {
        "prop_thruster": "Thruster", "prop_creative_thruster": "Creative Thruster", "prop_ion_thruster": "Ion Thruster",
        "prop_vector_thruster": "Vector Thruster", "prop_solid_fuel_thruster": "Solid Fuel Thruster",
        "prop_single_rcs_thruster": "RCS Thruster (Single)", "prop_rcs_thruster": "RCS Thruster",
        "prop_redstone_magnet": "Redstone Magnet", "prop_optical_sensor": "Optical Sensor",
        "prop_inline_optical_sensor": "Inline Optical Sensor", "prop_hot_air_burner": "Hot Air Burner (Propulsion)",
        "prop_hot_air_pump": "Hot Air Pump", "prop_enveloped_shaft": "Enveloped Shaft", "prop_tilt_adapter": "Tilt Adapter",
        "prop_wing": "Wing (Propulsion)", "prop_tempered_wing": "Tempered Wing", "prop_liquid_burner": "Liquid Burner",
        "prop_solid_burner": "Solid Burner", "prop_stirling_engine": "Stirling Engine", "prop_reaction_wheel": "Reaction Wheel",
        "prop_lodestone_tracker": "Lodestone Tracker"}
    L = ["", "# --- Create Propulsion port (ported from Create Propulsion, MIT, and Create Propulsion: Simulated, GPL-3.0 code /"
             " CC BY-NC-SA 4.0 art - see META-INF/propulsion)"]
    for k, n in names.items():
        L.append("tile.createaerodyne.%s.name=%s" % (k, n))
    for c in COLORS:
        nice = {"silver": "Light Gray", "light_blue": "Light Blue"}.get(c, c.replace("_", " ").title())
        L.append("tile.createaerodyne.prop_envelope.%s.name=%s Envelope" % ("lightBlue" if c == "light_blue" else c, nice))
    L.append("item.createaerodyne.prop_optical_lens.name=Optical Lens")
    L += [
        "createaerodyne.prop.credit=From Create Propulsion (Propulsion Team) - ported to 1.12.2",
        "createaerodyne.prop.tip.thruster=Burns liquid fuel (kerosene, fuel, diesel, ...). Redstone on any side = throttle 0-15; also follows a helm / Flight Controller. Blocks in its exhaust cut the thrust.",
        "createaerodyne.prop.tip.creative=No fuel. Right-click: more thrust, sneak right-click: less. Redstone = throttle.",
        "createaerodyne.prop.tip.ion=Runs on Forge Energy. Redstone = throttle. Weak but silent and clean.",
        "createaerodyne.prop.tip.vector=Liquid fuel thruster on a 2-axis gimbal: redstone on a side tilts the nozzle that way, a helm / Flight Controller steers it.",
        "createaerodyne.prop.tip.solid=Right-click / hopper: furnace fuel (blaze cake = best). A redstone pulse lights it, then it burns until empty and pulls the next item from an inventory behind it.",
        "createaerodyne.prop.tip.rcs=Small cold-gas thruster, no fuel. Redstone = throttle; fires by itself to turn the ship the way the helm asks.",
        "createaerodyne.prop.tip.magnet=Redstone = strength. Pulls or pushes other powered magnets (ship to ship, ship to ground). Empty-hand sneak right-click flips its pole (N/S): N faces pull S faces.",
        "createaerodyne.prop.tip.optical=Looks along its lens (a red beam). Analog output: the closer the hit, the stronger. Right-click: range +2 (wraps round). Right-click with a block: only that block counts. Sneak right-click: clear the filter, or range -2 when there is none.",
        "createaerodyne.prop.tip.inline=Small sensor: full signal when a block is within %s blocks in front of the lens.",
        "createaerodyne.prop.tip.burner=Heats the air above it: build Envelopes (or any Aeronautics envelope) over it. Furnace fuel by hand or hopper; empty hand +1 / sneak -1 output, redstone raises it.",
        "createaerodyne.prop.tip.pump=Blows hot air up into a balloon: needs heat below (Liquid/Solid Burner, fire, lava, magma, blaze burner) and rotation on any side; output follows the RPM.",
        "createaerodyne.prop.tip.tilt=Turns its output shaft to an angle set by redstone: left side = +, right side = -, 15 = full angle (config). Stops there and holds.",
        "createaerodyne.prop.tip.wing=Lifting surface: air flowing over it pushes along its normal (place against a face).",
        "createaerodyne.prop.tip.lburner=Burns liquid fuel to heat the block above (Hot Air Pump, Stirling Engine).",
        "createaerodyne.prop.tip.sburner=Burns furnace fuel to heat the block above (Hot Air Pump, Stirling Engine).",
        "createaerodyne.prop.tip.stirling=Sits on a lit burner: turns heat into rotation on its shaft (front). Redstone stops it.",
        "createaerodyne.prop.tip.wheel=Spin it with a shaft: holds the ship steady about its axis (gyro damping), stronger with RPM.",
        "createaerodyne.prop.tip.lodestone=Holds a compass (right-click). Emits redstone on the side that points to the compass target: a compass renamed 'x y z' points there, else world spawn.",
        "createaerodyne.prop.status=%1$s: throttle %2$s%%, %3$s kN, %4$s (%5$s), exhaust clear %6$s%%",
        "createaerodyne.prop.creative_power=Creative Thruster: %1$s kN",
        "createaerodyne.prop.magnet=Redstone Magnet: pole %1$s, strength %2$s/15",
        "createaerodyne.prop.optical=Optical Sensor: range %1$s, filter %2$s, output %3$s",
        "createaerodyne.prop.tilt=Tilt Adapter: angle %1$s / target %2$s deg",
        "createaerodyne.prop.burner=%1$s: %2$s, fuel %3$s",
        "createaerodyne.prop.lodestone=Lodestone Tracker: target %1$s",
        "createaerodyne.subtitle.prop_thruster_loop=Thruster roars",
        "createaerodyne.subtitle.prop_ion_thruster_loop=Ion thruster hums",
        "createaerodyne.subtitle.prop_rcs_loop=RCS hisses",
    ]
    open(lang, "w").write(txt + "\n".join(L) + "\n")

    # ---------------- licences
    M = RES + "/META-INF/propulsion"
    os.makedirs(M, exist_ok=True)
    shutil.copy(OLD + "/LICENSE", M + "/LICENSE-Create-Propulsion-MIT.txt")
    shutil.copy(NEW + "/LICENSE", M + "/LICENSE-Create-Propulsion-Simulated.md")
    for f in os.listdir(NEW + "/LICENSES"):
        shutil.copy(NEW + "/LICENSES/" + f, M + "/" + f)
    print("ok:", len(os.listdir(A + "/models/block/propulsion")), "models")


if __name__ == "__main__":
    main()
