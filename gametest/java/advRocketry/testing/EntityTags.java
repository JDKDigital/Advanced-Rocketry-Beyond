package advRocketry.testing;

import advRocketry.util.TagIo;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;

public final class EntityTags {
    private EntityTags() {}

    public static CompoundTag saveWithoutId(Entity entity, HolderLookup.Provider registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        entity.saveWithoutId(output);
        return output.buildResult();
    }

    public static void load(Entity entity, HolderLookup.Provider registries, CompoundTag tag) {
        entity.load(TagIo.input(registries, tag));
    }

    public static void read(HolderLookup.Provider registries, CompoundTag source, Consumer<ValueInput> reader) {
        reader.accept(TagIo.input(registries, source));
    }
}
