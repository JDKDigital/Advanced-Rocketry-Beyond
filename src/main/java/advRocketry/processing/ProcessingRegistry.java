// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing;

import advRocketry.Main;
import advRocketry.life.AtmosphereAnalyzerItem;
import advRocketry.life.ElectricJetpackItem;
import advRocketry.life.PressureTankItem;
import advRocketry.life.SuitLiningItem;
import advRocketry.life.SuitPlatingItem;
import advRocketry.orbit.BeaconFinderItem;
import advRocketry.orbit.BiomeChangerRemoteItem;
import advRocketry.orbit.DataUnitItem;
import advRocketry.orbit.LinkerItem;
import advRocketry.orbit.SatelliteChipItem;
import advRocketry.space.BiomeMaterials;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TintedParticleLeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ProcessingRegistry {
    public static Consumer<ProcessingBlockEntity> clientMachineTick = machine -> {};
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, Main.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, Main.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Main.MODID);
    private static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Main.MODID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Main.MODID);
    private static final DeferredRegister<RecipeBookCategory> RECIPE_BOOK_CATEGORIES =
            DeferredRegister.create(Registries.RECIPE_BOOK_CATEGORY, Main.MODID);
    public static final Supplier<RecipeType<LiquidFuelRecipe>> LIQUID_FUEL_TYPE =
            TYPES.register("liquid_fuel", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return "adv_rocketry:liquid_fuel";
                }
            });
    public static final Supplier<RecipeSerializer<LiquidFuelRecipe>> LIQUID_FUEL_SERIALIZER =
            SERIALIZERS.register("liquid_fuel", LiquidFuelRecipe::serializer);
    public static final Supplier<RecipeType<ArmorSealingRecipe>> SEALING_TYPE =
            TYPES.register("armor_sealing", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return "adv_rocketry:armor_sealing";
                }
            });
    public static final Supplier<RecipeSerializer<ArmorSealingRecipe>> SEALING_SERIALIZER =
            SERIALIZERS.register("armor_sealing", ArmorSealingRecipe::serializer);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Main.MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, Main.MODID);
    public static final Supplier<SoundEvent> LASER_GUN_SOUND = SOUNDS.register(
            "basic_laser_gun",
            () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Main.MODID, "basic_laser_gun")));
    public static final Supplier<SoundEvent> RAILGUN_SOUND = SOUNDS.register(
            "railgunbang",
            () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Main.MODID, "railgunbang")));
    public static final Supplier<SoundEvent> ELECTRIC_SHOCK_SOUND = SOUNDS.register(
            "electricshocksmall",
            () -> SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath(Main.MODID, "electricshocksmall")));
    public static final Map<MachineType, Supplier<SoundEvent>> MACHINE_SOUNDS = new EnumMap<>(MachineType.class);

    static {
        Map<String, Supplier<SoundEvent>> recordings = new HashMap<>();
        for (String id : List.of(
                "rollingmachine",
                "lathe",
                "electrolyser",
                "electricarcfurnace",
                "cuttingmachine",
                "crystallizer",
                "precass"))
            recordings.put(
                    id,
                    SOUNDS.register(
                            id,
                            () -> SoundEvent.createVariableRangeEvent(
                                    Identifier.fromNamespaceAndPath(Main.MODID, id))));
        for (MachineType type : MachineType.values())
            if (type.sound() != null) MACHINE_SOUNDS.put(type, recordings.get(type.sound()));
    }

    public static final Supplier<MenuType<MachineMenu>> MENU =
            MENUS.register("machine", () -> IMenuTypeExtension.create(MachineMenu::new));

    public static final Map<MachineType, Supplier<Block>> MACHINE_BLOCKS = new EnumMap<>(MachineType.class);
    public static final Map<String, Supplier<Block>> PART_BLOCKS = new LinkedHashMap<>();
    public static final Map<String, Supplier<Item>> PART_ITEMS = new LinkedHashMap<>();
    public static final Map<String, Integer> COLORS = new HashMap<>();
    public static final Supplier<RecipeType<ProcessingRecipe>> RECIPE_TYPE =
            TYPES.register("processing", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return Main.MODID + ":processing";
                }
            });
    public static final Supplier<RecipeSerializer<ProcessingRecipe>> SERIALIZER =
            SERIALIZERS.register("processing", ProcessingRecipeSerializer::create);
    public static final Supplier<RecipeBookCategory> RECIPE_BOOK_CATEGORY =
            RECIPE_BOOK_CATEGORIES.register("processing", RecipeBookCategory::new);

    static {
        for (MachineType type : MachineType.MULTIBLOCKS) {
            Supplier<Block> block = BLOCKS.register(
                    type.id(), id -> new ProcessingBlock(type, blockProps(id).strength(3f)));
            MACHINE_BLOCKS.put(type, block);
            ITEMS.register(type.id(), id -> new BlockItem(block.get(), blockItemProps(id)));
        }
        LegacyContent.register();
        Supplier<Block> press = BLOCKS.register(
                "plate_press", id -> new PlatePressBlock(blockProps(id).strength(3f)));
        PART_BLOCKS.put("plate_press", press);
        ITEMS.register("plate_press", id -> new BlockItem(press.get(), blockItemProps(id)));
    }

    public static final Supplier<BlockEntityType<ProcessingBlockEntity>> BLOCK_ENTITY = ENTITIES.register(
            "processing_machine",
            () -> new BlockEntityType<>(
                    ProcessingBlockEntity::new,
                    MACHINE_BLOCKS.values().stream().map(Supplier::get).toArray(Block[]::new)));

    public static BlockBehaviour.Properties blockProps(Identifier id) {
        return BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id));
    }

    public static Item.Properties itemProps(Identifier id) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id));
    }

    public static Item.Properties blockItemProps(Identifier id) {
        return itemProps(id).useBlockDescriptionPrefix();
    }

    public static void registerPartItem(String name, int color) {
        PART_ITEMS.put(name, ITEMS.register(name, id -> {
            if (name.equals("item_holoprojector"))
                return new HoloProjectorItem(itemProps(id).stacksTo(1));
            if (name.equals("atm_analyzer")) return new AtmosphereAnalyzerItem(itemProps(id));
            if (name.equals("satellite_id_chip")) return new SatelliteChipItem(itemProps(id));
            if (name.equals("linker")) return new LinkerItem(itemProps(id));
            if (name.equals("biome_changer_remote")) return new BiomeChangerRemoteItem(itemProps(id));
            if (name.equals("beacon_finder")) return new BeaconFinderItem(itemProps(id));
            if (name.equals("item_data_storage")) return new DataUnitItem(itemProps(id));
            if (name.equals("jackhammer")) return new JackhammerItem(itemProps(id));
            if (name.equals("basic_laser_gun")) return new LaserGunItem(itemProps(id));
            if (name.equals("electric_jetpack")) return new ElectricJetpackItem(itemProps(id));
            if (name.endsWith("thermal_lining") || name.endsWith("pressure_frame"))
                return new SuitLiningItem(itemProps(id));
            if (name.equals("armor_plating")) return new SuitPlatingItem(itemProps(id));
            if (name.equals("thermite")) return new ThermiteItem(itemProps(id));
            if (name.equals("carbon_scrubber_cartridge"))
                return new Item(itemProps(id).durability(32766));
            if (name.startsWith("portable_pressure_tank_"))
                return new PressureTankItem(
                        switch (name) {
                            case "portable_pressure_tank_steel" -> 2000;
                            case "portable_pressure_tank_titanium" -> 4000;
                            case "portable_pressure_tank_iridium" -> 8000;
                            default -> 1000;
                        },
                        itemProps(id));
            return new Item(itemProps(id));
        }));
        if (color != -1) COLORS.put(name, color);
    }

    public static void registerPartBlock(String name, int color) {
        Supplier<Block> block = BLOCKS.register(name, id -> switch (name) {
            case "alien_sapling" ->
                new AlienSaplingBlock(
                        blockProps(id).noCollision().randomTicks().instabreak().sound(SoundType.GRASS));
            case "electric_mushroom" ->
                new ElectricMushroomBlock(
                        blockProps(id).noCollision().randomTicks().instabreak().sound(SoundType.GRASS));
            case "alien_leaves" ->
                new TintedParticleLeavesBlock(
                        0.01f,
                        blockProps(id)
                                .strength(0.2f)
                                .randomTicks()
                                .lightLevel(state -> 8)
                                .sound(SoundType.GRASS)
                                .ignitedByLava()
                                .noOcclusion()
                                .isValidSpawn((state, level, pos, type) -> false));
            case "alien_log" ->
                new RotatedPillarBlock(
                        blockProps(id).strength(3f).sound(SoundType.WOOD).ignitedByLava());
            case "charcoal_log" ->
                new RotatedPillarBlock(blockProps(id).strength(3f).sound(SoundType.WOOD));
            case "geode" -> new Block(blockProps(id).strength(6f, 2000f).requiresCorrectToolForDrops());
            case "alien_planks" ->
                new Block(blockProps(id)
                        .strength(2f)
                        .sound(SoundType.WOOD)
                        .lightLevel(state -> 15)
                        .ignitedByLava());
            case "amethyst_crystal_block",
                    "citrine_crystal_block",
                    "emerald_crystal_block",
                    "ruby_crystal_block",
                    "sapphire_crystal_block",
                    "wulfentite_crystal_block" ->
                new CrystalBlock(blockProps(id).strength(3f).requiresCorrectToolForDrops());
            default -> new MachinePartBlock(blockProps(id).strength(3f).requiresCorrectToolForDrops());
        });
        PART_BLOCKS.put(name, block);
        PART_ITEMS.put(name, ITEMS.register(name, id -> new BlockItem(block.get(), blockItemProps(id))));
        if (color != -1) COLORS.put(name, color);
    }

    /** Every machine that runs processing recipes, this mod's own first. */
    public static Map<Identifier, Block> machines() {
        Map<Identifier, Block> machines = new LinkedHashMap<>();
        for (MachineType type : MachineType.values())
            machines.put(type.identifier(), BuiltInRegistries.BLOCK.getValue(type.identifier()));
        for (Block block : BuiltInRegistries.BLOCK)
            if (block instanceof ProcessingBlock machine) machines.putIfAbsent(machine.machine(), block);
        return machines;
    }

    private static void machineBlocks(BlockEntityTypeAddBlocksEvent event) {
        event.modify(
                BLOCK_ENTITY.get(),
                BuiltInRegistries.BLOCK.stream()
                        .filter(block -> block instanceof ProcessingBlock)
                        .toArray(Block[]::new));
    }

    public static Block part(String name) {
        return PART_BLOCKS.get(name).get();
    }

    public static Item item(String name) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Main.MODID, name));
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        TYPES.register(bus);
        SERIALIZERS.register(bus);
        RECIPE_BOOK_CATEGORIES.register(bus);
        MENUS.register(bus);
        SOUNDS.register(bus);
        bus.addListener(ProcessingRegistry::addCreative);
        bus.addListener(ProcessingRegistry::machineBlocks);
        NeoForge.EVENT_BUS.addListener(ProcessingRecipes::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(ProcessingRecipes::onRecipesReceived);
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == MachinePorts.TAB.get()) {
            MACHINE_BLOCKS.values().forEach(block -> event.accept(new ItemStack(block.get())));
            PART_ITEMS.values().forEach(item -> event.accept(item.get()));
            event.accept(part("plate_press"));
            BiomeMaterials.ALL.values().forEach(block -> event.accept(block.get()));
        }
    }
}
