// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.life.client.LeakMarker;
import advRocketry.processing.ProcessingFluids;
import advRocketry.util.ClientSync;
import advRocketry.util.MachineEnergy;
import advRocketry.util.TagBlockEntity;
import advRocketry.util.TagIo;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public final class OxygenBlockEntity extends TagBlockEntity implements MenuProvider {
    public static final int TANK_CAPACITY = 16000;
    public static final int ENERGY_CAPACITY = 10000;
    public static final int CHARGER_ENERGY_CAPACITY = ElectricJetpackItem.CAPACITY;
    private static final int RESCAN_DELAY = 20;
    private static final int FALLBACK_SCAN_INTERVAL = 600;

    public boolean active;
    private static final LongOpenHashSet EMPTY_ROOM = new LongOpenHashSet();

    private LongOpenHashSet room = EMPTY_ROOM;
    private LongSet watchedChunks = LongSets.EMPTY_SET;
    private final BlockPos[] neighbors;
    private final CarbonScrubberBlockEntity[] adjacentScrubbers = new CarbonScrubberBlockEntity[6];
    private boolean updatingNeighbors;
    private boolean roomKnown;
    private boolean checkedSky;
    private BlockPos leak;
    private boolean dirty;
    private long lastScan;
    private long fallbackScan;
    private BoundingBox explored;
    public final MachineEnergy energy = MachineEnergy.consumer(CHARGER_ENERGY_CAPACITY, this::setChanged);
    private final ClientSync clientSync = new ClientSync();
    public final FluidTank tank =
            new FluidTank(
                    TANK_CAPACITY,
                    fluid -> fluid.is(ProcessingFluids.OXYGEN) || (charger() && fluid.is(ProcessingFluids.HYDROGEN))) {
                @Override
                protected void onContentsChanged() {
                    setChanged();
                }
            };

    public OxygenBlockEntity(BlockPos pos, BlockState state) {
        super(LifeSupportRegistry.OXYGEN_ENTITY.get(), pos, state);
        if (!charger()) energy.setCapacity(ENERGY_CAPACITY);
        Direction[] directions = Direction.values();
        neighbors = new BlockPos[directions.length];
        for (int i = 0; i < directions.length; i++) neighbors[i] = pos.relative(directions[i]);
    }

    private boolean fillsFromTank(ItemStack armor) {
        if (armor.isEmpty() || !tank.getFluid().is(ProcessingFluids.OXYGEN)) return false;
        var handler = FluidUtil.getFluidHandler(armor).orElse(null);
        return handler != null && handler.fill(tank.getFluid().copy(), IFluidHandler.FluidAction.SIMULATE) > 0;
    }

    public boolean charger() {
        return getBlockState().getBlock() instanceof OxygenBlock block && block.charger;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new OxygenMenu(id, inventory, this);
    }

    public BlockPos leak() {
        return leak;
    }

    public int roomSize() {
        return room.size();
    }

    public void setRoom(Set<BlockPos> room) {
        LongOpenHashSet keys = new LongOpenHashSet(room.size());
        LongSet chunks = new LongOpenHashSet();
        for (BlockPos pos : room) {
            keys.add(pos.asLong());
            for (int x = (pos.getX() - 1) >> 4; x <= (pos.getX() + 1) >> 4; x++)
                for (int z = (pos.getZ() - 1) >> 4; z <= (pos.getZ() + 1) >> 4; z++) chunks.add(ChunkPos.pack(x, z));
        }
        checkedSky = false;
        watchedChunks = chunks;
        assignRoom(keys, BoundingBox.encapsulatingPositions(room).orElse(null));
    }

    private void assignRoom(LongOpenHashSet room, BoundingBox explored) {
        this.room = room;
        this.explored = explored;
        roomKnown = true;
        SealedRooms.register(this);
        dirty = false;
        lastScan = level == null ? 0 : level.getGameTime();
        // Distribute periodic validation across ticks when many vents power up together.
        long untilPhase =
                FALLBACK_SCAN_INTERVAL - Math.floorMod(lastScan - worldPosition.hashCode(), FALLBACK_SCAN_INTERVAL);
        fallbackScan = lastScan + (untilPhase < RESCAN_DELAY ? FALLBACK_SCAN_INTERVAL : untilPhase);
    }

    boolean supplies(BlockPos pos, long key) {
        if (!active) return false;
        if (!roomKnown) return pos.closerThan(worldPosition, AdvancedRocketryConfig.oxygenVentSize());
        return explored != null && explored.isInside(pos) && room.contains(key);
    }

    void blockChanged(BlockPos pos) {
        if (!updatingNeighbors
                && roomKnown
                && explored != null
                && pos.getX() >= explored.minX() - 1
                && pos.getX() <= explored.maxX() + 1
                && pos.getY() >= explored.minY() - 1
                && (checkedSky || pos.getY() <= explored.maxY() + 1)
                && pos.getZ() >= explored.minZ() - 1
                && pos.getZ() <= explored.maxZ() + 1) dirty = true;
    }

    LongSet watchedChunks() {
        if (roomKnown) return watchedChunks;
        int radius = AdvancedRocketryConfig.oxygenVentSize();
        var chunks = new LongOpenHashSet();
        for (int x = (worldPosition.getX() - radius) >> 4; x <= (worldPosition.getX() + radius) >> 4; x++)
            for (int z = (worldPosition.getZ() - radius) >> 4; z <= (worldPosition.getZ() + radius) >> 4; z++)
                chunks.add(ChunkPos.pack(x, z));
        return chunks;
    }

    void chunkChanged(boolean loaded) {
        if (!loaded || room.isEmpty()) dirty = true;
    }

    private boolean scanDue() {
        if (!roomKnown) return true;
        long elapsed = level.getGameTime() - lastScan;
        return elapsed < 0 || level.getGameTime() >= fallbackScan || dirty && elapsed >= RESCAN_DELAY;
    }

    private Discovery discovery;
    long lastScanRequest;

    void abandonScan() {
        discovery = null;
        dirty = true;
    }

    private static final class Discovery {
        final SealedRooms.Reader reader;
        final List<LongSet> leaks = new ArrayList<>(6);
        int face;
        SealedRooms.FaceScan current;
        SealedRooms.Scan worst;
        BoundingBox explored;

        Discovery(Level level) {
            reader = new SealedRooms.Reader(level);
        }
    }

    boolean scanning() {
        return discovery != null;
    }

    boolean invalidateScan(long chunk) {
        if (discovery == null || !discovery.reader.touched(chunk)) return false;
        discovery = null;
        dirty = true;
        return true;
    }

    int advanceScan(int budget) {
        if (discovery == null) discovery = new Discovery(level);
        var job = discovery;
        int remaining = budget;
        while (remaining > 0) {
            if (job.current == null)
                job.current = new SealedRooms.FaceScan(
                        job.reader,
                        neighbors[job.face],
                        worldPosition,
                        AdvancedRocketryConfig.oxygenVentSize(),
                        AdvancedRocketryConfig.oxygenVentVolumeBased(),
                        job.leaks);
            remaining -= job.current.advance(remaining);
            var scan = job.current.result;
            if (scan == null) break;
            job.explored = job.explored == null ? scan.explored() : job.explored.encapsulate(scan.explored());
            if (scan.leaked()) {
                if (job.worst == null || rank(scan) > rank(job.worst)) job.worst = scan;
                job.leaks.add(job.current.room);
            }
            if (!scan.room().isEmpty() || ++job.face == neighbors.length) {
                leak = scan.room().isEmpty() && job.worst != null ? job.worst.leak() : null;
                checkedSky = job.reader.checkedSky();
                watchedChunks = job.reader.watchedChunks();
                assignRoom(scan.room(), job.explored);
                discovery = null;
                break;
            }
            job.current = null;
        }
        return budget - remaining;
    }

    private static long rank(SealedRooms.Scan scan) {
        return (scan.gap() != null ? 1L << 40 : 0) + scan.visited();
    }

    private void forgetRoom() {
        discovery = null;
        SealedRooms.cancel(this);
        SealedRooms.remove(this);
        watchedChunks = LongSets.EMPTY_SET;
        room = EMPTY_ROOM;
        roomKnown = false;
        dirty = false;
        explored = null;
    }

    public void tick() {
        if (level == null) return;
        clientSync.update(
                this, energy.getEnergyStored() + 31L * (leak == null ? 0 : leak.hashCode()) + (active ? 7 : 0));
        if (charger()) {
            for (var player : level.getEntitiesOfClass(Player.class, new AABB(worldPosition).expandTowards(0, 2, 0))) {
                var armor = player.getItemBySlot(EquipmentSlot.CHEST);
                boolean storesAir = SuitAbilities.airSupply(armor).capacity() > 0;
                if (armor.getItem() instanceof SpaceSuitItem suit) {
                    int moved = suit.transferOxygen(armor, tank.getFluid().copy(), true);
                    tank.drain(moved, IFluidHandler.FluidAction.EXECUTE);
                    if (!level.isClientSide())
                        energy.consume(new JetpackEnergy(armor).receiveEnergy(energy.getEnergyStored(), false), false);
                } else if (!level.isClientSide() && !storesAir && fillsFromTank(armor)) {
                    var handler = FluidUtil.getFluidHandler(armor).orElse(null);
                    int moved = handler.fill(tank.getFluid().copy(), IFluidHandler.FluidAction.EXECUTE);
                    tank.drain(moved, IFluidHandler.FluidAction.EXECUTE);
                    if (moved > 0) player.setItemSlot(EquipmentSlot.CHEST, handler.getContainer());
                } else if (tank.getFluid().is(ProcessingFluids.OXYGEN)) {
                    int moved = SpaceBreathing.fill(level, armor, tank.getFluidAmount());
                    tank.drain(moved, IFluidHandler.FluidAction.EXECUTE);
                }
            }
            return;
        }
        LongOpenHashSet previousRoom = active ? room : EMPTY_ROOM;
        int scrubbers = 0;
        int adjacent = 0;
        for (BlockPos next : neighbors) {
            if (level.getBlockEntity(next) instanceof CarbonScrubberBlockEntity scrubber) {
                adjacentScrubbers[adjacent++] = scrubber;
                if (scrubber.canScrub()) scrubbers++;
            }
        }
        int power = (int) Math.ceil((1 + scrubbers * 10) * AdvancedRocketryConfig.oxygenVentPowerMultiplier());
        boolean powered = energy.getEnergyStored() >= power && !level.hasNeighborSignal(worldPosition);
        if (powered) {
            if (discovery != null || scanDue()) SealedRooms.advance(this);
        } else {
            SealedRooms.cancel(this);
            discovery = null;
            if (roomKnown) forgetRoom();
        }
        int consumption = (int) Math.ceil(room.size()
                * Math.max(.01 - scrubbers * .005, 0)
                * AdvancedRocketryConfig.oxygenVentConsumptionMultiplier());
        boolean previous = active;
        active = powered && !room.isEmpty() && tank.getFluidAmount() >= consumption;
        if (!previousRoom.isEmpty() && (!active || previousRoom != room) && level instanceof ServerLevel serverLevel)
            LightingRegistry.atmosphereLost(serverLevel, previousRoom, active ? room : EMPTY_ROOM);
        if (active != previous) {
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        for (int i = 0; i < adjacent; i++) {
            var scrubber = adjacentScrubbers[i];
            adjacentScrubbers[i] = null;
            if (scrubber.isRemoved()) continue;
            if (active && AdvancedRocketryConfig.scrubberRequiresCartridge() && level.getGameTime() % 200 == 0)
                scrubber.useCharge();
            boolean scrubbing = active && scrubber.canScrub();
            BlockState state = scrubber.getBlockState();
            if (state.getValue(CarbonScrubberBlock.POWERED) != scrubbing) {
                updatingNeighbors = true;
                try {
                    level.setBlock(scrubber.getBlockPos(), state.setValue(CarbonScrubberBlock.POWERED, scrubbing), 3);
                } finally {
                    updatingNeighbors = false;
                }
            }
        }
        if (active) {
            energy.consume(power, false);
            tank.drain(consumption, IFluidHandler.FluidAction.EXECUTE);
        }
    }

    public void tickClient() {
        if (level == null || charger()) return;
        if (!active) {
            if (leak != null) LeakMarker.tick(this, leak);
            return;
        }
        if (level.getGameTime() % 85 != Math.floorMod(worldPosition.hashCode(), 85)) return;
        level.playLocalSound(
                worldPosition.getX() + .5,
                worldPosition.getY() + .5,
                worldPosition.getZ() + .5,
                LifeSupportRegistry.OXYGEN_VENT_SOUND.get(),
                SoundSource.BLOCKS,
                .5f,
                1f,
                false);
    }

    public void decommission() {
        active = false;
        SealedRooms.remove(this);
        if (level instanceof ServerLevel serverLevel) LightingRegistry.atmosphereLost(serverLevel, room, EMPTY_ROOM);
        forgetRoom();
        if (level == null) return;
        for (Direction direction : Direction.values()) {
            BlockPos next = worldPosition.relative(direction);
            BlockState state = level.getBlockState(next);
            if (state.is(LifeSupportRegistry.CARBON_SCRUBBER.get()) && state.getValue(CarbonScrubberBlock.POWERED))
                level.setBlock(next, state.setValue(CarbonScrubberBlock.POWERED, false), 3);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (roomKnown) {
            dirty = true;
            SealedRooms.register(this);
        }
    }

    @Override
    public void setRemoved() {
        SealedRooms.cancel(this);
        discovery = null;
        SealedRooms.remove(this);
        super.setRemoved();
    }

    @Override
    protected void saveTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveTag(tag, registries);
        tag.putInt("energy", energy.getEnergyStored());
        tag.putBoolean("active", active);
        if (leak != null) tag.putLong("leak", leak.asLong());
        tag.put("tank", TagIo.save(tank, registries));
    }

    @Override
    protected void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        energy.setEnergy(tag.getIntOr("energy", 0));
        active = tag.getBooleanOr("active", false);
        leak = tag.contains("leak") ? BlockPos.of(tag.getLongOr("leak", 0L)) : null;
        TagIo.load(tank, registries, tag.getCompoundOrEmpty("tank"));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        decommission();
    }
}
