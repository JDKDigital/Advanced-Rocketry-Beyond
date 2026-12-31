// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life;

import advRocketry.Main;
import advRocketry.ModComponents;
import advRocketry.ModTags;
import advRocketry.api.SuitCapabilities;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.util.HandlerBridge;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.fluid.ItemAccessFluidHandler;

public final class LifeSupportRegistry {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, Main.MODID);
    public static final Supplier<SoundEvent> OXYGEN_VENT_SOUND = SOUNDS.register(
            "airhissloop",
            () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Main.MODID, "airhissloop")));
    public static final SoundEvent AIRLOCK_OPEN_EVENT =
            SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Main.MODID, "airlock_open"));
    public static final SoundEvent AIRLOCK_CLOSE_EVENT =
            SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Main.MODID, "airlock_close"));

    static {
        SOUNDS.register("airlock_open", () -> AIRLOCK_OPEN_EVENT);
        SOUNDS.register("airlock_close", () -> AIRLOCK_CLOSE_EVENT);
    }

    public static final ArmorMaterial SUIT_MATERIAL = new ArmorMaterial(
            0,
            Map.of(ArmorType.HELMET, 1, ArmorType.CHESTPLATE, 3, ArmorType.LEGGINGS, 2, ArmorType.BOOTS, 1),
            15,
            SoundEvents.ARMOR_EQUIP_LEATHER,
            0,
            0,
            ModTags.STEEL_PLATES,
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Main.MODID, "spacesuit")));
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Main.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Main.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Main.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Main.MODID);
    public static final Supplier<OxygenBlock> VENT =
            BLOCKS.registerBlock("oxygen_vent", props -> new OxygenBlock(false, props), props -> props.strength(3));
    public static final Supplier<OxygenBlock> CHARGER =
            BLOCKS.registerBlock("oxygen_charger", props -> new OxygenBlock(true, props), props -> props.strength(3));
    public static final Supplier<AirlockDoorBlock> AIRLOCK = BLOCKS.registerBlock(
            "airlock_door",
            AirlockDoorBlock::new,
            props -> props.strength(3).sound(SoundType.METAL).noOcclusion());
    public static final Supplier<SuitWorkstationBlock> SUIT_WORKSTATION =
            BLOCKS.registerBlock("suit_workstation", SuitWorkstationBlock::new, props -> props.strength(3));
    public static final Supplier<Block> PIPE_SEALER =
            BLOCKS.registerBlock("pipe_sealer", Block::new, props -> props.strength(2));
    public static final Supplier<AtmosphereDetectorBlock> ATMOSPHERE_DETECTOR =
            BLOCKS.registerBlock("atmosphere_detector", AtmosphereDetectorBlock::new, props -> props.strength(2));
    public static final Supplier<CarbonScrubberBlock> CARBON_SCRUBBER =
            BLOCKS.registerBlock("carbon_scrubber", CarbonScrubberBlock::new, props -> props.strength(3));
    public static final Supplier<BlockEntityType<OxygenBlockEntity>> OXYGEN_ENTITY = ENTITIES.register(
            "oxygen_machine", () -> new BlockEntityType<>(OxygenBlockEntity::new, VENT.get(), CHARGER.get()));
    public static final Supplier<BlockEntityType<AirlockDoorBlockEntity>> AIRLOCK_ENTITY =
            ENTITIES.register("airlock_door", () -> new BlockEntityType<>(AirlockDoorBlockEntity::new, AIRLOCK.get()));
    public static final Supplier<BlockEntityType<SuitWorkstationBlockEntity>> SUIT_WORKSTATION_ENTITY =
            ENTITIES.register(
                    "suit_workstation",
                    () -> new BlockEntityType<>(SuitWorkstationBlockEntity::new, SUIT_WORKSTATION.get()));
    public static final Supplier<BlockEntityType<AtmosphereDetectorBlockEntity>> DETECTOR_ENTITY = ENTITIES.register(
            "atmosphere_detector",
            () -> new BlockEntityType<>(AtmosphereDetectorBlockEntity::new, ATMOSPHERE_DETECTOR.get()));
    public static final Supplier<BlockEntityType<CarbonScrubberBlockEntity>> SCRUBBER_ENTITY = ENTITIES.register(
            "carbon_scrubber", () -> new BlockEntityType<>(CarbonScrubberBlockEntity::new, CARBON_SCRUBBER.get()));

    static {
        ITEMS.registerSimpleBlockItem("oxygen_vent", VENT);
        ITEMS.registerSimpleBlockItem("oxygen_charger", CHARGER);
        ITEMS.registerSimpleBlockItem("airlock_door", AIRLOCK);
        ITEMS.registerSimpleBlockItem("suit_workstation", SUIT_WORKSTATION);
        ITEMS.registerSimpleBlockItem("pipe_sealer", PIPE_SEALER);
        ITEMS.registerSimpleBlockItem("atmosphere_detector", ATMOSPHERE_DETECTOR);
        ITEMS.registerSimpleBlockItem("carbon_scrubber", CARBON_SCRUBBER);
    }

    public static final Supplier<MenuType<SuitMenu>> SUIT_MENU =
            MENUS.register("suit_modules", () -> IMenuTypeExtension.create(SuitMenu::new));
    public static final Supplier<MenuType<OxygenMenu>> OXYGEN_MENU =
            MENUS.register("oxygen_machine", () -> IMenuTypeExtension.create(OxygenMenu::new));
    public static final Supplier<MenuType<SuitWorkstationMenu>> SUIT_WORKSTATION_MENU =
            MENUS.register("suit_workstation", () -> IMenuTypeExtension.create(SuitWorkstationMenu::new));
    public static final Supplier<SpaceSuitItem> HELMET = ITEMS.registerItem(
            "space_helmet", props -> new SpaceSuitItem(ArmorType.HELMET, 4, suit(props, ArmorType.HELMET)));
    public static final Supplier<SealDetectorItem> SEAL_DETECTOR =
            ITEMS.registerItem("seal_detector", SealDetectorItem::new, props -> props.stacksTo(1));
    public static final Supplier<SpaceSuitItem> CHEST = ITEMS.registerItem(
            "space_chestplate", props -> new SpaceSuitItem(ArmorType.CHESTPLATE, 6, suit(props, ArmorType.CHESTPLATE)));
    public static final Supplier<SpaceSuitItem> LEGS = ITEMS.registerItem(
            "space_leggings", props -> new SpaceSuitItem(ArmorType.LEGGINGS, 4, suit(props, ArmorType.LEGGINGS)));
    public static final Supplier<SpaceSuitItem> BOOTS = ITEMS.registerItem(
            "space_boots", props -> new SpaceSuitItem(ArmorType.BOOTS, 4, suit(props, ArmorType.BOOTS)));

    private LifeSupportRegistry() {}

    private static Item.Properties suit(Item.Properties props, ArmorType type) {
        return props.attributes(SUIT_MATERIAL.createAttributes(type))
                .enchantable(SUIT_MATERIAL.enchantmentValue())
                .component(
                        DataComponents.EQUIPPABLE,
                        Equippable.builder(type.getSlot())
                                .setEquipSound(SUIT_MATERIAL.equipSound())
                                .setAsset(SUIT_MATERIAL.assetId())
                                .build());
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        MENUS.register(bus);
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        bus.addListener(LifeSupportRegistry::capabilities);
        NeoForge.EVENT_BUS.addListener(SuitPlatingItem::plate);
        bus.addListener(LifeSupportRegistry::creative);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                SUIT_WORKSTATION_ENTITY.get(),
                (entity, direction) -> HandlerBridge.item(entity.suit));
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                SCRUBBER_ENTITY.get(),
                (entity, direction) -> HandlerBridge.item(entity.cartridge));
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK, OXYGEN_ENTITY.get(), (entity, direction) -> HandlerBridge.fluid(entity.tank));
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK,
                OXYGEN_ENTITY.get(),
                (entity, direction) -> HandlerBridge.energy(entity.energy));
        event.registerItem(
                SuitCapabilities.HAZARD_PROTECTION,
                (stack, context) -> SpaceSuitItem.protection(stack),
                HELMET.get(),
                CHEST.get(),
                LEGS.get(),
                BOOTS.get());
        event.registerItem(
                SuitCapabilities.HELMET_DISPLAY, (stack, context) -> SpaceSuitItem.displays(stack), HELMET.get());
        event.registerItem(
                Capabilities.Energy.ITEM,
                (stack, access) -> new JetpackCharger(access),
                CHEST.get(),
                ProcessingRegistry.item("electric_jetpack"));
        ProcessingRegistry.PART_ITEMS.values().stream()
                .map(Supplier::get)
                .filter(item -> item instanceof PressureTankItem)
                .forEach(item -> event.registerItem(
                        Capabilities.Fluid.ITEM,
                        (stack, access) -> new ItemAccessFluidHandler(
                                access, ModComponents.TANK_CONTENT.get(), ((PressureTankItem) item).capacity()),
                        item));
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == MachinePorts.TAB.get()) {
            event.accept(HELMET.get());
            event.accept(SEAL_DETECTOR.get());
            event.accept(CHEST.get());
            event.accept(LEGS.get());
            event.accept(BOOTS.get());
            event.accept(VENT.get());
            event.accept(CHARGER.get());
            event.accept(AIRLOCK.get());
            event.accept(SUIT_WORKSTATION.get());
            event.accept(PIPE_SEALER.get());
            event.accept(ATMOSPHERE_DETECTOR.get());
            event.accept(CARBON_SCRUBBER.get());
        }
    }
}
