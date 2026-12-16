package advRocketry.datagen;

import advRocketry.Main;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.advancements.AdvancementProvider;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.data.event.GatherDataEvent;

public final class ModDataGenerators {
    private ModDataGenerators() {}

    public static void register(IEventBus bus) {
        bus.addListener(ModDataGenerators::gather);
    }

    private static void gather(GatherDataEvent.Client event) {
        event.createDatapackRegistryObjects(ModRegistryEntries.builder(), Set.of(Main.MODID));
        var output = event.getGenerator().getPackOutput();
        var lookup = event.getLookupProvider();
        event.addProvider(new LootTableProvider(
                output,
                Set.of(),
                List.of(new LootTableProvider.SubProviderEntry(ModBlockLoot::new, LootContextParamSets.BLOCK)),
                lookup));
        event.addProvider(new ModTagProvider<>(output, Registries.BLOCK, lookup, ModTagContent::blocks));
        event.addProvider(new ModTagProvider<>(output, Registries.ITEM, lookup, ModTagContent::items));
        event.addProvider(new ModTagProvider<>(output, Registries.FLUID, lookup, ModTagContent::fluids));
        event.addProvider(new ModTagProvider<>(output, Registries.ENTITY_TYPE, lookup, ModTagContent::entities));
        event.addProvider(new ModTagProvider<>(output, Registries.BIOME, lookup, ModTagContent::biomes));
        event.addProvider(new ModDataMaps(output, lookup));
        event.addProvider(new ModRecipeProvider.Runner(output, lookup));
        event.addProvider(new AdvancementProvider(output, lookup, List.of(new ModAdvancements())));
        event.addProvider(new ModLanguage(output));
        event.addProvider(new ModModelProvider(output));
        event.addProvider(new ModSounds(output));
    }
}
