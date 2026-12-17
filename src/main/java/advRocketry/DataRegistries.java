package advRocketry;

import advRocketry.multiblock.Multiblock;
import advRocketry.orbit.AsteroidCatalog;
import advRocketry.space.PlanetDefinition;
import advRocketry.space.PlanetOres;
import advRocketry.space.StarDefinition;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.NewDatapackRegistryEvent;

public final class DataRegistries {
    public static final ResourceKey<Registry<AsteroidCatalog.Definition>> ASTEROID = key("asteroid");
    public static final ResourceKey<Registry<StarDefinition>> STAR = key("star");
    public static final ResourceKey<Registry<PlanetDefinition>> PLANET = key("planet");
    public static final ResourceKey<Registry<PlanetOres.Profile>> ORE_PROFILE = key("ore_profile");
    public static final ResourceKey<Registry<Multiblock>> MULTIBLOCK = key("multiblock");

    private DataRegistries() {}

    private static <T> ResourceKey<Registry<T>> key(String name) {
        return ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(Main.MODID, name));
    }

    public static void register(IEventBus bus) {
        bus.addListener(DataRegistries::registries);
    }

    private static void registries(NewDatapackRegistryEvent event) {
        event.worldRegistry(ASTEROID, AsteroidCatalog.Definition.CODEC, AsteroidCatalog.Definition.CODEC);
        event.worldRegistry(STAR, StarDefinition.CODEC);
        event.worldRegistry(PLANET, PlanetDefinition.CODEC);
        event.worldRegistry(ORE_PROFILE, PlanetOres.Profile.CODEC);
        event.worldRegistry(MULTIBLOCK, Multiblock.CODEC, Multiblock.CODEC);
    }
}
