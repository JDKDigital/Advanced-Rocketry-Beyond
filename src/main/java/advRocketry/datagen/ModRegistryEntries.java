package advRocketry.datagen;

import advRocketry.DataRegistries;
import advRocketry.Main;
import advRocketry.orbit.AsteroidCatalog;
import advRocketry.space.OreWorldgen;
import advRocketry.space.PlanetClock;
import advRocketry.space.PlanetDefinition;
import advRocketry.space.PlanetVegetation;
import advRocketry.space.StarDefinition;
import advRocketry.space.TerrainType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.data.worldgen.Carvers;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.EasingType;
import net.minecraft.util.TriState;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.attribute.AmbientAdditionsSettings;
import net.minecraft.world.attribute.AmbientParticle;
import net.minecraft.world.attribute.AmbientSounds;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.attribute.modifier.BooleanModifier;
import net.minecraft.world.attribute.modifier.ColorModifier;
import net.minecraft.world.attribute.modifier.FloatModifier;
import net.minecraft.world.clock.ClockTimeMarkers;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;
import net.minecraft.world.timeline.Timeline;
import net.minecraft.world.timeline.Timelines;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.neoforged.neoforge.data.event.DatapackRegistryGatherer;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

final class ModRegistryEntries {
    private ModRegistryEntries() {}

    static void gather(DatapackRegistryGatherer gatherer) {
        gatherer.add(Registries.WORLD_CLOCK, ModRegistryEntries::worldClocks)
                .add(Registries.TIMELINE, ModRegistryEntries::timelines)
                .add(Registries.DIMENSION_TYPE, ModRegistryEntries::dimensionTypes)
                .add(Registries.FEATURE, ModRegistryEntries::features)
                .add(Registries.PLACED_FEATURE, ModRegistryEntries::placedFeatures)
                .add(Registries.BIOME, ModRegistryEntries::biomes)
                .add(Registries.ENCHANTMENT, ModRegistryEntries::enchantments)
                .add(NeoForgeRegistries.Keys.BIOME_MODIFIERS, ModRegistryEntries::biomeModifiers)
                .add(DataRegistries.ASTEROID, ModRegistryEntries::asteroids)
                .add(DataRegistries.STAR, ModRegistryEntries::stars)
                .add(DataRegistries.PLANET, ModRegistryEntries::planets)
                .add(DataRegistries.MULTIBLOCK, ModMultiblocks::bootstrap);
    }

    private static <T> ResourceKey<T> key(ResourceKey<? extends Registry<T>> registry, String path) {
        return ResourceKey.create(registry, Identifier.fromNamespaceAndPath(Main.MODID, path));
    }

    private static void worldClocks(BootstrapContext<WorldClock> context) {
        for (int slot = 0; slot < PlanetClock.SLOTS; slot++)
            context.register(key(Registries.WORLD_CLOCK, PlanetClock.typeName(slot)), new WorldClock());
        context.register(key(Registries.WORLD_CLOCK, "space"), new WorldClock());
    }

    private static void timelines(BootstrapContext<Timeline> context) {
        var clocks = context.lookup(Registries.WORLD_CLOCK);
        for (int slot = 0; slot < PlanetClock.SLOTS; slot++)
            context.register(
                    key(Registries.TIMELINE, PlanetClock.timelineName(slot)),
                    planetDay(clocks.getOrThrow(key(Registries.WORLD_CLOCK, PlanetClock.typeName(slot)))));
    }

    private static Timeline planetDay(Holder<WorldClock> clock) {
        EasingType skyAngleEase = EasingType.symmetricCubicBezier(0.362F, 0.241F);
        return Timeline.builder(clock)
                .setPeriodTicks(24000)
                .addTimeMarker(ClockTimeMarkers.DAY, 1000, true)
                .addTimeMarker(ClockTimeMarkers.NOON, 6000, true)
                .addTimeMarker(ClockTimeMarkers.NIGHT, 13000, true)
                .addTimeMarker(ClockTimeMarkers.MIDNIGHT, 18000, true)
                .addTimeMarker(ClockTimeMarkers.WAKE_UP_FROM_SLEEP, 0)
                .addTimeMarker(ClockTimeMarkers.ROLL_VILLAGE_SIEGE, 18000)
                .addTrack(
                        EnvironmentAttributes.SUN_ANGLE,
                        track -> track.setEasing(skyAngleEase)
                                .addKeyframe(6000, 360.0F)
                                .addKeyframe(6000, 0.0F))
                .addTrack(
                        EnvironmentAttributes.MOON_ANGLE,
                        track -> track.setEasing(skyAngleEase)
                                .addKeyframe(6000, 540.0F)
                                .addKeyframe(6000, 180.0F))
                .addTrack(
                        EnvironmentAttributes.STAR_ANGLE,
                        track -> track.setEasing(skyAngleEase)
                                .addKeyframe(6000, 360.0F)
                                .addKeyframe(6000, 0.0F))
                .addModifierTrack(
                        EnvironmentAttributes.FIREFLY_BUSH_SOUNDS,
                        BooleanModifier.OR,
                        track -> track.addKeyframe(12600, true).addKeyframe(23401, false))
                .addModifierTrack(
                        EnvironmentAttributes.FOG_COLOR,
                        ColorModifier.MULTIPLY_RGB,
                        track -> track.addKeyframe(133, ARGB.vector3fFromRGB24(-1))
                                .addKeyframe(11867, ARGB.vector3fFromRGB24(-1))
                                .addKeyframe(13670, ARGB.vector3fFromRGB24(Timelines.NIGHT_FOG_COLOR_MULTIPLIER))
                                .addKeyframe(22330, ARGB.vector3fFromRGB24(Timelines.NIGHT_FOG_COLOR_MULTIPLIER)))
                .addModifierTrack(
                        EnvironmentAttributes.SKY_COLOR,
                        ColorModifier.MULTIPLY_RGB,
                        track -> track.addKeyframe(133, ARGB.vector3fFromRGB24(-1))
                                .addKeyframe(11867, ARGB.vector3fFromRGB24(-1))
                                .addKeyframe(13670, ARGB.vector3fFromRGB24(-16777216))
                                .addKeyframe(22330, ARGB.vector3fFromRGB24(-16777216)))
                .addModifierTrack(
                        EnvironmentAttributes.SKY_LIGHT_COLOR,
                        ColorModifier.MULTIPLY_RGB,
                        track -> track.addKeyframe(730, ARGB.vector3fFromRGB24(-1))
                                .addKeyframe(11270, ARGB.vector3fFromRGB24(-1))
                                .addKeyframe(13140, ARGB.vector3fFromRGB24(Timelines.NIGHT_SKY_LIGHT_COLOR))
                                .addKeyframe(22860, ARGB.vector3fFromRGB24(Timelines.NIGHT_SKY_LIGHT_COLOR)))
                .addModifierTrack(
                        EnvironmentAttributes.SKY_LIGHT_FACTOR,
                        FloatModifier.MULTIPLY,
                        track -> track.addKeyframe(730, 1.0F)
                                .addKeyframe(11270, 1.0F)
                                .addKeyframe(13140, 0.24F)
                                .addKeyframe(22860, 0.24F))
                .addModifierTrack(
                        EnvironmentAttributes.SKY_LIGHT_LEVEL,
                        FloatModifier.MULTIPLY,
                        track -> track.addKeyframe(133, 1.0F)
                                .addKeyframe(11867, 1.0F)
                                .addKeyframe(13670, 0.26666668F)
                                .addKeyframe(22330, 0.26666668F))
                .addTrack(
                        EnvironmentAttributes.SUNRISE_SUNSET_COLOR,
                        track -> track.addKeyframe(71, ARGB.vector4fFromARGB32(1609540403))
                                .addKeyframe(310, ARGB.vector4fFromARGB32(703969843))
                                .addKeyframe(565, ARGB.vector4fFromARGB32(117167155))
                                .addKeyframe(730, ARGB.vector4fFromARGB32(16770355))
                                .addKeyframe(11270, ARGB.vector4fFromARGB32(16770355))
                                .addKeyframe(11397, ARGB.vector4fFromARGB32(83679283))
                                .addKeyframe(11522, ARGB.vector4fFromARGB32(268028723))
                                .addKeyframe(11690, ARGB.vector4fFromARGB32(703969843))
                                .addKeyframe(11929, ARGB.vector4fFromARGB32(1609540403))
                                .addKeyframe(12243, ARGB.vector4fFromARGB32(-1310226637))
                                .addKeyframe(12358, ARGB.vector4fFromARGB32(-857440717))
                                .addKeyframe(12512, ARGB.vector4fFromARGB32(-371166669))
                                .addKeyframe(12613, ARGB.vector4fFromARGB32(-153261261))
                                .addKeyframe(12732, ARGB.vector4fFromARGB32(-19242189))
                                .addKeyframe(12841, ARGB.vector4fFromARGB32(-19440589))
                                .addKeyframe(13035, ARGB.vector4fFromARGB32(-321760973))
                                .addKeyframe(13252, ARGB.vector4fFromARGB32(-1043577037))
                                .addKeyframe(13775, ARGB.vector4fFromARGB32(918435635))
                                .addKeyframe(13888, ARGB.vector4fFromARGB32(532362547))
                                .addKeyframe(14039, ARGB.vector4fFromARGB32(163001139))
                                .addKeyframe(14192, ARGB.vector4fFromARGB32(11744051))
                                .addKeyframe(21807, ARGB.vector4fFromARGB32(11678515))
                                .addKeyframe(21961, ARGB.vector4fFromARGB32(163001139))
                                .addKeyframe(22112, ARGB.vector4fFromARGB32(532362547))
                                .addKeyframe(22225, ARGB.vector4fFromARGB32(918435635))
                                .addKeyframe(22748, ARGB.vector4fFromARGB32(-1043577037))
                                .addKeyframe(22965, ARGB.vector4fFromARGB32(-321760973))
                                .addKeyframe(23159, ARGB.vector4fFromARGB32(-19440589))
                                .addKeyframe(23272, ARGB.vector4fFromARGB32(-19242189))
                                .addKeyframe(23488, ARGB.vector4fFromARGB32(-371166669))
                                .addKeyframe(23642, ARGB.vector4fFromARGB32(-857440717))
                                .addKeyframe(23757, ARGB.vector4fFromARGB32(-1310226637)))
                .addModifierTrack(
                        EnvironmentAttributes.STAR_BRIGHTNESS,
                        FloatModifier.MAXIMUM,
                        track -> track.addKeyframe(92, 0.037F)
                                .addKeyframe(627, 0.0F)
                                .addKeyframe(11373, 0.0F)
                                .addKeyframe(11732, 0.016F)
                                .addKeyframe(11959, 0.044F)
                                .addKeyframe(12399, 0.143F)
                                .addKeyframe(12729, 0.258F)
                                .addKeyframe(13228, 0.5F)
                                .addKeyframe(22772, 0.5F)
                                .addKeyframe(23032, 0.364F)
                                .addKeyframe(23356, 0.225F)
                                .addKeyframe(23758, 0.101F))
                .addModifierTrack(
                        EnvironmentAttributes.CLOUD_COLOR,
                        ColorModifier.MULTIPLY_ARGB,
                        track -> track.addKeyframe(133, ARGB.vector4fFromARGB32(-1))
                                .addKeyframe(11867, ARGB.vector4fFromARGB32(-1))
                                .addKeyframe(13670, ARGB.vector4fFromARGB32(Timelines.NIGHT_CLOUD_COLOR_MULTIPLIER))
                                .addKeyframe(22330, ARGB.vector4fFromARGB32(Timelines.NIGHT_CLOUD_COLOR_MULTIPLIER)))
                .addTrack(
                        EnvironmentAttributes.EYEBLOSSOM_OPEN,
                        track -> track.addKeyframe(12600, TriState.TRUE).addKeyframe(23401, TriState.FALSE))
                .addModifierTrack(
                        EnvironmentAttributes.CREAKING_ACTIVE,
                        BooleanModifier.OR,
                        track -> track.addKeyframe(12600, true).addKeyframe(23401, false))
                .addModifierTrack(
                        EnvironmentAttributes.TURTLE_EGG_HATCH_CHANCE,
                        FloatModifier.MAXIMUM,
                        track -> track.setEasing(EasingType.CONSTANT)
                                .addKeyframe(21062, 1.0F)
                                .addKeyframe(21905, 0.002F))
                .addModifierTrack(
                        EnvironmentAttributes.CAT_WAKING_UP_GIFT_CHANCE,
                        FloatModifier.MAXIMUM,
                        track -> track.setEasing(EasingType.CONSTANT)
                                .addKeyframe(362, 0.0F)
                                .addKeyframe(23667, 0.7F))
                .addModifierTrack(
                        EnvironmentAttributes.BEES_STAY_IN_HIVE,
                        BooleanModifier.OR,
                        track -> track.addKeyframe(12542, true).addKeyframe(23460, false))
                .addModifierTrack(
                        EnvironmentAttributes.MONSTERS_BURN,
                        BooleanModifier.OR,
                        track -> track.addKeyframe(12542, false).addKeyframe(23460, true))
                .build();
    }

    private static void dimensionTypes(BootstrapContext<DimensionType> context) {
        var clocks = context.lookup(Registries.WORLD_CLOCK);
        var timelines = context.lookup(Registries.TIMELINE);
        var infiniburn = context.lookup(Registries.BLOCK).getOrThrow(BlockTags.INFINIBURN_OVERWORLD);
        for (int slot = 0; slot < PlanetClock.SLOTS; slot++)
            context.register(
                    key(Registries.DIMENSION_TYPE, PlanetClock.typeName(slot)),
                    dimension(
                            false,
                            infiniburn,
                            EnvironmentAttributeMap.builder()
                                    .set(EnvironmentAttributes.CAN_START_RAID, false)
                                    .set(EnvironmentAttributes.CAN_PILLAGER_PATROL_SPAWN, false)
                                    .build(),
                            HolderSet.direct(
                                    timelines.getOrThrow(key(Registries.TIMELINE, PlanetClock.timelineName(slot)))),
                            clocks.getOrThrow(key(Registries.WORLD_CLOCK, PlanetClock.typeName(slot)))));
        context.register(
                key(Registries.DIMENSION_TYPE, "space"),
                dimension(
                        true,
                        infiniburn,
                        EnvironmentAttributeMap.builder()
                                .set(EnvironmentAttributes.SKY_LIGHT_LEVEL, 4f)
                                .set(EnvironmentAttributes.SKY_LIGHT_FACTOR, Timelines.NIGHT_SKY_LIGHT_FACTOR)
                                .set(
                                        EnvironmentAttributes.SKY_LIGHT_COLOR,
                                        ARGB.vector3fFromRGB24(Timelines.NIGHT_SKY_LIGHT_COLOR))
                                .set(EnvironmentAttributes.STAR_BRIGHTNESS, .5f)
                                .set(EnvironmentAttributes.CAN_START_RAID, false)
                                .set(EnvironmentAttributes.CAN_PILLAGER_PATROL_SPAWN, false)
                                .set(
                                        EnvironmentAttributes.BED_RULE,
                                        new BedRule(
                                                BedRule.Rule.ALWAYS,
                                                BedRule.Rule.ALWAYS,
                                                false,
                                                false,
                                                Optional.empty()))
                                .build(),
                        HolderSet.empty(),
                        clocks.getOrThrow(key(Registries.WORLD_CLOCK, "space"))));
    }

    private static DimensionType dimension(
            boolean fixedTime,
            HolderSet<Block> infiniburn,
            EnvironmentAttributeMap attributes,
            HolderSet<Timeline> timelines,
            Holder<WorldClock> clock) {
        return new DimensionType(
                fixedTime,
                true,
                false,
                false,
                1,
                -64,
                384,
                384,
                infiniburn,
                0,
                new DimensionType.MonsterSettings(ConstantInt.of(0), 0),
                DimensionType.Skybox.OVERWORLD,
                CardinalLighting.Type.DEFAULT,
                attributes,
                timelines,
                Optional.of(clock));
    }

    private static void features(BootstrapContext<Feature> context) {
        context.register(key(Registries.FEATURE, "planet_ecosystem"), PlanetVegetation.ECOSYSTEM);
        context.register(key(Registries.FEATURE, "rootwood_tree"), PlanetVegetation.ROOTWOOD);
        for (String name : OreWorldgen.NAMES) {
            Block ore = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Main.MODID, name + "_ore"));
            context.register(
                    key(Registries.FEATURE, name + "_ore"),
                    OreWorldgen.feature(
                            name,
                            List.of(
                                    new BlockReplacement(
                                            new TagMatchTest(BlockTags.STONE_ORE_REPLACEABLES),
                                            ore.defaultBlockState()),
                                    new BlockReplacement(
                                            new TagMatchTest(BlockTags.DEEPSLATE_ORE_REPLACEABLES),
                                            ore.defaultBlockState()))));
        }
    }

    private static void placedFeatures(BootstrapContext<PlacedFeature> context) {
        var features = context.lookup(Registries.FEATURE);
        context.register(
                key(Registries.PLACED_FEATURE, "planet_ecosystem"),
                new PlacedFeature(
                        features.getOrThrow(key(Registries.FEATURE, "planet_ecosystem")),
                        List.of(BiomeFilter.biome())));
        for (String name : OreWorldgen.NAMES)
            context.register(
                    key(Registries.PLACED_FEATURE, name + "_ore"),
                    new PlacedFeature(
                            features.getOrThrow(key(Registries.FEATURE, name + "_ore")),
                            List.of(
                                    OreWorldgen.count(name),
                                    InSquarePlacement.spread(),
                                    HeightRangePlacement.uniform(
                                            VerticalAnchor.absolute(0), VerticalAnchor.absolute(63)),
                                    BiomeFilter.biome())));
    }

    private static void biomeModifiers(BootstrapContext<BiomeModifier> context) {
        var biomes = context.lookup(Registries.BIOME);
        var placed = context.lookup(Registries.PLACED_FEATURE);
        for (String name : OreWorldgen.NAMES)
            context.register(
                    key(NeoForgeRegistries.Keys.BIOME_MODIFIERS, name + "_ore"),
                    new BiomeModifiers.AddFeaturesBiomeModifier(
                            biomes.getOrThrow(BiomeTags.IS_OVERWORLD),
                            HolderSet.direct(placed.getOrThrow(key(Registries.PLACED_FEATURE, name + "_ore"))),
                            GenerationStep.Decoration.UNDERGROUND_ORES));
    }

    private record BiomeSpec(
            String name,
            boolean precipitation,
            float temperature,
            float downfall,
            int fog,
            int water,
            int sky,
            int grass,
            int foliage,
            float creatures) {}

    private static final List<BiomeSpec> BIOMES = List.of(
            new BiomeSpec("alien_forest", true, .8f, .7f, 7907327, 8947967, 7907327, 7829503, 5636065, .1f),
            new BiomeSpec("crystalchasms", true, .1f, .2f, 10467583, 4159204, 10467583, 10798573, 10994670, .1f),
            new BiomeSpec("deepswamp", true, .9f, .9f, 2109472, 4159204, 2109472, 6986584, 4614972, .1f),
            new BiomeSpec("hotdryrock", false, .9f, 0, 13605992, 4159204, 13605992, 11701085, 9990730, .1f),
            new BiomeSpec("marsh", true, .8f, .9f, 7907327, 4159204, 7907327, 6719569, 5601092, .1f),
            new BiomeSpec("moon", false, .3f, 0, 7829367, 4159204, 7829367, 7829367, 7829367, .1f),
            new BiomeSpec("moondark", false, .3f, 0, 5592405, 4159204, 5592405, 5592405, 5592405, .1f),
            new BiomeSpec("oceanspires", true, .5f, .5f, 7907327, 4159204, 7907327, 7905380, 6522199, .1f),
            new BiomeSpec("space", false, 1, 0, 0, 4159204, 0, 0, 0, 0),
            new BiomeSpec("stormland", true, .9f, .9f, 2105376, 4159204, 2105376, 2105376, 2105376, 0),
            new BiomeSpec("volcanic", false, 1, 0, 4469538, 4159204, 4469538, 7820346, 6110765, .1f),
            new BiomeSpec("volcanicbarren", false, 1, 0, 4469538, 4159204, 4469538, 7820346, 6110765, .1f),
            new BiomeSpec("alien_river", true, .65f, .9f, 7907327, 4427910, 7907327, 6719569, 5601092, .1f),
            new BiomeSpec("root_caverns", true, .7f, .95f, 2636378, 4427910, 0, 5601092, 5636065, .1f),
            new BiomeSpec("fungal_caverns", true, .65f, .8f, 3881056, 4427910, 0, 5601092, 5636065, .1f),
            new BiomeSpec("mineral_caves", false, .4f, .2f, 2894384, 4159204, 0, 7829367, 7829367, 0),
            new BiomeSpec("lava_tubes", false, 1.2f, 0, 4469538, 4159204, 0, 7820346, 6110765, 0),
            new BiomeSpec("lunar_tubes", false, .2f, 0, 5592405, 4159204, 0, 7829367, 7829367, 0),
            new BiomeSpec("subglacial_caves", false, -.2f, 0, 10467583, 4159204, 0, 10798573, 10994670, 0));

    private static void biomes(BootstrapContext<Biome> context) {
        var placed = context.lookup(Registries.PLACED_FEATURE);
        var carvers = context.lookup(Registries.CARVER);
        for (BiomeSpec spec : BIOMES) {
            var generation = new BiomeGenerationSettings.Builder(placed, carvers);
            if (!spec.name().equals("space")) {
                generation.addFeature(
                        GenerationStep.Decoration.VEGETAL_DECORATION,
                        placed.getOrThrow(key(Registries.PLACED_FEATURE, "planet_ecosystem")));
                generation.addCarver(carvers.getOrThrow(Carvers.CAVE));
            }
            var effects = new BiomeSpecialEffects.Builder()
                    .waterColor(spec.water())
                    .grassColorOverride(spec.grass())
                    .foliageColorOverride(spec.foliage());
            var attributes = EnvironmentAttributeMap.builder()
                    .set(EnvironmentAttributes.FOG_COLOR, ARGB.vector3fFromRGB24(spec.fog()))
                    .set(EnvironmentAttributes.WATER_FOG_COLOR, ARGB.vector3fFromRGB24(329011))
                    .set(EnvironmentAttributes.SKY_COLOR, ARGB.vector3fFromRGB24(spec.sky()))
                    .set(EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY, spec.creatures());
            switch (spec.name()) {
                case "root_caverns", "fungal_caverns" -> {
                    attributes.set(
                            EnvironmentAttributes.AMBIENT_PARTICLES,
                            AmbientParticle.of(ParticleTypes.SPORE_BLOSSOM_AIR, .007f));
                    attributes.set(
                            EnvironmentAttributes.AMBIENT_SOUNDS,
                            new AmbientSounds(
                                    Optional.empty(),
                                    AmbientSounds.LEGACY_CAVE_SETTINGS.mood(),
                                    List.of(new AmbientAdditionsSettings(
                                            Holder.direct(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER), .0015))));
                }
                case "volcanic", "volcanicbarren", "lava_tubes" -> {
                    attributes.set(
                            EnvironmentAttributes.AMBIENT_PARTICLES, AmbientParticle.of(ParticleTypes.ASH, .006f));
                    attributes.set(
                            EnvironmentAttributes.AMBIENT_SOUNDS,
                            new AmbientSounds(
                                    Optional.empty(),
                                    Optional.empty(),
                                    List.of(new AmbientAdditionsSettings(
                                            SoundEvents.AMBIENT_BASALT_DELTAS_ADDITIONS, .001))));
                }
                case "crystalchasms", "mineral_caves" ->
                    attributes.set(
                            EnvironmentAttributes.AMBIENT_SOUNDS,
                            new AmbientSounds(
                                    Optional.empty(),
                                    AmbientSounds.LEGACY_CAVE_SETTINGS.mood(),
                                    List.of(new AmbientAdditionsSettings(
                                            Holder.direct(SoundEvents.AMETHYST_BLOCK_CHIME), .0008))));
                case "subglacial_caves" ->
                    attributes.set(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.LEGACY_CAVE_SETTINGS);
                default -> {}
            }
            context.register(
                    key(Registries.BIOME, spec.name()),
                    new Biome.BiomeBuilder()
                            .hasPrecipitation(spec.precipitation())
                            .temperature(spec.temperature())
                            .downfall(spec.downfall())
                            .specialEffects(effects.build())
                            .putAttributes(attributes)
                            .mobSpawnSettings(new MobSpawnSettings.Builder().build())
                            .generationSettings(generation.build())
                            .build());
        }
        cryogenicBiome(context, placed, carvers, "hydrocarbon_dunes", 0xb3844a, 0x9b7349);
        cryogenicBiome(context, placed, carvers, "tidal_ice", 0x090e19, 0x162134);
    }

    private static void cryogenicBiome(
            BootstrapContext<Biome> context,
            HolderGetter<PlacedFeature> placed,
            HolderGetter<WorldCarver> carvers,
            String name,
            int sky,
            int fog) {
        context.register(
                key(Registries.BIOME, name),
                new Biome.BiomeBuilder()
                        .hasPrecipitation(false)
                        .temperature(0)
                        .downfall(0)
                        .specialEffects(new BiomeSpecialEffects.Builder()
                                .waterColor(0x405764)
                                .build())
                        .putAttributes(EnvironmentAttributeMap.builder()
                                .set(EnvironmentAttributes.SKY_COLOR, ARGB.vector3fFromRGB24(sky))
                                .set(EnvironmentAttributes.FOG_COLOR, ARGB.vector3fFromRGB24(fog))
                                .set(EnvironmentAttributes.WATER_FOG_COLOR, ARGB.vector3fFromRGB24(0x243841)))
                        .mobSpawnSettings(new MobSpawnSettings.Builder().build())
                        .generationSettings(new BiomeGenerationSettings.Builder(placed, carvers).build())
                        .build());
    }

    private static void enchantments(BootstrapContext<Enchantment> context) {
        var items = context.lookup(Registries.ITEM);
        var key = key(Registries.ENCHANTMENT, "spacebreathing");
        context.register(
                key,
                Enchantment.enchantment(Enchantment.definition(
                                items.getOrThrow(ItemTags.ARMOR_ENCHANTABLE),
                                1,
                                1,
                                Enchantment.constantCost(1),
                                Enchantment.constantCost(1),
                                1,
                                EquipmentSlotGroup.ARMOR))
                        .build(key.identifier()));
    }

    private static AsteroidCatalog.Ore ore(String item, float weight) {
        return new AsteroidCatalog.Ore(Identifier.parse(item), weight);
    }

    private static void asteroids(BootstrapContext<AsteroidCatalog.Definition> context) {
        Identifier cobblestone = Identifier.withDefaultNamespace("cobblestone");
        context.register(
                key(DataRegistries.ASTEROID, "small"),
                new AsteroidCatalog.Definition(
                        10,
                        200,
                        .5f,
                        .3f,
                        .5f,
                        20,
                        1,
                        cobblestone,
                        List.of(
                                ore("minecraft:iron_ore", 15),
                                ore("minecraft:gold_ore", 10),
                                ore("minecraft:redstone_ore", 10))));
        context.register(
                key(DataRegistries.ASTEROID, "light"),
                new AsteroidCatalog.Definition(
                        60,
                        200,
                        .5f,
                        .2f,
                        .5f,
                        15,
                        1,
                        cobblestone,
                        List.of(
                                ore("adv_rocketry:aluminum_ore", 20),
                                ore("adv_rocketry:titanium_ore", 10),
                                ore("minecraft:quartz_block", 5))));
        context.register(
                key(DataRegistries.ASTEROID, "iridium"),
                new AsteroidCatalog.Definition(
                        100,
                        75,
                        .5f,
                        .2f,
                        .3f,
                        2,
                        1,
                        cobblestone,
                        List.of(ore("minecraft:iron_ore", 25), ore("adv_rocketry:iridium_ore", 5))));
        context.register(
                key(DataRegistries.ASTEROID, "strange"),
                new AsteroidCatalog.Definition(
                        120,
                        50,
                        .5f,
                        .2f,
                        .5f,
                        1,
                        1,
                        cobblestone,
                        List.of(ore("adv_rocketry:dilithium_ore", 20), ore("minecraft:emerald_ore", 5))));
    }

    private static void star(
            BootstrapContext<StarDefinition> context,
            String key,
            String name,
            int temperature,
            int x,
            int z,
            int planets,
            int gasGiants) {
        context.register(
                key(DataRegistries.STAR, key),
                new StarDefinition(name, temperature, 1, x, z, false, List.of(), planets, gasGiants));
    }

    private static void stars(BootstrapContext<StarDefinition> context) {
        star(context, "sol", "Sol", 100, 0, 0, 9, 1);
        star(context, "alpha_centauri", "Alpha Centauri", 100, 300, -200, 5, 0);
        star(context, "bernards_star", "Bernards Star", 50, -200, 80, 7, 0);
        star(context, "proxima_centauri", "Proxima Centaurs", 200, -150, 250, 3, 0);
        star(context, "magnis_vulpes", "Magnis Vulpes", 70, -150, -250, 2, 0);
        star(context, "ma_roo", "Ma-Roo", 200, 50, -250, 6, 0);
        star(context, "alykitt", "Alykitt", 120, 75, 200, 3, 1);
    }

    private static void planets(BootstrapContext<PlanetDefinition> context) {
        Identifier sol = Identifier.fromNamespaceAndPath(Main.MODID, "sol");
        PlanetDefinition.Resources none =
                new PlanetDefinition.Resources(List.of(), List.of(), List.of(), true, List.of(), List.of(), List.of());
        context.register(
                key(DataRegistries.PLANET, "earth"),
                new PlanetDefinition(
                        new PlanetDefinition.Identity(
                                "Earth",
                                sol,
                                Optional.empty(),
                                Optional.of(Identifier.withDefaultNamespace("overworld")),
                                true,
                                "",
                                false),
                        new PlanetDefinition.Physical(false, 100, true, Optional.of(286), 1, List.of()),
                        new PlanetDefinition.Orbit(100, 0, 0, 24000, false),
                        new PlanetDefinition.Sky(0xffffff, 0xc0d8ff, false, 0xffffff, false, false, Optional.empty()),
                        new PlanetDefinition.Terrain(
                                TerrainType.TERRESTRIAL,
                                63,
                                Identifier.withDefaultNamespace("stone"),
                                Identifier.withDefaultNamespace("water"),
                                true,
                                true,
                                false,
                                false,
                                List.of(),
                                Map.of()),
                        new PlanetDefinition.Features(false, 1, false, 1, false, 1),
                        none));
        context.register(
                key(DataRegistries.PLANET, "luna"),
                new PlanetDefinition(
                        new PlanetDefinition.Identity(
                                "Luna",
                                sol,
                                Optional.of(Identifier.fromNamespaceAndPath(Main.MODID, "earth")),
                                Optional.empty(),
                                true,
                                "",
                                false),
                        new PlanetDefinition.Physical(false, 0, false, Optional.of(200), .166f, List.of()),
                        new PlanetDefinition.Orbit(150, 0, 0, 128000, false),
                        new PlanetDefinition.Sky(0, 0, false, 0xffffff, false, false, Optional.empty()),
                        new PlanetDefinition.Terrain(
                                TerrainType.MOON,
                                63,
                                Identifier.withDefaultNamespace("stone"),
                                Identifier.withDefaultNamespace("water"),
                                true,
                                false,
                                false,
                                false,
                                List.of(
                                        new PlanetDefinition.WeightedBiome(
                                                Identifier.fromNamespaceAndPath(Main.MODID, "moon"), Optional.empty()),
                                        new PlanetDefinition.WeightedBiome(
                                                Identifier.fromNamespaceAndPath(Main.MODID, "moondark"),
                                                Optional.empty())),
                                Map.of()),
                        new PlanetDefinition.Features(true, 1, false, 1, false, 1),
                        none));
    }
}
