package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.StationLogic;
import advRocketry.space.GalaxyData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

final class FlightSlots {
    static final int SPACING = 512;
    private static final int EDGE = 1024;
    private static final int CANDIDATES_PER_SHIP = 4;
    private static final int MIN_CANDIDATES = 256;

    private FlightSlots() {}

    static BlockPos position(int index) {
        int shell = (int) Math.sqrt(index);
        int step = index - shell * shell;
        int east = step <= shell ? shell : step - shell - 1;
        int south = step <= shell ? step : shell;
        return new BlockPos(
                -(EDGE + east * SPACING),
                Math.max(1024, AdvancedRocketryConfig.orbitHeight()),
                -(EDGE + south * SPACING));
    }

    static int used(ServerLevel space, UUID except) {
        return (int) FlightOwnership.of(space.getServer()).shipsIn(space, except).stream()
                .filter(FlightSlots::contains)
                .count();
    }

    @Nullable
    static BlockPos allocate(RocketEntity rocket, ServerLevel space) {
        List<BlockPos> free = free(rocket, space, 1);
        return free.isEmpty() ? null : free.getFirst();
    }

    static List<BlockPos> free(RocketEntity rocket, ServerLevel space, int count) {
        List<BlockPos> free = new ArrayList<>();
        int room = Math.min(count, AdvancedRocketryConfig.maxSeamlessFlights() - used(space, rocket.getUUID()));
        List<BlockPos> ships = FlightOwnership.of(space.getServer()).shipsIn(space, rocket.getUUID());
        GalaxyData galaxy = GalaxyData.get(space.getServer());
        for (int index = 0; index < candidates() && free.size() < room; index++) {
            BlockPos slot = position(index);
            if (!taken(ships, slot)
                    && space.getWorldBorder().isWithinBounds(slot)
                    && StationLogic.at(galaxy, space, slot) == null
                    && !TransferSaves.savedShip(space, ChunkPos.containing(slot), ship -> true)) free.add(slot);
        }
        return free;
    }

    static boolean contains(BlockPos ship) {
        return onGrid(ship.getX()) && onGrid(ship.getZ());
    }

    private static boolean onGrid(int coordinate) {
        return coordinate <= -EDGE && (coordinate + EDGE) % SPACING == 0;
    }

    private static int candidates() {
        return Math.max(MIN_CANDIDATES, AdvancedRocketryConfig.maxSeamlessFlights() * CANDIDATES_PER_SHIP);
    }

    private static boolean taken(List<BlockPos> ships, BlockPos slot) {
        return ships.stream().anyMatch(ship -> near(ship, slot));
    }

    private static boolean near(BlockPos ship, BlockPos slot) {
        return Math.abs(ship.getX() - slot.getX()) < SPACING / 2 && Math.abs(ship.getZ() - slot.getZ()) < SPACING / 2;
    }
}
