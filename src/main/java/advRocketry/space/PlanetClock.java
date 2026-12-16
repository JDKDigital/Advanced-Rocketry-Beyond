package advRocketry.space;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;

public final class PlanetClock {
    private static final int SYNC_INTERVAL = 20;
    private static final long TOLERANCE = 20;
    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final Map<Holder<WorldClock>, Integer> OWNERS = new HashMap<>();

    public static final int SLOTS = 32;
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
            int[] users = new int[SLOTS];
            SLOT_BY_PLANET.values().forEach(used -> users[used]++);
            slot = 0;
            for (int candidate = 1; candidate < SLOTS; candidate++)
                if (users[candidate] < users[slot]) slot = candidate;
            SLOT_BY_PLANET.put(planetId, slot);
        }
        return typeName(slot);
    }

    private static final class State {
        long lastTicks;
        long lastGameTime;
    }

    public static void tick(ServerLevel level, Planet planet, Runnable changed) {
        if (level.getGameTime() % SYNC_INTERVAL != 0 || level.players().isEmpty()) return;
        Holder<WorldClock> clock = level.dimensionType().defaultClock().orElse(null);
        if (clock == null || clock.is(WorldClocks.OVERWORLD)) return;
        var overworldClock = level.registryAccess().get(WorldClocks.OVERWORLD).orElse(null);
        if (overworldClock == null) return;
        ServerClockManager clocks = level.clockManager();
        float rate = (float) (24000d / Math.max(1, planet.rotationPeriod));
        long now = level.getGameTime();
        double base = clocks.getTotalTicks(overworldClock) + (double) clocks.getPartialTick(overworldClock);
        double scaled = base * 24000d / Math.max(1, planet.rotationPeriod);
        long desired = (long) Math.floor(scaled) + planet.dayTimeOffset;
        long actual = clocks.getTotalTicks(clock);
        State state = STATES.get(planet.id);
        boolean owned = state != null && Integer.valueOf(planet.id).equals(OWNERS.get(clock));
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
        if (clocks.getRate(clock) != rate) clocks.setRate(clock, rate);
        if (!owned || Math.abs(actual - desired) > TOLERANCE) {
            clocks.setTotalTicks(clock, desired);
            actual = desired;
        }
        if (state == null) {
            state = new State();
            STATES.put(planet.id, state);
        }
        OWNERS.put(clock, planet.id);
        state.lastTicks = actual;
        state.lastGameTime = now;
    }

    public static synchronized void reset() {
        STATES.clear();
        OWNERS.clear();
        SLOT_BY_PLANET.clear();
    }
}
