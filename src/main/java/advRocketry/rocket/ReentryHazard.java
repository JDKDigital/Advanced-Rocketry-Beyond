package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

final class ReentryHazard {
    static final double HOT_SPEED = 40;
    private static final double STRAIN_PER_DAMAGE = 6;
    private static final int INTERVAL = 10;
    private static final float LEAST_HEALTH = 1;

    private ReentryHazard() {}

    static double strain(double before, double after) {
        return Math.max(0, before - HOT_SPEED) - Math.max(0, after - HOT_SPEED);
    }

    static void tick(RocketEntity rocket, long now, boolean arriving) {
        SpaceNavigation ship = rocket.navigation;
        if (ship.route != null || !AdvancedRocketryConfig.reentryHazards()) ship.strain = 0;
        if (ship.strain <= 0 || !arriving && now % INTERVAL != 0) return;
        float damage = (float) (ship.strain / STRAIN_PER_DAMAGE);
        ship.strain = 0;
        for (Entity passenger : List.copyOf(rocket.getPassengers())) {
            if (!(passenger instanceof LivingEntity crew)) continue;
            float burn = Math.min(damage, crew.getHealth() - LEAST_HEALTH);
            if (burn > 0
                    && crew.hurtServer(
                            (ServerLevel) rocket.level(), crew.damageSources().onFire(), burn)
                    && crew instanceof Player player)
                player.sendOverlayMessage(Component.translatable("message.adv_rocketry.rocket.entry_too_fast")
                        .withStyle(ChatFormatting.RED));
        }
    }
}
