package advRocketry.rocket;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

final class ArrivalWait {
    static final int LIMIT = 200;

    @Nullable
    private UUID pilot;

    private int remaining;

    void begin(RocketEntity rocket) {
        if (rocket.getFirstPassenger() instanceof ServerPlayer player && player.connection.hasChannel(ArrivalSeen.TYPE))
            begin(player.getUUID());
    }

    void begin(UUID player) {
        pilot = player;
        remaining = LIMIT;
    }

    void seen(UUID player) {
        if (player.equals(pilot)) pilot = null;
    }

    boolean holds(RocketEntity rocket) {
        if (pilot == null) return false;
        if (remaining-- <= 0
                || rocket.getPassengers().stream()
                        .noneMatch(rider -> rider.getUUID().equals(pilot))) pilot = null;
        return pilot != null;
    }
}
