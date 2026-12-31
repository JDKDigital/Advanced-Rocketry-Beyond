package advRocketry.rocket;

import advRocketry.util.TagIo;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

record FlightRecord(
        UUID ship,
        State state,
        long epoch,
        Identifier dimension,
        BlockPos berth,
        List<UUID> crew,
        @Nullable CompoundTag snapshot,
        @Nullable CompoundTag deployment,
        boolean vacant) {
    enum State {
        STABLE,
        PREPARED,
        COMMITTED,
        RETIRED
    }

    static FlightRecord stable(RocketEntity ship) {
        return of(ship, State.STABLE, null, null);
    }

    static FlightRecord of(
            RocketEntity ship, State state, @Nullable CompoundTag snapshot, @Nullable CompoundTag deployment) {
        return new FlightRecord(
                ship.getUUID(),
                state,
                ship.seamless.epoch(),
                key(ship.level()),
                ship.blockPosition(),
                List.copyOf(ship.seatOrder),
                snapshot,
                deployment,
                false);
    }

    FlightRecord retired() {
        return new FlightRecord(ship, State.RETIRED, epoch, dimension, berth, List.of(), null, null, false);
    }

    FlightRecord vacated() {
        return new FlightRecord(ship, state, epoch, dimension, berth, crew, snapshot, deployment, true);
    }

    boolean unsettled() {
        return state == State.PREPARED || state == State.COMMITTED;
    }

    private static Identifier key(Level level) {
        return level.dimension().identifier();
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        TagIo.putUuid(tag, "ship", ship);
        tag.putString("state", state.name());
        tag.putLong("epoch", epoch);
        tag.putString("dimension", dimension.toString());
        tag.putLong("berth", berth.asLong());
        ListTag riders = new ListTag();
        for (UUID rider : crew) riders.add(TagIo.uuidTag(rider));
        tag.put("crew", riders);
        if (snapshot != null) tag.put("snapshot", snapshot);
        if (deployment != null) tag.put("deployment", deployment);
        if (vacant) tag.putBoolean("vacant", true);
        return tag;
    }

    static FlightRecord load(UUID expected, CompoundTag tag) throws IOException {
        Identifier dimension = Identifier.tryParse(tag.getStringOr("dimension", ""));
        State state = null;
        for (State candidate : State.values())
            if (candidate.name().equals(tag.getStringOr("state", ""))) state = candidate;
        List<UUID> crew = new ArrayList<>();
        for (Tag rider : tag.getListOrEmpty("crew")) crew.add(TagIo.uuid(rider));
        FlightRecord record = new FlightRecord(
                expected,
                state,
                tag.getLongOr("epoch", 0L),
                dimension,
                BlockPos.of(tag.getLongOr("berth", 0L)),
                crew,
                tag.getCompound("snapshot").orElse(null),
                tag.getCompound("deployment").orElse(null),
                tag.getBooleanOr("vacant", false));
        if (!TagIo.hasUuid(tag, "ship")
                || !expected.equals(TagIo.uuid(tag, "ship"))
                || state == null
                || dimension == null
                || record.epoch < 1
                || !(tag.get("berth") instanceof LongTag)
                || record.unsettled() == (record.snapshot == null))
            throw new IOException("flight record contents are not valid");
        return record;
    }
}
