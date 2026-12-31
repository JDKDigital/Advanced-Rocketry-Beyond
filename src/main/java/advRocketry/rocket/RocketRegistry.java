// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.Main;
import advRocketry.processing.FluidContainers;
import advRocketry.processing.MachinePorts;
import advRocketry.util.HandlerBridge;
import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class RocketRegistry {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Main.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Main.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Main.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Main.MODID);
    private static final DeferredRegister<EntityType<?>> ROCKETS =
            DeferredRegister.create(Registries.ENTITY_TYPE, Main.MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, Main.MODID);
    public static final Supplier<SoundEvent> ENGINE_SOUND = SOUNDS.register(
            "combustionrocket",
            () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Main.MODID, "combustionrocket")));
    public static final Supplier<EntityType<RocketEntity>> ROCKET = ROCKETS.register(
            "rocket",
            id -> EntityType.Builder.of(RocketEntity::new, MobCategory.MISC)
                    .sized(1, 1)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
    public static final Supplier<EntityType<SeatEntity>> SEAT_MOUNT = ROCKETS.register(
            "seat_mount",
            id -> EntityType.Builder.of(SeatEntity::new, MobCategory.MISC)
                    .sized(.1f, .1f)
                    .passengerAttachments(0)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
    public static final Map<String, Supplier<RocketPartBlock>> PARTS = new LinkedHashMap<>();
    public static final Supplier<Block> LANDING_FLOAT =
            BLOCKS.registerBlock("landing_float", Block::new, props -> props.strength(1));
    public static final Supplier<RocketFireBlock> ROCKET_FIRE = BLOCKS.registerBlock(
            "rocket_fire",
            RocketFireBlock::new,
            props -> props.noCollision().replaceable().lightLevel(state -> 15).noLootTable());
    public static final Supplier<FuelingStationBlock> FUELING_STATION =
            BLOCKS.registerBlock("fueling_station", FuelingStationBlock::new, props -> props.strength(3));
    public static final Supplier<RocketMonitoringBlock> MONITORING_STATION =
            BLOCKS.registerBlock("monitoring_station", RocketMonitoringBlock::new, props -> props.strength(3));
    public static final Supplier<RocketCargoPortBlock> ITEM_LOADER =
            cargoPort("rocket_item_loader", RocketCargoPortBlock.Kind.ITEM_LOAD);
    public static final Supplier<RocketCargoPortBlock> ITEM_UNLOADER =
            cargoPort("rocket_item_unloader", RocketCargoPortBlock.Kind.ITEM_UNLOAD);
    public static final Supplier<RocketCargoPortBlock> FLUID_LOADER =
            cargoPort("rocket_fluid_loader", RocketCargoPortBlock.Kind.FLUID_LOAD);
    public static final Supplier<RocketCargoPortBlock> FLUID_UNLOADER =
            cargoPort("rocket_fluid_unloader", RocketCargoPortBlock.Kind.FLUID_UNLOAD);
    public static final Supplier<RocketCargoPortBlock> GUIDANCE_ACCESS =
            cargoPort("guidance_access_hatch", RocketCargoPortBlock.Kind.GUIDANCE);

    static {
        ITEMS.registerSimpleBlockItem("landing_float", LANDING_FLOAT);
        ITEMS.registerSimpleBlockItem("fueling_station", FUELING_STATION);
        ITEMS.registerSimpleBlockItem("monitoring_station", MONITORING_STATION);
        part("rocket_motor", RocketPartBlock.Kind.ENGINE);
        part("advanced_rocket_motor", RocketPartBlock.Kind.ENGINE);
        part("nuclear_rocket_motor", RocketPartBlock.Kind.ENGINE);
        part("electric_rocket_motor", RocketPartBlock.Kind.ENGINE);
        part("fuel_tank", RocketPartBlock.Kind.TANK);
        part("nuclear_fuel_tank", RocketPartBlock.Kind.TANK);
        part("energy_cell_tank", RocketPartBlock.Kind.TANK);
        part("guidance_computer", RocketPartBlock.Kind.GUIDANCE);
        part("rocket_builder", RocketPartBlock.Kind.BUILDER);
        part("deployable_rocket_builder", RocketPartBlock.Kind.DEPLOYABLE_BUILDER);
        part("station_builder", RocketPartBlock.Kind.STATION_BUILDER);
        part("launch_pad", RocketPartBlock.Kind.PAD);
        part("seat", RocketPartBlock.Kind.SEAT);
        part("mining_drill", RocketPartBlock.Kind.DRILL);
    }

    public static final Supplier<BlockEntityType<RocketBlockEntity>> BLOCK_ENTITY = ENTITIES.register(
            "rocket_component",
            () -> new BlockEntityType<>(
                    RocketBlockEntity::new,
                    PARTS.values().stream()
                            .map(Supplier::get)
                            .filter(RocketPartBlock::hasBlockEntity)
                            .toArray(Block[]::new)));
    public static final Supplier<BlockEntityType<FuelingStationBlockEntity>> FUELING_STATION_ENTITY = ENTITIES.register(
            "fueling_station", () -> new BlockEntityType<>(FuelingStationBlockEntity::new, FUELING_STATION.get()));
    public static final Supplier<BlockEntityType<RocketMonitoringBlockEntity>> MONITORING_STATION_ENTITY =
            ENTITIES.register(
                    "monitoring_station",
                    () -> new BlockEntityType<>(RocketMonitoringBlockEntity::new, MONITORING_STATION.get()));
    public static final Supplier<BlockEntityType<RocketCargoPortBlockEntity>> CARGO_PORT_ENTITY = ENTITIES.register(
            "rocket_cargo_port",
            () -> new BlockEntityType<>(
                    RocketCargoPortBlockEntity::new,
                    ITEM_LOADER.get(),
                    ITEM_UNLOADER.get(),
                    FLUID_LOADER.get(),
                    FLUID_UNLOADER.get(),
                    GUIDANCE_ACCESS.get()));
    public static final Supplier<MenuType<RocketMenu>> MENU =
            MENUS.register("rocket_builder", () -> IMenuTypeExtension.create(RocketMenu::new));
    public static final Supplier<MenuType<RocketCargoPortMenu>> CARGO_PORT_MENU =
            MENUS.register("rocket_cargo_port", () -> IMenuTypeExtension.create(RocketCargoPortMenu::new));
    public static final Supplier<MenuType<FuelingStationMenu>> FUELING_MENU =
            MENUS.register("fueling_station", () -> IMenuTypeExtension.create(FuelingStationMenu::new));
    public static final Supplier<MenuType<RocketMonitoringMenu>> MONITORING_MENU =
            MENUS.register("monitoring_station", () -> IMenuTypeExtension.create(RocketMonitoringMenu::new));

    private RocketRegistry() {}

    public static final Supplier<MenuType<RocketConsoleMenu>> CONSOLE_MENU =
            MENUS.register("rocket_console", () -> IMenuTypeExtension.create(RocketConsoleMenu::new));

    private static Supplier<RocketCargoPortBlock> cargoPort(String id, RocketCargoPortBlock.Kind kind) {
        Supplier<RocketCargoPortBlock> block =
                BLOCKS.registerBlock(id, props -> new RocketCargoPortBlock(kind, props), props -> props.strength(3));
        ITEMS.registerSimpleBlockItem(id, block);
        return block;
    }

    /** Every registered rocket part, including parts other mods register. */
    public static Stream<RocketPartBlock> parts() {
        return BuiltInRegistries.BLOCK.stream().<RocketPartBlock>mapMulti((block, parts) -> {
            if (block instanceof RocketPartBlock part) parts.accept(part);
        });
    }

    private static void part(String id, RocketPartBlock.Kind kind) {
        Supplier<RocketPartBlock> block = BLOCKS.registerBlock(id, props -> new RocketPartBlock(kind, props), props -> {
            props = props.strength(3).requiresCorrectToolForDrops();
            if (kind == RocketPartBlock.Kind.SEAT
                    || kind == RocketPartBlock.Kind.ENGINE
                    || kind == RocketPartBlock.Kind.TANK) props = props.noOcclusion();
            return props;
        });
        PARTS.put(id, block);
        ITEMS.registerSimpleBlockItem(id, block);
    }

    public static void register(IEventBus bus) {
        // Resolve retired parts in saved chunks, inventories and rocket palettes.
        Map.of(
                        "bipropellant_rocket_motor",
                        "rocket_motor",
                        "advanced_bipropellant_rocket_motor",
                        "advanced_rocket_motor",
                        "bipropellant_fuel_tank",
                        "fuel_tank",
                        "oxidizer_fuel_tank",
                        "fuel_tank")
                .forEach((oldName, newName) -> {
                    var from = Identifier.fromNamespaceAndPath(Main.MODID, oldName);
                    var to = Identifier.fromNamespaceAndPath(Main.MODID, newName);
                    BLOCKS.addAlias(from, to);
                    ITEMS.addAlias(from, to);
                });
        RocketDataSerializers.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        SOUNDS.register(bus);
        ROCKETS.register(bus);
        bus.addListener(RocketRegistry::capabilities);
        bus.addListener(RocketRegistry::creative);
        bus.addListener(RocketRegistry::componentBlocks);
        NeoForge.EVENT_BUS.addListener(RocketTransfer::watched);
        NeoForge.EVENT_BUS.addListener(RocketEntity::serverStopped);
        NeoForge.EVENT_BUS.addListener(RocketEntity::playerLoggedOut);
        NeoForge.EVENT_BUS.addListener(RocketEntity::playerLoggedIn);
        NeoForge.EVENT_BUS.addListener(RocketEntity::protectPassengers);
        NeoForge.EVENT_BUS.addListener(RocketRegistry::checkPartStats);
    }

    private static void componentBlocks(BlockEntityTypeAddBlocksEvent event) {
        event.modify(
                BLOCK_ENTITY.get(),
                parts().filter(RocketPartBlock::hasBlockEntity).toArray(Block[]::new));
    }

    private static void checkPartStats(DataMapsUpdatedEvent event) {
        if (event.getCause() != DataMapsUpdatedEvent.UpdateCause.SERVER_RELOAD) return;
        event.ifRegistry(
                Registries.BLOCK, blocks -> RocketPartStats.problems(blocks).forEach(LOGGER::warn));
    }

    private static @Nullable ResourceHandler<ItemResource> items(@Nullable IItemHandler handler) {
        return handler == null ? null : HandlerBridge.item(handler);
    }

    private static @Nullable ResourceHandler<FluidResource> fluids(@Nullable IFluidHandler handler) {
        return handler == null ? null : HandlerBridge.fluid(handler);
    }

    private static @Nullable EnergyHandler energy(@Nullable IEnergyStorage handler) {
        return handler == null ? null : HandlerBridge.energy(handler);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                FUELING_STATION_ENTITY.get(),
                (entity, side) -> items(entity.automationItems(side)));
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                CARGO_PORT_ENTITY.get(),
                (entity, side) -> items(
                        entity.kind() == RocketCargoPortBlock.Kind.GUIDANCE
                                ? entity.guidance()
                                : entity.kind() == RocketCargoPortBlock.Kind.ITEM_LOAD
                                                || entity.kind() == RocketCargoPortBlock.Kind.ITEM_UNLOAD
                                        ? entity.inventory
                                        : FluidContainers.automation(entity.inventory)));
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK,
                CARGO_PORT_ENTITY.get(),
                (entity, side) -> fluids(
                        entity.kind() == RocketCargoPortBlock.Kind.FLUID_LOAD
                                        || entity.kind() == RocketCargoPortBlock.Kind.FLUID_UNLOAD
                                ? entity.automation()
                                : null));
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK, FUELING_STATION_ENTITY.get(), (entity, side) -> fluids(entity.tank));
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK, FUELING_STATION_ENTITY.get(), (entity, side) -> energy(entity.energy));
        event.registerEntity(Capabilities.Fluid.ENTITY, ROCKET.get(), (entity, context) -> fluids(entity.fluids));
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK,
                BLOCK_ENTITY.get(),
                (entity, direction) -> fluids(
                        entity.kind() == RocketPartBlock.Kind.TANK && !entity.energyCell() ? entity.tank : null));
        event.registerEntity(
                Capabilities.Energy.ENTITY,
                ROCKET.get(),
                (entity, direction) ->
                        energy(entity.structure().fuel == RocketPartBlock.Fuel.ELECTRIC ? entity.cells : null));
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK,
                BLOCK_ENTITY.get(),
                (entity, direction) -> energy(
                        entity.kind() == RocketPartBlock.Kind.BUILDER
                                        || entity.kind() == RocketPartBlock.Kind.DEPLOYABLE_BUILDER
                                        || entity.kind() == RocketPartBlock.Kind.STATION_BUILDER
                                        || entity.energyCell()
                                ? entity.energy
                                : null));
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                BLOCK_ENTITY.get(),
                (entity, direction) -> items(
                        entity.kind() == RocketPartBlock.Kind.STATION_BUILDER
                                ? entity.stationInventory
                                : entity.kind() == RocketPartBlock.Kind.GUIDANCE ? entity.guidanceInventory : null));
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == MachinePorts.TAB.get()) {
            event.accept(FUELING_STATION.get());
            event.accept(MONITORING_STATION.get());
            event.accept(ITEM_LOADER.get());
            event.accept(ITEM_UNLOADER.get());
            event.accept(FLUID_LOADER.get());
            event.accept(FLUID_UNLOADER.get());
            event.accept(GUIDANCE_ACCESS.get());
            event.accept(LANDING_FLOAT.get());
            PARTS.values().forEach(part -> event.accept(part.get()));
        }
    }
}
