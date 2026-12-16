package advRocketry.multiblock;

import advRocketry.DataRegistries;
import advRocketry.Main;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class Multiblocks {
    private Multiblocks() {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Main.MODID, path);
    }

    public static Multiblock get(RegistryAccess registries, Identifier id) {
        return registries.lookupOrThrow(DataRegistries.MULTIBLOCK).getValue(id);
    }

    public static Multiblock get(Level level, String path) {
        return get(level.registryAccess(), id(path));
    }

    public static Multiblock require(Level level, String path) {
        Multiblock multiblock = get(level, path);
        if (multiblock == null) throw new IllegalStateException("Missing multiblock " + id(path));
        return multiblock;
    }

    public static List<Identifier> ids(RegistryAccess registries) {
        return registries.lookupOrThrow(DataRegistries.MULTIBLOCK).entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<ResourceKey<Multiblock>, Multiblock> entry) ->
                                entry.getValue().order())
                        .thenComparing(entry -> entry.getKey().identifier()))
                .map(entry -> entry.getKey().identifier())
                .toList();
    }

    public static Component title(Identifier id) {
        return BuiltInRegistries.BLOCK
                .getOptional(id)
                .map(Block::getName)
                .orElseGet(() -> Component.literal(id.toString()));
    }

    public static Identifier forController(RegistryAccess registries, Block block) {
        for (var entry : registries.lookupOrThrow(DataRegistries.MULTIBLOCK).entrySet())
            if (entry.getValue().controller() == block) return entry.getKey().identifier();
        return null;
    }
}
