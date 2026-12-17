package advRocketry.space;

import com.mojang.logging.LogUtils;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

public final class PlanetClock {
    private static final int SYNC_INTERVAL = 20;
    private static final long TOLERANCE = 20;
    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final Map<Holder<WorldClock>, Owner> OWNERS = new HashMap<>();
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final int SLOTS = 128;
    private static final Map<Integer, Integer> SLOT_BY_PLANET = new HashMap<>();

    private PlanetClock() {}

    public static String typeName(int slot) {
        return slot == 0 ? "planet" : "planet_" + slot;
    }

    public static String timelineName(int slot) {
        return slot == 0 ? "planet_day" : "planet_day_" + slot;
    }

    public static synchronized String claimType(int planetId) {
        Integer slot = SLOT_BY_PLANET.get(planetId);
        if (slot == null) {
            slot = leastUsed(SLOT_BY_PLANET.values());
            if (SLOT_BY_PLANET.containsValue(slot))
                LOGGER.warn(
                        "All {} planet clocks are in use, planet {} shares its day cycle with another planet",
                        SLOTS,
                        planetId);
            SLOT_BY_PLANET.put(planetId, slot);
        }
        return typeName(slot);
    }

    public static int leastUsed(Collection<Integer> claimed) {
        int[] users = new int[SLOTS];
        claimed.forEach(used -> users[used]++);
        int slot = 0;
        for (int candidate = 1; candidate < SLOTS; candidate++) if (users[candidate] < users[slot]) slot = candidate;
        return slot;
    }

    public static boolean yields(boolean occupied, boolean ownerOccupied) {
        return ownerOccupied || !occupied;
    }

    private record Owner(int planet, ResourceKey<Level> dimension) {
        boolean occupied(ServerLevel from) {
            ServerLevel level = from.getServer().getLevel(dimension);
            return level != null && !level.players().isEmpty();
        }
    }

    private static final class State {
        long lastTicks;
        long lastGameTime;
    }

    public static void tick(ServerLevel level, Planet planet, Runnable changed) {
        if (level.getGameTime() % SYNC_INTERVAL == 0) sync(level, planet, changed);
    }

    public static void sync(ServerLevel level, Planet planet, Runnable changed) {
        Holder<WorldClock> clock = level.dimensionType().defaultClock().orElse(null);
        if (clock == null || clock.is(WorldClocks.OVERWORLD)) return;
        var overworldClock = level.registryAccess().get(WorldClocks.OVERWORLD).orElse(null);
        if (overworldClock == null) return;
        ServerClockManager clocks = level.clockManager();
        float rate = (float) (24000d / Math.max(1, planet.rotationPeriod));
        long now = level.getGameTime();
        double base = clocks.getInstance(overworldClock).totalTicks()
                + (double) clocks.getInstance(overworldClock).partialTick();
        double scaled = base * 24000d / Math.max(1, planet.rotationPeriod);
        long desired = (long) Math.floor(scaled) + planet.dayTimeOffset;
        long actual = clocks.getInstance(clock).totalTicks();
        State state = STATES.get(planet.id);
        Owner owner = OWNERS.get(clock);
        boolean owned = state != null && owner != null && owner.planet() == planet.id;
        if (owner != null
                && owner.planet() != planet.id
                && yields(!level.players().isEmpty(), owner.occupied(level))) return;
        if (owned) {
            long expected = state.lastTicks + Math.round(rate * (now - state.lastGameTime));
            if (Math.abs(actual - expected) > TOLERANCE) {
                planet.dayTimeOffset = actual - (long) Math.floor(scaled);
                changed.run();
                state.lastTicks = actual;
                state.lastGameTime = now;
                return;
            }
        }
        if (clocks.getInstance(clock).rate() != rate) clocks.setRate(clock, rate);
        if (!owned || Math.abs(actual - desired) > TOLERANCE) {
            clocks.setTotalTicks(clock, desired);
            actual = desired;
        }
        if (state == null) {
            state = new State();
            STATES.put(planet.id, state);
        }
        OWNERS.put(clock, new Owner(planet.id, level.dimension()));
        state.lastTicks = actual;
        state.lastGameTime = now;
    }

    public static synchronized void reset() {
        STATES.clear();
        OWNERS.clear();
        SLOT_BY_PLANET.clear();
    }
}
