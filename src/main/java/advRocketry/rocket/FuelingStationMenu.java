// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.util.ModMenu;
import advRocketry.util.SplitIntData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class FuelingStationMenu extends ModMenu {
    private final FuelingStationBlockEntity entity;
    private final SplitIntData data;

    public FuelingStationMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(
                id,
                inventory,
                new FuelingStationBlockEntity(
                        buffer.readBlockPos(),
                        RocketRegistry.FUELING_STATION.get().defaultBlockState()));
    }

    public FuelingStationMenu(int id, Inventory inventory, FuelingStationBlockEntity entity) {
        super(RocketRegistry.FUELING_MENU.get(), id);
        this.entity = entity;
        if (entity.getLevel() == null) entity.setLevel(inventory.player.level());
        data = entity.getLevel().isClientSide()
                ? SplitIntData.client(3)
                : SplitIntData.server(3, index -> switch (index) {
                    case 0 -> entity.tank.getFluidAmount();
                    case 1 -> entity.energy.getEnergyStored();
                    default -> entity.outputMode();
                });
        addDataSlots(data);
        for (int slot = 0; slot < 2; slot++)
            addSlot(new SlotItemHandler(entity.inventory, slot, 117 + slot * 28, 35) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return getSlotIndex() == 0 && entity.acceptsContainer(stack);
                }
            });
        addPlayerInventory(inventory, 8, 101);
    }

    public int fluidAmount() {
        return data.value(0);
    }

    public int energy() {
        return data.value(1);
    }

    public int outputMode() {
        return data.value(2);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != 0 || !stillValid(player)) return false;
        entity.cycleOutputMode();
        broadcastChanges();
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return !entity.isRemoved() && player.distanceToSqr(entity.getBlockPos().getCenter()) <= 64;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return index < 2 ? quickMove(player, index, 2) : quickMove(player, index, 0, 1, 2, slots.size());
    }
}
