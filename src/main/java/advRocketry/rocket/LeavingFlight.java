// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.orbit.OrbitalRegistry;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.util.Texts;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

final class LeavingFlight {
    private static final int CONFIRM_TICKS = 40;

    private final Map<UUID, Integer> asked = new HashMap<>();

    void tick(RocketEntity rocket, ServerLevel level) {
        if (rocket.flight() == 0) {
            asked.clear();
            return;
        }
        for (Entity passenger : List.copyOf(rocket.getPassengers())) {
            if (!(passenger instanceof Player player) || !player.isShiftKeyDown()) continue;
            if (rocket.flight() == 3) {
                player.setShiftKeyDown(false);
                player.sendOverlayMessage(Component.translatable("message.adv_rocketry.rocket.cannot_leave_in_space"));
                continue;
            }
            Integer first = asked.remove(player.getUUID());
            if (first == null || rocket.tickCount - first > CONFIRM_TICKS) {
                asked.put(player.getUUID(), rocket.tickCount);
                player.setShiftKeyDown(false);
                player.sendOverlayMessage(Component.translatable(
                        "message.adv_rocketry.rocket.press_again_to_leave", Component.keybind("key.sneak")));
            } else if (rocket.getPassengers().stream().noneMatch(other -> other instanceof Player && other != player))
                player.sendSystemMessage(whereabouts(rocket, level));
        }
    }

    private static Component whereabouts(RocketEntity rocket, ServerLevel level) {
        if (rocket.flight() == 1
                && (!rocket.freeLaunch || rocket.guidedFlight)
                && !rocket.guidanceChip().is(OrbitalRegistry.SATELLITE_CHIP.get())) {
            if (rocket.structure.destination == GalaxyData.SPACE_ID)
                return Texts.translate(
                        "message.adv_rocketry.rocket.left_flying_to_station", rocket.structure.stationId);
            Planet target = GalaxyData.get(level.getServer()).planets.get(rocket.structure.destination);
            if (target != null) return Texts.translate("message.adv_rocketry.rocket.left_flying_to", target.name);
        }
        return Texts.translate(
                rocket.flight() == 1
                        ? "message.adv_rocketry.rocket.left_turning_back"
                        : "message.adv_rocketry.rocket.left_landing",
                rocket.getBlockX(),
                rocket.getBlockZ());
    }
}
