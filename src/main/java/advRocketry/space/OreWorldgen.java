// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.space;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Native ore features use the original per-ore count and clump settings at generation time. */
public final class OreWorldgen {
    private static final DeferredRegister<MapCodec<? extends Feature>> FEATURES =
            DeferredRegister.create(Registries.FEATURE_TYPE, Main.MODID);
    private static final DeferredRegister<MapCodec<? extends PlacementModifier>> MODIFIERS =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, Main.MODID);
    public static final List<String> NAMES = List.of("tin", "aluminum", "titanium", "dilithium", "iridium");

    static {
        FEATURES.register("configurable_ore", () -> ConfigurableOre.CODEC);
        MODIFIERS.register("ore_count", () -> ConfigurableCount.CODEC);
    }

    private OreWorldgen() {}

    public static ConfigurableOre feature(String name, List<BlockReplacement> targets) {
        return new ConfigurableOre(name, targets, 0);
    }

    public static ConfigurableCount count(String name) {
        return new ConfigurableCount(name);
    }

    public static void register(IEventBus bus) {
        FEATURES.register(bus);
        MODIFIERS.register(bus);
    }

    public record ConfigurableOre(String ore, List<BlockReplacement> targets, float discardChanceOnAirExposure)
            implements Feature {
        static final MapCodec<ConfigurableOre> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.STRING.fieldOf("ore").forGetter(ConfigurableOre::ore),
                        BlockReplacement.CODEC.listOf().fieldOf("targets").forGetter(ConfigurableOre::targets),
                        Codec.floatRange(0, 1)
                                .optionalFieldOf("discard_chance_on_air_exposure", 0f)
                                .forGetter(ConfigurableOre::discardChanceOnAirExposure))
                .apply(i, ConfigurableOre::new));

        @Override
        public MapCodec<ConfigurableOre> codec() {
            return CODEC;
        }

        @Override
        public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
            if (!AdvancedRocketryConfig.oreEnabled(ore)) return false;
            return new OreFeature(targets, AdvancedRocketryConfig.oreClumpSize(ore), discardChanceOnAirExposure)
                    .place(level, generator, random, origin);
        }
    }

    public record ConfigurableCount(String ore) implements RepeatingPlacement {
        static final MapCodec<ConfigurableCount> CODEC =
                Codec.STRING.fieldOf("ore").xmap(ConfigurableCount::new, ConfigurableCount::ore);

        @Override
        public int count(RandomSource random, BlockPos origin) {
            return AdvancedRocketryConfig.orePerChunk(ore, false);
        }

        @Override
        public MapCodec<ConfigurableCount> codec() {
            return CODEC;
        }
    }
}
