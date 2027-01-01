# Datapacks

Use a datapack, KubeJS script or mod to change these settings. Recipes,
tags and data maps reload with `/reload`. Stars, planets, asteroids, ore
profiles and multiblocks load when the world starts.

## Survival acquisition

Centrifuge casings, the Basic Laser Gun, and the Earthbright Visor use crafting
recipes. Silicon, steel, titanium, titanium aluminide, and titanium-iridium alloy dusts
each take one ingot in the press. These recipes don't require FE to be processed.

Ores, terrain, alien vegetation, and colored crystals come from world generation.
Landing floats form when a rocket lands over lava. The station assembler packs space stations for launch. Creative Energy Input is available only in creative mode. Satellite research uses `item_data_storage`, and planet selection uses `holographic_planet_selector`.

## Processing recipes

Recipe type `adv_rocketry:processing`, under `data/<namespace>/recipe/`.
Override a shipped recipe by its id, or disable it with a `neoforge:false`
condition.

| Field | Meaning |
|---|---|
| `machine` | Machine id, e.g. `lathe`, `centrifuge`, `plate_press`, or `examplemod:star_forge` for a machine from another mod |
| `ticks`, `energy` | Duration and FE per tick |
| `inputs` | NeoForge sized ingredients such as `{ "ingredient": "#c:plates/gold", "count": 1 }`, used up |
| `catalysts` | Sized ingredients that must be present but are not used up |
| `fluid_inputs` | Sized fluid ingredients |
| `outputs` | `id` or `tag`, with optional `count`, `components` and per-item `chance` |
| `fluid_outputs` | Fluid stacks |
| `weighted_outputs`, `rolls` | A random pool rolled `rolls` times |

An output tag resolves to its first item. The machine skips weighted outputs
with empty tags.

Outputs preserve their component patches when resolved through tags. Each operation
may produce at most 4096 items, including weighted rolls; output pools have at most
256 entries. Large results are split into stacks before saving.

The machine sets aside catalysts first, even if the same item also matches a
consumable ingredient. It consumes ingredients when the batch finishes. If the
outputs fill up or power runs short, the batch pauses without using ingredients
or FE. A missing input also pauses the batch until you replace it. The machine
keeps its progress and any outputs it has already rolled when you reload the
world or rebuild the multiblock with the same controller.

### Common fluids and output overrides

Suits, oxygen vents and chargers accept `#c:oxygen`; jetpacks and chargers accept
`#c:hydrogen`. Terraformers consume `#c:oxygen` and `#c:nitrogen`. Tanks preserve
the supplied fluid ID and components; a partly filled tank only mixes identical
fluid stacks. AR supplies source and flowing entries in these common tags.
Rocket propellant defaults use `#c:hydrogen` and `#c:rocket_fuel`
through the `adv_rocketry:rocket_propellant` fluid data map. The Fuel Generator's
rocket-fuel recipe also accepts `#c:rocket_fuel`.

Fluid recipe inputs use `{ "ingredient": "#c:oxygen", "amount": 10 }`. Fluid outputs
use a concrete registry ID, for example `{ "id": "othermod:oxygen", "amount": 100 }`.
To choose another mod's electrolyzer outputs, override
`data/adv_rocketry/recipe/processing/hydrogenoxygen.json` in your datapack:

```json
{
  "type": "adv_rocketry:processing",
  "machine": "electrolyzer",
  "ticks": 100,
  "energy": 20,
  "fluid_inputs": [{ "ingredient": "#c:water", "amount": 10 }],
  "fluid_outputs": [
    { "id": "othermod:hydrogen", "amount": 100 },
    { "id": "othermod:oxygen", "amount": 100 }
  ]
}
```

Replace the example IDs with installed fluids. Override
`data/adv_rocketry/recipe/processing/rocketfuel.json` the same way to choose the
chemical reactor's fuel output. Add replacement fluids to the common tags if
their mod does not already do so. Reload recipes and tags with `/reload`.

Gas-collection outputs come from a planet's `gases` list, the
`adv_rocketry:harvestable_gases` fluid tag, and the `adv_rocketry:gas_giant_gas`
data map for generated gas giants. All three accept fluid IDs from other mods. Pumps return the fluid they collect,
and dismantling a rocket returns the fluid it holds. Neither needs a separate
output setting.

### Armor sealing

`adv_rocketry:armor_sealing` recipes select an `armor_type` (`helmet`, `chestplate`,
`leggings`, `boots`, or `body`) and specify `materials` (NeoForge sized ingredients),
`ticks`, and `energy` per tick. The chemical reactor preserves the armor's components
and adds the airtight enchantment. Override `adv_rocketry:sealing/<armor_type>` to
change a default recipe, or disable it with a `neoforge:false` condition.

### Coil timing

The block data map `adv_rocketry:processing_time` assigns a duration multiplier to
coils in multiblock `K` positions. Values range from 0.001 to 1000 and multiply
together. Override `data/adv_rocketry/data_maps/block/processing_time.json`; blocks
without an entry use a multiplier of 1.

### Multiblock validation

Definitions require exactly one `c` controller, defined symbols, and no more than
16384 occupied cells. Each dimension is limited to 64. Orbital lasers require two
`O` output hatches and a `P` energy input; railguns and astrobody processors require
`I`, `O`, and `P`; satellite builders require `P`. These roles must resolve to the
corresponding port blocks. Biome source weights must match their biome list.

## Liquid generator fuels

Recipe type `adv_rocketry:liquid_fuel`, under `data/<namespace>/recipe/`.
The Fuel Generator consumes the specified fluid amount once, then generates
`fe_per_tick` for `ticks` active ticks. Burning pauses when its energy buffer is
full. JEI shows all loaded fuel recipes and their total energy.

```json
{
  "type": "adv_rocketry:liquid_fuel",
  "fuel": { "ingredient": "adv_rocketry:rocket_fuel", "amount": 1000 },
  "ticks": 1200,
  "fe_per_tick": 360
}
```

`fuel` is a NeoForge sized fluid ingredient; use `"ingredient": "#yourpack:generator_fuels"`
to match a fluid tag. Amount must be 1 to 16,000 mB, duration
1 to 1,000,000 ticks, and output 1 to 1,000,000 FE/t. Each batch produces
`ticks * fe_per_tick` FE regardless of how much fluid it consumes. Keep the
amount within the tank capacity.

Override `adv_rocketry:liquid_fuel/rocket_fuel` or `adv_rocketry:liquid_fuel/lava`
to change the shipped fuels. Add recipe files for other liquids, including modded
ones. If several recipes match a fluid, the generator uses the first recipe ID in lexical order.
Use `/reload` to apply recipe and tag changes. Fuel already burning keeps its
original duration and output. The next batch uses the updated recipe. Unsupported fluid
remains recoverable from the tank. A recipe can be disabled with a `neoforge:false`
condition as with other recipes.

## Stars

`data/<namespace>/adv_rocketry/star/`: `name`, `temperature`, `size`, map
position `x` and `z`, `black_hole`, `companions` (each with `temperature`,
`size`, `black_hole` and `separation`), and how many random planets
(`generated_planets`) and gas giants (`generated_gas_giants`) to add.

## Planets

`data/<namespace>/adv_rocketry/planet/`. Required: `name` and `star`.

- **Identity:** `parent` (makes it a moon), `dimension`, `known`, `icon`.
- **Home planet:** `home` (default `false`). When a rocket launches from an unlisted dimension, the
  flight starts at the home planet for navigation purposes. A return flight lands in that planet's
  dimension. Set `home: true` on your pack's home world, then reset the galaxy. If no planet sets
  this flag, the planet with `dimension` set to `minecraft:overworld` is home.
- **Physics:** `gas_giant`, `atmosphere`, `oxygen`, `temperature`, `gravity`,
  `gases`.
- **Orbit:** `orbital_distance`, `orbital_theta`, `orbital_phi`,
  `rotation_period`, `retrograde`.
- **Sky:** `sky_color`, `fog_color` (`#rrggbb` or an integer), `rings`,
  `ring_color`, `sky_render_override`, `color_override`, `shading`.
- **Terrain:** `terrain` (`terrestrial`, `asteroid`, `cave`, `moon`,
  `volcanic`), `sea_level`, `filler_block`, `ocean_block`, `caves`,
  `structures`, `force_rivers`, `noise_profile`, `biome_features`, `cave_biomes`,
  `river_biome`, `frozen_river_biome`, and `surface_rules`. Planets use
  native biome features and modifiers. Each plant has its own requirements for
  pressure, temperature, and the block it grows on.
  `structure_sets` lists the structure sets a planet with `structures` may generate, by id or as a
  `#` tag. Leave the list empty or omit it to allow every installed set.
  `noise_profile` accepts `auto`, `temperate`, `volcanic`, `lunar`, `fractured`,
  `cavern`, `arid`, `storm`, `glacial`, `oceanic`, `hydrocarbon`, or `ice_shell`. `auto` derives a profile from terrain, pressure, temperature,
  and an exclusively hot-dry-rock palette. `oceanic` keeps the whole seabed at least six blocks under
  `sea_level`, with ridged trenches, and lets ocean biomes cover the planet; `auto` never picks it.
  Each planet keeps its selected profile.

  On planets with rivers, water oceans, pressure above 25, and temperatures from
  250 through 450 K, riverbanks give way to marshes and swamps. With `caves`
  enabled, underground waterways and occasional sinkholes connect to these rivers.

  **River gravity.** Higher gravity cuts deeper riverbeds and narrows the transition
  to the banks. River routes stay fixed. Depth at the channel center is
  `3 + 5 * sqrt(clamp(gravity, 0.15, 4))` blocks, plus local sediment variation.

  Forest and swamp riverbanks grow reeds along the water and sedges farther inland.
  Rootwood favors wet islands and floodplains, while bluewood grows on drier slopes.

  Volcanic terrain has fissure channels and broad, roofed lava
  tubes. Channels deepen with gravity; tubes obey `caves` and use the configured
  ocean fluid below sea level. The `arid` profile forms terraced plateaus and dry
  gullies with mineral/dripstone caves. `auto` selects it for new terrestrial
  planets whose palette consists only of `adv_rocketry:hotdryrock`; mixed palettes
  keep their usual profile.

  Stormlands have long ridges and sheltered valleys. Lunar terrain has dry rilles
  and basins with raised rims. Dark lunar biomes favor basin floors when
  present in the palette. Lunar planets at pressure 25 or below have no ocean
  fluid. `storm` is selected automatically for exclusively Stormland terrestrial
  palettes with pressure above 25 and temperature at most 450 K. Mixed palettes
  retain their normal terrain; explicit profiles remain available in datapacks.

  The `fractured` profile forms three layers of islands with tapered undersides
  and broken shelves. Island thickness increases with gravity. Cavities respect `caves`, while gaps
  between islands remain part of the terrain. These planets have no ocean fluid.
  Habitat depth follows each island layer so exposed lower shelves retain surface
  biomes. Island elevations use `sea_level` clamped to 48 to 120 to fit the world height.

  The `cavern` profile forms broad chambers at three elevations, with uneven
  floors, pillars, and connecting passages. Higher gravity lowers chamber
  ceilings. Moisture varies vertically so lush, root, fungal, and dripstone
  habitats can occupy different levels. `caves: false` disables these cavities.

  `auto` selects `glacial` for exclusively Crystal Chasms terrestrial palettes
  below 250 K and above pressure 25. Explicit `glacial` profiles are also supported.
  Broad valleys cut snowy uplands, coastal shelves overhang shallow water, and
  gravity deepens crevasses. Only planets with caves enabled have subglacial passages beneath the crevasses.
  Mixed palettes retain their usual terrain profile.
  Ocean Spires form tapered, leaning outcrops anchored to natural seabeds, with
  submerged and exposed variants. Placement rejects obstacles before changing any
  blocks. Shallow water supports patchy aquatic fronds with open gaps; deeper
  water stays sparse, and exposed tips can carry salt shrubs.
  Installed biome mods and datapacks participate in automatic selection through the
  biome registry. Terralith and Biomes O' Plenty surface biomes follow the normal
  temperature rules. `minecraft:is_nether` biomes (including Incendium and BOP's
  Nether biomes) enter the scorched pool above 450 K; `minecraft:is_end` biomes
  (including Nullscape and BOP's End biomes) enter the airless pool at pressure 25
  or below. Nether, End, river and underground tags are excluded from the ordinary
  surface pool. The existing `planet_biomes/airless`, `scorched`, and `excluded`
  tags can be replaced or extended by a datapack to change these choices.
  `adv_rocketry:planet_biomes/caves` adds optional temperate underground habitats;
  its defaults include selected Terralith caves and BOP's glowing grotto, while
  retaining vanilla lush/dripstone and AR caves. Missing optional entries are ignored.
  Imported surface biomes use their registered Overworld, Nether, or End surface
  rules with bedrock placements removed. AR retains its terrain, gravity, river,
  and cave shapes; biome features use the installed mod's definitions. Custom
  surface rules injected outside the noise-settings registry remain mod-dependent.
  Ocean habitats recognize Minecraft, common `c:`, and AR `planet_biomes/ocean`,
  `deep_ocean`, and `shallow_ocean` biome tags. Ocean habitats are restricted
  to water-bearing temperate planets and submerged continental basins: at least
  3 blocks of water, with deep habitats starting at 24 blocks and shallow habitats
  ending there. Ocean-only palettes receive a declared land fallback.
  Geophilic changes the vanilla biome definitions that planets draw from. When datapacks
  override the same definition, the higher-priority pack supplies the whole definition.
  Lithostitched-registered biomes participate through the same registry and tags.
  Dimension-scoped injectors retain their original targets; AR does not retarget
  Overworld-only injections to planets or import their terrain routing.
  Nautec's 1.21.1 ocean/beach feature modifiers apply through biome tags, including
  AR ocean spires. Their original placement filters and height ranges still apply.
  Nautec 2.0.14 for 1.21.1 contributes abyssal trenches, bioluminescent groves,
  hydrothermal vents, and prismarine reefs through these ocean tags. Common
  `c:is_hot/overworld` and `c:is_cold/overworld` tags guide planet climate selection.
  Automatic selection applies when creating planets; existing saved palettes and
  explicitly supplied biome lists are retained. No third-party biome data is bundled.
- **Biomes:** `biomes`, optionally weighted, e.g.
  `[{"biome": "minecraft:plains", "weight": 9}]`. `crater_biomes` limits craters
  to listed biomes.
- **Features:** `craters`, `volcanoes`, `geodes`, each with a `*_frequency`
  multiplier (higher is rarer). `reservoirs` places sealed underground fluid pockets: each entry
  names the fluid `block` to fill it with and takes `chance` (per cell), `spacing` (cell size in chunks,
  default 10), `min_radius`/`max_radius` (default 26/32), `min_depth`/`max_depth` (default 8/10) and
  `min_top`/`max_top` (default 0/30). A pocket is a half ellipsoid under a flat roof, and any open
  block around it is sealed with `filler_block`. `excluded_features` lists placed features, by id or
  `#` tag, that the planet leaves out of its biomes, including features other mods add through biome
  modifiers. Other dimensions with the same biomes keep them.
- **Resources:** `ores`, `laser_drill_ores`, `laser_drillable`, `geode_ores`,
  `crater_ores`, `warp_artifacts`. These take an id or `#tag` with an optional
  `count`.
- **Spawns:** `spawns`, e.g.
  `{"entity": "minecraft:sheep", "weight": 100, "min": 2, "max": 4}`, with an
  optional `data` compound for the spawned mob. Each entry spawns in its mob's own category, so
  monsters follow the usual monster spawn rules. `excluded_spawns` lists entity types, by id or `#`
  tag, removed from the spawns the planet's biomes provide; its own `spawns` still apply.
  `atmosphere_immune` lists entity types, by id or `#` tag, that spawn on this planet and live there
  unharmed even if its atmosphere isn't breathable. It never covers players. To make a mob immune on
  every planet, use the `adv_rocketry:atmosphere_immune` entity type tag instead.

Planet terrain uses AR's density fields for continents, ridges, warped channels,
chambers and tunnels, alongside native carvers. Caves default to enabled.
`caves: false` disables both
underground carving and automatic cave-biome selection. Wet temperate planets
retain vanilla lush and dripstone caves alongside root, fungal and mineral caves.
Cold planets select subglacial caves; hot and airless profiles use mineral and
lava/lunar tube habitats. River biomes follow the same channel field as terrain
and stop at the cave layer. Fractured islands and enclosed caverns omit rivers.

`cave_biomes` replaces the cave biomes the profile would choose. With one or two biomes, the first
fills the caves and the last the deep caves. Longer lists assign roles by position: wet warm caves
and caves beside rivers, wet cold caves, dry caves, all other caves, then deep caves, and any further
biomes form scattered patches. A role past the end of the list uses the last biome. `river_biome` and
`frozen_river_biome` replace the default river biomes where rivers form; they do not add rivers to a
planet without them.

A planet's biomes take their surface blocks from the dimension they generate in, so biomes from
another mod's dimension keep that mod's surfaces; biomes from no dimension use the Overworld, Nether
or End surfaces by tag. `surface_rules` names the noise settings whose surface rule all of the
planet's biomes from other mods use instead, for example `"the_bumblezone:bz_noise_settings"`.
Terraforming resolves biomes at each vertical quart cell rather than flattening
an entire column into its surface biome.

Several custom worlds ship as presets. You can use them in your pack or disable them.

The seven companion biome IDs are `alien_river`, `root_caverns`,
`fungal_caverns`, `mineral_caves`, `lava_tubes`, `lunar_tubes`, and
`subglacial_caves`, all under `adv_rocketry`. They are excluded from random
surface palettes but remain available for explicit definitions. Generation is
seeded per planet and independent of replacement Overworld/Nether noise graphs.

If you omit `dimension`, the planet uses its own ID as its dimension ID. `icon` takes a name from `adv_rocketry:textures/planets/` or a full
texture path.

New definitions join an existing world at the next startup, and a planet keeps
its id even if other definitions change. The `resetPlanetsFromDefinitions`
config option rebuilds the galaxy from the current definitions while keeping
stations, satellites, missions and terrain.

### Dynamic skies

An optional `sky` object in a planet definition controls its cosmetic layers:

```json
"sky": {
  "profile": "frozen",
  "clouds": {
    "coverage": 0.4,
    "color": "#b8d9ff",
    "height": 220,
    "speed": 0.5,
    "direction": 120
  },
  "haze": 0.8,
  "sunset": 1.2,
  "stars": 1.1,
  "star_density": 1.0,
  "twinkle": 0.6,
  "distortion": 0.5,
  "galaxy": 0.65,
  "aurora": 0.6,
  "nebula": 0.15,
  "seed": 37
}
```

Every field is optional. The default `profile`, `auto`, uses pressure,
terrain, planet temperature and local biome temperature. Explicit profiles are
`clear`, `temperate`, `dense`, `frozen` and `ash`. Existing `sky_color`,
`fog_color` and `color_override` still determine the atmospheric palette.

Cloud coverage defaults to automatic (`-1`); values from `0` to `1` set its
baseline. Zero disables clouds even in rain. Weather increases nonzero coverage
and darkens the layers. Cloud color accepts `#RRGGBB` or an RGB integer; omitted
or `-1` uses the profile's tint. Height defaults to 192 (range 64 to 512); clouds
fade out over the next 96 blocks during ascent. Speed defaults to 0.35 (0 to 4),
and direction to 45 degrees (0 to 360). Seed is an integer controlling stable
variation. Heights and pressure jointly determine atmospheric visibility.

Haze, sunset and stars default to 1 (range 0 to 2). Aurora and nebula default to 0
(range 0 to 1). Auroras require atmosphere and darkness, independently of rings.
Nebula and galactic-band orientation is shared within a star system. Airless worlds have no
atmospheric clouds or auroras. All numeric settings reject non-finite values.
These settings persist with the planet and synchronize to clients; existing
saved planets retain their settings under the normal definition-loading rules.

The client `advancedVfx`, `effectDetail` and `reducedMotion` controls also apply.
Detail 0 suppresses cloud/night decoration, detail 1 uses one cloud layer, and
detail 2 adds wisps. Reduced motion freezes wind and aurora animation; normal
celestial motion and camera parallax remain. Sky override switches still apply.

Shader packs can add their own clouds, fog and sky effects. The tested
Complementary configuration disables its cloud, aurora, atmospheric/border/bloom
fog and light-shaft layers so planetary settings own those effects; terrain
lighting and shadows remain shader-driven. The optional Iris 1.8 compatibility
bridge enables only this mod's planet shader programs. Other Iris versions or
shader packs may need separate validation; unsupported bridge versions log a
warning and use the available vanilla-program fallback.

## Ore profiles

`data/<namespace>/adv_rocketry/ore_profile/` gives generated planets ores by
climate. A profile names a `pressure` (`super_high`, `high`, `normal`, `low`,
`none`), a `temperature` (`too_hot`, `hot`, `normal`, `cold`, `frigid`,
`snowball`) or both, and an `ores` list of
`{"block", "min_height", "max_height", "size", "count"}`, with optional `deepslate_block` and
`filler_block` that replace `block` where the ore lands in deepslate or in the planet's
`filler_block`. A profile that matches both pressure and temperature takes precedence over one
that matches only one of them. A planet's own `ores` list takes the same entries and overrides all
profiles.

## Asteroids

`data/<namespace>/adv_rocketry/asteroid/`: `distance`, `mass`,
`mass_variability`, `richness`, `richness_variability`, `probability`,
`time_multiplier`, a `base` item and weighted `ores`. The display name comes
from the `asteroid.<namespace>.<id>` translation key.

`required_artifacts` is an optional list of item ids or `#tags`, each with an optional `count`,
in the same shape as a planet's `warp_artifacts`. The Observatory needs all the required artifacts in its slots
to find the asteroid in a scan or program a chip for it. You can reuse the artifacts.
The slots appear when at least one asteroid requires an artifact and accept only items that an
asteroid calls for. The screen shows the stored artifacts plus one free slot. Scroll to see more
than seven slots.

## Rocket parts

Each kind of rocket part reads its stats from its own block data map, ARB's parts included.
Entries go in `data/adv_rocketry/data_maps/block/<map>.json`, and entries from several packs
merge. An entry replaces the part's whole set of stats, so repeat any field you want to keep.

**Engines: `adv_rocketry:rocket_engine`**

| Field | Required | Default | Meaning |
|---|---|---|---|
| `consumption` | yes | | Fuel points the engine burns per tick of ascent. |
| `thrust` | no | `0` | Thrust per engine, before the `thrustMultiplier` server config. Nuclear engines take their thrust from the propellant and ignore this. |
| `fuel` | no | `monopropellant` | `monopropellant`, `nuclear` or `electric`. A rocket's engines must share one fuel. |

An engine without an entry produces no thrust.

**Tanks: `adv_rocketry:rocket_tank`**

| Field | Required | Default | Meaning |
|---|---|---|---|
| `capacity` | yes | | Millibuckets per tank, before the `fuelCapacityMultiplier` server config. |
| `fuel` | no | `monopropellant` | `monopropellant`, `nuclear` or `electric`. For `electric` the capacity is in FE, and 100 FE is one fuel point. A rocket's tanks must match its engines' fuel. |

A tank without an entry holds 1000 mB of monopropellant.

**Guidance parts: `adv_rocketry:rocket_guidance`**

| Field | Required | Default | Meaning |
|---|---|---|---|
| `min_orbit` | no | no limit | The closest `orbital_distance` from the star the guidance part can target. |
| `max_orbit` | no | no limit | The furthest `orbital_distance` from the star the guidance part can target. |

A guidance part without an entry, or without either bound, can select any body around the same
star. See Guidance window below.

**Rocket builders: `adv_rocketry:rocket_builder`**

| Field | Required | Default | Meaning |
|---|---|---|---|
| `parts` | no | any part | The rocket parts this builder may assemble: a block, a `#tag` or a list. |

The map applies to Rocket Builders and Deployable Rocket Builders. A scan fails, naming the part,
when the structure contains an engine, tank, guidance part, seat or drill that is not in `parts`.
Other blocks are not checked. ARB's own builders have no entry, so they assemble any part.

```json
{
  "values": {
    "examplemod:scrap_rocket_builder": { "parts": "#examplemod:scrap_builder_parts" }
  }
}
```

ARB ships these entries:

| Part | Map | Stats |
|---|---|---|
| Rocket Motor | `rocket_engine` | thrust 10, consumption 1 |
| Advanced Rocket Motor | `rocket_engine` | thrust 50, consumption 3 |
| Nuclear Rocket Motor | `rocket_engine` | `nuclear`, consumption 1 |
| Electric Rocket Motor | `rocket_engine` | `electric`, thrust 80, consumption 3 |
| Fuel Tank | `rocket_tank` | 1000 mB |
| Nuclear Fuel Tank | `rocket_tank` | `nuclear`, 1000 mB |
| Energy Cell Tank | `rocket_tank` | `electric`, 200000 FE |
| Guidance Computer | `rocket_guidance` | no window |

This example retunes two of ARB's parts and adds an engine, a tank and two guidance parts from
another mod.

`data/adv_rocketry/data_maps/block/rocket_engine.json`:

```json
{
  "values": {
    "adv_rocketry:rocket_motor": { "fuel": "monopropellant", "thrust": 12, "consumption": 1 },
    "examplemod:scrap_rocket_motor": { "fuel": "monopropellant", "thrust": 6, "consumption": 3 }
  }
}
```

`data/adv_rocketry/data_maps/block/rocket_tank.json`:

```json
{
  "values": {
    "adv_rocketry:nuclear_fuel_tank": { "fuel": "nuclear", "capacity": 2000 },
    "examplemod:scrap_fuel_tank": { "fuel": "monopropellant", "capacity": 600 }
  }
}
```

`data/adv_rocketry/data_maps/block/rocket_guidance.json`:

```json
{
  "values": {
    "examplemod:jury_rigged_guidance": { "max_orbit": 0 },
    "examplemod:navigation_computer": { "min_orbit": 50, "max_orbit": 600 }
  }
}
```

The Rocket Motor gains thrust, and the Nuclear Fuel Tank holds twice as much. The scrap motor
gives little thrust and burns fuel three times as fast as the Rocket Motor. The scrap tank holds
600 mB of the same propellant, so both can share a rocket with ARB's monopropellant parts. The
jury-rigged guidance only selects bodies in the launch planet's moon system, since no planet
orbits at 0. The navigation computer also reaches planets that orbit their star between 50 and
600.

When data maps load, the server logs a warning for each entry whose block is not a part of that
map's kind (for example a tank in `rocket_guidance`), and for each non-nuclear engine without
thrust. A rocket keeps the stats it was assembled with. A placed tank takes a changed capacity the
next time it is filled.

**Guidance window.** A guidance part can target a body only if that body's planet orbits its star
within the window; a moon counts as its parent planet. Bodies in the launch planet's own moon
system, including the stations that orbit them, are always allowed. A launch from a station
counts the planet the station orbits as its launch planet. Earth sits at 100 by default, Rime at
525 and Tholin at 760, so `"max_orbit": 600` reaches Rime but not Tholin, from Earth or from Rime
alike: reaching a planet never extends the window. Randomly generated planets are simply inside
or outside it. A pack tiers its guidance parts by where it places its planets; moving a planet
also changes its default temperature and how large and bright its sun looks. To limit ARB's own
Guidance Computer, give `adv_rocketry:guidance_computer` an entry in a datapack.

Destination cycling skips bodies outside the window, and a launch toward one is refused. If a
rocket carries several guidance parts, the window covering all of them applies: the lowest
`min_orbit` and the highest `max_orbit`, where a part without a bound lifts that bound. The window
does not limit asteroid mining, gas missions or free flight. Launches still follow the usual rules
on top of the window: from a planet's surface a rocket only reaches its own moon system and the
stations that orbit its planet, and other planets need a launch from a station.

**Travel within a star system.** Set the `travelWithinStarSystem` server config to `true` to let
rockets fly directly to any planet or station around the same star, from a planet's surface or
from a station. The guidance window is then the only limit, and a station counts as the planet it
orbits. A trip pays the same trans-body burn as a launch from a station to that planet. A station
that is docked to another station or in warp transit can't be targeted, and other star systems
still need a warp.

The launch fuel check covers the whole climb: orbit height plus any trans-body burn, so a rocket
that could not finish its burn is refused before it lifts off.

Station warps can reach any planet, including planets around the station's own star. Set the
`warpWithinStarSystem` server config to `false` to limit warps to other star systems, so that
travel within a system is by rocket and guidance windows apply to all of it.

**Parts from other mods.** A mod adds a part by registering a block of the class
`advRocketry.rocket.RocketPartBlock`, constructed with its kind, for example
`new RocketPartBlock(RocketPartBlock.Kind.TANK, properties)`. Rocket assembly recognises the kinds
`ENGINE`, `TANK`, `GUIDANCE`, `SEAT` and `DRILL`. ARB gives tank, guidance and builder parts its
`adv_rocketry:rocket_component` block entity, including their fluid, item and energy handlers, so
the mod registers no block entity of its own. The block has the block-state properties `facing`
and `tankstates`, which its blockstate file must cover. Engines are placed facing down, and
sneak-using an engine rotates it. JEI lists every registered part under the propellants that fit
it.

## Space suits

Any armor can work as a space suit by declaring its abilities in three item data maps. ARB's own suit
uses the same maps. Each piece covers `vacuum`, and modules in the chestplate add what their own
`hazard_protection` entry lists, for the whole suit. `vacuum` and `low_oxygen` are the exception: a
module cannot add them, so the pieces must cover them themselves. To make the suit cover everything, give `adv_rocketry:space_chestplate`
all the hazards. Airtight armor covers `vacuum` and `low_oxygen`.

Items in the tag `adv_rocketry:suit_modules/protection` fit in the chestplate, and items in
`adv_rocketry:suit_modules/display` fit in the helmet and add their `helmet_display` entry.

- **`adv_rocketry:hazard_protection`** lists the `hazards` a piece covers: `low_oxygen`, `vacuum`,
  `hot` (above 450 K), `superheated` (900 K and up), `cold` (250 K and below), `extreme_cold` (150 K and
  below), `high_pressure` (above 200) and `super_high_pressure` (above 800). `vacuum` also covers
  `low_oxygen`, `superheated` covers `hot`, `extreme_cold` covers `cold`, and `super_high_pressure` covers
  `high_pressure`. Cold only affects players, and only on worlds with an atmosphere above 25. Items in
  `minecraft:freeze_immune_wearables` also stop `cold`, but not `extreme_cold`. Helmet and chestplate must both cover `low_oxygen`; all
  four pieces must cover any other hazard. Only the hazards a set leaves uncovered affect the wearer.
- **`adv_rocketry:air_supply`** gives a chestplate a `capacity` of air, and an optional `refill`: how much
  it regains each second in breathable air. Air is used in a vacuum, in thin air and without oxygen. The
  oxygen charger fills it. An airtight chestplate uses the larger of this capacity and its own.
- **`adv_rocketry:helmet_display`** lists the `displays` a helmet turns on: `atmosphere`, the readout and
  leak markers, and `beacons`, the beacon markers.

For example, `data/adv_rocketry/data_maps/item/air_supply.json`:

```json
{ "values": { "examplemod:pressure_chestplate": { "capacity": 4000, "refill": 20 } } }
```

**Armor whose abilities depend on the stack.** A mod registers an item capability from
`advRocketry.api.SuitCapabilities` in `RegisterCapabilitiesEvent`: `HAZARD_PROTECTION`, `AIR_SUPPLY` or
`HELMET_DISPLAY`. It is asked on both the client and the server, so it must only read data the stack
syncs. Returning null uses the data map instead.

## Multiblocks

`data/<namespace>/adv_rocketry/multiblock/`. Each definition names its
`controller` block and lists `layers` from top to bottom. A layer is a list of
rows, starting at the controller's front and going back. Rows read left to right
as seen from the front.

- `c` marks the controller and a space is ignored.
- Every other character is defined in `keys`, with `any` (block ids, `#tags` or
  lists) and `air` (true if air is allowed).
- `rotates` (default true) turns the layout with the controller's facing.
- `order` sets the position in the projector list.

Machines find some parts by key, so a replacement layout should keep the
shipped letters for ports, motors, coils, lenses and panels.

### Machines from other mods

A mod adds a machine by registering a block of the class `advRocketry.processing.ProcessingBlock`, and an
item for it. The block's id is also the id of the machine and of its layout:

```java
BLOCKS.registerBlock("star_forge", properties -> new ProcessingBlock(STAR_FORGE_SOUND, false, properties));
```

The first argument is the sound the machine loops while running, or null for none. The second hides the
parts of the formed machine, for machines with their own renderer. ARB supplies the block entity, the
menu, the projector entry and the JEI category. The blockstate file must cover the properties `facing`
and `state`, which is true while the machine is formed.

`data/examplemod/adv_rocketry/multiblock/star_forge.json`:

```json
{
  "controller": "examplemod:star_forge",
  "keys": {
    "I": { "any": ["adv_rocketry:block_item_input_block"] },
    "L": { "any": ["adv_rocketry:block_fluid_input_block"] },
    "O": { "any": ["adv_rocketry:block_item_output_block"] },
    "P": { "any": ["adv_rocketry:block_energy_input_block"] },
    "S": { "any": ["adv_rocketry:block_structure_block"] }
  },
  "layers": [
    ["IcO", "LSP"]
  ]
}
```

The keys `K` and `M` change the recipe time: coils in `K` and motors in `M` multiply it, as in ARB's own
machines. Use other letters for coils and motors that are only decoration.

`data/examplemod/recipe/star_forge/nether_star.json`:

```json
{
  "type": "adv_rocketry:processing",
  "machine": "examplemod:star_forge",
  "ticks": 200,
  "energy": 100,
  "inputs": [{ "ingredient": "minecraft:diamond", "count": 2 }],
  "fluid_inputs": [{ "ingredient": "minecraft:water", "amount": 500 }],
  "outputs": [{ "id": "minecraft:nether_star" }]
}
```

**Custom model.** Pass true to hide the parts, and register a block entity renderer in
`advRocketry.api.RegisterMachineRenderersEvent` on the client. It draws only while the machine is formed.
Only ARB's own casing, hatches and other machine parts can be hidden.
Override `getRenderBoundingBox` if the model reaches outside the controller block, or it disappears when
the controller is out of view.

```java
event.register(STAR_FORGE.get(), StarForgeRenderer::new);
```

## Tags

| Tag | Type | Purpose |
|---|---|---|
| `adv_rocketry:planet_biomes/excluded`, `high_pressure`, `single`, `airless`, `scorched`, `caves` | biome | Automatic planet biome selection |
| `adv_rocketry:rocket_blacklist` | block | Cannot be part of a rocket |
| `adv_rocketry:sealable`, `adv_rocketry:unsealable` | block | Always or never airtight |
| `adv_rocketry:torches` | block | Torches that go out in vacuum |
| `adv_rocketry:atmosphere_immune` | entity type | Unaffected by atmosphere |
| `adv_rocketry:harvestable_gases` | fluid | Collectable from every gas giant |
| `adv_rocketry:laser_drill_ores` | item | Orbital laser ore pool |
| `adv_rocketry:geode_ores` | block | Geode ore pool |
| `adv_rocketry:motors`, `coils`, `machine_ports` | block | Parts the multiblocks accept |
| `adv_rocketry:machine_slabs` | block | Slabs accepted by the etcher, processor, railgun and elevator |

## Data maps

Under `data/<namespace>/data_maps/<registry>/`:

| Data map | Registry | Fields |
|---|---|---|
| `adv_rocketry:black_hole_fuel` | item | `burn_time` in ticks |
| `adv_rocketry:rocket_propellant` | fluid | Fuel points per mB for `monopropellant` or `nuclear`, plus optional `nuclear_thrust` per motor |
| `adv_rocketry:gas_giant_gas` | fluid | `min_gravity`, `max_gravity`, `chance` |
| `adv_rocketry:satellite_module` | item | `power_generation`, `energy_storage`, `data_storage` |
| `adv_rocketry:rocket_engine` | block | `consumption`, `thrust`, `fuel`; see [Rocket parts](#rocket-parts) |
| `adv_rocketry:rocket_tank` | block | `capacity`, `fuel`; see [Rocket parts](#rocket-parts) |
| `adv_rocketry:rocket_guidance` | block | `min_orbit`, `max_orbit`; see [Rocket parts](#rocket-parts) |
| `adv_rocketry:rocket_builder` | block | `parts`; see [Rocket parts](#rocket-parts) |
| `adv_rocketry:hazard_protection` | item | `hazards`; see [Space suits](#space-suits) |
| `adv_rocketry:air_supply` | item | `capacity`, `refill`; see [Space suits](#space-suits) |
| `adv_rocketry:helmet_display` | item | `displays`; see [Space suits](#space-suits) |

### Nuclear rocket propellants

Place `data/adv_rocketry/data_maps/fluid/rocket_propellant.json` in a datapack with higher priority than the mod defaults. This example replaces the defaults, keeps ordinary Rocket Fuel, and gives nuclear rockets two alternatives to hydrogen.

```json
{
  "replace": true,
  "values": {
    "#c:rocket_fuel": { "monopropellant": 2.0 },
    "adv_rocketry:liquid_methane": { "nuclear": 1.0, "nuclear_thrust": 50 },
    "minecraft:water": { "nuclear": 0.5, "nuclear_thrust": 20 }
  }
}
```

`nuclear` is a positive number of fuel points per mB. `nuclear_thrust` is a positive integer giving thrust per Nuclear Rocket Motor and defaults to 35. Nuclear Cores cap the combined motor thrust before the server's rocket thrust multiplier applies. Omit `replace` to add fuels alongside existing entries.

## Client effect resource packs

Visual profiles belong in resource packs at `assets/adv_rocketry/effects/<effect>.json`.
They reload with client resources and do not change server gameplay. Supported IDs are
`hologram`, `rocket`, `laser`, `railgun`, `blackhole`, `terraformer`, `gravity`, `etcher`,
`planet`, `celestial`, `elevator`, `materials`, `diagnostics`, `hud`, `transport`, `audio`, and `solar_array`.

| Field | Default | Bounds |
|---|---|---|
| `enabled` | `true` | Boolean |
| `color` | `7401434` (cyan RGB) | Integer, 0 to 16777215 |
| `opacity` | `0.65` | 0 to 1 |
| `speed` | `1.0` | 0 to 4 |
| `segments` | `32` | 8 to 64 |

Color, opacity and speed control the visual effects. For audio, use `enabled`.
The solar array pulses its green output indicators and sends a cyan sweep along the
connecting bar while generating power. Its profile color controls the bar; reduced
motion freezes both animations, and disabling advanced VFX removes the overlays.
Client configuration offers `advancedVFX`, `reducedMotion`, `singularityDistortion`, and
`effectDetail` (0 = low, 1 = medium, 2 = high). Low detail disables procedural clouds;
scene distortion requires high detail. Shared effect geometry allows up to 64, 128, or 256
draw reservations per frame and caps ring segments at 16, 32, or 64 respectively.
Reduced motion freezes procedural movement and suppresses exhaust particles and lens distortion.
The singularity lens handles at most four nearby sources and uses scene depth to retain foreground
occlusion. With Iris installed, it retains the geometry effect and skips scene distortion.
`distantTerrainDetail` sets the ground drawn beyond the loaded chunks during rocket flights:
`FULL`, `REDUCED` (a quarter of the shapes) or `OFF`.
`devThrusters` shows starry jetpack flames on the mod's developers. Developers who turn it off hide their own from everyone.
Hold Shift with a holographic projector to separate the construction preview into layers;
Shift-scroll still selects a layer.

### Starfields and galactic light

`star_density` defaults to 1 (range 0 to 4). At that density, the sky contains 10,000 stars at low detail,
24,000 at medium and 48,000 at high. Stars cluster along the galactic plane. `stars` controls visibility independently of density.
`twinkle` defaults to 0.6 and `distortion` to 0.5 (both range 0 to 1).
Distortion and chromatic scintillation fade with atmosphere; reduced motion
freezes both effects. Twinkle remains subtle in vacuum.

`galaxy` defaults to 0.65 (range 0 to 2) and controls the dusty galactic band;
`nebula` adds diffuse blue/violet clouds. Detail 0 or disabled advanced VFX
omits these diffuse layers while retaining the starfield.

Defined non-black-hole systems appear along their relative map X/Z directions,
with color set by stellar temperature. Size and distance determine how bright
they look. Systems at the observer's map position are hidden. The band core points toward the
map's system centroid. The shared plane is tilted for presentation. Dust lanes,
arm-like clouds and background stars are procedural decoration: the map does
not define a three-dimensional physical galaxy. Cached geometry rebuilds when
the system catalog, observer, density or detail changes, and on resource reload.
