package advRocketry.rocket;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

public final class FlightRepair {
    public enum Action {
        NONE,
        ACCEPT,
        RESTORE,
        RELEASE
    }

    public record Plan(Action action, String description) {}

    private FlightRepair() {}

    public static List<UUID> candidates(MinecraftServer server) {
        return FlightOwnership.of(server).ships().stream()
                .filter(id -> inspect(server, id).action != Action.NONE)
                .sorted()
                .toList();
    }

    public static Plan plan(MinecraftServer server, UUID id) {
        FlightRecord record = FlightOwnership.of(server).record(id);
        if (inspect(server, id).action == Action.RELEASE) {
            ServerLevel level = FlightOwnership.of(server).level(record.dimension());
            if (level != null) TransferSaves.loadShips(level, ChunkPos.containing(record.berth()));
        }
        return inspect(server, id);
    }

    private static Plan inspect(MinecraftServer server, UUID id) {
        FlightOwnership index = FlightOwnership.of(server);
        FlightRecord record = index.record(id);
        RocketEntity ship = RocketEntity.loaded(server, id);
        if (ship != null) {
            if (ship.seamless.status() == SeamlessFlight.Status.NEWER_SCHEMA)
                return none("This rocket was saved by a newer version. Update the mod to use it");
            if (!ship.suspended())
                return none(
                        FlightOwnership.holds(ship)
                                ? "This rocket is waiting for its save to finish and needs no repair"
                                : "This rocket needs no repair");
            return new Plan(
                    Action.ACCEPT,
                    "Accept this loaded rocket as the only valid copy. Any other copy will be ignored. "
                            + FlightDiagnostics.describe(ship)
                            + index.evidence(id));
        }
        if (record == null)
            return none(
                    index.problem(id) == null
                            ? "No rocket or flight record has this id"
                            : "The flight record cannot be read: " + index.problem(id)
                                    + ". Load the chunk with the rocket, then run this again" + index.evidence(id));
        if (index.pending(id)) return none("This rocket is waiting for its save to finish and needs no repair");
        if (record.unsettled())
            return new Plan(Action.RESTORE, "Restore this rocket from its flight record. " + describe(record));
        if (index.occupiesSlot(record))
            return new Plan(
                    Action.RELEASE,
                    "Free the place in space kept for this rocket, which is not there. If the rocket still exists it stays usable. "
                            + describe(record));
        return none("This rocket is not loaded and its record needs no repair. " + describe(record));
    }

    public static String apply(MinecraftServer server, UUID id) {
        Plan plan = plan(server, id);
        FlightOwnership index = FlightOwnership.of(server);
        try {
            return switch (plan.action) {
                case NONE -> null;
                case ACCEPT -> {
                    index.accept(RocketEntity.loaded(server, id));
                    yield "Rocket " + id + " was accepted and is being saved";
                }
                case RESTORE -> {
                    index.restore(index.record(id));
                    yield "Rocket " + id + " was restored";
                }
                case RELEASE -> {
                    index.release(id);
                    yield "The place in space kept for rocket " + id + " is free";
                }
            };
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException("Rocket " + id + " was not repaired: " + error.getMessage(), error);
        }
    }

    static String describe(FlightRecord record) {
        return "record=" + record.state()
                + " epoch=" + record.epoch()
                + " dimension=" + record.dimension()
                + " position=" + record.berth().toShortString()
                + " crew=" + record.crew();
    }

    private static Plan none(String description) {
        return new Plan(Action.NONE, description);
    }
}
