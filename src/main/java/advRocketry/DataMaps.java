package advRocketry;

import advRocketry.api.AirSupply;
import advRocketry.api.HazardProtection;
import advRocketry.api.HelmetDisplay;
import advRocketry.rocket.RocketPartStats;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

public final class DataMaps {
    private static final Codec<Float> POSITIVE = Codec.floatRange(Float.MIN_NORMAL, Float.MAX_VALUE);

    public record BlackHoleFuel(int burnTime) {
        public static final Codec<BlackHoleFuel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        ExtraCodecs.POSITIVE_INT.fieldOf("burn_time").forGetter(BlackHoleFuel::burnTime))
                .apply(instance, BlackHoleFuel::new));
    }

    public record Propellant(Optional<Float> monopropellant, Optional<Float> nuclear, int nuclearThrust) {
        public static final int DEFAULT_NUCLEAR_THRUST = 35;
        public static final Codec<Propellant> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        POSITIVE.optionalFieldOf("monopropellant").forGetter(Propellant::monopropellant),
                        POSITIVE.optionalFieldOf("nuclear").forGetter(Propellant::nuclear),
                        ExtraCodecs.POSITIVE_INT
                                .optionalFieldOf("nuclear_thrust", DEFAULT_NUCLEAR_THRUST)
                                .forGetter(Propellant::nuclearThrust))
                .apply(instance, Propellant::new));
    }

    public record GasGiantGas(float minGravity, float maxGravity, float chance) {
        public static final Codec<GasGiantGas> CODEC = RecordCodecBuilder.<GasGiantGas>create(instance ->
                        instance.group(
                                        Codec.floatRange(0, Float.MAX_VALUE)
                                                .optionalFieldOf("min_gravity", 0f)
                                                .forGetter(GasGiantGas::minGravity),
                                        Codec.floatRange(0, Float.MAX_VALUE)
                                                .optionalFieldOf("max_gravity", 16f)
                                                .forGetter(GasGiantGas::maxGravity),
                                        Codec.floatRange(0, 1)
                                                .optionalFieldOf("chance", 1f)
                                                .forGetter(GasGiantGas::chance))
                                .apply(instance, GasGiantGas::new))
                .validate(gas -> gas.maxGravity < gas.minGravity
                        ? DataResult.error(() -> "max_gravity is below min_gravity")
                        : DataResult.success(gas));
    }

    public record SatelliteModule(int powerGeneration, int energyStorage, int dataStorage, int horizonBonus) {
        public SatelliteModule(int powerGeneration, int energyStorage, int dataStorage) {
            this(powerGeneration, energyStorage, dataStorage, 0);
        }

        public static final Codec<SatelliteModule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        ExtraCodecs.NON_NEGATIVE_INT
                                .optionalFieldOf("power_generation", 0)
                                .forGetter(SatelliteModule::powerGeneration),
                        ExtraCodecs.NON_NEGATIVE_INT
                                .optionalFieldOf("energy_storage", 0)
                                .forGetter(SatelliteModule::energyStorage),
                        ExtraCodecs.NON_NEGATIVE_INT
                                .optionalFieldOf("data_storage", 0)
                                .forGetter(SatelliteModule::dataStorage),
                        Codec.intRange(0, 10000)
                                .optionalFieldOf("horizon_bonus_percent", 0)
                                .forGetter(SatelliteModule::horizonBonus))
                .apply(instance, SatelliteModule::new));
    }

    public static final DataMapType<Item, BlackHoleFuel> BLACK_HOLE_FUEL =
            type("black_hole_fuel", Registries.ITEM, BlackHoleFuel.CODEC);
    public static final DataMapType<Fluid, Propellant> ROCKET_PROPELLANT =
            type("rocket_propellant", Registries.FLUID, Propellant.CODEC);
    public static final DataMapType<Fluid, GasGiantGas> GAS_GIANT_GAS =
            type("gas_giant_gas", Registries.FLUID, GasGiantGas.CODEC);
    public static final DataMapType<Item, SatelliteModule> SATELLITE_MODULE =
            type("satellite_module", Registries.ITEM, SatelliteModule.CODEC);
    public static final DataMapType<Block, Float> PROCESSING_TIME =
            type("processing_time", Registries.BLOCK, Codec.floatRange(.001f, 1000f));
    public static final DataMapType<Block, RocketPartStats.Engine> ROCKET_ENGINE =
            type("rocket_engine", Registries.BLOCK, RocketPartStats.Engine.CODEC);
    public static final DataMapType<Block, RocketPartStats.Tank> ROCKET_TANK =
            type("rocket_tank", Registries.BLOCK, RocketPartStats.Tank.CODEC);
    public static final DataMapType<Block, RocketPartStats.Guidance> ROCKET_GUIDANCE =
            type("rocket_guidance", Registries.BLOCK, RocketPartStats.Guidance.CODEC);
    public static final DataMapType<Block, RocketPartStats.Builder> ROCKET_BUILDER =
            type("rocket_builder", Registries.BLOCK, RocketPartStats.Builder.CODEC);
    public static final DataMapType<Item, HazardProtection> HAZARD_PROTECTION =
            type("hazard_protection", Registries.ITEM, HazardProtection.CODEC);
    public static final DataMapType<Item, AirSupply> AIR_SUPPLY = type("air_supply", Registries.ITEM, AirSupply.CODEC);
    public static final DataMapType<Item, HelmetDisplay> HELMET_DISPLAY =
            type("helmet_display", Registries.ITEM, HelmetDisplay.CODEC);

    private DataMaps() {}

    private static <R, T> DataMapType<R, T> type(String name, ResourceKey<Registry<R>> registry, Codec<T> codec) {
        return DataMapType.builder(Identifier.fromNamespaceAndPath(Main.MODID, name), registry, codec)
                .synced(codec, false)
                .build();
    }

    public static void register(IEventBus bus) {
        bus.addListener(DataMaps::types);
    }

    private static void types(RegisterDataMapTypesEvent event) {
        event.register(BLACK_HOLE_FUEL);
        event.register(ROCKET_PROPELLANT);
        event.register(GAS_GIANT_GAS);
        event.register(SATELLITE_MODULE);
        event.register(PROCESSING_TIME);
        event.register(ROCKET_ENGINE);
        event.register(ROCKET_TANK);
        event.register(ROCKET_GUIDANCE);
        event.register(ROCKET_BUILDER);
        event.register(HAZARD_PROTECTION);
        event.register(AIR_SUPPLY);
        event.register(HELMET_DISPLAY);
    }
}
