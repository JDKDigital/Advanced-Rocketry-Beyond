---
navigation:
  title: Troubleshooting
  icon: adv_rocketry:item_holoprojector
  position: 61
  parent: worlds.md
---

# Troubleshooting

## A machine does not form

Compare the frame with the projector one layer at a time. Check which way the controller faces, where the specialized casings and air gaps go, and whether each port is an input or an output. If the projector offers several parts for one position, use one of the parts it lists.

## A formed machine stays idle

Check that the machine has power, the items and fluid amounts the recipe calls for, and any reusable tools. Leave room for all the outputs, including items that only have a chance to appear. If the server has reloaded its recipes, reopen the recipe page.

## A cable transfers nothing

Set the face touching the source to Extract. Check whether that face needs a redstone signal or only runs while the signal is off. Check the filters, fluid locks, and space at the destination. A disabled face or an unloaded section will interrupt the route. Each energy output can transfer up to 5,000 FE/t.

## A rocket will not launch

Read the rocket's status. Compare thrust with mass and check the tanks, propellant, destination, and fuel requirement. Finish assembly before trying to launch. Mining and gas missions each need an uncrewed rocket built for that job.

## A room has no breathable air

Keep your suit on while you check the vent's oxygen, FE, and room-size limit. Look for an open door, a gap, or an incomplete pipe-sealer frame with the Seal Detector and the Atmosphere Analyzer.

## A station or satellite service fails

Check the station or satellite ID, the planetary system, available power, and orbit. A space elevator needs the correct station altitude and orientation. If you're trying to warp, unlink the elevator to release the anchor.

## You lost a Station Id Chip

Recover it with a blank chip in a Station Builder. See [replace a lost chip](station_building.md). Server operators can use `/advancedrocketry station list` and `/advancedrocketry station chip <number> [player]`.

## Recipes differ from defaults

Reopen the recipe panel to see what your server accepts. Data packs can change recipes, costs, world generation, and atmosphere settings. If a recipe or resource still doesn't match the guide, check with your server operator.

[Back to Planets and equipment](worlds.md)
