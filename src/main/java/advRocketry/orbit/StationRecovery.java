package advRocketry.orbit;

import advRocketry.ModComponents;
import advRocketry.rocket.RocketBlockEntity;
import advRocketry.space.GalaxyData;
import advRocketry.util.Texts;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class StationRecovery {
    public static final int ENERGY = 1000;

    private StationRecovery() {}

    public static void claim(GalaxyData galaxy, long id, UUID player) {
        Station station = galaxy.stations.get(id);
        if (station != null && station.owner == null)
            StationLogic.update(galaxy, station, record -> record.owner = player);
    }

    public static boolean recoverable(Station station, UUID player) {
        return station != null && station.free() && (station.owner == null || station.owner.equals(player));
    }

    public static long next(GalaxyData galaxy, UUID player, long current) {
        long first = 0;
        long next = 0;
        for (var entry : galaxy.stations.entrySet()) {
            long id = entry.getKey();
            if (!recoverable(entry.getValue(), player)) continue;
            if (first == 0 || id < first) first = id;
            if (id > current && (next == 0 || id < next)) next = id;
        }
        return next == 0 ? first : next;
    }

    public static ItemStack chip(long id) {
        ItemStack chip = new ItemStack(OrbitalRegistry.STATION_CHIP.get());
        chip.set(ModComponents.STATION_LINK, new StationLink(id));
        return chip;
    }

    public static boolean recover(RocketBlockEntity builder, ServerPlayer player, long id) {
        if (!(builder.getLevel() instanceof ServerLevel level)) return false;
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        ItemStack blank = builder.stationInventory.getStackInSlot(1);
        Component error = null;
        if (!recoverable(galaxy.stations.get(id), player.getUUID()))
            error = Component.translatable("message.adv_rocketry.station_recovery.not_available");
        else if (!blank.is(OrbitalRegistry.STATION_CHIP.get())
                || blank.has(ModComponents.STATION_LINK)
                || !builder.stationInventory.getStackInSlot(3).isEmpty())
            error = Component.translatable("message.adv_rocketry.station_recovery.supply_blank_chip");
        else if (builder.energy.consume(ENERGY, true) < ENERGY)
            error = Component.translatable("message.adv_rocketry.station_recovery.requires_1_000_fe");
        if (error != null) {
            builder.status = error;
            player.sendSystemMessage(error);
        } else {
            claim(galaxy, id, player.getUUID());
            builder.energy.consume(ENERGY, false);
            ItemStack chip = builder.stationInventory.extractItem(1, 1, false);
            chip.set(ModComponents.STATION_LINK, new StationLink(id));
            builder.stationInventory.setStackInSlot(3, chip);
            builder.status = Texts.translate("message.adv_rocketry.station_chip.linked", id);
        }
        builder.setChanged();
        level.sendBlockUpdated(builder.getBlockPos(), builder.getBlockState(), builder.getBlockState(), 3);
        return error == null;
    }
}
