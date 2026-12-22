---
navigation:
  title: Deploy and expand a station
  icon: adv_rocketry:station_builder
  position: 39
  parent: stations.md
item_ids:
  - adv_rocketry:station_builder
  - adv_rocketry:space_station
  - adv_rocketry:docking_port
---

# Deploy and expand a station

Build your station module on launch pads inside the Station Builder's scan area. Pack the module, load it into a rocket's Satellite Hatch, and launch the rocket to deploy it.

By default the launch pad can be up to **16 by 16** blocks. Server owners can raise this to **64 by 64** with the `stationPadSize` setting. You can keep building outward once the station is in space.

Keep the programmed Station Id Chip so you can return to the module after it's deployed. Set up landing pads, power, and a sealed habitat there.

## Replace a lost chip

Put a blank Station Id Chip and at least **1,000 FE** in any Station Builder. Pick your station with the station button, then press **Recover chip**. This works from any planet and doesn't need a launch pad.

You can recover chips for stations you own. You own a station if you packed it. A station from before owners were recorded belongs to the first player who carries its chip, flies to it with its chip or recovers a chip for it.

If you're already on the station, use a blank chip on one of its Landing Pads to link it. Saved return locations aren't restored, so add those again.

To make a spare, copy the programmed chip in a [Satellite Builder](satellite_builder.md).

## Add modules

Give the new module's Docking Port the same label as the port on the station, and leave room for the incoming module. Horizontal ports rotate into alignment on deployment. If you're docking vertically, build the ports facing one another.

By default you can build within **1,024 blocks** of the station center. Dock incoming modules within your server's boundary. See [station controls](station_controls.md) and [warp](warp_travel.md) to move the station.

## Crafting

### Station Builder

<RecipeFor id="adv_rocketry:station_builder" fallbackText="No crafting recipe is enabled for this item on this server." />

### Docking Port

<RecipeFor id="adv_rocketry:docking_port" fallbackText="No crafting recipe is enabled for this item on this server." />


[Back to Space stations](stations.md)
