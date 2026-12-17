# Changelog

## 26w51a - 2026-12-16

**Create Legacy+ 26w51a (PREVIEW 3)** — unofficial 1.12.2 port of Create (built on Siepert's Create Legacy) with ported Create add-ons.

**This Create is much closer to the original Create now:** more of Create's own blocks, looks and rules are in, and this preview adds several ported add-ons plus hooks so separate add-ons can plug into the core.

**New since 26w50a**
- **Casings on more blocks** (Create: Encased style): copper, railway, refined radiance and shadow steel encased shafts and cogwheels, encased fluid pipes in five more casings, re-cased gearboxes and relays, and a casing frame for other blocks.
- **Create: Engine Engineer port** (MIT): combustion engines built from parts (crank throws, cylinders, heads, camshafts, manifolds, turbocharger, intercooler), from a single cylinder up to a boosted V12, plus the fuel refinery column. Includes the upstream **Split Pin** and **Balanced Crank Throw** (lower speed ripple), with goggle read-outs.
- **Boiling water reactor** (our own code and art, inspired by Create: Going Nuclear, which is All Rights Reserved): reactor multiblock with a glass core window, fuel channels and control rods, a control desk with gauges, trends and SCRAM, stacked steam turbines driving Create rotation, and a real meltdown (corium, breached shell) when it runs dry.
- **Loconautics bogey building**: boiler bogeys are now built from chassis, piston frame, wheels, pistons, valve motion and coupling rods with the Bogey Toolbox; 105 coloured pieces and 20 coloured wheels. Bogey parts join up properly, tyres sit on the rail heads, bogeys tilt on slopes and train bodies pitch the right way. Long bogeys follow curves; train wheels have depth.
- **Create: Linear Bearing port** (Apache-2.0): linear bearing and casing slide joint with end stops and brake, magnetic port, torsional anchor, andesite lamp, redstone converter, gyroscopic gearbox, slippery copycat and bubble gum block. Plus our own **Mechanical Cylinder**.
- **Celeritas support:** trains, pistons, bearings, gantries, pulleys and carts render with Celeritas; the first world join after launch no longer disconnects.
- **Add-on hooks** used by the new add-ons Create: Heavy Machinery, Create: Workshop & Mechanisms and Create: Pipes'n Physics Legacy (fan processing registry, goggle info lines, reverse kinetic connections, pump/valve and open pipe-end hooks). Existing pipe stubs stay sealed unless Pipes'n Physics is told otherwise.
- Gondola Swivel rides chain conveyors and physics cars and survives reloads; item icons fit their inventory slot (about 50 items); meteor craters no longer cause cascading world generation.

**Needs:** MelonLib, CTM, MixinBooter; Rifted Valkyrium 2.0.0 for physics trains and airships. Replaces Create Legacy (same mod id).

PREVIEW — expect bugs, please report them in Issues (attach `logs/latest.log`).

**Credits:** Create Legacy by Siepert / Melon Studios (MIT). Create by simibubi & the Create team (MIT). Bits 'n' Bobs (MIT). Create: New Age (BSD-3). Loconautics (code MIT). Create Aeronautics (code MIT). Clockwork (Apache-2.0). Create Propulsion (MIT code, CC BY-NC-SA art). Transmission & Linkage (CC BY-NC 4.0). Create: Engine Engineer by R-unic (MIT). Create: Linear Bearing (Apache-2.0). Where upstream art is All Rights Reserved, this port uses its own art. Unofficial, not made by the Create team. Made with AI (Claude Opus 5.5), directed by Josie.

### Screenshots
![bogey building](https://raw.githubusercontent.com/crunkazcanbe/Create-Legacy-Plus/main/docs/images/bogey_building.png)
![encased shafts more casings](https://raw.githubusercontent.com/crunkazcanbe/Create-Legacy-Plus/main/docs/images/encased_shafts_more_casings.png)
![engine split pin goggles](https://raw.githubusercontent.com/crunkazcanbe/Create-Legacy-Plus/main/docs/images/engine_split_pin_goggles.png)
![reactor control desk](https://raw.githubusercontent.com/crunkazcanbe/Create-Legacy-Plus/main/docs/images/reactor_control_desk.png)

## 26w50a - 2026-12-09

**PREVIEW 2 of Create Legacy+** — unofficial 1.12.2 port of Create (built on Siepert's Create Legacy) with ported Create add-ons.

**This Create is much closer to the original mod and lots of stuff is functional.**

**What's new since 26w45b**
- **Real Create look:** Create 6 models and textures (Create MIT art, commit 6cd9c9be) for basins, depots, chutes, cogwheels, gearboxes, shafts, encased blocks, crafters, funnels, fluid pipes, gauges, display boards and more. Fan particles, sounds, rotation indicators and placement overlays work like Create.
- **Belts rewritten:** items ride Create's TransportedItemStack model at Create's speed (rpm/480), the texture scrolls with them, and you can build **sloped belts**. Funnels and tunnels follow Create's rules. Andesite and brass **belt casing** gives encased belts. Processing no longer dupes items.
- **Boilers and wide tanks:** Create's 1x1, 2x2 and 3x3 fluid tanks and steam boilers, with the gauge, whistle and boiler heat rules.
- **Machines behave like Create:** basins pour their output like a spout, chutes and crushing wheels throttle, the encased fan does separate smoking and blasting, stress values match Create, and Display Boards spin small cogs.
- **Loconautics 100%:** every Loconautics block and item is in (524 ids). That includes boilerworks (boiler bodies, see-through firebox doors, safety valve, stoker), boiler bogeys and train wheels, headlights, combustion engines, a transmission, a turntable bearing, hoses between physics cars so the tender feeds the loco, and gauge panels.
- **NEW Gondola Swivel (our own):** keeps hanging cabins level on slopes. It works on trains, chain conveyors and physics ships, with damped sway and a Ponder scene.
- **Aeronautics finished:** Torsion Spring, Linked Typewriter, Directional and Modulating Linked Receivers, dyed sails, plus a port of Transmission & Linkage (hydraulic rods, universal joints).
- **Aerodyne Propulsion:** Airliner Turbofan (3x3x5) and Engine Pylon. Also merged in: the Create Propulsion thrusters, hot air burner and envelopes.
- Many crash and bug fixes: a mixer particle crash, mechanical crafter desync, ghost items under chutes, trains stopping in curves, and funnels that never moved items.

**Needs:** MelonLib, CTM, MixinBooter; Rifted Valkyrium 2.0.0 for physics trains/airships. Replaces Create Legacy (same mod id).

**PREVIEW — expect bugs.** Please report them in Issues (attach `logs/latest.log`).

**Credits:** Create Legacy by Siepert / Melon Studios (MIT). Create by simibubi & the Create team (MIT). Bits 'n' Bobs (MIT). Create: New Age (BSD-3). Loconautics (code MIT). Create Aeronautics (code MIT). Clockwork (Apache-2.0). Create Propulsion (MIT code, CC BY-NC-SA art). Transmission & Linkage (CC BY-NC 4.0). Where upstream art is ARR, this port uses its own art. Unofficial, and not made by the Create team. Made with AI (Claude Opus 5.5), directed by Josie.

## 26w45b - 2026-12-03

First public **PREVIEW** of **Create Legacy+** — Create Legacy for Minecraft 1.12.2 (Forge / Cleanroom) plus ported Create add-ons. Unofficial: not made by the Create team.

**Inside:** Create Legacy base + completeness pass (basin potion brewing, nixies, train mail, copycat bars, pick-up minecart contraptions, JEI fixes); **Bits 'n' Bobs** (chain drives, flanged cogs, flywheel bearing, chairs, lamps, nixie boards); **New Age** (electricity: coils + magnets, brushes, motors, energisers, wires, heat, Stirling engine, nuclear reactor); **Loconautics** (physics trains, derailments, couplers + brake hoses, driver HUD, Bogey Drive, turntable); **Aeronautics** (airships, levitite, propellers on ships, docking, merging glue, magnets, tyres, goggles); **Clockwork** (wings/flaps, brass propellers, gimbal, Sterling engine, Wanderwand, gas ducts/thrusters/combustors/balloons); **Aerodyne Propulsion** (jets, rockets, flight controller).

**Needs:** MelonLib, CTM, MixinBooter; Rifted Valkyrium 2.0.0 for physics trains/airships. Replaces Create Legacy (same mod id).

**Known issues:** tight curves/crests derail fast trains (by design, see the HUD advice); tools on ship rotors do nothing; many block ids (use REID/JEID); not tested on a dedicated server.

**Please report bugs** in Issues (attach `logs/latest.log`).

**Credits:** Create Legacy by Siepert / Melon Studios (MIT); Create by simibubi & team (MIT); Bits 'n' Bobs (MIT); Create: New Age by Antarctic Gardens (BSD-3); Loconautics by Lycoris (code MIT); Create Aeronautics by the Simulated Team (code MIT); Clockwork + Kelvin by Valkyrien Skies (Apache-2.0). ARR upstream art replaced with our own. Made with AI (Claude Opus 5.5), directed by Josie.

