// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.space;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.life.SealedRooms;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;

/** Original breathable-bed and optional planet-respawn policy. */
public final class PlanetRespawn {
    private PlanetRespawn() {}

    static boolean allowed(ServerLevel level, Planet planet, BlockPos position) {
        return AdvancedRocketryConfig.allowPlanetRespawn() && safeAtmosphere(level, planet, position);
    }

    private static boolean safeAtmosphere(ServerLevel level, Planet planet, BlockPos position) {
        return AdvancedRocketryConfig.forcePlanetRespawn()
                || planet.breathable()
                || SealedRooms.breathable(level, position);
    }

    public static void sleep(CanPlayerSleepEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Planet planet =
                GalaxyData.get(level.getServer()).byDimension(level.dimension().identifier());
        if (planet == null || planet.id == GalaxyData.EARTH_ID) return;
        if (!safeAtmosphere(level, planet, event.getPos()))
            event.setProblem(new BedSleepingProblem(Component.translatable("block.minecraft.bed.no_sleep")));
    }

    public static void setSpawn(PlayerSetSpawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isForced() || event.getNewSpawn() == null)
            return;
        ServerLevel level = player.level().getServer().getLevel(event.getSpawnLevel());
        if (level == null) return;
        Planet planet =
                GalaxyData.get(level.getServer()).byDimension(level.dimension().identifier());
        if (planet != null && planet.id != GalaxyData.EARTH_ID && !allowed(level, planet, event.getNewSpawn()))
            event.setCanceled(true);
    }

    public static void respawn(PlayerRespawnPositionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerPlayer.RespawnConfig config = player.getRespawnConfig();
        if (config == null || config.forced()) return;
        ServerLevel level =
                player.level().getServer().getLevel(config.respawnData().dimension());
        if (level == null) return;
        Planet planet = GalaxyData.get(player.level().getServer())
                .byDimension(level.dimension().identifier());
        if (planet == null
                || planet.id == GalaxyData.EARTH_ID
                || allowed(level, planet, config.respawnData().pos())) return;
        ServerLevel overworld = player.level().getServer().overworld();
        event.setTeleportTransition(new TeleportTransition(
                overworld,
                Vec3.atBottomCenterOf(overworld.getRespawnData().pos()),
                Vec3.ZERO,
                0,
                0,
                TeleportTransition.DO_NOTHING));
        event.setCopyOriginalSpawnPosition(false);
    }
}
