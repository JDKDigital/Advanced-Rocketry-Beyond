package advRocketry.rocket;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.Tag;
import org.jspecify.annotations.Nullable;

final class SeamlessFlight {
    static final String KEY = "seamless_flight";
    static final String SCHEMA = "schema";
    static final String EPOCH = "epoch";
    static final int CURRENT_SCHEMA = 2;
    static final SeamlessFlight ABSENT = new SeamlessFlight(null);

    enum Status {
        ABSENT,
        ACTIVE,
        INACTIVE_WRITER,
        NEWER_SCHEMA,
        MALFORMED
    }

    @Nullable
    private final Tag raw;

    private SeamlessFlight(@Nullable Tag raw) {
        this.raw = raw;
    }

    static SeamlessFlight read(CompoundTag rocket) {
        Tag saved = rocket.get(KEY);
        return saved == null ? ABSENT : new SeamlessFlight(saved.copy());
    }

    SeamlessFlight owned(long epoch) {
        CompoundTag data = raw instanceof CompoundTag saved ? saved.copy() : new CompoundTag();
        data.putInt(SCHEMA, CURRENT_SCHEMA);
        data.putLong(EPOCH, epoch);
        return new SeamlessFlight(data);
    }

    void write(CompoundTag rocket) {
        if (raw == null) rocket.remove(KEY);
        else rocket.put(KEY, raw.copy());
    }

    boolean present() {
        return raw != null;
    }

    boolean suspended() {
        Status status = status();
        return status != Status.ABSENT && status != Status.ACTIVE;
    }

    long epoch() {
        return status() == Status.ACTIVE ? ((CompoundTag) raw).getLongOr(EPOCH, 0L) : 0;
    }

    int schema() {
        return raw instanceof CompoundTag data && data.get(SCHEMA) instanceof IntTag ? data.getIntOr(SCHEMA, 0) : 0;
    }

    Status status() {
        if (raw == null) return Status.ABSENT;
        int schema = schema();
        if (schema <= 0) return Status.MALFORMED;
        if (schema > CURRENT_SCHEMA) return Status.NEWER_SCHEMA;
        if (schema < CURRENT_SCHEMA) return Status.INACTIVE_WRITER;
        return ((CompoundTag) raw).getLongOr(EPOCH, 0L) > 0 ? Status.ACTIVE : Status.MALFORMED;
    }

    @Nullable
    String reason() {
        return switch (status()) {
            case ABSENT, ACTIVE -> null;
            case INACTIVE_WRITER ->
                "saved seamless flight data (schema " + schema() + ") cannot be resumed by this version";
            case NEWER_SCHEMA ->
                "saved seamless flight data (schema " + schema() + ") is newer than supported schema " + CURRENT_SCHEMA;
            case MALFORMED -> "saved seamless flight data has no valid schema version or ownership number";
        };
    }
}
