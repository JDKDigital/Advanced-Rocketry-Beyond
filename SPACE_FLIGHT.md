# Seamless space flight

With these settings, a rocket with a crew flies to its destination through space instead of being moved there at once. They are in development and off by default. Uncrewed rockets, mining and gas missions always use the old travel.

Server owners can change them under `[rockets]` in `config/adv_rocketry-server.toml`. A copy of that file in the world's `serverconfig` folder overrides it for that world.

| Setting | Default | What it does |
| --- | --- | --- |
| `seamlessCrewedLaunches` | `false` | The main switch. The settings below, except `experimentalSpaceFlight`, need it. |
| `experimentalSpaceFlight` | `false` | A pilot with an empty Guidance Computer flies by hand. Without the main switch this is the older, simpler space flight. |
| `guidedSeamlessFlights` | `false` | An autopilot flies programmed trips between planets and moons. |
| `stationSeamlessFlights` | `false` | An autopilot flies programmed trips to and from stations. |
| `reentryHazards` | `false` | A pilot who flies into air too fast by hand burns the crew. It never kills and does not harm the ship or its cargo. |
| `maxSeamlessFlights` | `64` | How many crewed ships can be in space at once, counting ships whose crew is offline. |

Travel rules, guidance range and fuel use stay the same.

Players can set `distantTerrainDetail` in their client config if the planet below costs too many frames.

## Before you turn it on

Make a backup of the world. No rocket has to be rebuilt.

## Turning it off again

Ships already in space finish their trip after a restart, by autopilot or by hand. New launches use the old travel. Nothing in the world has to be reset.

If you want to go back to an older version of the mod, land every ship first. Older versions do not know about ships on a seamless flight.

## Commands for operators

- `/advancedrocketry flight status` shows the settings, how many ships are in flight and the state of every loaded rocket. Add a rocket's ID to see only that one.
- `/advancedrocketry flight repair` lists rockets that may need help. A listed rocket can still be in use, so add its ID to see what would be done. Nothing changes until you add `confirm`.

Leaving a ship while it takes off or lands takes two presses of Sneak, and a chat message says where the ship is going. Nobody can leave a ship in space. A ship waits in space while its whole crew is offline, and they get their seats back when they return. If they come back somewhere else, for example after dying, the empty ship flies home and lands near its launch pad.
