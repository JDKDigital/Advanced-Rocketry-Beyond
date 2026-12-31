// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.orbit.StationAssembly;
import advRocketry.orbit.StationRecovery;
import advRocketry.space.GalaxyData;
import advRocketry.util.ModMenu;
import advRocketry.util.SplitIntData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class RocketMenu extends ModMenu {
    public final RocketBlockEntity entity;
    private final SplitIntData data;
    private final int machineSlots;
    private final int[] selectedStation;

    public RocketMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, readOpening(buffer), SplitIntData.client(9), new int[1]);
    }

    private static RocketBlockEntity readOpening(RegistryFriendlyByteBuf buffer) {
        return new RocketBlockEntity(buffer.readBlockPos(), Block.stateById(buffer.readVarInt()));
    }

    public static void writeOpeningData(RegistryFriendlyByteBuf buffer, RocketBlockEntity entity) {
        buffer.writeBlockPos(entity.getBlockPos());
        buffer.writeVarInt(Block.getId(entity.getBlockState()));
    }

    public RocketMenu(int id, Inventory inventory, RocketBlockEntity entity) {
        this(id, inventory, entity, new int[] {firstStation(inventory.player, entity)});
    }

    private RocketMenu(int id, Inventory inventory, RocketBlockEntity entity, int[] selectedStation) {
        this(
                id,
                inventory,
                entity,
                SplitIntData.server(9, index -> switch (index) {
                    case 0 -> entity.destination;
                    case 1 -> entity.mass;
                    case 2 -> entity.thrust;
                    case 3 -> entity.fuel;
                    case 4 -> entity.energy.getEnergyStored() / 100;
                    case 5 -> entity.buildRemaining;
                    case 6 -> entity.buildTotal;
                    case 8 -> entity.electric ? 1 : 0;
                    default -> selectedStation[0];
                }),
                selectedStation);
    }

    private static int firstStation(Player player, RocketBlockEntity entity) {
        return entity.kind() == RocketPartBlock.Kind.STATION_BUILDER && player instanceof ServerPlayer serverPlayer
                ? nextStation(serverPlayer, 0)
                : 0;
    }

    private static int nextStation(ServerPlayer player, int current) {
        return (int) StationRecovery.next(GalaxyData.get(player.level().getServer()), player.getUUID(), current);
    }

    private RocketMenu(
            int id, Inventory inventory, RocketBlockEntity entity, SplitIntData data, int[] selectedStation) {
        super(RocketRegistry.MENU.get(), id);
        this.entity = entity;
        this.data = data;
        this.selectedStation = selectedStation;
        boolean stationBuilder = entity.kind() == RocketPartBlock.Kind.STATION_BUILDER;
        boolean guidance = entity.kind() == RocketPartBlock.Kind.GUIDANCE;
        if (stationBuilder || guidance) {
            if (stationBuilder) {
                addSlot(new SlotItemHandler(entity.stationInventory, 0, 14, 57));
                addSlot(new SlotItemHandler(entity.stationInventory, 1, 62, 57));
                addSlot(new SlotItemHandler(entity.stationInventory, 2, 126, 57));
                addSlot(new SlotItemHandler(entity.stationInventory, 3, 174, 57));
            } else addSlot(new SlotItemHandler(entity.guidanceInventory, 0, 13, 29));
            addPlayerInventory(inventory, 37, stationBuilder ? 142 : 90);
        }
        machineSlots = stationBuilder ? 4 : guidance ? 1 : 0;
        addDataSlots(data);
    }

    public int value(int index) {
        return data.value(index);
    }

    @Override
    public boolean stillValid(Player player) {
        return entity != null
                && !entity.isRemoved()
                && player.distanceToSqr(entity.getBlockPos().getCenter()) <= 64;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (machineSlots == 0 || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        if (index < machineSlots) return quickMove(player, index, machineSlots);
        ItemStack stack = slots.get(index).getItem();
        var handler =
                entity.kind() == RocketPartBlock.Kind.GUIDANCE ? entity.guidanceInventory : entity.stationInventory;
        for (int target = 0; target < (machineSlots == 4 ? 2 : 1); target++)
            if (handler.isItemValid(target, stack)) {
                ItemStack moved = quickMove(player, index, target, target + 1, machineSlots, slots.size());
                if (!moved.isEmpty()) return moved;
            }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!stillValid(player) || player.level().isClientSide()) return false;
        if (button == 3 && entity.kind() == RocketPartBlock.Kind.GUIDANCE) {
            if (getSlot(0).hasItem()) return false;
            entity.cycleDestination();
            return true;
        }
        if (button == 4
                && entity.kind() == RocketPartBlock.Kind.STATION_BUILDER
                && player instanceof ServerPlayer serverPlayer) {
            if (!entity.allowScan(serverPlayer)) return false;
            StationAssembly.pack(entity, serverPlayer);
            return true;
        }
        if ((button == 5 || button == 6)
                && entity.kind() == RocketPartBlock.Kind.STATION_BUILDER
                && player instanceof ServerPlayer serverPlayer) {
            if (button == 6) return StationRecovery.recover(entity, serverPlayer, selectedStation[0]);
            selectedStation[0] = nextStation(serverPlayer, selectedStation[0]);
            return true;
        }
        if (entity.kind() != RocketPartBlock.Kind.BUILDER && entity.kind() != RocketPartBlock.Kind.DEPLOYABLE_BUILDER)
            return false;
        if (button == 0 || button == 1) {
            if (!(player instanceof ServerPlayer serverPlayer) || !entity.allowScan(serverPlayer)) return false;
            if (entity.kind() == RocketPartBlock.Kind.DEPLOYABLE_BUILDER) {
                if (button == 0) DeployableAssembly.scan(entity);
                else entity.beginAssembly(serverPlayer);
            } else if (button == 0) RocketAssembly.scan(entity);
            else entity.beginAssembly(serverPlayer);
            return true;
        }
        if (button == 2) {
            RocketAssembly.launch(entity);
            return true;
        }
        return false;
    }
}
