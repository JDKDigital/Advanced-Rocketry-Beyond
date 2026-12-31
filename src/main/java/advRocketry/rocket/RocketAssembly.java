// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.DataMaps;
import advRocketry.ModTags;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.space.GalaxyData;
import advRocketry.util.AssemblyFailure;
import advRocketry.util.Texts;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Original 16 by 16 launch-pad and 64-block tower scan, with native ship storage. */
public final class RocketAssembly {
    private static final Set<RocketPartBlock.Kind> ASSEMBLED_KINDS = EnumSet.of(
            RocketPartBlock.Kind.ENGINE,
            RocketPartBlock.Kind.TANK,
            RocketPartBlock.Kind.GUIDANCE,
            RocketPartBlock.Kind.SEAT,
            RocketPartBlock.Kind.DRILL);

    private RocketAssembly() {}

    public static void scan(RocketBlockEntity builder) {
        run(builder, false);
    }

    static void assemble(RocketBlockEntity builder) {
        run(builder, true);
    }

    private static void run(RocketBlockEntity builder, boolean assemble) {
        if (!(builder.getLevel() instanceof ServerLevel level)) return;
        builder.ready = false;
        try {
            LaunchPad bounds = LaunchPad.scan(level, builder.getBlockPos(), LaunchPad.ROCKET_SIZE);
            int width = bounds.width(), depth = bounds.depth(), height = bounds.height();
            BlockPos origin = bounds.origin();
            RocketStructure structure = new RocketStructure();
            structure.width = width;
            structure.depth = depth;
            structure.height = height;
            boolean guidance = capture(
                    builder,
                    level,
                    structure,
                    origin,
                    Direction.DOWN,
                    Component.translatable("message.adv_rocketry.rocket_assembly.noun_rocket"),
                    Component.translatable("message.adv_rocketry.rocket_assembly.engines_face_down"));
            if (!guidance)
                throw new AssemblyFailure(
                        Component.translatable("message.adv_rocketry.rocket_assembly.a_guidance_computer_is_required"));
            var launchPlanet = GalaxyData.get(level.getServer()).planet(level);
            float gravity = launchPlanet.gravity;
            int targetHeight = launchPlanet.id == GalaxyData.SPACE_ID
                    ? AdvancedRocketryConfig.stationClearanceHeight()
                    : AdvancedRocketryConfig.orbitHeight();
            int minimumFuel = scanFuel(
                    builder,
                    level,
                    structure,
                    gravity,
                    ship -> ship.requiredFuel(origin.getY(), gravity, targetHeight));
            builder.status = Texts.translate(
                    "status.adv_rocketry.rocket_assembly.ready_at_least_mb_required_for",
                    RocketFuelRegistry.amount(structure.fuel, minimumFuel));
            builder.ready = true;
            if (assemble)
                commit(
                        builder,
                        level,
                        structure,
                        origin,
                        rocket -> rocket.initialize(structure, origin),
                        Component.translatable("message.adv_rocketry.rocket_assembly.name_rocket"));
        } catch (IllegalArgumentException exception) {
            builder.status = AssemblyFailure.describe(exception);
        }
        publish(builder, level);
    }

    // An empty rocket can be fueled after assembly. Estimate with one viable fluid at a time:
    // its thrust and its fuel multiplier must come from the same data-map entry.
    static int scanFuel(
            RocketBlockEntity builder,
            ServerLevel level,
            RocketStructure ship,
            float gravity,
            ToIntFunction<RocketStructure> requiredPoints) {
        var stored = ship.storedFuel(level.registryAccess());
        var fluids = stored.primaryAmount() > 0 || ship.fuel == RocketPartBlock.Fuel.ELECTRIC
                ? List.of(stored.primaryFluid())
                : BuiltInRegistries.FLUID.getDataMap(DataMaps.ROCKET_PROPELLANT).keySet().stream()
                        .map(ResourceKey::identifier)
                        .sorted()
                        .toList();
        double minimum = Double.POSITIVE_INFINITY;
        int bestThrust = ship.thrust;
        boolean configured = false;
        for (var fluid : fluids) {
            double multiplier = RocketFuelRegistry.multiplier(ship.fuel, fluid);
            if (multiplier <= 0) continue;
            configured = true;
            if (ship.fuel == RocketPartBlock.Fuel.NUCLEAR) ship.thrust = ship.nuclearThrust(fluid);
            if (ship.acceleration(gravity) <= 0) continue;
            double amount = Math.ceil(requiredPoints.applyAsInt(ship) / multiplier);
            if (amount < minimum || amount == minimum && ship.thrust > bestThrust) {
                minimum = amount;
                bestThrust = ship.thrust;
            }
        }
        builder.thrust = ship.thrust = bestThrust;
        if (!configured)
            throw new AssemblyFailure(Component.translatable("message.adv_rocketry.rocket.no_configured_propellant"));
        if (!Double.isFinite(minimum))
            throw new AssemblyFailure(Component.translatable(
                    "message.adv_rocketry.rocket_assembly.thrust_must_exceed_rocket_mass_under"));
        if (AdvancedRocketryConfig.rocketsRequireFuel() && ship.capacity < minimum)
            throw new AssemblyFailure(Texts.translate(
                    "message.adv_rocketry.rocket_assembly.insufficient_tank_capacity",
                    RocketFuelRegistry.amount(ship.fuel, (long) minimum)));
        return (int) minimum;
    }

    static boolean capture(
            RocketBlockEntity builder,
            ServerLevel level,
            RocketStructure structure,
            BlockPos origin,
            Direction engineFacing,
            Component noun,
            Component engineError) {
        Set<RocketPartBlock.Fuel> engines = new HashSet<>();
        RocketBlockEntity computer = null;
        RocketPartStats.Guidance guidance = null;
        RocketPartStats.Builder limit = builder.getBlockState().getBlock() instanceof RocketPartBlock builderPart
                ? builderPart.builder()
                : RocketPartStats.Builder.DEFAULT;
        for (int y = 0; y < structure.height; y++)
            for (int z = 0; z < structure.depth; z++)
                for (int x = 0; x < structure.width; x++) {
                    BlockPos position = origin.offset(x, y, z);
                    if (!level.hasChunkAt(position))
                        throw new AssemblyFailure(Texts.translate(
                                "message.adv_rocketry.rocket_assembly.the_extends_into_unloaded_chunks", noun));
                    var state = level.getBlockState(position);
                    if (state.isAir() || state.canBeReplaced()) continue;
                    if (state.is(ModTags.ROCKET_BLACKLIST))
                        throw new AssemblyFailure(Texts.translate(
                                "message.adv_rocketry.rocket_assembly.the_contains_a_blacklisted_block", noun));
                    if (state.getDestroySpeed(level, position) < 0)
                        throw new AssemblyFailure(Texts.translate(
                                "message.adv_rocketry.rocket_assembly.the_contains_an_unmovable_block", noun));
                    var entity = level.getBlockEntity(position);
                    CompoundTag data =
                            entity == null ? new CompoundTag() : entity.saveWithFullMetadata(level.registryAccess());
                    structure.cells.add(new RocketStructure.Cell(new BlockPos(x, y, z), state, data));
                    if (state.is(ProcessingRegistry.part("gas_intake"))) structure.intakePower += 10;
                    if (!(state.getBlock() instanceof RocketPartBlock part)) continue;
                    if (ASSEMBLED_KINDS.contains(part.kind) && !limit.accepts(part))
                        throw new AssemblyFailure(Texts.translate(
                                "message.adv_rocketry.rocket_assembly.this_builder_cannot_assemble", part.getName()));
                    switch (part.kind) {
                        case ENGINE -> {
                            if (state.getValue(BlockStateProperties.FACING) != engineFacing)
                                throw new AssemblyFailure(engineError);
                            var engine = part.engine();
                            engines.add(engine.fuel());
                            structure.thrust += engine.thrust();
                            structure.consumption += engine.consumption();
                        }
                        case GUIDANCE -> {
                            if (entity instanceof RocketBlockEntity guidanceEntity) {
                                computer = guidanceEntity;
                                guidance = guidance == null ? part.guidance() : guidance.widest(part.guidance());
                            }
                        }
                        case SEAT -> structure.seats++;
                        case DRILL ->
                            structure.drillingPower += level.isEmptyBlock(position.above())
                                            && level.isEmptyBlock(position.above(2))
                                    ? .02f
                                    : .01f;
                        default -> {}
                    }
                }
        if (computer != null && guidance != null) guide(builder, level, structure, origin, computer, guidance);
        aggregate(builder, structure, engines, noun);
        return computer != null;
    }

    // The last guidance part in scan order supplies the destination; the window covering all of them applies.
    private static void guide(
            RocketBlockEntity builder,
            ServerLevel level,
            RocketStructure structure,
            BlockPos origin,
            RocketBlockEntity computer,
            RocketPartStats.Guidance guidance) {
        structure.guidance = guidance;
        structure.destination = computer.destination;
        structure.stationId = computer.stationId;
        var route = GuidanceComputer.route(level, computer.guidanceInventory.getStackInSlot(0), origin);
        if (route != null) {
            structure.destination = route.planet();
            structure.stationId = route.stationId();
        } else if (structure.destination != GalaxyData.SPACE_ID || structure.stationId <= 0) {
            structure.destination = GuidanceComputer.reachable(level, origin, structure.destination, guidance);
            if (structure.destination != GalaxyData.SPACE_ID) structure.stationId = 0;
        }
        builder.destination = structure.destination;
    }

    private static void aggregate(
            RocketBlockEntity builder, RocketStructure structure, Set<RocketPartBlock.Fuel> engines, Component noun) {
        builder.mass = structure.cells.size();
        builder.thrust = structure.thrust;
        if (engines.size() != 1)
            throw new AssemblyFailure(
                    Texts.translate("message.adv_rocketry.rocket_assembly.use_one_engine_and_fuel_type", noun));
        structure.fuel = engines.iterator().next();
        structure.countNuclearParts();
        long capacity = 0;
        for (var cell : structure.cells)
            if (cell.state().getBlock() instanceof RocketPartBlock part && part.kind == RocketPartBlock.Kind.TANK) {
                var tank = part.tank();
                if (tank.fuel() == structure.fuel) capacity += tank.scaledCapacity();
                else
                    throw new AssemblyFailure(Component.translatable(
                            "message.adv_rocketry.rocket_assembly.do_not_mix_propellant_tank_types"));
            }
        structure.thrust = (int) Math.round(structure.thrust * AdvancedRocketryConfig.rocketThrustMultiplier());
        structure.capacity = (int) Math.min(capacity, Integer.MAX_VALUE);
        builder.thrust = structure.thrust;
        builder.fuel = structure.capacity;
        builder.electric = structure.fuel == RocketPartBlock.Fuel.ELECTRIC;
        builder.scannedVolume = structure.width * structure.depth * structure.height;
    }

    static RocketEntity commit(
            RocketBlockEntity builder,
            ServerLevel level,
            RocketStructure structure,
            BlockPos origin,
            Consumer<RocketEntity> setup,
            Component name) {
        AssemblyAccess.checkBreak(
                level,
                structure.cells.stream()
                        .map(cell -> origin.offset(cell.position()))
                        .toList(),
                builder.assemblyPlayer(level));
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.TRIGGERED);
        if (rocket == null) throw new IllegalStateException("Rocket entity registration failed");
        setup.accept(rocket);
        rocket.linkBuilder(builder.getBlockPos());
        if (!level.addFreshEntity(rocket))
            throw new AssemblyFailure(
                    Texts.translate("message.adv_rocketry.rocket_assembly.assembly_was_cancelled", name));
        builder.lastAssembledRocket = rocket;
        BreakDebug.assembled(level, structure, origin, builder.assemblyPlayer(level));
        for (var cell : structure.cells) level.removeBlockEntity(origin.offset(cell.position()));
        for (var cell : structure.cells)
            level.setBlock(origin.offset(cell.position()), Blocks.AIR.defaultBlockState(), 2);
        if (builder.assemblyPlayer(level) instanceof ServerPlayer player) TransferSaves.inventoryChanged(player);
        TransferSaves.assembled(
                level,
                rocket,
                Stream.concat(
                                Stream.concat(
                                        Stream.of(builder.getBlockPos()),
                                        TransferSaves.launchSite(origin, structure.width, structure.depth)),
                                structure.cells.stream().map(cell -> origin.offset(cell.position())))
                        .toList());
        builder.status = Texts.translate("status.adv_rocketry.rocket_assembly.assembled", name);
        return rocket;
    }

    static void publish(RocketBlockEntity builder, ServerLevel level) {
        builder.setChanged();
        level.sendBlockUpdated(builder.getBlockPos(), builder.getBlockState(), builder.getBlockState(), 3);
        for (var player : level.players())
            if (player.containerMenu instanceof RocketMenu menu && menu.entity == builder)
                player.sendSystemMessage(builder.status);
    }

    public static void launch(RocketBlockEntity builder) {
        if (!(builder.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = builder.getBlockPos();
        RocketEntity rocket = builder.lastAssembledRocket;
        if (rocket == null || rocket.isRemoved() || !rocket.launchFrom(builder))
            rocket = RocketInfrastructureLink.builderRockets(level, pos, pos.getCenter()).stream()
                    .filter(candidate -> candidate.launchFrom(builder))
                    .findFirst()
                    .orElse(null);
        builder.status = rocket == null
                ? Component.translatable("status.adv_rocketry.rocket_assembly.no_ready_rocket_linked_to_this")
                : Component.translatable("status.adv_rocketry.rocket_assembly.rocket_launched");
        builder.setChanged();
        level.sendBlockUpdated(pos, builder.getBlockState(), builder.getBlockState(), 3);
    }
}
