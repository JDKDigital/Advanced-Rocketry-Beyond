// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.util.AssemblyFailure;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Palette-compressed ship contents, including native block-entity inventories and components. */
public final class RocketStructure {
    private static final String LEGACY_BIPROPELLANT = "BIPROPELLANT";
    private static final int COMPACT_BITS = 4, WIDE_BITS = 6, HEIGHT_BITS = 6;

    // Convert the liquid volume once, before a saved mission or entity rewrites its block palette.
    public static void migrateLegacyPropellant(CompoundTag rocket) {
        if (!LEGACY_BIPROPELLANT.equals(rocket.getCompound("ship").getString("fuel")) || !rocket.contains("oxidizer"))
            return;
        double carry = Math.clamp(rocket.getDouble("primary_fuel_carry"), 0, 1)
                + Math.clamp(rocket.getDouble("oxidizer_fuel_carry"), 0, 1);
        rocket.putInt(
                "propellant",
                Math.clamp(
                        (long) rocket.getInt("propellant") + rocket.getInt("oxidizer") - (long) carry,
                        0,
                        Integer.MAX_VALUE));
        rocket.putDouble("primary_fuel_carry", carry - (long) carry);
        rocket.putString("primary_fluid", "adv_rocketry:rocket_fuel");
        rocket.remove("oxidizer");
        rocket.remove("oxidizer_fluid");
        rocket.remove("oxidizer_fuel_carry");
    }

    public record Cell(BlockPos position, BlockState state, CompoundTag data) {}

    public final List<Cell> cells = new ArrayList<>();
    public int width = 1, height = 1, depth = 1;
    public int thrust, consumption, capacity;
    private int nuclearMotors, nuclearCores;
    public int seats;
    public float drillingPower;
    public int intakePower;
    public RocketPartBlock.Fuel fuel = RocketPartBlock.Fuel.MONOPROPELLANT;
    public int destination = 1;
    public long stationId;

    public record StoredFuel(ResourceLocation primaryFluid, int primaryAmount) {}

    public StoredFuel storedFuel(HolderLookup.Provider registries) {
        ResourceLocation primary = RocketFuelRegistry.defaultFluid(fuel);
        int primaryAmount = 0;
        for (Cell cell : cells) {
            if (!(cell.state().getBlock() instanceof RocketPartBlock part) || part.kind != RocketPartBlock.Kind.TANK)
                continue;
            FluidTank tank = new FluidTank(1000);
            tank.readFromNBT(registries, cell.data().getCompound("tank"));
            if (tank.isEmpty()) continue;
            ResourceLocation fluid = RocketFuelRegistry.fluidId(tank.getFluid());
            if (!RocketFuelRegistry.allowed(part.fuel, tank.getFluid()))
                throw new AssemblyFailure(Component.translatable(
                        "message.adv_rocketry.rocket_structure.rocket_tank_contains_an_unconfigured_fuel"));
            if (primaryAmount > 0 && !primary.equals(fluid))
                throw new AssemblyFailure(Component.translatable(
                        "message.adv_rocketry.rocket_structure.do_not_mix_propellants_in_rocket"));
            primary = fluid;
            primaryAmount += tank.getFluidAmount();
        }
        return new StoredFuel(primary, primaryAmount);
    }

    void countNuclearParts() {
        if (fuel != RocketPartBlock.Fuel.NUCLEAR) return;
        nuclearMotors = 0;
        nuclearCores = 0;
        for (Cell cell : cells) {
            if (cell.state().getBlock() instanceof RocketPartBlock part
                    && part.kind == RocketPartBlock.Kind.ENGINE
                    && part.fuel == RocketPartBlock.Fuel.NUCLEAR) nuclearMotors++;
            if (cell.state().is(ProcessingRegistry.part("nuclear_core"))) nuclearCores++;
        }
    }

    int nuclearThrust(ResourceLocation fluid) {
        long motorThrust = (long) nuclearMotors * RocketFuelRegistry.nuclearThrust(fluid);
        long coreThrust = nuclearCores * Math.round(1000 * AdvancedRocketryConfig.nuclearCoreThrustRatio());
        return Math.clamp(
                Math.round(Math.min(motorThrust, coreThrust) * AdvancedRocketryConfig.rocketThrustMultiplier()),
                0,
                Integer.MAX_VALUE);
    }

    public CompoundTag save(boolean inventories) {
        CompoundTag tag = new CompoundTag();
        ListTag palette = new ListTag();
        Map<BlockState, Integer> states = new LinkedHashMap<>();
        int[] blocks = new int[cells.size()];
        ListTag entities = new ListTag();
        int bits = Math.max(width, depth) > 16 ? WIDE_BITS : COMPACT_BITS;
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            int index = states.computeIfAbsent(cell.state(), state -> {
                palette.add(NbtUtils.writeBlockState(state));
                return states.size();
            });
            blocks[i] = (index << (2 * bits + HEIGHT_BITS))
                    | (cell.position().getY() << (2 * bits))
                    | (cell.position().getZ() << bits)
                    | cell.position().getX();
            if (inventories && !cell.data().isEmpty()) {
                CompoundTag entity = new CompoundTag();
                entity.putInt("index", i);
                entity.put("data", cell.data().copy());
                entities.add(entity);
            }
        }
        tag.put("palette", palette);
        tag.putIntArray("blocks", blocks);
        if (bits != COMPACT_BITS) tag.putInt("position_bits", bits);
        tag.put("block_entities", entities);
        tag.putInt("width", width);
        tag.putInt("height", height);
        tag.putInt("depth", depth);
        tag.putInt("thrust", thrust);
        tag.putInt("consumption", consumption);
        tag.putInt("capacity", capacity);
        tag.putInt("seats", seats);
        tag.putFloat("drilling_power", drillingPower);
        tag.putInt("intake_power", intakePower);
        tag.putInt("destination", destination);
        tag.putLong("station_id", stationId);
        tag.putString("fuel", fuel.name());
        return tag;
    }

    public static RocketStructure load(CompoundTag tag) {
        RocketStructure structure = new RocketStructure();
        List<BlockState> palette = new ArrayList<>();
        for (Tag entry : tag.getList("palette", Tag.TAG_COMPOUND))
            palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), (CompoundTag) entry));
        Map<Integer, CompoundTag> entities = new HashMap<>();
        for (Tag entry : tag.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag entity = (CompoundTag) entry;
            entities.put(entity.getInt("index"), entity.getCompound("data"));
        }
        int[] blocks = tag.getIntArray("blocks");
        int bits = tag.contains("position_bits") ? tag.getInt("position_bits") : COMPACT_BITS;
        int mask = (1 << bits) - 1;
        for (int i = 0; i < blocks.length; i++) {
            int packed = blocks[i];
            int state = packed >>> (2 * bits + HEIGHT_BITS);
            if (state >= palette.size())
                throw new AssemblyFailure(Component.translatable(
                        "message.adv_rocketry.rocket_structure.rocket_contains_an_invalid_block_palette"));
            structure.cells.add(new Cell(
                    new BlockPos(
                            packed & mask,
                            (packed >>> (2 * bits)) & ((1 << HEIGHT_BITS) - 1),
                            (packed >>> bits) & mask),
                    palette.get(state),
                    entities.getOrDefault(i, new CompoundTag()).copy()));
        }
        structure.width = tag.getInt("width");
        structure.height = tag.getInt("height");
        structure.depth = tag.getInt("depth");
        structure.thrust = tag.getInt("thrust");
        structure.consumption = tag.getInt("consumption");
        structure.capacity = tag.getInt("capacity");
        structure.seats = tag.getInt("seats");
        structure.drillingPower = tag.getFloat("drilling_power");
        structure.intakePower = tag.getInt("intake_power");
        structure.destination = tag.getInt("destination");
        structure.stationId = tag.getLong("station_id");
        if (LEGACY_BIPROPELLANT.equals(tag.getString("fuel"))) {
            // Both retired tank blocks resolve to standard tanks via their registry aliases.
            structure.capacity =
                    Math.clamp((long) structure.capacity + tag.getInt("oxidizer_capacity"), 0, Integer.MAX_VALUE);
        } else {
            structure.fuel = RocketPartBlock.Fuel.valueOf(tag.getString("fuel"));
        }
        structure.countNuclearParts();
        return structure;
    }

    public double acceleration(float gravity) {
        return (thrust - cells.size() * gravity) / 10000d;
    }

    public int requiredFuel(int launchY, float gravity) {
        return requiredFuel(launchY, gravity, AdvancedRocketryConfig.orbitHeight());
    }

    public int requiredFuel(int launchY, float gravity, int orbitHeight) {
        double acceleration = acceleration(AdvancedRocketryConfig.gravityAffectsFuel() ? gravity : 1f);
        return acceleration <= 0
                ? Integer.MAX_VALUE
                : (int) Math.ceil(2 * consumption * Math.sqrt(2 * Math.max(0, orbitHeight - launchY) / acceleration));
    }
}
