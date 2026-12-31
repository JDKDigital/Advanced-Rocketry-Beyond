// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.AsteroidChipItem;
import advRocketry.orbit.GasMission;
import advRocketry.orbit.LandingPadLogic;
import advRocketry.orbit.LinkTarget;
import advRocketry.orbit.LinkerItem;
import advRocketry.orbit.MiningMission;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.PlanetIdChipItem;
import advRocketry.orbit.Station;
import advRocketry.orbit.StationLink;
import advRocketry.orbit.StationLogic;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlock;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.space.GalaxyData;
import advRocketry.space.GasGiantGases;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.space.TerrainType;
import advRocketry.util.HandlerBridge;
import advRocketry.util.LegacyStacks;
import advRocketry.util.ServerDrivenEntity;
import advRocketry.util.TagIo;
import advRocketry.util.Texts;
import advRocketry.util.TicketedTransit;
import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;

/** Persistent native rocket: carries the exact assembled blocks and their saved inventories. */
public final class RocketEntity extends ServerDrivenEntity {
    public static void registerChunkTickets(RegisterTicketControllersEvent event) {
        TRANSIT.register(event);
    }

    private static final TicketedTransit<RocketEntity> TRANSIT = new TicketedTransit<>(
            "advanced_rocketry_flight",
            rocket -> rocket.flight() != 0 || rocket.asteroidRcs(),
            () -> AdvancedRocketryConfig.chunkLoading("rockets"));
    static final EntityDataAccessor<CompoundTag> SHIP =
            SynchedEntityData.defineId(RocketEntity.class, RocketDataSerializers.COMPOUND_TAG);
    static final EntityDataAccessor<Integer> FLIGHT =
            SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Float> TILT =
            SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.FLOAT);
    private float tiltShown = Float.NaN;
    private float tiltShownOld;
    boolean poweredLanding;
    double uprightHeight = Double.NaN;
    private static final double CLIMB = .5;

    @Nullable
    private RocketStructure hullClearanceOf;

    private HullClearance hullClearance;
    RocketStructure structure = new RocketStructure();
    int propellant;
    Identifier primaryFluid = RocketFuelRegistry.defaultFluid(RocketPartBlock.Fuel.MONOPROPELLANT);
    double primaryFuelCarry;
    private int selectedGas;
    boolean deployable;
    Direction forwardDirection = Direction.NORTH;
    static final EntityDataAccessor<Boolean> COASTING =
            SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.BOOLEAN);
    static final int ADRIFT_TICKS = 200;
    int launchPlanet = Integer.MIN_VALUE;
    double launchX;
    double launchY;
    double launchZ;
    double horizontalSpeed;
    int landingY;
    int transferHeight = AdvancedRocketryConfig.orbitHeight();
    int overridePlanet = Integer.MIN_VALUE;
    double overrideX;
    double overrideZ;

    @Nullable
    private BlockPos builderPos;

    @Nullable
    private UUID missionSource;

    static final int CREW_WAIT_TICKS = 12000;
    private final LeavingFlight leaving = new LeavingFlight();
    private static final double PARKED_REACH = 4;
    private static final int RECONNECT_TICKS = 200;
    private static final int SPACE_WAIT_TICKS = 100;
    private static final String LEFT_ROCKET = "adv_rocketry_left_rocket";
    private static final String GAVE_UP = "adv_rocketry_gave_up_rocket";
    private static final Set<UUID> RETURNING = new HashSet<>();
    final List<UUID> awaitingCrew = new ArrayList<>();
    private final Map<UUID, ResourceKey<Level>> leftBehind = new HashMap<>();
    int crewWait;
    int landingRetry;
    final List<UUID> seatOrder = new ArrayList<>();
    private boolean duplicate;
    boolean arriving;
    final ArrivalWait arrivalWait = new ArrivalWait();

    @Nullable
    String ownershipProblem;

    public boolean returnedFrom(UUID source) {
        return source.equals(missionSource);
    }

    double verticalSpeed;
    static final EntityDataAccessor<CompoundTag> NAVIGATION =
            SynchedEntityData.defineId(RocketEntity.class, RocketDataSerializers.COMPOUND_TAG);
    SpaceNavigation navigation;
    static final EntityDataAccessor<Boolean> ASTEROID_RCS =
            SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.BOOLEAN);
    boolean leftForMission;
    final Set<BlockPos> asteroidPath = new HashSet<>();
    Vec3 asteroidVelocity = Vec3.ZERO;
    boolean freeLaunch;
    boolean guidedFlight;
    SeamlessFlight seamless = SeamlessFlight.ABSENT;
    int forwardInput, turnInput, verticalInput, inputAge;
    OrbitalMotion.Input orbitalInput = OrbitalMotion.Input.NONE;
    int landingMarked;

    @Nullable
    private Player controller;

    private int controlSequence;
    private int controlTick;
    private int controlCount;

    @Nullable
    private Quaterniond attitudeSynced;

    @Nullable
    private Quaterniond attitudeShown;

    @Nullable
    private Quaterniond attitudeShownOld;

    final TicketedTransit<RocketEntity>.Tracker transit = TRANSIT.track(this);
    final List<ItemStack> missionCargo = new ArrayList<>();
    private RocketStructure inventoryCellsOf;
    private List<RocketStructure.Cell> inventoryCells = List.of();
    public final IFluidHandler fluids = new RocketFluidHandler();
    final IEnergyStorage cells = new RocketCells();

    public RocketEntity(EntityType<? extends RocketEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SHIP, new CompoundTag());
        builder.define(FLIGHT, 0);
        builder.define(NAVIGATION, new CompoundTag());
        builder.define(ASTEROID_RCS, false);
        builder.define(COASTING, false);
        builder.define(TILT, 0f);
    }

    <T> void sync(EntityDataAccessor<T> key, T value) {
        entityData.set(key, value);
    }

    <T> T synced(EntityDataAccessor<T> key) {
        return entityData.get(key);
    }

    public RocketStructure structure() {
        return structure;
    }

    public int flight() {
        return entityData.get(FLIGHT);
    }

    @Nullable
    public SpaceNavigation navigation() {
        CompoundTag data = entityData.get(NAVIGATION);
        return level().isClientSide() ? data.isEmpty() ? null : SpaceNavigation.load(data) : navigation;
    }

    public void spaceControls(Player pilot, int forward, int turn, int vertical, boolean toggleRcs) {
        if (level().isClientSide() || getFirstPassenger() != pilot || suspended()) return;
        if (flight() == 0
                && level() instanceof ServerLevel level
                && GalaxyData.get(level.getServer()).planet(level).terrain == TerrainType.ASTEROID) {
            if (toggleRcs) entityData.set(ASTEROID_RCS, !asteroidRcs());
            if (!asteroidRcs()) {
                asteroidVelocity = Vec3.ZERO;
                return;
            }
        } else if (flight() != 3 || navigation == null || navigation.orbital) return;
        forwardInput = Math.clamp(forward, -1, 1);
        turnInput = Math.clamp(turn, -1, 1);
        verticalInput = Math.clamp(vertical, -1, 1);
        inputAge = 0;
        if (toggleRcs && navigation != null) navigation.rcs = !navigation.rcs;
    }

    void orbitalControls(Player pilot, OrbitalFlightControl control) {
        if (level().isClientSide() || getFirstPassenger() != pilot || suspended()) return;
        if (control.ship() != getId() || flight() != 3 || navigation == null || !navigation.orbital) return;
        if (!control.input().valid() || navigation.route != null) return;
        if (controlTick != tickCount) controlCount = 0;
        controlTick = tickCount;
        if (++controlCount > OrbitalFlightControl.MAX_PER_TICK) return;
        if (controller == pilot && control.sequence() - controlSequence <= 0) return;
        controller = pilot;
        controlSequence = control.sequence();
        orbitalInput = control.input();
        inputAge = 0;
        if (control.toggleRcs()) navigation.rcs = !navigation.rcs;
        if (control.toggleAssist()) navigation.assist = !navigation.assist;
        if (control.toggleOrbit()) {
            navigation.circling = !navigation.circling && navigation.focus != -1;
            if (navigation.circling) navigation.rcs = true;
        }
    }

    void clearControls() {
        forwardInput = turnInput = verticalInput = 0;
        orbitalInput = OrbitalMotion.Input.NONE;
    }

    @Nullable
    private Quaterniondc attitude() {
        if (flight() != 3) return null;
        if (level().isClientSide()) return attitudeSynced;
        return navigation != null && navigation.orbital ? navigation.attitude : null;
    }

    @Nullable
    public Quaterniondc attitude(float partialTick) {
        if (flight() != 3 || attitudeShown == null) return attitude();
        return attitudeShownOld.slerp(attitudeShown, partialTick, new Quaterniond());
    }

    public boolean asteroidRcs() {
        return entityData.get(ASTEROID_RCS);
    }

    boolean emptyGuidance() {
        return guidanceCell() != null && guidanceChip().isEmpty();
    }

    @Nullable
    RocketStructure.Cell guidanceCell() {
        for (RocketStructure.Cell cell : structure.cells)
            if (cell.state().getBlock() instanceof RocketPartBlock part && part.kind == RocketPartBlock.Kind.GUIDANCE)
                return cell;
        return null;
    }

    static boolean isItemPort(RocketStructure.Cell cell) {
        return cell.state().getBlock() instanceof PortBlock port
                && (port.kind() == MachinePorts.Kind.ITEM_INPUT || port.kind() == MachinePorts.Kind.ITEM_OUTPUT);
    }

    List<RocketStructure.Cell> inventoryCells() {
        if (inventoryCellsOf != structure) {
            inventoryCells = structure.cells.stream()
                    .filter(cell -> PackedInventory.create(cell, registryAccess()) != null)
                    .toList();
            inventoryCellsOf = structure;
        }
        return inventoryCells;
    }

    public boolean enginesActive() {
        if (entityData.get(COASTING)) return false;
        if (flight() == 1) return true;
        if (flight() != 2 || !AdvancedRocketryConfig.automaticRetroRockets()) return false;
        return tilt() > 0 ? tilt() < RocketAttitude.FLAT : getY() < 300;
    }

    public boolean protectedFlight() {
        return FlightOwnership.protects(this);
    }

    public float tilt() {
        return flight() == 3 || asteroidRcs() ? RocketAttitude.FLAT : entityData.get(TILT);
    }

    public float tilt(float partialTick) {
        return Float.isNaN(tiltShown) ? tilt() : Mth.lerp(partialTick, tiltShownOld, tiltShown);
    }

    public float heading(float yaw, float tilt) {
        return flight() == 3 || asteroidRcs() ? yaw : RocketAttitude.heading(yaw, tilt);
    }

    public Vec3 rotated(Vec3 local) {
        Quaterniondc attitude = attitude(1);
        if (attitude != null)
            return OrbitalMotion.rotate(attitude, RocketAttitude.rotate(local, RocketAttitude.FLAT, 0));
        float tilt = tilt(1);
        return RocketAttitude.rotate(local, tilt, heading(getYRot(), tilt));
    }

    double uprightHeight(ServerLevel level) {
        int reach = (int) Math.ceil(hullClearance().radius) + 1;
        int top = landingY;
        for (int x = blockPosition().getX() - reach; x <= blockPosition().getX() + reach; x++)
            for (int z = blockPosition().getZ() - reach; z <= blockPosition().getZ() + reach; z++)
                if (level.hasChunk(x >> 4, z >> 4))
                    top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
        return top - landingY + Math.max(4d, Math.max(structure.width, structure.depth) / 2d + 2);
    }

    void tiltForLanding(ServerLevel level) {
        float tilt = entityData.get(TILT);
        if (tilt <= 0) return;
        poweredLanding = true;
        if (tilt >= RocketAttitude.FLAT && tickCount % 5 == 0 || Double.isNaN(uprightHeight))
            uprightHeight = uprightHeight(level);
        entityData.set(
                TILT,
                Math.min(tilt, RocketAttitude.step(tilt, RocketAttitude.descent(getY() - landingY, uprightHeight))));
    }

    private HullClearance hullClearance() {
        if (hullClearanceOf != structure) {
            hullClearance = new HullClearance(structure);
            hullClearanceOf = structure;
        }
        return hullClearance;
    }

    private HullClearance.Pose pose(double y, float tilt) {
        return new HullClearance.Pose(new Vec3(getX(), y, getZ()), tilt, getYRot());
    }

    void tiltForAscent(ServerLevel level, double previousY) {
        float tilt = entityData.get(TILT);
        float target = RocketAttitude.ascent(getY(), launchY, transferHeight);
        float rate =
                Math.max(RocketAttitude.MAX_STEP, target - RocketAttitude.ascent(previousY, launchY, transferHeight));
        target = Math.min(target, tilt + rate);
        if (target <= 0) return;
        HullClearance.Pose from = pose(previousY, tilt);
        if (hullClearance().strikes(level, from, pose(getY(), target)))
            target = hullClearance().strikes(level, from, pose(getY(), tilt)) ? RocketAttitude.step(tilt, 0) : tilt;
        entityData.set(TILT, target);
    }

    double clearDescent(ServerLevel level, float previousTilt, double nextY) {
        if (previousTilt <= 0) return nextY;
        HullClearance hull = hullClearance();
        HullClearance.Pose from = pose(getY(), previousTilt);
        if (!hull.strikes(level, from, pose(nextY, entityData.get(TILT))) || hull.overlaps(level, from)) return nextY;
        float upright = RocketAttitude.step(previousTilt, 0);
        double[] heights = {getY(), getY() + CLIMB, getY() + CLIMB};
        float[] tilts = {upright, upright, previousTilt};
        for (int option = 0; option < heights.length; option++) {
            if (hull.strikes(level, from, pose(heights[option], tilts[option]))) continue;
            entityData.set(TILT, tilts[option]);
            verticalSpeed = 0;
            return heights[option];
        }
        return nextY;
    }

    public int propellant() {
        return propellant;
    }

    public int monitorFuel() {
        return propellant;
    }

    public int monitorCapacity() {
        return structure.capacity;
    }

    public int monitorVelocity() {
        return (int) Math.round((getY() - yo) * 100);
    }

    public double relativeHeight() {
        int ground = level().getHeight(
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        blockPosition().getX(),
                        blockPosition().getZ());
        return Math.clamp((getY() - ground) / Math.max(1d, transferHeight - ground), 0, 1);
    }

    public static boolean occupiesLandingColumn(ServerLevel level, AABB column, @Nullable RocketEntity requester) {
        return TRANSIT.active()
                .anyMatch(rocket -> rocket != requester
                        && !rocket.isRemoved()
                        && rocket.level() == level
                        && rocket.getBoundingBox().intersects(column));
    }

    public BlockPos selectedLandingPad(long stationId) {
        var cell = guidanceCell();
        if (cell == null) return null;
        var pads = cell.data().getCompoundOrEmpty("station_landing_pads");
        return pads.contains(Long.toString(stationId))
                ? BlockPos.of(pads.getLongOr(Long.toString(stationId), 0L))
                : null;
    }

    public boolean selectLandingPad(@Nullable BlockPos pos) {
        if (!(level() instanceof ServerLevel level) || flight() != 0) return false;
        var chip = guidanceChip();
        if (!chip.is(OrbitalRegistry.STATION_CHIP.get())) return false;
        long id = StationLink.read(chip);
        var galaxy = GalaxyData.get(level.getServer());
        var station = galaxy.stations.get(id);
        if (station == null || !station.deployed) return false;
        if (pos != null
                && (!station.landingPads.containsKey(pos.asLong())
                        || !LandingPadLogic.available(
                                PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID)),
                                pos,
                                this))) return false;
        var cell = guidanceCell();
        if (cell == null) return false;
        var pads = cell.data().getCompoundOrEmpty("station_landing_pads");
        if (pos == null) pads.remove(Long.toString(id));
        else pads.putLong(Long.toString(id), pos.asLong());
        cell.data().put("station_landing_pads", pads);
        return true;
    }

    public void cycleConsoleDestination() {
        if (!(level() instanceof ServerLevel level)
                || flight() != 0
                || !guidanceChip().isEmpty()) return;
        structure.destination =
                GuidanceComputer.nextDestination(level, blockPosition(), structure.destination, structure.guidance);
        if (structure.destination != GalaxyData.SPACE_ID) structure.stationId = 0;
    }

    public int selectedGas() {
        return selectedGas;
    }

    public BlockPos missionOrigin() {
        return deployable && flight() != 0 ? BlockPos.containing(launchX, launchY, launchZ) : blockPosition();
    }

    public int moveCargoItems(ItemStackHandler station, boolean unload) {
        return RocketCargo.moveItems(this, station, unload);
    }

    public boolean cargoComplete(boolean fluid, boolean unload) {
        return RocketCargo.complete(this, fluid, unload);
    }

    public int moveCargoFluid(FluidTank station, boolean unload) {
        return RocketCargo.moveFluid(this, station, unload);
    }

    public ItemStack guidanceChip() {
        var cell = guidanceCell();
        if (cell == null) return ItemStack.EMPTY;
        ItemStackHandler inventory = new ItemStackHandler(1);
        TagIo.load(inventory, registryAccess(), cell.data().getCompoundOrEmpty("guidance_inventory"));
        return inventory.getStackInSlot(0).copy();
    }

    public boolean setGuidanceChip(ItemStack chip) {
        if (flight() != 0 || !chip.isEmpty() && !GuidanceComputer.accepts(chip)) return false;
        var cell = guidanceCell();
        if (cell == null) return false;
        ItemStackHandler inventory = new ItemStackHandler(1);
        inventory.setStackInSlot(0, chip.copyWithCount(chip.isEmpty() ? 0 : 1));
        cell.data().put("guidance_inventory", TagIo.save(inventory, registryAccess()));
        if (PlanetIdChipItem.programmed(chip)) {
            structure.destination = PlanetIdChipItem.planet(chip);
            structure.stationId = 0;
        } else if (chip.is(OrbitalRegistry.STATION_CHIP.get())) {
            structure.destination = GalaxyData.SPACE_ID;
            structure.stationId = StationLink.read(chip);
        }
        if (level() instanceof ServerLevel server) {
            var route = GuidanceComputer.route(server, chip, blockPosition());
            if (route != null) {
                structure.destination = route.planet();
                structure.stationId = route.stationId();
            }
        }
        return true;
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (duplicate) return;
        if (!arriving && level() instanceof ServerLevel server && alreadyExists(server)) {
            duplicate = true;
            return;
        }
        transit.added();
    }

    boolean suspended() {
        return ownershipProblem != null || seamless.suspended();
    }

    boolean enter(ServerLevel level) {
        arriving = true;
        try {
            return level.addFreshEntity(this);
        } finally {
            arriving = false;
        }
    }

    void supersede() {
        reject();
        discard();
    }

    void reject() {
        duplicate = true;
    }

    private boolean alreadyExists(ServerLevel server) {
        return loaded(server.getServer(), getUUID()) != null
                || MiningMission.active(server, getUUID())
                || missionSource != null && returning(server.getServer(), missionSource) != null;
    }

    @Nullable
    @Override
    public Entity teleport(TeleportTransition transition) {
        ServerLevel destination = transition.newLevel();
        if (!(level() instanceof ServerLevel source) || isRemoved()) return super.teleport(transition);
        if (destination == source) {
            ChunkPos arrival = ChunkPos.containing(BlockPos.containing(transition.position()));
            source.getChunk(arrival.x(), arrival.z());
            TicketedTransit.keepLoaded(source, arrival);
            return super.teleport(transition);
        }
        List<Entity> riders = List.copyOf(getPassengers());
        if (!CommonHooks.onTravelToDimension(this, destination.dimension())) return null;
        for (Entity rider : riders) if (!CommonHooks.onTravelToDimension(rider, destination.dimension())) return null;
        if (!(getType().create(destination, EntitySpawnReason.DIMENSION_TRAVEL) instanceof RocketEntity arrived))
            return null;
        stopRiding();
        ejectPassengers();
        arrived.restoreFrom(this);
        arrived.teleportSetPosition(
                PositionMoveRotation.of(this), PositionMoveRotation.of(transition), transition.relatives());
        if (!arrived.enter(destination)) {
            for (Entity rider : riders) rider.startRiding(this, true, false);
            return null;
        }
        for (UUID id : arrived.awaitingCrew) arrived.leftBehind.putIfAbsent(id, source.dimension());
        removeAfterChangingDimensions();
        for (Entity rider : riders) {
            Entity moved = rider.teleport(calculatePassengerTransition(transition, rider));
            if (moved != null) moved.startRiding(arrived, true, false);
            else rider.teleportTo(getX(), findLandingHeight(source), getZ());
        }
        source.resetEmptyTime();
        destination.resetEmptyTime();
        transition.postTeleportTransition().onTransition(arrived);
        teleportSpectators(transition, source);
        return arrived;
    }

    @Override
    public boolean shouldBeSaved() {
        if (duplicate) return false;
        RemovalReason reason = getRemovalReason();
        if (reason != null && !reason.shouldSave()) return false;
        return !isPassenger();
    }

    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (passenger instanceof Player player) {
            awaitingCrew.remove(passenger.getUUID());
            leftBehind.remove(passenger.getUUID());
            if (gaveUp(player)) passenger.getPersistentData().remove(GAVE_UP);
            crewWait = 0;
            keepSeats();
        }
    }

    void claimSeats() {
        for (Entity passenger : getPassengers())
            if (passenger instanceof Player && !seatOrder.contains(passenger.getUUID()))
                seatOrder.add(passenger.getUUID());
    }

    private void keepSeats() {
        if (level().isClientSide() || seatOrder.isEmpty()) return;
        List<Entity> seated = new ArrayList<>(getPassengers());
        seated.sort(Comparator.comparingInt(passenger -> {
            int seat = seatOrder.indexOf(passenger.getUUID());
            return seat < 0 ? Integer.MAX_VALUE : seat;
        }));
        passengers = ImmutableList.copyOf(seated);
    }

    private boolean adrift() {
        return flight() == 3
                && navigation != null
                && navigation.orbital
                && getPassengers().stream().noneMatch(Player.class::isInstance);
    }

    boolean holdForCrew(ServerLevel level) {
        if (awaitingCrew.isEmpty() || flight() == 0) {
            seatParkedCrew(level);
            if (!adrift()) {
                crewWait = 0;
                return false;
            }
            if (++crewWait < ADRIFT_TICKS) return false;
            crewWait = 0;
            RocketTransfer.sendHome(this, level);
            return true;
        }
        for (UUID id : List.copyOf(awaitingCrew)) {
            ServerPlayer member = level.getServer().getPlayerList().getPlayer(id);
            if (member == null || !member.isAlive()) continue;
            awaitingCrew.remove(id);
            seat(member, level, leftBehind.remove(id));
        }
        if (getPassengers().stream().anyMatch(Player.class::isInstance)) {
            crewWait = 0;
            return false;
        }
        boolean orbiting = flight() == 3 && navigation != null && navigation.orbital;
        if (awaitingCrew.isEmpty()) {
            crewWait = 0;
            if (orbiting) RocketTransfer.sendHome(this, level);
            else abortTransfer(level);
            return true;
        }
        if (orbiting) return true;
        if (++crewWait > CREW_WAIT_TICKS) {
            awaitingCrew.clear();
            leftBehind.clear();
            crewWait = 0;
            abortTransfer(level);
        }
        return true;
    }

    private void seatParkedCrew(ServerLevel level) {
        for (UUID id : List.copyOf(awaitingCrew)) {
            ServerPlayer member = level.getServer().getPlayerList().getPlayer(id);
            if (member == null || !member.isAlive()) continue;
            awaitingCrew.remove(id);
            ResourceKey<Level> left = leftBehind.remove(id);
            if (left != null && member.level() != level) {
                seat(member, level, left);
                continue;
            }
            if (member.level() == level
                    && !member.isPassenger()
                    && canAddPassenger(member)
                    && getBoundingBox().inflate(PARKED_REACH).contains(member.position()))
                member.startRiding(this, true, false);
        }
    }

    private void seatReturningCrew(ServerLevel level) {
        if (flight() == 0) return;
        for (UUID id : List.copyOf(awaitingCrew)) {
            ServerPlayer member = level.getServer().getPlayerList().getPlayer(id);
            if (member == null
                    || !member.isAlive()
                    || member.level() != level
                    || member.isPassenger()
                    || gaveUp(member)) continue;
            member.teleportTo(getX(), getY(), getZ());
            member.startRiding(this, true, false);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (!level().isClientSide() && !duplicate && reason.shouldDestroy()) {
            transit.removed();
            FlightOwnership.destroyed(this);
        }
    }

    private void seat(ServerPlayer member, ServerLevel level, @Nullable ResourceKey<Level> left) {
        if (member.isPassenger() || gaveUp(member)) return;
        boolean parked = flight() == 0;
        boolean elsewhere = member.level() != level;
        if (elsewhere
                ? !member.level().dimension().equals(left) || parked && member.tickCount >= RECONNECT_TICKS
                : parked) return;
        if (!canAddPassenger(member)) {
            setDown(member);
            return;
        }
        if (elsewhere)
            member.teleportTo(level, getX(), getY(), getZ(), Set.of(), member.getYRot(), member.getXRot(), true);
        if (member.level() != level) {
            setDown(member);
            return;
        }
        member.teleportTo(getX(), getY(), getZ());
        member.startRiding(this, true, true);
    }

    boolean gaveUp(Player member) {
        CompoundTag data = member.getPersistentData();
        return data.contains(GAVE_UP) && getUUID().equals(TagIo.uuid(data, GAVE_UP))
                || member.tickCount >= RECONNECT_TICKS
                        && data.contains(LEFT_ROCKET)
                        && getUUID().equals(TagIo.uuid(data, LEFT_ROCKET));
    }

    private static void setDown(ServerPlayer player) {
        if (player.tickCount >= RECONNECT_TICKS || !(player.level() instanceof ServerLevel level)) return;
        BlockPos position = player.blockPosition();
        int x = position.getX(), z = position.getZ(), ground;
        boolean unsupported = nothingBelow(level, player);
        if (LandingFloatLogic.isVoid(level, x, z)) {
            GalaxyData galaxy = GalaxyData.get(level.getServer());
            Station station = StationLogic.at(galaxy, level, position);
            if (station == null && StationLogic.inSpace(galaxy, level)) {
                sendToRespawn(player);
                return;
            }
            ground = station == null ? LandingFloatLogic.voidLandingHeight(level) : station.y + 1;
            unsupported = LandingFloatLogic.placeIfNeeded(level, x + .5, z + .5, ground, 1, 1) || unsupported;
        } else {
            ground = LandingFloatLogic.groundHeight(level, x, z, 2);
            LandingFloatLogic.placeIfNeeded(level, x + .5, z + .5, ground, 1, 1);
        }
        if (ground >= player.getY() && !unsupported) {
            player.resetFallDistance();
            return;
        }
        BlockPos support = new BlockPos(x, ground - 1, z);
        while (support.getY() < level.getMaxY() && !standable(level, support, player)) support = support.above();
        if (!standable(level, support, player)) {
            sendToRespawn(player);
            return;
        }
        if (!holds(level, support, player)) {
            level.setBlock(support, RocketRegistry.LANDING_FLOAT.get().defaultBlockState(), 3);
            unsupported = true;
        }
        ground = support.getY() + 1;
        if (ground < player.getY() || unsupported) player.teleportTo(player.getX(), ground, player.getZ());
        player.resetFallDistance();
    }

    public static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity().getPersistentData().contains(LEFT_ROCKET))
            RETURNING.add(event.getEntity().getUUID());
    }

    private static void sendToRespawn(ServerPlayer player) {
        player.teleport(player.findRespawnPositionAndUseSpawnBlock(true, TeleportTransition.DO_NOTHING));
        player.resetFallDistance();
    }

    private static boolean standable(ServerLevel level, BlockPos support, ServerPlayer player) {
        return (level.getBlockState(support).isAir() || holds(level, support, player))
                && level.noCollision(
                        player,
                        player.getDimensions(player.getPose())
                                .makeBoundingBox(player.getX(), support.getY() + 1, player.getZ()));
    }

    private static boolean nothingBelow(ServerLevel level, ServerPlayer player) {
        BlockPos position = player.blockPosition();
        if (level.getBlockState(position).is(RocketRegistry.LANDING_FLOAT.get())) return true;
        for (int y = position.getY(); y >= level.getMinY(); y--)
            if (holds(level, position.atY(y), player) || liquid(level.getBlockState(position.atY(y)))) return false;
        return true;
    }

    private static boolean liquid(BlockState state) {
        FluidState fluid = state.getFluidState();
        return state.getBlock() instanceof LiquidBlock && (fluid.is(FluidTags.WATER) || fluid.is(FluidTags.LAVA));
    }

    private static boolean holds(ServerLevel level, BlockPos pos, ServerPlayer player) {
        double x = player.getX() - pos.getX(), z = player.getZ() - pos.getZ(), half = player.getBbWidth() / 2;
        AABB feet = new AABB(x - half, 0, z - half, x + half, 2, z + half);
        return level.getBlockState(pos).getCollisionShape(level, pos).toAabbs().stream()
                .anyMatch(feet::intersects);
    }

    private static boolean inOpenSpace(ServerPlayer player) {
        GalaxyData galaxy = GalaxyData.get(player.level().getServer());
        return StationLogic.inSpace(galaxy, player.level())
                && StationLogic.at(galaxy, player.level(), player.blockPosition()) == null;
    }

    private static void settleReturningRiders(MinecraftServer server) {
        for (UUID id : List.copyOf(RETURNING)) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            CompoundTag data = player == null ? new CompoundTag() : player.getPersistentData();
            if (player == null || !data.contains(LEFT_ROCKET) || player.isPassenger() || !player.isAlive()) {
                RETURNING.remove(id);
                continue;
            }
            RocketEntity rocket = loaded(server, TagIo.uuid(data, LEFT_ROCKET));
            if (rocket == null && player.tickCount < SPACE_WAIT_TICKS && inOpenSpace(player)) continue;
            RETURNING.remove(id);
            if (rocket != null && rocket.level() instanceof ServerLevel level && rocket.awaitingCrew.remove(id))
                rocket.seat(player, level, rocket.leftBehind.remove(id));
            if (!player.isPassenger()) setDown(player);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        transit.removed();
        RemovalReason reason = getRemovalReason();
        if (!level().isClientSide() && !duplicate && reason != null && reason.shouldDestroy())
            FlightOwnership.destroyed(this);
        super.onRemovedFromLevel();
    }

    public static void serverStopped(ServerStoppedEvent event) {
        TRANSIT.clear();
        TransferSaves.clear();
        RETURNING.clear();
    }

    public static void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        CompoundTag data = event.getEntity().getPersistentData();
        if (event.getEntity().getVehicle() instanceof RocketEntity ship && ship.flight() != 0) {
            if (ship.gaveUp(event.getEntity())) data.remove(GAVE_UP);
            TagIo.putUuid(data, LEFT_ROCKET, ship.getUUID());
        } else if (data.contains(LEFT_ROCKET) && !RETURNING.remove(id)) {
            TagIo.putUuid(data, GAVE_UP, TagIo.uuid(data, LEFT_ROCKET));
            data.remove(LEFT_ROCKET);
        }
        if (event.getEntity().getVehicle() instanceof RocketEntity rocket && !rocket.awaitingCrew.contains(id))
            rocket.awaitingCrew.add(id);
    }

    static Stream<RocketEntity> loaded(MinecraftServer server) {
        return TRANSIT.active()
                .filter(rocket -> !rocket.isRemoved() && rocket.level().getServer() == server);
    }

    static void protectPassengers(EntityInvulnerabilityCheckEvent event) {
        boolean inFlight = event.getEntity().getVehicle() instanceof RocketEntity rocket && rocket.flight() != 0;
        if (inFlight && event.getSource().is(DamageTypes.IN_WALL)) event.setInvulnerable(true);
    }

    @Nullable
    static RocketEntity loaded(MinecraftServer server, UUID id) {
        return TRANSIT.active()
                .filter(rocket -> !rocket.isRemoved()
                        && rocket.getUUID().equals(id)
                        && rocket.level().getServer() == server)
                .findFirst()
                .orElse(null);
    }

    public static boolean returned(MinecraftServer server, @Nullable UUID source) {
        return source != null && returning(server, source) != null;
    }

    @Nullable
    static RocketEntity returning(MinecraftServer server, UUID source) {
        return TRANSIT.active()
                .filter(rocket -> !rocket.isRemoved()
                        && rocket.returnedFrom(source)
                        && rocket.level().getServer() == server)
                .findFirst()
                .orElse(null);
    }

    public void initialize(RocketStructure structure, BlockPos origin) {
        this.structure = structure;
        snapTo(origin.getX() + structure.width / 2d, origin.getY(), origin.getZ() + structure.depth / 2d, 0, 0);
        RocketStructure.StoredFuel stored = structure.storedFuel(registryAccess());
        primaryFluid = stored.primaryFluid();
        propellant = Math.clamp(stored.primaryAmount(), 0, Math.max(0, structure.capacity));
        syncShip();
        refreshDimensions();
    }

    void syncShip() {
        entityData.set(SHIP, structure.clientSave(registryAccess()));
    }

    public void initializeDeployable(RocketStructure structure, BlockPos origin, Direction forwardDirection) {
        initialize(structure, origin);
        deployable = true;
        this.forwardDirection = forwardDirection;
    }

    public void linkBuilder(BlockPos position) {
        builderPos = position.immutable();
    }

    public boolean belongsToBuilder(BlockPos position) {
        return position.equals(builderPos);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (accessor.equals(NAVIGATION) && level().isClientSide()) {
            SpaceNavigation synced = navigation();
            attitudeSynced = synced != null && synced.orbital ? synced.attitude : null;
        }
        if (structure != null && accessor.equals(NAVIGATION) && attitude() != null) setBoundingBox(makeBoundingBox());
        if (structure != null && (accessor.equals(FLIGHT) || accessor.equals(ASTEROID_RCS) || accessor.equals(TILT)))
            setBoundingBox(makeBoundingBox());
        if (accessor.equals(SHIP)
                && level().isClientSide()
                && !entityData.get(SHIP).isEmpty()) {
            structure = RocketStructure.load(entityData.get(SHIP));
            refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (structure == null) return super.getDimensions(pose);
        return EntityDimensions.scalable(Math.max(structure.width, structure.depth), structure.height);
    }

    @Override
    protected AABB makeBoundingBox(Vec3 position) {
        if (structure == null) return super.makeBoundingBox(position);
        AABB local = cellBounds();
        Quaterniondc attitude = attitude();
        if (attitude != null)
            return RocketAttitude.bounds(
                            local,
                            corner -> OrbitalMotion.rotate(
                                    attitude, RocketAttitude.rotate(corner, RocketAttitude.FLAT, 0)))
                    .move(position.x, position.y, position.z);
        float tilt = tilt();
        if (tilt <= 0) return local.move(position.x, position.y, position.z);
        if (flight() != 3 && !asteroidRcs())
            return RocketAttitude.bounds(local, tilt, heading(getYRot(), tilt))
                    .move(position.x, position.y, position.z);
        double minX = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (double x : new double[] {local.minX, local.maxX})
            for (double z : new double[] {local.minY, local.maxY}) {
                Vec3 corner = new Vec3(x, 0, z).yRot((float) -Math.toRadians(getYRot()));
                minX = Math.min(minX, corner.x);
                maxX = Math.max(maxX, corner.x);
                minZ = Math.min(minZ, corner.z);
                maxZ = Math.max(maxZ, corner.z);
            }
        return new AABB(
                position.x + minX,
                position.y - local.maxZ,
                position.z + minZ,
                position.x + maxX,
                position.y - local.minZ,
                position.z + maxZ);
    }

    public AABB cellBounds() {
        return cellBounds(structure);
    }

    static AABB cellBounds(RocketStructure structure) {
        double halfWidth = structure.width / 2d;
        double halfDepth = structure.depth / 2d;
        if (structure.cells.isEmpty())
            return new AABB(-halfWidth, 0, -halfDepth, halfWidth, structure.height, halfDepth);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (RocketStructure.Cell cell : structure.cells) {
            BlockPos pos = cell.position();
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        return new AABB(minX - halfWidth, minY, minZ - halfDepth, maxX + 1 - halfWidth, maxY + 1, maxZ + 1 - halfDepth);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < structure.seats;
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction callback) {
        int index = getPassengers().indexOf(passenger);
        List<RocketStructure.Cell> seats = structure.cells.stream()
                .filter(cell -> cell.state().getBlock() instanceof RocketPartBlock part
                        && part.kind == RocketPartBlock.Kind.SEAT)
                .toList();
        if (index >= 0 && index < seats.size()) {
            BlockPos seat = seats.get(index).position();
            Quaterniondc attitude = attitude(1);
            if (attitude != null) {
                Vec3 eye = new Vec3(0, passenger.getEyeHeight(), 0);
                Vec3 offset = rotated(new Vec3(
                                -structure.width / 2d + seat.getX() + .5,
                                seat.getY() + .5,
                                -structure.depth / 2d + seat.getZ() + .5))
                        .add(OrbitalMotion.rotate(attitude, eye))
                        .subtract(eye);
                callback.accept(passenger, getX() + offset.x, getY() + offset.y, getZ() + offset.z);
                return;
            }
            if (flight() == 3 || asteroidRcs()) {
                Vec3 offset = new Vec3(
                                -structure.width / 2d + seat.getX() + .5,
                                seat.getY() + .5,
                                -structure.depth / 2d + seat.getZ() + .5)
                        .xRot((float) -Math.PI / 2)
                        .yRot((float) -Math.toRadians(getYRot()));
                callback.accept(passenger, getX() + offset.x, getY() + offset.y, getZ() + offset.z);
                return;
            }
            float tilt = tilt(1);
            if (tilt > 0) {
                double upright = RocketPartBlock.SEAT_HEIGHT - passenger.getVehicleAttachmentPoint(this).y;
                Vec3 offset = rotated(new Vec3(
                        -structure.width / 2d + seat.getX() + .5,
                        seat.getY() + Mth.lerp(tilt / RocketAttitude.FLAT, upright, .5),
                        -structure.depth / 2d + seat.getZ() + .5));
                callback.accept(passenger, getX() + offset.x, getY() + offset.y, getZ() + offset.z);
                return;
            }
            callback.accept(
                    passenger,
                    getX() - structure.width / 2d + seat.getX() + .5,
                    getY() + seat.getY() + RocketPartBlock.SEAT_HEIGHT - passenger.getVehicleAttachmentPoint(this).y,
                    getZ() - structure.depth / 2d + seat.getZ() + .5);
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        if (player.getItemInHand(hand)
                        .is(ProcessingRegistry.PART_ITEMS.get("atm_analyzer").get())
                && structure.intakePower > 0) {
            if (level() instanceof ServerLevel serverLevel && GasMission.possible(serverLevel, this)) {
                Planet giant = GasMission.giant(serverLevel, this);
                if (giant != null) {
                    var gases = GasGiantGases.harvestable(giant);
                    selectedGas = (selectedGas + 1) % gases.size();
                    player.sendOverlayMessage(
                            Texts.translate("message.adv_rocketry.rocket.collecting", gases.get(selectedGas)));
                }
            }
            return InteractionResult.SUCCESS;
        }
        if (player.getItemInHand(hand).getItem() instanceof LinkerItem) {
            if (!level().isClientSide()) {
                ItemStack linker = player.getItemInHand(hand);
                LinkTarget data = LinkerItem.target(linker);
                if (data.position().isPresent()
                        && data.position().get().dimension().equals(level().dimension())
                        && level().getBlockEntity(data.position().get().pos()) instanceof RocketInfrastructure port) {
                    if (!port.link(this)) {
                        player.sendOverlayMessage(
                                Component.translatable("message.adv_rocketry.rocket.rocket_must_be_landed_and_within"));
                        return InteractionResult.FAIL;
                    }
                    LinkerItem.setTarget(linker, LinkTarget.EMPTY);
                    player.sendOverlayMessage(
                            Component.translatable("message.adv_rocketry.rocket.rocket_infrastructure_linked"));
                    return InteractionResult.SUCCESS;
                }
                LinkerItem.setTarget(linker, data.withRocket(getUUID()));
                player.sendOverlayMessage(Texts.translate("message.adv_rocketry.rocket.selected_rocket", getUUID()));
            }
            return InteractionResult.SUCCESS;
        }
        if (level().isClientSide()) {
            if (FluidUtil.tryEmptyContainer(player.getItemInHand(hand), fluids, Integer.MAX_VALUE, player, false)
                    .isSuccess()) return InteractionResult.SUCCESS;
        } else if (FluidUtil.interactWithFluidHandler(player, hand, fluids)) return InteractionResult.SUCCESS;
        if (!player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
        if (!level().isClientSide()) {
            if ((player.isShiftKeyDown() || structure.seats == 0)
                    && flight() == 0
                    && player instanceof ServerPlayer serverPlayer) RocketConsoleMenu.open(serverPlayer, this, 0);
            else if (!player.startRiding(this))
                player.sendOverlayMessage(
                        Component.translatable("message.adv_rocketry.rocket.the_rocket_needs_an_available_seat"));
        }
        return InteractionResult.SUCCESS;
    }

    public boolean launch(Player pilot) {
        if (getFirstPassenger() != pilot) return false;
        return beginLaunch(pilot);
    }

    public boolean launchFrom(RocketBlockEntity builder) {
        if (builderPos == null
                || !builderPos.equals(builder.getBlockPos())
                || builder.getLevel() != level()
                || !getPassengers().isEmpty()) return false;
        return beginLaunch(null);
    }

    public boolean launchFromMonitor() {
        return getPassengers().isEmpty() && beginLaunch(null);
    }

    private boolean beginLaunch(@Nullable Player pilot) {
        if (refuseSuspended(pilot) || !RocketLaunch.begin(this, pilot)) return false;
        boolean guarded = freeLaunch && FlightOwnership.protects(this);
        if (pilot == null || guarded) {
            awaitingCrew.clear();
            leftBehind.clear();
        }
        if (guarded) claimSeats();
        return true;
    }

    @Override
    public void tick() {
        if (duplicate) {
            discard();
            return;
        }
        if (level().isClientSide()) {
            tiltShownOld = Float.isNaN(tiltShown) ? tilt() : tiltShown;
            tiltShown = tilt();
            attitudeShownOld = attitudeShown == null ? attitudeSynced : attitudeShown;
            attitudeShown = attitudeSynced;
            if (attitudeShown == null) attitudeShownOld = null;
        }
        super.tick();
        if (level().isClientSide()) return;
        if (!(level() instanceof ServerLevel serverLevel)) return;
        leaving.tick(this, serverLevel);
        transit.ticked(serverLevel);
        transit.update();
        if (FlightOwnership.holds(this)) return;
        if (flight() == 0) seatOrder.clear();
        if (suspended()) {
            seatReturningCrew(serverLevel);
            return;
        }
        if (flight() != 0 && tickCount % 20 == 0) FlightApproach.showTerrain(this, serverLevel, getX(), getZ());
        if (holdForCrew(serverLevel) || arrivalWait.holds(this)) return;
        LegacyFlight.tick(this, serverLevel);
    }

    void leaveForMission(ServerLevel level) {
        leftForMission = true;
        ChunkPos chunk = chunkPosition();
        ChunkPos launch = deployable ? ChunkPos.containing(BlockPos.containing(launchX, launchY, launchZ)) : chunk;
        if (launch.equals(chunk)) TransferSaves.missionStarted(level, chunk);
        else TransferSaves.missionStarted(level, chunk, launch);
        discard();
    }

    public static void tickUnscheduled(MinecraftServer server) {
        TRANSIT.tickUnscheduled(server);
        settleReturningRiders(server);
    }

    boolean enoughFuel(int fuelPoints) {
        return RocketFuelRegistry.availablePoints(propellant, primaryFuelCarry, structure.fuel, primaryFluid) + 1e-9
                >= fuelPoints;
    }

    void updateNuclearThrust() {
        if (structure.fuel != RocketPartBlock.Fuel.NUCLEAR) return;
        int thrust = structure.nuclearThrust(primaryFluid);
        if (structure.thrust != thrust) {
            structure.thrust = thrust;
            syncShip();
        }
    }

    boolean burnFuel(int fuelPoints) {
        if (!enoughFuel(fuelPoints)) return false;
        double primaryCost =
                RocketFuelRegistry.unroundedCost(fuelPoints, primaryFuelCarry, structure.fuel, primaryFluid);
        int primaryDrain = (int) Math.floor(primaryCost + 1e-9);
        propellant -= primaryDrain;
        primaryFuelCarry = Math.max(0, primaryCost - primaryDrain);
        return true;
    }

    ItemStack miningChip() {
        ItemStack chip = guidanceChip();
        return AsteroidChipItem.programmed(chip) ? chip : null;
    }

    private void writeState(CompoundTag tag) {
        tag.put("ship", structure.save(true));
        tag.putInt("propellant", propellant);
        tag.putString("primary_fluid", primaryFluid.toString());
        tag.putDouble("primary_fuel_carry", primaryFuelCarry);
        tag.putInt("selected_gas", selectedGas);
        tag.putBoolean("deployable", deployable);
        tag.putString("forward_direction", forwardDirection.getName());
        if (launchPlanet != Integer.MIN_VALUE) tag.putInt("launch_planet", launchPlanet);
        tag.putDouble("launch_x", launchX);
        tag.putDouble("launch_y", launchY);
        tag.putDouble("launch_z", launchZ);
        if (builderPos != null) tag.putLong("builder_pos", builderPos.asLong());
        ListTag cargo = new ListTag();
        for (ItemStack stack : missionCargo) cargo.add(TagIo.save(stack, registryAccess()));
        tag.put("mission_cargo", cargo);
        LegacyStacks.mark(tag);
    }

    private void readState(CompoundTag tag) {
        RocketStructure.migrateLegacy(tag);
        structure = RocketStructure.load(tag.getCompoundOrEmpty("ship"));
        propellant = Math.clamp(tag.getIntOr("propellant", 0), 0, structure.capacity);
        primaryFluid = savedFluid(tag, "primary_fluid", structure.fuel);
        primaryFuelCarry = Math.clamp(tag.getDoubleOr("primary_fuel_carry", 0D), 0, 1);
        selectedGas = tag.getIntOr("selected_gas", 0);
        deployable = tag.getBooleanOr("deployable", false);
        Direction direction = Direction.byName(tag.getStringOr("forward_direction", ""));
        forwardDirection = direction != null && direction.getAxis().isHorizontal() ? direction : Direction.NORTH;
        launchPlanet = tag.contains("launch_planet") ? tag.getIntOr("launch_planet", 0) : Integer.MIN_VALUE;
        launchX = tag.getDoubleOr("launch_x", 0D);
        launchY = tag.contains("launch_y") ? tag.getDoubleOr("launch_y", 0D) : getY();
        launchZ = tag.getDoubleOr("launch_z", 0D);
        builderPos = tag.contains("builder_pos") ? BlockPos.of(tag.getLongOr("builder_pos", 0L)) : null;
        missionCargo.clear();
        for (Tag entry : tag.getListOrEmpty("mission_cargo"))
            TagIo.parseItem(registryAccess(), entry).ifPresent(missionCargo::add);
    }

    public CompoundTag miningSnapshot() {
        CompoundTag tag = new CompoundTag();
        TagIo.putUuid(tag, "source_rocket", getUUID());
        writeState(tag);
        tag.putDouble("y", getY());
        tag.putDouble("x", getX());
        tag.putDouble("z", getZ());
        return tag;
    }

    public static RocketEntity returnFromMission(ServerLevel level, CompoundTag mission, List<ItemStack> harvest) {
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.TRIGGERED);
        if (rocket == null) throw new IllegalStateException("Rocket entity registration failed");
        rocket.missionSource = TagIo.hasUuid(mission, "source_rocket") ? TagIo.uuid(mission, "source_rocket") : null;
        rocket.readState(mission);
        rocket.missionCargo.addAll(harvest);
        double x = mission.getDoubleOr("x", 0D), z = mission.getDoubleOr("z", 0D);
        if (rocket.deployable && mission.contains("launch_y")) {
            rocket.entityData.set(FLIGHT, 2);
            rocket.syncShip();
            rocket.setPos(
                    rocket.launchX + rocket.forwardDirection.getStepX() * 64d,
                    mission.getDoubleOr("y", 0D),
                    rocket.launchZ + rocket.forwardDirection.getStepZ() * 64d);
            rocket.refreshDimensions();
            return rocket;
        }
        // Older mission snapshots lack a berth; retain their vertical landing route.
        rocket.deployable = false;
        rocket.landingY = rocket.findLandingHeight(level, x, z);
        rocket.verticalSpeed = -1;
        rocket.entityData.set(FLIGHT, 2);
        rocket.syncShip();
        int returnHeight = GalaxyData.get(level.getServer()).planet(level).id == GalaxyData.SPACE_ID ? 100 : 200;
        rocket.setPos(x, Math.min(level.getMaxY() - rocket.structure.height, rocket.landingY + returnHeight), z);
        rocket.refreshDimensions();
        return rocket;
    }

    int findLandingHeight(ServerLevel level) {
        return findLandingHeight(level, getX(), getZ());
    }

    int findLandingHeight(ServerLevel level, double centerX, double centerZ) {
        return findLandingHeight(level, centerX, centerZ, LandingFloatLogic.voidLandingHeight(level));
    }

    int findLandingHeight(ServerLevel level, double centerX, double centerZ, int voidHeight) {
        int floor = level.getMinY() + 1;
        int pad = floor, hull = floor;
        Set<BlockPos> columns = new HashSet<>();
        for (RocketStructure.Cell cell : structure.cells)
            columns.add(cell.position().atY(0));
        BlockPos origin = BlockPos.containing(centerX - structure.width / 2d, 0, centerZ - structure.depth / 2d);
        for (int x = 0; x < structure.width; x++)
            for (int z = 0; z < structure.depth; z++) {
                int blockX = origin.getX() + x, blockZ = origin.getZ() + z;
                level.getChunk(SectionPos.blockToSectionCoord(blockX), SectionPos.blockToSectionCoord(blockZ));
                int ground = LandingFloatLogic.groundHeight(level, blockX, blockZ, structure.height + 1);
                pad = Math.max(pad, ground);
                if (columns.contains(new BlockPos(x, 0, z))) hull = Math.max(hull, ground);
            }
        return hull > floor ? hull : pad > floor ? pad : voidHeight;
    }

    void enterSpaceFlight(ServerLevel level) {
        RocketTransfer.enterSpaceFlight(this, level);
    }

    void transfer(ServerLevel level) {
        RocketTransfer.transfer(this, level);
    }

    void abortTransfer(ServerLevel level) {
        RocketTransfer.abortTransfer(this, level);
    }

    public BlockPos origin() {
        return BlockPos.containing(getX() - structure.width / 2d, getY(), getZ() - structure.depth / 2d);
    }

    void disassemble(@Nullable Player player) {
        if (!refuseSuspended(player)) RocketDisassembly.disassemble(this, player);
    }

    private boolean refuseSuspended(@Nullable Player player) {
        if (!suspended() && !FlightOwnership.holds(this)) return false;
        if (player != null)
            player.sendOverlayMessage(
                    Component.translatableWithFallback(
                            "message.adv_rocketry.rocket.flight_suspended",
                            "This rocket is suspended because its saved flight data cannot be used by this version. Ask an operator to run /advancedrocketry flight status"));
        return true;
    }

    private static Identifier savedFluid(CompoundTag tag, String key, RocketPartBlock.Fuel type) {
        Identifier saved = Identifier.tryParse(tag.getStringOr(key, ""));
        return saved != null && BuiltInRegistries.FLUID.containsKey(saved)
                ? saved
                : RocketFuelRegistry.defaultFluid(type);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        var tag = new CompoundTag();
        saveTag(tag);
        output.store(tag);
    }

    private void saveTag(CompoundTag tag) {
        if (missionSource != null) TagIo.putUuid(tag, "mission_source", missionSource);
        seamless.write(tag);
        writeState(tag);
        tag.putDouble("horizontal_speed", horizontalSpeed);
        tag.putBoolean("coasting", entityData.get(COASTING));
        tag.putInt("flight", flight());
        if (entityData.get(TILT) > 0) tag.putFloat("tilt", entityData.get(TILT));
        tag.putBoolean("free_launch", freeLaunch);
        if (guidedFlight) tag.putBoolean("guided_flight", true);
        tag.putBoolean("asteroid_rcs", asteroidRcs());
        tag.putDouble("rcs_vx", asteroidVelocity.x);
        tag.putDouble("rcs_vy", asteroidVelocity.y);
        tag.putDouble("rcs_vz", asteroidVelocity.z);
        if (navigation != null) tag.put("space_navigation", navigation.save());
        tag.putDouble("vertical_speed", verticalSpeed);
        tag.putInt("landing_y", landingY);
        tag.putInt("transfer_height", transferHeight);
        tag.putInt("override_planet", overridePlanet);
        tag.putDouble("override_x", overrideX);
        tag.putDouble("override_z", overrideZ);
        ListTag crew = new ListTag();
        Set<UUID> members = new LinkedHashSet<>();
        for (Entity passenger : getPassengers()) if (passenger instanceof Player) members.add(passenger.getUUID());
        boolean crewed = !members.isEmpty();
        members.addAll(awaitingCrew);
        for (UUID id : members) crew.add(new IntArrayTag(UUIDUtil.uuidToIntArray(id)));
        tag.put("crew", crew);
        CompoundTag left = new CompoundTag();
        leftBehind.forEach((id, dimension) ->
                left.putString(id.toString(), dimension.identifier().toString()));
        if (!left.isEmpty()) tag.put("crew_left", left);
        tag.putInt("crew_wait", crewed ? 0 : crewWait);
        if (!seatOrder.isEmpty()) {
            ListTag seats = new ListTag();
            for (UUID id : seatOrder) seats.add(TagIo.uuidTag(id));
            tag.put("seat_order", seats);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        loadTag(TagIo.read(input));
    }

    private void loadTag(CompoundTag tag) {
        missionSource = TagIo.hasUuid(tag, "mission_source") ? TagIo.uuid(tag, "mission_source") : null;
        seamless = SeamlessFlight.read(tag);
        readState(tag);
        horizontalSpeed = tag.getDoubleOr("horizontal_speed", 0D);
        entityData.set(COASTING, tag.getBooleanOr("coasting", false));
        entityData.set(FLIGHT, tag.getIntOr("flight", 0));
        entityData.set(TILT, Math.clamp(tag.getFloatOr("tilt", 0F), 0, RocketAttitude.FLAT));
        freeLaunch = tag.getBooleanOr("free_launch", false);
        guidedFlight = tag.getBooleanOr("guided_flight", false);
        entityData.set(ASTEROID_RCS, tag.getBooleanOr("asteroid_rcs", false));
        asteroidVelocity =
                new Vec3(tag.getDoubleOr("rcs_vx", 0D), tag.getDoubleOr("rcs_vy", 0D), tag.getDoubleOr("rcs_vz", 0D));
        navigation = tag.contains("space_navigation")
                ? SpaceNavigation.load(tag.getCompoundOrEmpty("space_navigation"))
                : null;
        entityData.set(NAVIGATION, navigation == null ? new CompoundTag() : navigation.save());
        verticalSpeed = tag.getDoubleOr("vertical_speed", 0D);
        landingY = tag.getIntOr("landing_y", 0);
        transferHeight = tag.contains("transfer_height") && tag.getIntOr("transfer_height", 0) > 0
                ? tag.getIntOr("transfer_height", 0)
                : AdvancedRocketryConfig.orbitHeight();
        overridePlanet = tag.contains("override_planet") ? tag.getIntOr("override_planet", 0) : Integer.MIN_VALUE;
        overrideX = tag.getDoubleOr("override_x", 0D);
        overrideZ = tag.getDoubleOr("override_z", 0D);
        awaitingCrew.clear();
        for (Tag id : tag.getListOrEmpty("crew"))
            id.asIntArray().ifPresent(ints -> awaitingCrew.add(UUIDUtil.uuidFromIntArray(ints)));
        leftBehind.clear();
        CompoundTag left = tag.getCompoundOrEmpty("crew_left");
        for (UUID id : awaitingCrew) {
            Identifier dimension = Identifier.tryParse(left.getStringOr(id.toString(), ""));
            if (left.contains(id.toString()) && dimension != null)
                leftBehind.put(id, ResourceKey.create(Registries.DIMENSION, dimension));
        }
        crewWait = tag.getIntOr("crew_wait", 0);
        seatOrder.clear();
        for (Tag id : tag.getListOrEmpty("seat_order")) seatOrder.add(TagIo.uuid(id));
        syncShip();
        refreshDimensions();
    }

    private final class RocketCells extends HandlerBridge.EnergyView {
        @Override
        protected void restore(int energy) {
            propellant = energy;
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            if (!canReceive()) return 0;
            int received = Math.clamp((long) structure.capacity - propellant, 0, Math.max(0, amount));
            if (!simulate) propellant += received;
            return received;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return propellant;
        }

        @Override
        public int getMaxEnergyStored() {
            return structure.capacity;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return flight() == 0 && structure.fuel == RocketPartBlock.Fuel.ELECTRIC;
        }
    }

    private record StoredFuel(Identifier fluid, int amount, double carry) {}

    private final class RocketFluidHandler extends HandlerBridge.FluidView<StoredFuel> {
        @Override
        protected StoredFuel save() {
            return new StoredFuel(primaryFluid, propellant, primaryFuelCarry);
        }

        @Override
        protected void restore(StoredFuel saved) {
            primaryFluid = saved.fluid();
            propellant = saved.amount();
            primaryFuelCarry = saved.carry();
            updateNuclearThrust();
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0
                    ? new FluidStack(BuiltInRegistries.FLUID.getValue(primaryFluid), propellant)
                    : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 && structure.fuel != RocketPartBlock.Fuel.ELECTRIC ? structure.capacity : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0
                    && RocketFuelRegistry.allowed(structure.fuel, stack)
                    && (propellant == 0 || primaryFluid.equals(RocketFuelRegistry.fluidId(stack)));
        }

        @Override
        public int fill(FluidStack stack, FluidAction action) {
            if (flight() != 0 || !isFluidValid(0, stack)) return 0;
            int filled = Math.clamp(structure.capacity - propellant, 0, stack.getAmount());
            if (action.execute() && filled > 0) {
                Identifier fluid = RocketFuelRegistry.fluidId(stack);
                if (!fluid.equals(primaryFluid)) primaryFuelCarry = 0;
                primaryFluid = fluid;
                propellant += filled;
                updateNuclearThrust();
            }
            return filled;
        }

        @Override
        public FluidStack drain(FluidStack stack, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int amount, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }
}
