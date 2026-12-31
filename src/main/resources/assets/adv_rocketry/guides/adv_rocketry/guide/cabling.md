---
navigation:
  title: Cables, pipes, and conduits
  icon: adv_rocketry:energy_cable
  position: 25
  parent: automation.md
item_ids:
  - adv_rocketry:energy_cable
  - adv_rocketry:fluid_pipe
  - adv_rocketry:item_conduit
---

# Cables, pipes, and conduits

Right-click a cable to configure its six sides. The list on the left names the block each side touches. The button beside it changes what that side does. **Extract** takes from the block, **Insert** puts into it, and **Off** disconnects the side, even from another cable. New sides start on Insert. Set the one touching your source to Extract.

The line at the top says whether the network is moving anything and, if not, what to fix. An Extract button in yellow means that side has nothing to take from.

| Network | Rate |
| --- | --- |
| Energy | 5,000 FE/t per machine input and output connection |
| Fluid | 4,000 mB/t per connected network |
| Items | 16 items per second per connected network |

Two energy inputs and two outputs can sustain **10,000 FE/t**. Each output connection tops out at 5,000 FE/t, and a connected machine may accept less. The network checks up to 256 slots or tanks per source attempt and 2,048 per network tick. If it hasn't found a match yet, it resumes where it stopped on the next pass.

**Share: Evenly** sends successive items to different destinations that can accept them. **Fill first** fills one destination before moving on. The **Shared filter** slot applies to every side of this conduit whose own filter is off. Click it with an item to match its type and components. You keep the item. Click it with an empty cursor to clear it.

**Pull** under **All sides** sets whether this conduit takes things always, only with a redstone signal, or only without one.

## Side filters and routing

Click a side in the list to see its settings on the right. The menu opens on the side touching a machine, Extract sides first. Each side has nine filter slots. Click with an item or filled container, or drag an item or fluid from JEI. You keep what you used. Click a slot with an empty cursor to clear it.

With **Filter: Off**, the shared filter decides what passes. With **Filter: On**, **Only these** passes matching entries and blocks everything when empty. **All but these** blocks matching entries. **Exact** checks the type and its components. **By type** checks only the item or fluid type. To filter by tag, type one such as `c:ingots/iron` and press **Add tag**. It goes in the first empty slot. Type `3=c:ingots/iron` to choose slot 3. Hover over a paper entry to read its tag.

Higher **Priority** destinations receive items first. Anything left over goes to lower priorities. Within a priority group, **Send** on the Extract side picks the order: in order, nearest, furthest, random, or rotate. Distance counts pipe hops. Rotate picks a new preferred destination each operation. **Share: Evenly** distributes individual items and needs **Send: In order**.

On an Extract side, **Pull** controls when a redstone signal allows extraction, and **Max** cycles from one unit per extraction through larger amounts up to no limit. On an Insert side, **Push** controls when a signal allows insertion. **Color** cycles between none and 16 dye colors. Two pipes join only when their colors match, so an uncolored pipe can't bridge colors. Click a pipe with a dye to set its color or use a tagged wrench to toggle the side between disconnected and Insert.

## Retry delays, sensors, and overflow

Set **Retry** to **Slower** if empty sources are wasting scans. It's on **Steady** by default. Each side waits exponentially longer after a failed attempt, up to 80 ticks for items, 20 for fluids, or 4 for energy. Moving anything resets the delay. If you change the configuration or what a connected machine can supply or accept, the source can try again right away. If you just add items to a connected inventory, the source may wait until the next retry. Item pipes normally check once a second.

With **Redstone pulse when moving** on, a successful transfer at this endpoint sends a redstone signal at strength 15 to adjacent blocks for 20 ticks. Keep the signal off the endpoint's own Pull/Push wiring unless you want it to control the next transfer.

Leave **Extra** on **Keep** (the default) to keep undelivered items or fluids. With **Destroy**, an Insert side deletes matching overflow after trying every eligible receiver. The face's filter and its **Push** setting still apply. Jade shows the same reason line as the menu, along with the side you are looking at, its color, and its filter.

## Storage and crafting

Open **Storage** on an Item Conduit to browse inventories on eligible Extract faces, 36 entries per page. Search by name or `@mod`. Left-click to withdraw up to a stack or right-click for one. The list refreshes while it's open and checks stock again when you click. It displays counts up to 99 and lists up to 4,096 distinct stacks. A large inventory can take several ticks to scan.

**Deposit held** sends the stack on your cursor through eligible Insert faces. Both ends still check their filters and redstone signal settings. Each open terminal can check 256 inventories per tick for manual transfers, independently of automatic transfers. You keep anything that won't fit, even with voiding enabled.

Place withdrawn ingredients in the crafting grid and take the result with a normal click. Shift-clicking the result is disabled. **Refill grid** pulls more of the exact ingredients you placed, up to a stack per occupied cell. Crafting uses only ingredients you've collected and handles containers like ordinary crafting. Close the terminal to stop scanning and return the grid's contents to your inventory. Anything that doesn't fit drops beside you.

## Fluid locks and buffers

To lock the connected, loaded pipe network to one fluid, sneak and right-click a fluid pipe with a **filled bucket**. You keep the bucket. Any fluid already in the pipes stays there.

With an **empty bucket**, the same action discards all the fluid buffered in the loaded network. Fluid in connected machines stays in their tanks, and the network keeps its lock. To remove the lock, select **Clear fluid lock** in the menu.

If two branches have incompatible locks or fluids in their buffers, the joined network stops transferring. Check both branches before reconnecting them.

Traveling bands show when a transfer succeeds. Undelivered items and fluids stay buffered. A route pauses in unloaded chunks and resumes when they load. Pipes won't load chunks themselves. Split networks larger than **4,096 sections**.

Use a [pipe-sealer frame](habitats.md) where cables cross a pressurized wall.

## Crafting

### Energy Cable

<RecipeFor id="adv_rocketry:energy_cable" fallbackText="No crafting recipe is enabled for this item on this server." />

### Fluid Pipe

<RecipeFor id="adv_rocketry:fluid_pipe" fallbackText="No crafting recipe is enabled for this item on this server." />

### Item Conduit

<RecipeFor id="adv_rocketry:item_conduit" fallbackText="No crafting recipe is enabled for this item on this server." />


[Back to Power and automation](automation.md)
