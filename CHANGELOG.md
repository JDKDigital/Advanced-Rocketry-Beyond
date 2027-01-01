# Changelog

## 1.5.0

- Added seamless space flight for rockets with a crew. It is in development and off by default. Rockets tip over on the way up, fly through space and flip upright to land, without a loading screen. Turn it on with `seamlessCrewedLaunches` in the server config, together with one or more of these:
  - `experimentalSpaceFlight`: fly by hand with an empty Guidance Computer.
  - `guidedSeamlessFlights`: an autopilot flies programmed trips between planets and moons.
  - `stationSeamlessFlights`: an autopilot flies programmed trips to and from stations.
- Added the `reentryHazards` server config, off by default. Flying into air too fast by hand burns the crew.
- Added the `maxSeamlessFlights` server config. It limits how many crewed ships can be in space at once.
- Crews in space see the other ships around the same planet.
- Added `/advancedrocketry flight status` and `/advancedrocketry flight repair` for server operators.
- Added a guide page about flying through space.
- Leaving a rocket while it takes off or lands takes two presses of Sneak, and a chat message says where the rocket is going. You cannot leave it in space.
- Added starry jetpack thrusters for the mod's developers. Set `devThrusters` to false in the client config to turn them off.
- Redesigned every menu. Energy, fuel and fluids have bars, empty slots say what goes in them, buttons show the current setting, and all menus fit on screen at large GUI scales.
- Titanium Iridium is now called Titanium-Iridium Alloy, and making the ingots takes helium from a gas giant. The Advanced Rocket Motor now uses titanium plates and the Liquid Tank uses titanium pressure tanks, so you can still build both before your first gas mission.
- Added the Electric Rocket Motor and Energy Cell Tank. They run on FE and charge at a Fueling Station, which now stores 100,000 FE.
- Added the Electric Jetpack. It runs on FE and recharges on an Oxygen Charger, which stores 400,000 FE and shows it in its menu.
- Fixed the worn jetpack always being tinted red.
- The space suit no longer protects against everything. On its own it covers vacuum and unbreathable air. Heat and pressure need a Thermal Lining or Pressure Frame in the chestpiece, and the worst planets need the reinforced versions. Airtight armor no longer covers heat or pressure either.
- Datapacks can set what the space suit and its modules protect against. Every piece has to cover vacuum and unbreathable air itself. See the space suits section of `DATAPACKS.md`.
- Added frostbite on cold worlds with an atmosphere. At 250 K and below you slowly freeze and then take damage, as in powder snow. A Thermal Lining or a piece of leather armor stops it. At 150 K and below it is faster and stronger, and only the Reinforced Thermal Lining stops it. Atmosphere Detectors can detect cold atmospheres, so one set to another atmosphere on a cold world may need changing.
- The space suit has a new model and look: a dark miner's suit with a harness, an air pack, a breathing hose and headlamps. The visor is a violet force field that shows the player's face, and the headlamps, chest lights and air pack light glow in the dark. The textures are the `spacesuit` files in `textures/models/armor`. Resource packs that change the suit need updating.
- The Suit Workstation can color the space suit. Press Colors to pick a primary color for the suit body and a secondary color for the visor and the lights, or type hex values. You can color the piece in the workstation or everything you are wearing. The inventory icons match the new suit and show its colors.
- The jetpacks have a new model that matches the space suit: an armored hull with an engine on each side. They take the colors of the chestpiece they are in, and their inventory icons show them. The textures are the `jetpack` files in `textures/machine`. Resource packs that change the jetpacks need updating.
- Jetpacks show their exhaust while they run. The hydrogen jetpack burns with a flame, and the Electric Jetpack fires pulses of ions in the secondary color of the suit.
- Added Armor Plating for the space suit. One plate gives the piece it is in the armor and toughness of the same diamond piece, so a suit with four plates matches full diamond armor. The four plates take 48 diamonds.
- Fixed the finished Electric Arc Furnace being drawn backwards when its controller faces east or west.
- Fixed planets, stars, engine flames, rocket smoke and machine glow not being drawn with Iris shader packs.

The following code additions were contributed by JaisDK, thanks!

- Planet definitions can list mobs that are immune to that planet's atmosphere with `atmosphere_immune`. Listed mobs spawn there and take no harm from it, and they are not protected on other planets. See `DATAPACKS.md`.

## 1.4.2

- Rebuilt the cable, pipe and conduit menu. Each side names the block it touches, the settings shown fit what that side does, and a line at the top says why nothing is moving. Jade shows the same line.

## 1.4.1

- Fixed generated gas giants never having helium-3. It needed more gravity than a generated giant can have. Gases are chosen when the galaxy is generated, so this only affects new worlds.

## 1.4.0

- Stations can warp to gas giants. The Warp Controller and the Planet Selectors only accepted planets with a surface, so no station could reach the orbit that gas collection missions and the Deployable Rocket Assembler need.
- Fixed rockets disappearing with their cargo when the server crashed shortly after they arrived in another dimension. This affected rockets carrying two or more players and rockets with nobody aboard.
- Fixed rockets on mining and gas missions being lost or duplicated when the server crashed after they left or came back.
- Fixed a new station, or a module docked to one, disappearing when the server crashed shortly after a rocket deployed it.
- Fixed a rocket landing inside another rocket parked on a station's Landing Pad when the parked rocket's chunk was not loaded.
- A rocket turns back when the only landing spot left on a station is occupied. Everyone aboard sees an error on the action bar and a chat message with the reason. Before, it landed inside the parked rocket.
- Fixed players being thrown out of a rocket when the server autosaved just after it arrived in another dimension.
- Fixed the server crashing when a rocket arrived in another dimension while the disk was full. The save is tried again until it works.
- Fixed a satellite being lost when a power cut hit the server shortly after a rocket deployed it.
- Fixed a rocket disappearing, or its blocks and cargo being duplicated, when the server crashed shortly after the rocket was assembled.
- Fixed a station module that could no longer be docked when its rocket turned back and the server then crashed.
- Fixed a rocket flying to the planet it is on when its Guidance Computer was set directly with a Station Id Chip.
- Large rockets no longer land inside a rocket parked right beside their Landing Pad.
- When another mod blocks a rocket or one of its riders from entering a dimension, the rocket turns back with everyone aboard. Before, it could be deleted or leave the rider behind.
- Everyone aboard a rocket in flight gets their seat back after a server restart or reconnect. Only the first player to return was seated before. This also works when the rocket has already reached another dimension. If the rocket has no free seat, or has landed and is no longer loaded, they are set down on the ground. In open space they return to their respawn point.
- Rockets load their landing area while they are still on the way, so arriving somewhere new no longer freezes the server while the ground generates. The `rockets` chunk loading setting turns this off.
- Fixed the mod losing track of a rocket that arrived at a station before the landing area had loaded. A second rocket could then land inside it.
- Fixed the client keeping the previous world in memory after each rocket trip.
- Fixed space elevators, railguns, orbital lasers, biome changers and returning missions freezing the server while a chunk they need generates. They now wait until it is loaded.

The following code additions were contributed by JaisDK, thanks!

- Other mods can register their own rocket engines, fuel tanks, guidance computers and rocket builders. Datapacks can change the stats of any rocket part, limit how far a guidance computer reaches and limit which parts a builder assembles. See Rocket parts in `DATAPACKS.md`.
- Added the `travelWithinStarSystem` server config, off by default. When it is on, rockets can fly from a planet or station straight to any planet or station around the same star. Guidance range still applies.
- Added the `warpWithinStarSystem` server config, on by default. Turn it off to limit station warps to other star systems.
- The launch fuel check now includes the extra burn for trips to moons, other planets and asteroids. A rocket that could not finish its burn is refused before it lifts off.
- Rocket blocks that take their look from their contents, such as FramedBlocks, keep it on an assembled rocket.
- Fixed a client crash on launch when another mod turns on the stencil buffer.
- Planets with their own ores also remove ores that are tagged `c:ores` but have no `_ore` in their name.
- Rocket passengers no longer suffocate while flying through the roof of a dimension.
- Rockets land under the roof of a dimension with a ceiling instead of on top of it.
- Planet definitions can choose their cave biomes, river biomes and surface blocks with `cave_biomes`, `river_biome`, `frozen_river_biome` and `surface_rules`. See `DATAPACKS.md`.
- Planet definitions can leave out world generation features and mobs with `excluded_features` and `excluded_spawns`. Other dimensions keep them.
- Planet ore entries can use a different block in deepslate or in the planet's filler block, with `deepslate_block` and `filler_block`.
- Biomes from another mod's dimension keep that dimension's surface blocks on planets. Before, they used Overworld, Nether or End surfaces.
- Fixed monsters listed in a planet's `spawns` never spawning.
- Any armor can work as a space suit. Datapacks and other mods choose which hazards a piece covers, how much air a chestplate holds and which displays a helmet shows. See Space suits in `DATAPACKS.md`.
- Only the hazards a suit leaves uncovered hurt the wearer. A space suit that runs out of oxygen still protects from heat and pressure.

## 1.3.2

- Sitting in a Seat inside an oxygenated room no longer hurts players without a suit.
- Fixed it so players sit on the Seat's cushion instead of floating above it.
- Rockets land on the floor of a station instead of stopping above it at the height of the structure tower the station was packed with.
- Added the `stationPadSize` server config, which sets how large a launch pad the Station Builder can pack. It defaults to 16 and goes up to 64. Rockets are still limited to 16 by 16.

## 1.3.1

- Lost Station Id Chips can be replaced in survival. Put a blank chip and 1,000 FE in a Station Builder, pick your station and press Recover chip. It works from any planet.
- Stations remember the player who packed them, and only that player can recover a chip for them. A station from an older version has no owner until someone carries its chip, flies to it with its chip or recovers a chip for it.
- Using a blank Station Id Chip on a Landing Pad aboard a station links the chip to that station.
- Added `/advancedrocketry station list` and `/advancedrocketry station chip <number> [player]` for operators.

## 1.3.0

- The Jackhammer now stores 1M FE and uses 100 FE per block. Recharge it in an FE item charger.
- The Jackhammer accepts pickaxe and shovel enchantments. Each level of Unbreaking increases the chance of mining a block without using FE.
- Added new model from the commissioned artist! The Jackhammer's new 3D model has twin pistons and a moving steel bit. Each time a player swings it plays the mining animation and eases back to idle.
- The Ingots, dusts and plates have new artwork that match our material coloring that better align with minecraft's visuals.

## 1.2.2

- The Station Builder explains in chat why it could not pack a station module.

## 1.2.1

- First release of the mod on 26.1.2.

## 1.2.0

- New models and textures for the Motor and its three upgrades, the Rocket Motor, Advanced Rocket Motor and Nuclear Rocket Motor, the Basic Laser Gun, and the formed Area Gravity Controller and Astrobody Data Processor.
- The Fuel Tank and Nuclear Fuel Tank each have their own look. The Fuel Tank's panel lines run from one tank block to the next, and the Nuclear Fuel Tank is plated.
- New block faces for the Atmosphere Terraformer, Carbon Scrubber, Centrifuge, Chemical Reactor, Crystallizer, Cutting Machine, Deployable Rocket Assembler, Docking Port, Electric Arc Furnace, Electrolyzer, Area Gravity Controller, Astrobody Data Processor, Beacon, Biome Scanner and Black Hole Generator.
- New art for the Advanced Machine Structure, the item and fluid hatches and the power plugs. Hatches and plugs show their icon on the four sides, with plain plating on top and bottom.
- Resource packs can give a connected block separate top and bottom textures by adding `up_` and `down_` versions of the five texture slots to its model.

## 1.1.4

- When more than one recipe can run on the items in a machine, it runs the one that uses the most of them. A recipe needing a single item no longer takes that item from the inputs of a larger recipe, such as a datapack Formation Core recipe on the Precision Laser Etcher losing its Certus Quartz to the Printed Calculation Processor.

## 1.1.3

- Added `/advancedrocketry tp <planet>` for operators. It teleports you to the surface of any landable planet and creates the planet's dimension first if nobody has visited it yet, so `/execute in` works for it afterwards.

## 1.1.2

- Smoothed the motion of the Sun, stars, and planets between game ticks.
- Removed the faint square behind Earth when viewed from Luna.
- Earth now waxes and wanes as Luna orbits, and Luna's shadow crosses Earth during an eclipse.
- Removed both Bipropellant Rocket Motors, the Bipropellant and Oxidizer Fuel Tanks, and their crafting recipes. Existing parts become their standard equivalents, and assembled bipropellant rockets convert their stored propellant and oxidizer to Rocket Fuel.
- Removed the Twice the Thrust advancement. Atomic Age now follows Rocket Science.
- Datapacks can choose which fluids Nuclear Rocket Motors burn and set fuel points per mB and thrust per motor for each fluid. The default is hydrogen at 35 thrust per motor, subject to the Nuclear Core limit.
- JEI shows each nuclear propellant's fuel value and thrust. The Field Guide explains which tanks and fuels go with each motor.
- Rocket scans use the fluid already in the tanks. With empty tanks, the scan reports the smallest volume of any configured fuel that can lift the rocket. Capacity errors now give the required mB, and launch checks use the fuel actually loaded.

## 1.1.1

- Planet lookups by dimension now use a map instead of searching the whole planet list, which cuts the server time spent on mob spawning in busy worlds.

## 1.1.0

- Rewrote nearly all the Field Guide pages.
- Shortened recipe galleries to a few useful examples and added JEI lookup instructions for the remaining recipes and uses.
- Raised the default Horizon module bonus from 15% to 25%. Each module multiplies the Black Hole Generator's output by 1.25, so six modules now produce 1,907 FE/t at default settings, up from 950 FE/t on the same fuel.
- Applied the new bonus to existing satellites built with standard Horizon modules and updated the generator display and satellite tooltips to show the combined bonus.
- Renamed the Atm Analyzer to Atmosphere Analyzer in the inventory and Field Guide.
- Clarified which machine and transport controls respond to a redstone signal.

## 1.0.0

Initial release.
