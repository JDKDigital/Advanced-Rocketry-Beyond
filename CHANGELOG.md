# Changelog

## 1.1.4 for Minecraft 26.1.2

- Ported to Minecraft 26.1.2 on NeoForge 26.1.2. It needs Java 25.
- Recipe JSON follows the 26.1 ingredient format. Item inputs and catalysts are written as `{ "ingredient": "minecraft:redstone_block", "count": 1 }`, and fluid inputs and generator fuels as `{ "ingredient": "minecraft:lava", "amount": 1000 }`. A tag is the same field with a `#` prefix, for example `"#c:water"`. Datapacks written for 1.21.1 with `item`, `fluid` or `tag` fields need updating.
- Each planet keeps its own day length through a world clock. The mod ships 32 clocks, so a 33rd planet loaded in the same session shares a clock with an earlier one.
- Galaxy data is saved to `data/adv_rocketry/galaxy.dat`. A world from 1.21.1 has its old file copied there the first time it loads.
- Chunks kept loaded by rockets and machines in a 1.21.1 world are not carried over. A machine or vehicle gets its ticket back the next time its chunk is loaded.
- New models and textures for the Motor and its three upgrades, the Rocket Motor, Advanced Rocket Motor and Nuclear Rocket Motor, the Basic Laser Gun, and the formed Area Gravity Controller and Astrobody Data Processor.
- The Fuel Tank and Nuclear Fuel Tank share a new plated look.
- New art for the Data Bus and Centrifuge Casing in the plated style of the hatches. The Data Bus shows its screen on the four sides, with plating on top and bottom.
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
