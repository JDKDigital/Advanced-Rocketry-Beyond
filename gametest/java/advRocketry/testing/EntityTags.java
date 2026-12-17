package advRocketry.testing;

import advRocketry.util.TagIo;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class EntityTags {
    private EntityTags() {}

    public static CompoundTag saveWithoutId(Entity entity, HolderLookup.Provider registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        entity.saveWithoutId(output);
        return output.buildResult();
    }

    public static boolean persists(Entity entity, HolderLookup.Provider registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        return entity.save(output);
    }

    public static void load(Entity entity, HolderLookup.Provider registries, CompoundTag tag) {
        entity.load(TagIo.input(registries, tag));
    }

    public static void write(HolderLookup.Provider registries, CompoundTag target, Consumer<ValueOutput> writer) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        writer.accept(output);
        target.merge(output.buildResult());
    }

    public static void read(HolderLookup.Provider registries, CompoundTag source, Consumer<ValueInput> reader) {
        reader.accept(TagIo.input(registries, source));
    }

    public static boolean saveInto(Entity entity, CompoundTag target, HolderLookup.Provider registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        boolean saved = entity.save(output);
        target.merge(output.buildResult());
        return saved;
    }

    public static Entity loadEntity(CompoundTag tag, Level level) {
        return EntityType.loadEntityRecursive(
                tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), entity -> entity);
    }
}
