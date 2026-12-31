// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.ModComponents;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.PlanetIdChipItem;
import advRocketry.orbit.StationLink;
import advRocketry.space.GalaxyData;
import advRocketry.util.ClientSync;
import advRocketry.util.ComponentText;
import advRocketry.util.MachineEnergy;
import advRocketry.util.TagBlockEntity;
import advRocketry.util.TagIo;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jspecify.annotations.Nullable;

public final class RocketBlockEntity extends TagBlockEntity implements MenuProvider {
    public int destination = 1;
    public long stationId;
    public CompoundTag stationLandingPads = new CompoundTag();
    public Component status = Component.translatable("status.adv_rocketry.rocket.awaiting_scan");
    public int mass;
    public int thrust;
    public int fuel;
    boolean electric;
    public int scannedVolume;
    public int buildRemaining;
    public int buildTotal;
    public boolean ready;
    RocketEntity lastAssembledRocket;
    private UUID assemblyOwner;
    private static final Map<ServerPlayer, Long> SCAN_REQUESTS = new WeakHashMap<>();
    private long lastScanRequest = Long.MIN_VALUE;

    public boolean allowScan(ServerPlayer player) {
        if (!(level instanceof ServerLevel server)) return false;
        long now = server.getGameTime();
        long previous = SCAN_REQUESTS.getOrDefault(player, Long.MIN_VALUE);
        if ((lastScanRequest != Long.MIN_VALUE && now >= lastScanRequest && now - lastScanRequest < 20)
                || (previous != Long.MIN_VALUE && now >= previous && now - previous < 20)) return false;
        lastScanRequest = now;
        SCAN_REQUESTS.put(player, now);
        return true;
    }

    ServerPlayer assemblyPlayer(ServerLevel server) {
        // Automated builders use NeoForge's standard fake player so protection mods can deny them.
        return assemblyOwner == null
                ? FakePlayerFactory.getMinecraft(server)
                : server.getServer().getPlayerList().getPlayer(assemblyOwner);
    }

    public void beginAssembly() {
        beginAssembly(null);
    }

    public void beginAssembly(ServerPlayer player) {
        if (!(level instanceof ServerLevel server)) return;
        if (buildRemaining > 0) return;
        if (kind() == RocketPartBlock.Kind.DEPLOYABLE_BUILDER) DeployableAssembly.scan(this);
        else RocketAssembly.scan(this);
        if (!ready) return;
        if (energy.consume(100, true) < 100) {
            status = Component.translatable("status.adv_rocketry.rocket.assembly_requires_100_fe_per_tick");
            setChanged();
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            return;
        }
        buildTotal = Math.max(1, (int) Math.round(scannedVolume * AdvancedRocketryConfig.buildSpeedMultiplier()));
        buildRemaining = buildTotal;
        assemblyOwner = player == null ? null : player.getUUID();
        status = Component.translatable("status.adv_rocketry.rocket.assembling_rocket");
        setChanged();
        server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    public void tick() {
        clientSync.update(this, energy.getEnergyStored());
        if (buildRemaining <= 0 || !(level instanceof ServerLevel)) return;
        if (energy.consume(100, true) < 100) return;
        energy.consume(100, false);
        buildRemaining--;
        if (buildRemaining == 0) {
            if (kind() == RocketPartBlock.Kind.DEPLOYABLE_BUILDER) DeployableAssembly.assemble(this);
            else RocketAssembly.assemble(this);
            assemblyOwner = null;
        }
        if (buildRemaining == 0 || buildRemaining % 20 == 0) setChanged();
    }

    public final ItemStackHandler guidanceInventory = new ItemStackHandler(1) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            ItemStack chip = getStackInSlot(slot);
            if (PlanetIdChipItem.programmed(chip)) destination = PlanetIdChipItem.planet(chip);
            else if (chip.is(OrbitalRegistry.STATION_CHIP.get())) {
                destination = GalaxyData.SPACE_ID;
                stationId = StationLink.read(chip);
            }
            if (level instanceof ServerLevel server) {
                var route = GuidanceComputer.route(server, chip, worldPosition);
                if (route != null) {
                    destination = route.planet();
                    stationId = route.stationId();
                }
            }
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && GuidanceComputer.accepts(stack);
        }
    };
    public final ItemStackHandler stationInventory = new ItemStackHandler(4) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot) {
                case 0 -> stack.is(OrbitalRegistry.HATCH.get().asItem());
                case 1 -> stack.is(OrbitalRegistry.STATION_CHIP.get()) && !stack.has(ModComponents.STATION_LINK);
                default -> false;
            };
        }
    };
    public final MachineEnergy energy = new MachineEnergy(500000, Integer.MAX_VALUE, 0, this::setChanged) {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            fitCells();
            return super.receiveEnergy(amount, simulate);
        }

        @Override
        public int getMaxEnergyStored() {
            fitCells();
            return super.getMaxEnergyStored();
        }
    };

    private void fitCells() {
        if (energyCell()) energy.setCapacity(tankStats().scaledCapacity());
    }

    private final ClientSync clientSync = new ClientSync();
    // Capacity follows the part's data map entry, which can change on a datapack reload.
    public final FluidTank tank = new FluidTank(tankStats().scaledCapacity(), this::validFuel) {
        @Override
        public int fill(FluidStack resource, IFluidHandler.FluidAction action) {
            setCapacity(tankStats().scaledCapacity());
            return super.fill(resource, action);
        }

        @Override
        public int getCapacity() {
            return tankStats().scaledCapacity();
        }

        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };

    public RocketBlockEntity(BlockPos pos, BlockState state) {
        super(RocketRegistry.BLOCK_ENTITY.get(), pos, state);
    }

    public RocketPartBlock.@Nullable Kind kind() {
        return getBlockState().getBlock() instanceof RocketPartBlock part ? part.kind : null;
    }

    public RocketPartStats.Tank tankStats() {
        return getBlockState().getBlock() instanceof RocketPartBlock part ? part.tank() : RocketPartStats.Tank.DEFAULT;
    }

    public boolean energyCell() {
        return kind() == RocketPartBlock.Kind.TANK && tankStats().fuel() == RocketPartBlock.Fuel.ELECTRIC;
    }

    public RocketPartStats.Guidance guidanceStats() {
        return getBlockState().getBlock() instanceof RocketPartBlock part
                ? part.guidance()
                : RocketPartStats.Guidance.DEFAULT;
    }

    private boolean validFuel(FluidStack stack) {
        return getBlockState().getBlock() instanceof RocketPartBlock
                && RocketFuelRegistry.allowed(tankStats().fuel(), stack);
    }

    public void cycleDestination() {
        if (!(level instanceof ServerLevel serverLevel)) return;
        destination = GuidanceComputer.nextDestination(serverLevel, worldPosition, destination, guidanceStats());
        if (destination != GalaxyData.SPACE_ID) stationId = 0;
        setChanged();
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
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
        if (level == null || !(state.getBlock() instanceof RocketPartBlock part)) return;
        if (part.kind != RocketPartBlock.Kind.STATION_BUILDER && part.kind != RocketPartBlock.Kind.GUIDANCE) return;
        var contents = part.kind == RocketPartBlock.Kind.GUIDANCE ? guidanceInventory : stationInventory;
        for (int slot = 0; slot < contents.getSlots(); slot++)
            Block.popResource(level, pos, contents.getStackInSlot(slot));
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RocketMenu(id, inventory, this);
    }

    @Override
    protected void saveTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveTag(tag, registries);
        tag.putInt("destination", destination);
        tag.putLong("station_id", stationId);
        tag.putString("status", ComponentText.write(status, registries));
        tag.putBoolean("ready", ready);
        tag.putInt("mass", mass);
        tag.putInt("thrust", thrust);
        tag.putInt("fuel", fuel);
        tag.putBoolean("electric", electric);
        tag.putInt("scanned_volume", scannedVolume);
        tag.putInt("build_remaining", buildRemaining);
        tag.putInt("build_total", buildTotal);
        if (assemblyOwner != null) TagIo.putUuid(tag, "assembly_owner", assemblyOwner);
        tag.putInt("energy", energy.getEnergyStored());
        tag.put("tank", TagIo.save(tank, registries));
        tag.put("station_inventory", TagIo.save(stationInventory, registries));
        tag.put("station_landing_pads", stationLandingPads.copy());
        tag.put("guidance_inventory", TagIo.save(guidanceInventory, registries));
    }

    @Override
    protected void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        destination = tag.contains("destination") ? tag.getIntOr("destination", 0) : 1;
        stationId = tag.getLongOr("station_id", 0L);
        status = ComponentText.read(tag.getStringOr("status", ""), registries);
        ready = tag.getBooleanOr("ready", false);
        mass = tag.getIntOr("mass", 0);
        thrust = tag.getIntOr("thrust", 0);
        fuel = tag.getIntOr("fuel", 0);
        electric = tag.getBooleanOr("electric", false);
        scannedVolume = tag.getIntOr("scanned_volume", 0);
        buildRemaining = Math.max(0, tag.getIntOr("build_remaining", 0));
        buildTotal = Math.max(buildRemaining, tag.getIntOr("build_total", 0));
        assemblyOwner = TagIo.hasUuid(tag, "assembly_owner") ? TagIo.uuid(tag, "assembly_owner") : null;
        fitCells();
        energy.setEnergy(tag.getIntOr("energy", 0));
        TagIo.load(tank, registries, tag.getCompoundOrEmpty("tank"));
        if (tag.contains("station_inventory"))
            TagIo.load(stationInventory, registries, tag.getCompoundOrEmpty("station_inventory"));
        stationLandingPads = tag.getCompoundOrEmpty("station_landing_pads").copy();
        if (tag.contains("guidance_inventory"))
            TagIo.load(guidanceInventory, registries, tag.getCompoundOrEmpty("guidance_inventory"));
    }
}
