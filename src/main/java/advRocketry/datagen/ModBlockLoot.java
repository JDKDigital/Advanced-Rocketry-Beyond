package advRocketry.datagen;

import advRocketry.Main;
import advRocketry.ModComponents;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

public final class ModBlockLoot extends BlockLootSubProvider {
    public ModBlockLoot(LootTableSubProvider.Context output) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), output);
    }

    private static Block block(String path) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Main.MODID, path));
    }

    @Override
    protected void generate() {
        for (Block block : getKnownBlocks()) {
            String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
            switch (path) {
                case "rootwood_leaves" ->
                    add(block, createLeavesDrops(block, block("rootwood_sapling"), NORMAL_LEAVES_SAPLING_CHANCES));
                case "alien_leaves" ->
                    add(block, createLeavesDrops(block, block("alien_sapling"), NORMAL_LEAVES_SAPLING_CHANCES));
                case "liquid_tank" ->
                    add(
                            block,
                            LootTable.lootTable()
                                    .withPool(LootPool.lootPool()
                                            .setRolls(ContextIntProviders.exactly(1))
                                            .add(LootItem.lootTableItem(block)
                                                    .apply(CopyComponentsFunction.copyComponentsFromBlockEntity(
                                                                    LootContextParams.BLOCK_ENTITY)
                                                            .include(ModComponents.TANK_CONTENT.get())))));
                case "airlock_door" -> add(block, createDoorTable(block));
                case "thermite_wall_torch" -> dropOther(block, block("thermite_torch"));
                case "unlit_torch", "unlit_wall_torch" -> dropOther(block, Items.TORCH);
                default -> {
                    if (block.asItem() == Items.AIR) add(block, noDrop());
                    else dropSelf(block);
                }
            }
        }
    }

    @Override
    protected List<Block> getKnownBlocks() {
        return BuiltInRegistries.BLOCK.stream()
                .filter(block ->
                        BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Main.MODID))
                .filter(block -> block.getLootTable().isPresent())
                .toList();
    }
}
