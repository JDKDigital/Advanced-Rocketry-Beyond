// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.DataMaps;
import advRocketry.space.Planet;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/** Rocket part stats, read from one block data map per part kind. */
public final class RocketPartStats {
    public static final int DEFAULT_CAPACITY = 1000;

    private RocketPartStats() {}

    public record Engine(RocketPartBlock.Fuel fuel, int thrust, int consumption) {
        public static final Engine NONE = new Engine(RocketPartBlock.Fuel.MONOPROPELLANT, 0, 0);

        public static final Codec<Engine> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        RocketPartBlock.Fuel.CODEC
                                .optionalFieldOf("fuel", RocketPartBlock.Fuel.MONOPROPELLANT)
                                .forGetter(Engine::fuel),
                        ExtraCodecs.NON_NEGATIVE_INT
                                .optionalFieldOf("thrust", 0)
                                .forGetter(Engine::thrust),
                        ExtraCodecs.NON_NEGATIVE_INT.fieldOf("consumption").forGetter(Engine::consumption))
                .apply(instance, Engine::new));
    }

    public record Tank(RocketPartBlock.Fuel fuel, int capacity) {
        public static final Tank DEFAULT = new Tank(RocketPartBlock.Fuel.MONOPROPELLANT, DEFAULT_CAPACITY);

        public static final Codec<Tank> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        RocketPartBlock.Fuel.CODEC
                                .optionalFieldOf("fuel", RocketPartBlock.Fuel.MONOPROPELLANT)
                                .forGetter(Tank::fuel),
                        ExtraCodecs.POSITIVE_INT.fieldOf("capacity").forGetter(Tank::capacity))
                .apply(instance, Tank::new));

        /** Capacity in millibuckets after the server's fuel capacity multiplier. */
        public int scaledCapacity() {
            return Math.max(1, (int) Math.round(capacity * AdvancedRocketryConfig.fuelCapacityMultiplier()));
        }
    }

    public record Guidance(Optional<Integer> minOrbit, Optional<Integer> maxOrbit) {
        public static final Guidance DEFAULT = new Guidance(Optional.empty(), Optional.empty());

        public static final Codec<Guidance> CODEC = RecordCodecBuilder.<Guidance>create(instance -> instance.group(
                                ExtraCodecs.NON_NEGATIVE_INT
                                        .optionalFieldOf("min_orbit")
                                        .forGetter(Guidance::minOrbit),
                                ExtraCodecs.NON_NEGATIVE_INT
                                        .optionalFieldOf("max_orbit")
                                        .forGetter(Guidance::maxOrbit))
                        .apply(instance, Guidance::new))
                .validate(guidance -> guidance.minOrbit.isPresent()
                                && guidance.maxOrbit.isPresent()
                                && guidance.minOrbit.get() > guidance.maxOrbit.get()
                        ? DataResult.error(() -> "min_orbit is above max_orbit")
                        : DataResult.success(guidance));

        /** Whether a rocket from {@code from} may fly to {@code to}; its own moon system is always allowed. */
        public boolean allows(Planet from, Planet to, IntFunction<Planet> planets) {
            Planet origin = from.root(planets), target = to.root(planets);
            if (origin.id == target.id) return true;
            return minOrbit.map(min -> target.orbitalDistance >= min).orElse(true)
                    && maxOrbit.map(max -> target.orbitalDistance <= max).orElse(true);
        }

        /** The smallest window covering both. */
        public Guidance widest(Guidance other) {
            return new Guidance(
                    minOrbit.isEmpty() || other.minOrbit.isEmpty()
                            ? Optional.empty()
                            : Optional.of(Math.min(minOrbit.get(), other.minOrbit.get())),
                    maxOrbit.isEmpty() || other.maxOrbit.isEmpty()
                            ? Optional.empty()
                            : Optional.of(Math.max(maxOrbit.get(), other.maxOrbit.get())));
        }
    }

    public record Builder(Optional<HolderSet<Block>> parts) {
        public static final Builder DEFAULT = new Builder(Optional.empty());

        public static final Codec<Builder> CODEC =
                RecordCodecBuilder.create(instance -> instance.group(RegistryCodecs.homogeneousList(Registries.BLOCK)
                                .optionalFieldOf("parts")
                                .forGetter(Builder::parts))
                        .apply(instance, Builder::new));

        /** Whether this builder may assemble {@code part}. */
        public boolean accepts(Block part) {
            return parts.map(set -> set.contains(part.builtInRegistryHolder())).orElse(true);
        }
    }

    /** Data map entries that have no effect. */
    static List<String> problems(Registry<Block> blocks) {
        List<String> problems = new ArrayList<>();
        misplaced(blocks, DataMaps.ROCKET_ENGINE, Set.of(RocketPartBlock.Kind.ENGINE), "an engine", problems);
        misplaced(blocks, DataMaps.ROCKET_TANK, Set.of(RocketPartBlock.Kind.TANK), "a tank", problems);
        misplaced(blocks, DataMaps.ROCKET_GUIDANCE, Set.of(RocketPartBlock.Kind.GUIDANCE), "a guidance", problems);
        misplaced(
                blocks,
                DataMaps.ROCKET_BUILDER,
                Set.of(RocketPartBlock.Kind.BUILDER, RocketPartBlock.Kind.DEPLOYABLE_BUILDER),
                "a rocket builder",
                problems);
        blocks.getDataMap(DataMaps.ROCKET_BUILDER)
                .forEach((key, builder) -> builder.parts()
                        .filter(parts -> parts.size() == 0)
                        .flatMap(HolderSet::unwrapKey)
                        .ifPresent(tag -> problems.add("The rocket builder " + key.identifier()
                                + " cannot assemble any part: the block tag " + tag.location()
                                + " is missing or empty")));
        RocketRegistry.parts().forEach(part -> {
            Engine engine = part.engine();
            if (part.kind == RocketPartBlock.Kind.ENGINE
                    && engine.fuel() != RocketPartBlock.Fuel.NUCLEAR
                    && engine.thrust() == 0)
                problems.add("Rocket engine " + blocks.getKey(part) + " produces no thrust; give it a thrust in the "
                        + DataMaps.ROCKET_ENGINE.id() + " data map");
        });
        return problems;
    }

    private static void misplaced(
            Registry<Block> blocks,
            DataMapType<Block, ?> type,
            Set<RocketPartBlock.Kind> kinds,
            String kind,
            List<String> problems) {
        for (ResourceKey<Block> key : blocks.getDataMap(type).keySet())
            if (!(blocks.getValue(key) instanceof RocketPartBlock part) || !kinds.contains(part.kind))
                problems.add("The " + type.id() + " entry for " + key.identifier() + " is ignored: it is not " + kind
                        + " part");
    }
}
