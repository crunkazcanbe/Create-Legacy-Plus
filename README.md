# Create Legacy+ (Unofficial 1.12.2 port) — PREVIEW

**Create** on **Minecraft 1.12.2** — built on the excellent [Create Legacy](https://github.com/Siepert123/create-legacy)
by Siepert / Melon Studios, and extended with a big pile of Create add-ons ported down from modern versions:
physics trains, airships, electricity, chain drives, propellers, jet engines and more.

This is a community port. It is **not** the official Create mod and not made by the Create team or the add-on authors —
please send bugs here, not to them.

> **PREVIEW / beta.** Everything below was play-tested in single player, but this is a big mod and there will be bugs.
> Please **[report them](../../issues/new?template=bug_report.md)**!

![Airship with aviator's goggles HUD](docs/images/11_aviator_goggles_hud.png)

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

## Known issues
- Loconautics: tight radius-3 curves are safe only at ~20 km/h (one car) / ~10 km/h (coupled train); trains running
  hard down 45° slopes can throw the last car at the crest; very fast notch-up overshoots (watch the HUD advice).
- Aeronautics: drills / saws on a ship rotor do nothing; contraptions on ships don't collide with players; merging needs
  both ships upright; Valkyrien Skies clamps ships at y 1000; some upstream items are not ported yet (typewriter,
  laser pointer, plunger launcher, borehead…).
- Lots of new block ids — big packs should use RoughlyEnoughIDs / JustEnoughIDs.
- Not yet tested on a dedicated multiplayer server.

## Please report bugs!
**[Open an issue](../../issues/new?template=bug_report.md)** with `logs/latest.log`, any crash report and your mod list.
Screenshots help a lot.

## Credits & licenses
- **Create Legacy** by **Siepert** / Melon Studios — MIT (`LICENSE`). Create Legacy's own credit: the Create Team, for
  "creating" such an amazing mod.
- **[Create](https://github.com/Creators-of-Create/Create)** by **simibubi** and the Create team — MIT.
- **Create: Bits 'n' Bobs** (MIT), **Create: New Age** by Antarctic Gardens (BSD-3-Clause), **Create: Loconautics** by
  Lycoris (code MIT), **Create Aeronautics** by the Simulated Team (code MIT), **Clockwork** and **Kelvin** by the
  Valkyrien Skies team (Apache-2.0), **Rifted Valkyrium** / Valkyrien Skies authors.
  Where an upstream's art is All Rights Reserved (Loconautics, Aeronautics, Clockwork), it is **not** used — all of
  that art was drawn new for this port. Full details and license texts: [`licenses/`](licenses/).
- **Create: Aerodyne Propulsion**: our own (feature ideas only from public descriptions of AeroEngine, Gadgets & Gizmos
  and Aphelion; nothing copied).
- Made with AI (Claude Opus 5.5), directed by Josie. Built with Claude Code and Blockbench.
