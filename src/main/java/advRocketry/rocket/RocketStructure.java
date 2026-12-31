// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.util.AssemblyFailure;
import advRocketry.util.LegacyStacks;
import advRocketry.util.TagIo;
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
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Palette-compressed ship contents, including native block-entity inventories and components. */
public final class RocketStructure {
    private static final String LEGACY_BIPROPELLANT = "BIPROPELLANT";
    private static final int COMPACT_BITS = 4, WIDE_BITS = 6, HEIGHT_BITS = 6;

    public static void migrateLegacy(CompoundTag rocket) {
        if (LegacyStacks.upgrade(rocket))
            for (Tag entry : rocket.getCompoundOrEmpty("ship").getListOrEmpty("block_entities"))
                if (entry instanceof CompoundTag entity)
                    entity.getCompound("data").ifPresent(LegacyStacks::mark);
        migrateLegacyPropellant(rocket);
    }

    // Convert the liquid volume once, before a saved mission or entity rewrites its block palette.
    private static void migrateLegacyPropellant(CompoundTag rocket) {
        if (!LEGACY_BIPROPELLANT.equals(rocket.getCompoundOrEmpty("ship").getStringOr("fuel", ""))
                || !rocket.contains("oxidizer")) return;
        double carry = Math.clamp(rocket.getDoubleOr("primary_fuel_carry", 0D), 0, 1)
                + Math.clamp(rocket.getDoubleOr("oxidizer_fuel_carry", 0D), 0, 1);
        rocket.putInt(
                "propellant",
                Math.clamp(
                        (long) rocket.getIntOr("propellant", 0) + rocket.getIntOr("oxidizer", 0) - (long) carry,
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
    public RocketPartStats.Guidance guidance = RocketPartStats.Guidance.DEFAULT;
    public int destination = 1;
    public long stationId;

    public record StoredFuel(Identifier primaryFluid, int primaryAmount) {}

    public StoredFuel storedFuel(HolderLookup.Provider registries) {
        Identifier primary = RocketFuelRegistry.defaultFluid(fuel);
        int primaryAmount = 0;
        for (Cell cell : cells) {
            if (!(cell.state().getBlock() instanceof RocketPartBlock part) || part.kind != RocketPartBlock.Kind.TANK)
                continue;
            if (fuel == RocketPartBlock.Fuel.ELECTRIC) {
                primaryAmount = (int) Math.min(
                        Integer.MAX_VALUE, (long) primaryAmount + cell.data().getIntOr("energy", 0));
                continue;
            }
            FluidTank tank = new FluidTank(1000);
            TagIo.load(tank, registries, cell.data().getCompoundOrEmpty("tank"));
            if (tank.isEmpty()) continue;
            Identifier fluid = RocketFuelRegistry.fluidId(tank.getFluid());
            if (!RocketFuelRegistry.allowed(part.tank().fuel(), tank.getFluid()))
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
                    && part.engine().fuel() == RocketPartBlock.Fuel.NUCLEAR) nuclearMotors++;
            if (cell.state().is(ProcessingRegistry.part("nuclear_core"))) nuclearCores++;
        }
    }

    int nuclearThrust(Identifier fluid) {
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
        guidance.minOrbit().ifPresent(min -> tag.putInt("guidance_min_orbit", min));
        guidance.maxOrbit().ifPresent(max -> tag.putInt("guidance_max_orbit", max));
        return tag;
    }

    public CompoundTag clientSave(HolderLookup.Provider registries) {
        CompoundTag tag = save(false);
        ListTag entities = new ListTag();
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            if (cell.data().isEmpty()) continue;
            BlockEntity entity = BlockEntity.loadStatic(cell.position(), cell.state(), cell.data(), registries);
            if (entity == null) continue;
            CompoundTag update = entity.getUpdateTag(registries);
            if (update.isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("index", i);
            entry.put("data", update);
            entities.add(entry);
        }
        tag.put("block_entities", entities);
        return tag;
    }

    public static RocketStructure load(CompoundTag tag) {
        RocketStructure structure = new RocketStructure();
        List<BlockState> palette = new ArrayList<>();
        for (Tag entry : tag.getListOrEmpty("palette"))
            palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, (CompoundTag) entry));
        Map<Integer, CompoundTag> entities = new HashMap<>();
        for (Tag entry : tag.getListOrEmpty("block_entities")) {
            CompoundTag entity = (CompoundTag) entry;
            entities.put(entity.getIntOr("index", 0), entity.getCompoundOrEmpty("data"));
        }
        int[] blocks = tag.getIntArray("blocks").orElse(new int[0]);
        int bits = tag.getIntOr("position_bits", COMPACT_BITS);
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
        structure.width = tag.getIntOr("width", 0);
        structure.height = tag.getIntOr("height", 0);
        structure.depth = tag.getIntOr("depth", 0);
        structure.thrust = tag.getIntOr("thrust", 0);
        structure.consumption = tag.getIntOr("consumption", 0);
        structure.capacity = tag.getIntOr("capacity", 0);
        structure.seats = tag.getIntOr("seats", 0);
        structure.drillingPower = tag.getFloatOr("drilling_power", 0F);
        structure.intakePower = tag.getIntOr("intake_power", 0);
        structure.destination = tag.getIntOr("destination", 0);
        structure.stationId = tag.getLongOr("station_id", 0L);
        structure.guidance =
                new RocketPartStats.Guidance(tag.getInt("guidance_min_orbit"), tag.getInt("guidance_max_orbit"));
        if (LEGACY_BIPROPELLANT.equals(tag.getStringOr("fuel", ""))) {
            // Both retired tank blocks resolve to standard tanks via their registry aliases.
            structure.capacity =
                    Math.clamp((long) structure.capacity + tag.getIntOr("oxidizer_capacity", 0), 0, Integer.MAX_VALUE);
        } else {
            structure.fuel = RocketPartBlock.Fuel.valueOf(tag.getStringOr("fuel", ""));
        }
        structure.countNuclearParts();
        return structure;
    }

    public int capacityPoints() {
        return fuel == RocketPartBlock.Fuel.ELECTRIC ? capacity / RocketFuelRegistry.FE_PER_FUEL_POINT : capacity;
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
