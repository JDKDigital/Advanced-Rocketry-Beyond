// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.multiblock.FormedMachineParts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.util.ClientSync;
import advRocketry.util.ComponentText;
import advRocketry.util.HandlerBridge;
import advRocketry.util.MachineChunkLoading;
import advRocketry.util.MachineEnergy;
import advRocketry.util.TagBlockEntity;
import advRocketry.util.TagIo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Original satellite builder and launch hatch roles, backed by native inventory and FE storage. */
public final class OrbitalBlockEntity extends TagBlockEntity implements MenuProvider {
    public final LaserState laser = new LaserState();
    public final ObservationState observation = new ObservationState();
    public final HologramState hologram = new HologramState();
    public final OrbitalInventory inventory = new OrbitalInventory(this);
    public static final int ARTIFACT_SLOTS = 32;
    public final ItemStackHandler artifacts = new ItemStackHandler(ARTIFACT_SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return level != null && observatory() && AsteroidCatalog.isArtifact(level.registryAccess(), stack);
        }
    };
    private final ClientSync clientSync = new ClientSync();
    public final MachineEnergy energy = new MachineEnergy(100000, 100000, 100000, this::setChanged) {
        @Override
        public boolean canReceive() {
            return !producesEnergy();
        }

        @Override
        public boolean canExtract() {
            return producesEnergy();
        }
    };
    public Component status = Component.translatable("status.adv_rocketry.orbital.ready");
    public int builderProgress;
    public int warpDestination;
    public int powerMadeLastTick;
    public long blackHoleBurnUntil;
    public long horizonSatelliteId;
    public HorizonModules horizonModules = HorizonModules.NONE;
    public String elevatorDimension = "";
    public long elevatorPosition;
    long elevatorStation;

    @Override
    public void onLoad() {
        super.onLoad();
        if (spaceElevator() && level instanceof ServerLevel server) SpaceElevatorLogic.applyPending(this, server);
    }

    public int areaGravity = 15;
    public int areaRadius = 15;
    public int areaDirection = Direction.DOWN.ordinal();
    public float areaCurrentGravity;
    float areaSyncedGravity = Float.NaN;
    public boolean beaconEnabled = true;
    public String dockingId = "";
    public String dockingTarget = "";
    public int railgunMinimum = 1;
    public int railgunRedstone;
    public int railgunTicks;
    public long railgunFiredAt = -1000;
    public int researchChannels;
    public int[] researchProgress = new int[3];
    public int discoveryTicks;
    public int terraformingTicks;
    public int terraformingDirection = 1;
    public boolean terraformingEnabled;
    public boolean terraformerRunning;
    public int fieldLength;
    public boolean formed;
    private int lastStationComparatorSignal = -1;
    TerraformerLogic.Ports terraformerPorts;

    public OrbitalBlockEntity(BlockPos pos, BlockState state) {
        super(OrbitalRegistry.BLOCK_ENTITY.get(), pos, state);
        laser.terrain = AdvancedRocketryConfig.laserDrillPlanet();
    }

    public OrbitalBlock.Kind kind() {
        return ((OrbitalBlock) getBlockState().getBlock()).kind;
    }

    public boolean producesEnergy() {
        return solarArray() || microwaveReceiver() || blackHoleGenerator();
    }

    public boolean usesEnergy() {
        return switch (kind()) {
            case TERMINAL,
                    BUILDER,
                    MICROWAVE_RECEIVER,
                    SOLAR_ARRAY,
                    BLACK_HOLE_GENERATOR,
                    OBSERVATORY,
                    SPACE_ELEVATOR,
                    AREA_GRAVITY_CONTROLLER,
                    ORBITAL_LASER,
                    RAILGUN,
                    ASTROBODY_PROCESSOR,
                    WARP_CONTROLLER -> true;
            default -> false;
        };
    }

    public int pullFrom(PortBlockEntity port, int maximum) {
        int room = energy.getMaxEnergyStored() - energy.getEnergyStored();
        if (room <= 0) return 0;
        return energy.generate(port.energyStorage.consume(Math.min(room, maximum), false), false);
    }

    public boolean hatch() {
        return kind() == OrbitalBlock.Kind.HATCH;
    }

    public boolean builder() {
        return kind() == OrbitalBlock.Kind.BUILDER;
    }

    public boolean terminal() {
        return kind() == OrbitalBlock.Kind.TERMINAL;
    }

    public boolean microwaveReceiver() {
        return kind() == OrbitalBlock.Kind.MICROWAVE_RECEIVER;
    }

    public boolean solarArray() {
        return kind() == OrbitalBlock.Kind.SOLAR_ARRAY;
    }

    public boolean blackHoleGenerator() {
        return kind() == OrbitalBlock.Kind.BLACK_HOLE_GENERATOR;
    }

    public boolean stationGravityController() {
        return kind() == OrbitalBlock.Kind.STATION_GRAVITY_CONTROLLER;
    }

    public boolean observatory() {
        return kind() == OrbitalBlock.Kind.OBSERVATORY;
    }

    public boolean spaceElevator() {
        return kind() == OrbitalBlock.Kind.SPACE_ELEVATOR;
    }

    public boolean areaGravityController() {
        return kind() == OrbitalBlock.Kind.AREA_GRAVITY_CONTROLLER;
    }

    public boolean orbitalLaser() {
        return kind() == OrbitalBlock.Kind.ORBITAL_LASER;
    }

    public boolean biomeScanner() {
        return kind() == OrbitalBlock.Kind.BIOME_SCANNER;
    }

    public boolean beacon() {
        return kind() == OrbitalBlock.Kind.BEACON;
    }

    public boolean dockingPort() {
        return kind() == OrbitalBlock.Kind.DOCKING_PORT;
    }

    public boolean railgun() {
        return kind() == OrbitalBlock.Kind.RAILGUN;
    }

    public boolean astrobodyProcessor() {
        return kind() == OrbitalBlock.Kind.ASTROBODY_PROCESSOR;
    }

    public boolean atmosphereTerraformer() {
        return kind() == OrbitalBlock.Kind.ATMOSPHERE_TERRAFORMER;
    }

    public void toggleBeacon() {
        if (!beacon()) return;
        beaconEnabled = !beaconEnabled;
        status = beaconEnabled
                ? Component.translatable("status.adv_rocketry.orbital.beacon_enabled")
                : Component.translatable("status.adv_rocketry.orbital.beacon_disabled");
        BeaconLogic.tick(this);
        setChanged();
    }

    public int observatoryRange() {
        return ObservatoryStructure.range(this);
    }

    public boolean observatoryStructure() {
        return ObservatoryStructure.complete(this) && level.canSeeSky(ObservatoryStructure.skyPosition(this));
    }

    int unitData(int slot, ResearchType type) {
        return DataUnitItem.research(inventory.getStackInSlot(slot)).amount(type);
    }

    int takeUnitData(int slot, ResearchType type, int maximum) {
        ItemStack stack = inventory.getStackInSlot(slot);
        int taken = Math.min(maximum, unitData(slot, type));
        if (taken > 0) {
            StoredResearch research = DataUnitItem.research(stack);
            DataUnitItem.store(stack, research.type(), research.amount() - taken);
            inventory.setStackInSlot(slot, stack);
        }
        return taken;
    }

    public boolean startObservation() {
        return ObservatoryLogic.scan(this);
    }

    public IItemHandler automationItems() {
        if (!observatory()) return inventory;
        return new HandlerBridge.ItemView(inventory) {
            @Override
            public int getSlots() {
                return 2;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return inventory.getStackInSlot(slot == 0 ? 0 : 4);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (slot != 0 || !stack.is(OrbitalRegistry.ASTEROID_CHIP.get()) || AsteroidChipItem.programmed(stack))
                    return stack;
                return inventory.insertItem(0, stack, simulate);
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return slot == 1 ? inventory.extractItem(4, amount, simulate) : ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return inventory.getSlotLimit(slot == 0 ? 0 : 4);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot == 0
                        && stack.is(OrbitalRegistry.ASTEROID_CHIP.get())
                        && !AsteroidChipItem.programmed(stack);
            }
        };
    }

    public boolean programAsteroidChip() {
        return ObservatoryLogic.program(this);
    }

    public int addGeneratedEnergy(int amount) {
        return energy.generate(amount, false);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        OrbitalBlock.cleanup(this);
        if (level == null) return;
        for (int slot = 0; slot < inventory.getSlots(); slot++)
            Block.popResource(level, pos, inventory.storedStackInSlot(slot));
        for (int slot = 0; slot < artifacts.getSlots(); slot++)
            Block.popResource(level, pos, artifacts.getStackInSlot(slot));
    }

    @Override
    public void setRemoved() {
        FormedMachineParts.remove(this);
        super.setRemoved();
    }

    public void tickClient() {
        if (level == null) return;
        if (level.getGameTime() % 4 == 0) FormedMachineParts.update(this);
        if (areaGravityController()
                && areaCurrentGravity > .02f
                && level.getGameTime() % 45 == Math.floorMod(worldPosition.hashCode(), 45))
            level.playLocalSound(
                    worldPosition.getX() + .5,
                    worldPosition.getY() + .5,
                    worldPosition.getZ() + .5,
                    OrbitalRegistry.GRAVITY_SOUND.get(),
                    SoundSource.BLOCKS,
                    .5f,
                    1f,
                    false);
        if (atmosphereTerraformer()
                && terraformerRunning
                && level.getGameTime() % 140 == Math.floorMod(worldPosition.hashCode(), 140))
            level.playLocalSound(
                    worldPosition.getX() + .5,
                    worldPosition.getY() + .5,
                    worldPosition.getZ() + .5,
                    OrbitalRegistry.TERRAFORMER_SOUND.get(),
                    SoundSource.BLOCKS,
                    .7f,
                    1f,
                    false);
    }

    public void setTerraformerRunning(boolean running) {
        if (terraformerRunning == running) return;
        terraformerRunning = running;
        setChanged();
        if (level instanceof ServerLevel server)
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    private void updateStationComparator() {
        if (level == null || level.isClientSide()) return;
        int signal = StationMotionLogic.comparatorSignal(this);
        if (signal == lastStationComparatorSignal) return;
        lastStationComparatorSignal = signal;
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    public void tick() {
        clientSync.update(this, energy.getEnergyStored());
        MachineChunkLoading.refresh(this);
        boolean generating = powerMadeLastTick > 0;
        boolean laserRunning = laser.running;
        FormedState.tick(this);
        switch (kind()) {
            case HOLOGRAPHIC_SELECTOR -> HolographicSelectorLogic.tick(this);
            case BUILDER -> SatelliteBuilderLogic.tick(this);
            case WARP_CORE -> WarpCoreLogic.refuel(this);
            case BLACK_HOLE_GENERATOR -> BlackHoleGeneratorLogic.tick(this);
            case FORCE_FIELD_PROJECTOR -> {
                if (level != null && level.getGameTime() % 5 == 0) ForceFieldLogic.advance(this);
            }
            case STATION_ORIENTATION_CONTROLLER -> StationMotionLogic.tickOrientation(this);
            case STATION_ALTITUDE_CONTROLLER -> {
                StationMotionLogic.tickAltitude(this);
                updateStationComparator();
            }
            case ATMOSPHERE_TERRAFORMER -> TerraformerLogic.tick(this);
            case WARP_CONTROLLER -> PlanetDiscoveryLogic.tick(this);
            case ASTROBODY_PROCESSOR -> AstrobodyProcessorLogic.tick(this);
            case RAILGUN -> RailgunLogic.tick(this);
            case DOCKING_PORT -> DockingPortLogic.register(this);
            case BEACON -> BeaconLogic.tick(this);
            case SPACE_ELEVATOR -> SpaceElevatorLogic.collectEnergy(this);
            case AREA_GRAVITY_CONTROLLER -> AreaGravityLogic.tick(this);
            case ORBITAL_LASER -> OrbitalLaserLogic.tick(this);
            case OBSERVATORY -> ObservatoryLogic.tick(this);
            case STATION_GRAVITY_CONTROLLER -> {
                StationMotionLogic.tickGravity(this);
                updateStationComparator();
            }
            case SOLAR_ARRAY -> SolarArrayLogic.tick(this);
            case MICROWAVE_RECEIVER -> MicrowaveReceiverLogic.tick(this);
            default -> {}
        }
        if (level instanceof ServerLevel server
                && (generating != (powerMadeLastTick > 0) || laserRunning != laser.running))
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    public boolean warpCore() {
        return kind() == OrbitalBlock.Kind.WARP_CORE;
    }

    public boolean warpController() {
        return kind() == OrbitalBlock.Kind.WARP_CONTROLLER;
    }

    public boolean holographicSelector() {
        return kind() == OrbitalBlock.Kind.HOLOGRAPHIC_SELECTOR;
    }

    public boolean selectorControls() {
        return holographicSelector();
    }

    public boolean stationAltitudeController() {
        return kind() == OrbitalBlock.Kind.STATION_ALTITUDE_CONTROLLER;
    }

    public boolean stationOrientationController() {
        return kind() == OrbitalBlock.Kind.STATION_ORIENTATION_CONTROLLER;
    }

    public boolean forceFieldProjector() {
        return kind() == OrbitalBlock.Kind.FORCE_FIELD_PROJECTOR;
    }

    public int artifactsInUse() {
        for (int slot = ARTIFACT_SLOTS - 1; slot >= 0; slot--)
            if (!artifacts.getStackInSlot(slot).isEmpty()) return slot + 1;
        return 0;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new OrbitalMenu(id, inventory, this);
    }

    @Override
    protected void saveTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveTag(tag, registries);
        tag.put("inventory", TagIo.save(inventory, registries));
        if (artifactsInUse() > 0) tag.put("artifacts", TagIo.save(artifacts, registries));
        tag.put("energy", TagIo.save(energy, registries));
        tag.putString("status", ComponentText.write(status, registries));
        tag.putInt("builder_progress", builderProgress);
        tag.putInt("warp_destination", warpDestination);
        tag.putInt("holo_target", hologram.target);
        tag.putInt("holo_center", hologram.center);
        tag.putInt("holo_star", hologram.star);
        tag.putInt("holo_size", hologram.size);
        tag.putInt("holo_redstone", hologram.redstone);
        tag.putInt("power_last_tick", powerMadeLastTick);
        tag.putLong("black_hole_burn_until", blackHoleBurnUntil);
        tag.putLong("horizon_satellite", horizonSatelliteId);
        tag.putInt("observation_ticks", observation.ticks);
        tag.putInt("observatory_open_progress", observation.openProgress);
        tag.putInt("asteroid_candidate", observation.candidate);
        tag.putIntArray("asteroid_options", observation.options);
        tag.putInt("asteroid_option_index", observation.optionIndex);
        tag.putInt("asteroid_catalog_hash", observation.catalogHash);
        tag.putLong("asteroid_seed", observation.seed);
        tag.putString("elevator_dimension", elevatorDimension);
        tag.putLong("elevator_position", elevatorPosition);
        tag.putLong("elevator_station", elevatorStation);
        tag.putInt("area_gravity", areaGravity);
        tag.putInt("area_radius", areaRadius);
        tag.putInt("area_direction", areaDirection);
        tag.putFloat("area_current_gravity", areaCurrentGravity);
        tag.putInt("laser_x", laser.x);
        tag.putInt("laser_z", laser.z);
        tag.putInt("laser_mode", laser.mode);
        tag.putInt("laser_ticks", laser.ticks);
        tag.putInt("laser_depth", laser.depth);
        if (laser.nodeId != null) TagIo.putUuid(tag, "laser_node_id", laser.nodeId);
        tag.putInt("laser_target_planet", laser.targetPlanet);
        tag.putBoolean("laser_terrain", laser.terrain);
        tag.putBoolean("laser_running", laser.running);
        tag.putBoolean("laser_jammed", laser.jammed);
        tag.putBoolean("beacon_enabled", beaconEnabled);
        tag.putString("docking_id", dockingId);
        tag.putString("docking_target", dockingTarget);
        tag.putInt("railgun_minimum", railgunMinimum);
        tag.putInt("railgun_redstone", railgunRedstone);
        tag.putInt("railgun_ticks", railgunTicks);
        tag.putInt("research_channels", researchChannels);
        tag.putIntArray("research_progress", researchProgress);
        tag.putInt("discovery_ticks", discoveryTicks);
        tag.putInt("terraforming_ticks", terraformingTicks);
        tag.putInt("terraforming_direction", terraformingDirection);
        tag.putBoolean("terraforming_enabled", terraformingEnabled);
        tag.putBoolean("terraformer_running", terraformerRunning);
        tag.putInt("field_length", fieldLength);
    }

    @Override
    protected void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        CompoundTag savedInventory = tag.getCompoundOrEmpty("inventory").copy();
        savedInventory.putInt("Size", 12);
        TagIo.load(inventory, registries, savedInventory);
        CompoundTag savedArtifacts = tag.getCompoundOrEmpty("artifacts").copy();
        savedArtifacts.putInt("Size", ARTIFACT_SLOTS);
        TagIo.load(artifacts, registries, savedArtifacts);
        if (tag.contains("energy")) TagIo.load(energy, registries, tag.get("energy"));
        status = ComponentText.read(tag.getStringOr("status", ""), registries);
        builderProgress = Math.clamp(tag.getIntOr("builder_progress", 0), 0, 100);
        warpDestination = tag.getIntOr("warp_destination", 0);
        hologram.target = tag.contains("holo_target") ? tag.getIntOr("holo_target", 0) : -1;
        hologram.center = tag.contains("holo_center") ? tag.getIntOr("holo_center", 0) : -1;
        hologram.star = tag.getIntOr("holo_star", 0);
        hologram.size = tag.contains("holo_size") ? HologramState.clampSize(tag.getIntOr("holo_size", 0)) : 20;
        hologram.redstone = Math.floorMod(tag.getIntOr("holo_redstone", 0), 3);
        powerMadeLastTick = tag.getIntOr("power_last_tick", 0);
        blackHoleBurnUntil = tag.getLongOr("black_hole_burn_until", 0L);
        horizonSatelliteId = tag.getLongOr("horizon_satellite", 0L);
        horizonModules = HorizonModules.NONE;
        observation.ticks = tag.getIntOr("observation_ticks", 0);
        observation.openProgress = Math.clamp(tag.getIntOr("observatory_open_progress", 0), 0, 100);
        observation.candidate = tag.contains("asteroid_candidate") ? tag.getIntOr("asteroid_candidate", 0) : -1;
        observation.options = tag.getIntArray("asteroid_options").orElse(new int[0]);
        observation.catalogHash = tag.getIntOr("asteroid_catalog_hash", 0);
        observation.optionIndex = tag.contains("asteroid_option_index")
                ? Math.clamp(tag.getIntOr("asteroid_option_index", 0), -1, observation.options.length - 1)
                : -1;
        observation.seed = tag.getLongOr("asteroid_seed", 0L);
        elevatorDimension = tag.getStringOr("elevator_dimension", "");
        elevatorPosition = tag.getLongOr("elevator_position", 0L);
        elevatorStation = tag.getLongOr("elevator_station", 0L);
        areaGravity = tag.contains("area_gravity") ? tag.getIntOr("area_gravity", 0) : 15;
        areaRadius = tag.contains("area_radius") ? tag.getIntOr("area_radius", 0) : 15;
        areaDirection = tag.contains("area_direction")
                ? Math.floorMod(tag.getIntOr("area_direction", 0), Direction.values().length)
                : Direction.DOWN.ordinal();
        areaCurrentGravity = tag.getFloatOr("area_current_gravity", 0F);
        laser.x = tag.getIntOr("laser_x", 0);
        laser.z = tag.getIntOr("laser_z", 0);
        laser.mode = Math.floorMod(tag.getIntOr("laser_mode", 0), 4);
        laser.ticks = tag.getIntOr("laser_ticks", 0);
        laser.depth = tag.getIntOr("laser_depth", 0);
        laser.nodeId = TagIo.hasUuid(tag, "laser_node_id") ? TagIo.uuid(tag, "laser_node_id") : null;
        laser.node = null;
        laser.targetPlanet =
                tag.contains("laser_target_planet") ? tag.getIntOr("laser_target_planet", 0) : Integer.MIN_VALUE;
        if (tag.contains("laser_terrain")) laser.terrain = tag.getBooleanOr("laser_terrain", false);
        laser.running = tag.getBooleanOr("laser_running", false);
        laser.jammed = tag.getBooleanOr("laser_jammed", false);
        beaconEnabled = !tag.contains("beacon_enabled") || tag.getBooleanOr("beacon_enabled", false);
        dockingId = tag.getStringOr("docking_id", "");
        dockingTarget = tag.getStringOr("docking_target", "");
        railgunMinimum = tag.contains("railgun_minimum") ? Math.clamp(tag.getIntOr("railgun_minimum", 0), 1, 64) : 1;
        railgunRedstone = Math.floorMod(tag.getIntOr("railgun_redstone", 0), 3);
        railgunTicks = tag.getIntOr("railgun_ticks", 0);
        railgunFiredAt = tag.contains("railgun_fired_at") ? tag.getLongOr("railgun_fired_at", 0L) : -1000;
        researchChannels = tag.getIntOr("research_channels", 0) & 7;
        int[] progress = tag.getIntArray("research_progress").orElse(new int[0]);
        researchProgress = progress.length == 3 ? progress : new int[3];
        discoveryTicks = Math.max(0, tag.getIntOr("discovery_ticks", 0));
        terraformingTicks = Math.max(0, tag.getIntOr("terraforming_ticks", 0));
        terraformingDirection = tag.getIntOr("terraforming_direction", 0) == -1 ? -1 : 1;
        terraformingEnabled = tag.getBooleanOr("terraforming_enabled", false);
        terraformerRunning = tag.getBooleanOr("terraformer_running", false);
        fieldLength = Math.clamp(tag.getIntOr("field_length", 0), 0, 32);
        formed = tag.getBooleanOr("formed", false);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("railgun_fired_at", railgunFiredAt);
        tag.putBoolean("laser_running", laser.running);
        tag.putBoolean("beacon_enabled", beaconEnabled);
        tag.putFloat("area_current_gravity", areaCurrentGravity);
        tag.putString("elevator_dimension", elevatorDimension);
        tag.putInt("power_last_tick", powerMadeLastTick);
        tag.putInt("observatory_open_progress", observation.openProgress);
        tag.putBoolean("terraformer_running", terraformerRunning);
        tag.putLong("asteroid_seed", observation.seed);
        tag.putString("docking_id", dockingId);
        tag.putString("docking_target", dockingTarget);
        tag.putBoolean("formed", formed);
        tag.put("energy", TagIo.save(energy, registries));
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(ValueInput input) {
        readUpdate(TagIo.read(input), input.lookup());
    }

    @Override
    public void onDataPacket(Connection connection, ValueInput input) {
        readUpdate(TagIo.read(input), input.lookup());
    }

    private void readUpdate(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("railgun_fired_at")) railgunFiredAt = tag.getLongOr("railgun_fired_at", 0L);
        if (tag.contains("laser_running")) laser.running = tag.getBooleanOr("laser_running", false);
        if (tag.contains("beacon_enabled")) beaconEnabled = tag.getBooleanOr("beacon_enabled", false);
        if (tag.contains("area_current_gravity")) areaCurrentGravity = tag.getFloatOr("area_current_gravity", 0F);
        if (tag.contains("elevator_dimension")) elevatorDimension = tag.getStringOr("elevator_dimension", "");
        if (tag.contains("power_last_tick")) powerMadeLastTick = tag.getIntOr("power_last_tick", 0);
        if (tag.contains("observatory_open_progress"))
            observation.openProgress = Math.clamp(tag.getIntOr("observatory_open_progress", 0), 0, 100);
        if (tag.contains("terraformer_running")) terraformerRunning = tag.getBooleanOr("terraformer_running", false);
        if (tag.contains("asteroid_seed")) observation.seed = tag.getLongOr("asteroid_seed", 0L);
        if (tag.contains("docking_id")) dockingId = tag.getStringOr("docking_id", "");
        if (tag.contains("docking_target")) dockingTarget = tag.getStringOr("docking_target", "");
        if (tag.contains("formed")) formed = tag.getBooleanOr("formed", false);
        if (tag.contains("energy")) TagIo.load(energy, registries, tag.get("energy"));
    }
}
