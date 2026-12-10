# Create Legacy+ (Unofficial 1.12.2 port) — PREVIEW

**Create** on **Minecraft 1.12.2** — built on the excellent [Create Legacy](https://github.com/Siepert123/create-legacy)
by Siepert / Melon Studios, and extended with a big pile of Create add-ons ported down from modern versions:
physics trains, airships, electricity, chain drives, propellers, jet engines and more.

This is a community port. It is **not** the official Create mod and not made by the Create team or the add-on authors —
please send bugs here, not to them.

> **PREVIEW / beta.** Everything below was play-tested in single player, but this is a big mod and there will be bugs.
> Please **[report them](../../issues/new?template=bug_report.md)**!

![Airship with aviator's goggles HUD](docs/images/11_aviator_goggles_hud.png)

## What's new in 26w50a (Preview 2)
**This Create is much closer to the original mod, and lots of stuff is functional.**
- **Real Create look**: Create 6 models and textures (Create's MIT-licensed art) for basins, depots, chutes, cogwheels,
  gearboxes, shafts, encased blocks, crafters, funnels, fluid pipes, gauges and display boards. Create's particles,
  sounds, rotation indicators and placement overlays are in too.
- **Belts rewritten**: items move like in Create, at Create's speed, and you can build **sloped belts**. Funnels and
  tunnels follow Create's rules, and andesite / brass **belt casing** makes encased belts. Processing no longer dupes items.
- **Boilers and wide tanks**: Create's 1x1, 2x2 and 3x3 fluid tanks and steam boilers, with the gauge and whistle.
- **Loconautics 100%**: every block and item, including boilerworks, boiler bogeys, headlights, combustion engines,
  hoses between cars (the tender feeds the loco) and gauge panels.
- **Gondola Swivel** (our own): keeps hanging cabins level on slopes on trains, chain conveyors and physics ships.
- **Aeronautics finished**: Torsion Spring, Linked Typewriter, linked receivers, dyed sails, and a port of Transmission & Linkage.
- **Aerodyne Propulsion**: Airliner Turbofan + Engine Pylon, plus the Create Propulsion thrusters, burner and envelopes.

![Create look](docs/images/all_visual.png)
![Gondola Swivel](docs/images/02_cable_car_on_slope_cabin_level.png)
![Loconautics](docs/images/all_loco3.png)
![Belt casing](docs/images/01_belt_casing.png)

## What's inside
**Create Legacy base** — kinetics (shafts, cogs, belts, gearboxes), water wheels, windmills, steam engines, mechanical
press / mixer / saw / drill / deployer, fans (washing, smelting, haunting), chutes, funnels, tunnels, vaults, fluids,
contraptions, trains with schedules, ponder scenes, plus a completeness pass (potion brewing in basins, nixie tubes,
postboxes / train mail, copper shingles, copycat bars, minecart contraptions you can pick up, many recipe and
JEI fixes).

**Bundled modules** (all shown in game as their own mods):
- **Create: Bits 'n' Bobs Legacy** — chain drives, flanged cogs, chain pulley, gargantuan cog, flywheel bearing, chairs,
  lamps, nixie boards and more.
- **Create: New Age Legacy** — electricity for Create: generator coils + magnets, carbon brushes (Forge Energy out),
  electric motors and extensions, energisers, copper/iron/gold/diamond wire with connectors, street lights, heat pipes,
  solar heating plates, heat pump, Stirling engine and a thorium **nuclear reactor** with radiation.
- **Create: Loconautics Legacy** — physics trains on Create tracks: real derailments on curves and crests, couplers and
  brake hoses, driver HUD with speed advice, brake handle, Bogey Drive, Train Turntable.
- **Create: Aeronautics Legacy** — airships: levitite, envelopes, propellers on ships, swivel / gyroscopic bearings,
  springs, docking connectors, merging glue, ship magnet, tyres, winches, navigation table, sensors, aviator's goggles…
- **Create: Clockwork Legacy** — wings and flaps with real lift, smart flap bearings, brass propellers with blade
  controller, gimbal bearing, Sterling engine, Wanderwand, and the **gas** system (ducts, leaks, thrusters, combustors,
  air intake, gas balloons, hoses).
- **Create: Aerodyne Propulsion** (our own) — brass turbojet, turbofan with vectoring nozzle, bell rocket engine,
  solid boosters, flight controller with pilot HUD and stability assist, OpenComputers control.

## Screenshots
| | |
|---|---|
| ![Steam loco back on the rails](docs/images/t01_loco_rerailed.png) | ![Train turntable](docs/images/t06_turntable_turning.png) |
| ![Clockwork gas balloon](docs/images/23_showcase_balloon.png) | ![Aerodyne flight controller HUD](docs/images/a03_pilot_hud_hover.png) |
| ![New Age reactor](docs/images/26_reactor_overview.png) | ![Bits 'n' Bobs chain drive](docs/images/01_chain_drive_two_flanged_cogs.png) |
| ![Tyre sizes](docs/images/08_tyre_sizes_small_normal_large_monstrous.png) | |

## Requirements
- Minecraft **1.12.2** with **Forge 14.23.5.2860+** or **[Cleanroom](https://github.com/CleanroomMC/Cleanroom)**
- **[MelonLib](https://modrinth.com/mod/melonlib)** (required)
- **[ConnectedTexturesMod (CTM)](https://www.curseforge.com/minecraft/mc-mods/ctm)** (required)
- **[MixinBooter](https://www.curseforge.com/minecraft/mc-mods/mixinbooter)** (required)
- **[Rifted Valkyrium 2.0.0](https://modrinth.com/mod/rifted-valkyrium)** (Valkyrien Skies 1 for 1.12.2) — optional,
  needed for physics trains (Loconautics), airships (Aeronautics / Clockwork / Aerodyne)
- Optional: JEI / HEI, OpenComputers, Mekanism (FE interop tested)

This jar **replaces** Create Legacy (same mod id `create`) — don't install both.

## Add-ons
- [Steam 'n' Rails Legacy](https://github.com/crunkazcanbe/Steam-n-Rails-Legacy)
- [Create Deco Legacy](https://github.com/crunkazcanbe/Create-Deco-Legacy)
- [Create Big Cannons Legacy](https://github.com/crunkazcanbe/Create-Big-Cannons-Legacy)
- [Create Legacy+: Gadgets & Gizmos](https://github.com/crunkazcanbe/Create-Legacy-Plus-Gadgets-and-Gizmos)
- [Create: Power Grid Legacy](https://github.com/crunkazcanbe/Create-Power-Grid-Legacy)
- [Create: Enchantment Industry Legacy](https://github.com/crunkazcanbe/Create-Enchantment-Industry-Legacy)
- [TinyCreate Legacy](https://github.com/crunkazcanbe/TinyCreate-Legacy)

## Known issues
- Loconautics: tight radius-3 curves are safe only at ~20 km/h (one car) / ~10 km/h (coupled train); trains running
  hard down 45° slopes can throw the last car at the crest; very fast notch-up overshoots (watch the HUD advice).
- Aeronautics: drills / saws on a ship rotor do nothing; contraptions on ships don't collide with players; merging needs
  both ships upright; Valkyrien Skies clamps ships at y 1000; a few upstream items are not ported yet (laser pointer,
  plunger launcher, borehead…).
- Lots of new block ids — big packs should use RoughlyEnoughIDs / JustEnoughIDs.
- Not yet tested on a dedicated multiplayer server.

## Please report bugs!
**[Open an issue](../../issues/new?template=bug_report.md)** with `logs/latest.log`, any crash report and your mod list.
Screenshots help a lot.

## Credits & licenses
- **Create Legacy** by **Siepert** / Melon Studios — MIT (`LICENSE`). Create Legacy's own credit: the Create Team, for
  "creating" such an amazing mod.
- **[Create](https://github.com/Creators-of-Create/Create)** by **simibubi** and the Create team — MIT. Create art is used only
  from commit `6cd9c9be` (2025-09-19), the last version whose assets were MIT (`assets/create/CREATE_MIT_LICENSE.txt`).
- **Create: Bits 'n' Bobs** (MIT), **Create: New Age** by Antarctic Gardens (BSD-3-Clause), **Create: Loconautics** by
  Lycoris (code MIT), **Create Aeronautics** by the Simulated Team (code MIT), **Clockwork** and **Kelvin** by the
  Valkyrien Skies team (Apache-2.0), **Rifted Valkyrium** / Valkyrien Skies authors.
  Where an upstream's art is All Rights Reserved (Loconautics, Aeronautics, Clockwork), it is **not** used — all of
  that art was drawn new for this port. Full details and license texts: [`licenses/`](licenses/).
- **Create Propulsion** (MIT code; Create Propulsion: Simulated art CC BY-NC-SA) and **Create Aeronautics: Transmission &
  Linkage** by userenxv (CC BY-NC 4.0) — merged in with credit; because of those NC licences this jar is **not for sale**.
- **Gondola Swivel**: our own idea, code and art.
- **Create: Aerodyne Propulsion**: our own (feature ideas only from public descriptions of AeroEngine, Gadgets & Gizmos
  and Aphelion; nothing copied).
- Made with AI (Claude Opus 5.5), directed by Josie. Built with Claude Code and Blockbench.
