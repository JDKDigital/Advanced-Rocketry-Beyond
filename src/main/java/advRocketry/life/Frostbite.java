package advRocketry.life;

import advRocketry.api.Hazard;
import advRocketry.space.Planet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

final class Frostbite {
    private static final int COLD = 250;
    private static final int EXTREME_COLD = 150;
    private static final int THAW = 2;

    private Frostbite() {}

    static @Nullable Hazard hazard(Planet planet) {
        if (planet.atmosphere <= 25 || planet.temperature > COLD) return null;
        return planet.temperature <= EXTREME_COLD ? Hazard.EXTREME_COLD : Hazard.COLD;
    }

    static void tick(ServerPlayer player, ServerLevel level, Planet planet) {
        Hazard hazard = hazard(planet);
        if (hazard == null) return;
        boolean extreme = hazard == Hazard.EXTREME_COLD;
        if (!extreme && !player.canFreeze()
                || SuitAbilities.covered(player, hazard)
                || SealedRooms.breathable(level, SealedRooms.breathingPosition(player))) return;
        int frozen = player.getTicksRequiredToFreeze();
        player.setTicksFrozen(Math.min(frozen, player.getTicksFrozen() + (extreme ? 3 : 1)) + THAW);
        if (level.getGameTime() % 20 != 0) return;
        AtmosphereSync.warn(player);
        if (extreme && player.getTicksFrozen() >= frozen)
            player.hurtServer(level, player.damageSources().freeze(), 2);
    }
}
