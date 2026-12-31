package advRocketry.util;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

public final class TagIo {
    private static final MapCodec<CompoundTag> ROOT = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ProblemReporter PROBLEMS = new Problems("");

    private record Problems(String path) implements ProblemReporter {
        @Override
        public ProblemReporter forChild(ProblemReporter.PathElement child) {
            return new Problems(path + child.get());
        }

        @Override
        public void report(ProblemReporter.Problem problem) {
            LOGGER.warn(
                    "Could not read saved Advanced Rocketry data{}: {}",
                    path.isEmpty() ? "" : " at " + path,
                    problem.description());
        }
    }

    private TagIo() {}

    public static HolderLookup.Provider registries(Level level) {
        if (level != null) return level.registryAccess();
        var server = ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.registryAccess() : RegistryAccess.EMPTY;
    }

    public static CompoundTag read(ValueInput input) {
        return input.read(ROOT).map(CompoundTag::copy).orElseGet(CompoundTag::new);
    }

    public static ValueInput input(HolderLookup.Provider registries, CompoundTag tag) {
        return TagValueInput.create(PROBLEMS, registries, tag);
    }

    public static void load(BlockEntity entity, CompoundTag tag, HolderLookup.Provider registries) {
        entity.loadWithComponents(input(registries, tag));
    }

    public static CompoundTag save(ValueIOSerializable value, HolderLookup.Provider registries) {
        var output = TagValueOutput.createWithContext(PROBLEMS, registries);
        value.serialize(output);
        return output.buildResult();
    }

    public static void load(ValueIOSerializable value, HolderLookup.Provider registries, CompoundTag tag) {
        value.deserialize(input(registries, tag));
    }

    public static Tag save(EnergyStorage energy, HolderLookup.Provider registries) {
        return IntTag.valueOf(energy.getEnergyStored());
    }

    public static void load(EnergyStorage energy, HolderLookup.Provider registries, Tag tag) {
        var saved = new CompoundTag();
        saved.putInt("energy", tag.asInt().orElse(0));
        energy.deserialize(input(registries, saved));
    }

    public static Tag save(ItemStack stack, HolderLookup.Provider registries) {
        return ItemStack.CODEC
                .encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack)
                .getOrThrow();
    }

    public static Tag save(FluidStack stack, HolderLookup.Provider registries) {
        return FluidStack.CODEC
                .encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack)
                .getOrThrow();
    }

    public static Optional<ItemStack> parseItem(HolderLookup.Provider registries, Tag tag) {
        return ItemStack.CODEC
                .parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
                .resultOrPartial(problem -> LOGGER.warn("Could not read saved item {}: {}", tag, problem));
    }

    public static ItemStack item(HolderLookup.Provider registries, CompoundTag tag) {
        return tag.isEmpty() ? ItemStack.EMPTY : parseItem(registries, tag).orElse(ItemStack.EMPTY);
    }

    public static FluidStack fluid(HolderLookup.Provider registries, CompoundTag tag) {
        return tag.isEmpty()
                ? FluidStack.EMPTY
                : FluidStack.CODEC
                        .parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
                        .resultOrPartial(problem -> LOGGER.warn("Could not read saved fluid {}: {}", tag, problem))
                        .orElse(FluidStack.EMPTY);
    }

    public static Tag uuidTag(UUID id) {
        return UUIDUtil.CODEC.encodeStart(NbtOps.INSTANCE, id).getOrThrow();
    }

    public static UUID uuid(Tag tag) {
        return UUIDUtil.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow(IllegalArgumentException::new);
    }

    public static CompoundTag save(Entity entity) {
        var output = TagValueOutput.createWithContext(PROBLEMS, entity.registryAccess());
        entity.saveWithoutId(output);
        return output.buildResult();
    }

    public static void putUuid(CompoundTag tag, String key, UUID id) {
        tag.store(key, UUIDUtil.CODEC, id);
    }

    public static boolean hasUuid(CompoundTag tag, String key) {
        return tag.read(key, UUIDUtil.CODEC).isPresent();
    }

    public static UUID uuid(CompoundTag tag, String key) {
        return tag.read(key, UUIDUtil.CODEC).orElseThrow();
    }
}
