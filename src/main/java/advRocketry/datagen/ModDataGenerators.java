package advRocketry.datagen;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;

public final class ModDataGenerators {
    private ModDataGenerators() {}

    public static void register(IEventBus bus) {
        bus.addListener(ModDataGenerators::entries);
        bus.addListener(ModDataGenerators::gather);
    }

    private static void entries(GatherDataRegistryEntriesEvent event) {
        ModRegistryEntries.gather(event);
        event.lootTable(new LootTableProvider.SubProviderEntry(ModBlockLoot::new, LootContextParamSets.BLOCK))
                .advancement(ModAdvancements::new)
                .recipe(ModRecipeProvider::new);
    }

    private static void gather(GatherDataEvent.Client event) {
        var output = event.getGenerator().getPackOutput();
        var lookup = event.getWorldLookupProvider();
        event.addProvider(new ModTagProvider<>(output, Registries.BLOCK, lookup, ModTagContent::blocks));
        event.addProvider(new ModTagProvider<>(output, Registries.ITEM, lookup, ModTagContent::items));
        event.addProvider(new ModTagProvider<>(output, Registries.FLUID, lookup, ModTagContent::fluids));
        event.addProvider(new ModTagProvider<>(output, Registries.ENTITY_TYPE, lookup, ModTagContent::entities));
        event.addProvider(new ModTagProvider<>(output, Registries.BIOME, lookup, ModTagContent::biomes));
        event.addProvider(new ModDataMaps(output, event.getReloadableLookupProvider()));
        event.addProvider(new ModLanguage(output));
        event.addProvider(new ModModelProvider(output));
        event.addProvider(new ModSounds(output));
    }
}
