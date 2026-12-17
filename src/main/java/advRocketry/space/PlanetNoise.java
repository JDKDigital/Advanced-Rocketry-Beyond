package advRocketry.space;

import advRocketry.processing.ProcessingRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.OverworldBiomeBuilder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.BiomeCondition;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;

/** Independent planet terrain: no dependencies on overridden Overworld/Nether noise graphs. */
public final class PlanetNoise {
    private PlanetNoise() {}

    public static boolean channels(Planet p) {
        return p.hasRivers()
                || PlanetLandforms.profile(p).equals("volcanic")
                || PlanetLandforms.profile(p).equals("lunar");
    }

    public static NoiseGeneratorSettings settings(Planet p, long seed, HolderGetter<Biome> biomes) {
        return settings(p, seed, biomes, List.of());
    }

    public static NoiseGeneratorSettings settings(
            Planet p, long seed, HolderGetter<Biome> biomes, List<MaterialRule> importedSurfaces) {
        String profile = PlanetLandforms.profile(p);
        boolean dryLunar = p.generationVersion >= 5 && profile.equals("lunar") && p.atmosphere <= 25;
        DensityFunction zero = DensityFunctions.zero();
        DensityFunction erosion = field(p, seed, "erosion");
        DensityFunction depth = field(p, seed, "depth");
        DensityFunction surface = field(p, seed, "surface");
        NoiseRouter router = new NoiseRouter(
                field(p, seed, "temperature"),
                field(p, seed, "moisture"),
                field(p, seed, "continents"),
                erosion,
                depth,
                field(p, seed, "ridges"),
                surface,
                DensityFunctions.interpolated(field(p, seed, "density"), 4, 8));
        boolean aquifers =
                p.atmosphere > 0 && !dryLunar && !profile.equals("fractured") && !profile.equals("hydrocarbon");
        Optional<Aquifer.Config> aquiferConfig = aquifers
                ? Optional.of(new Aquifer.Config(
                        zero,
                        DensityFunctions.constant(-.15f),
                        zero,
                        zero,
                        OverworldBiomeBuilder.deepDarkRegion(erosion, depth),
                        surface))
                : Optional.empty();
        return new NoiseGeneratorSettings(
                NoiseSettings.create(-64, 384),
                p.fillerState(),
                p.atmosphere == 0 || dryLunar || profile.equals("fractured")
                        ? Blocks.AIR.defaultBlockState()
                        : BuiltInRegistries.BLOCK.getValue(p.ocean).defaultBlockState(),
                router,
                Holder.direct(surface(p, biomes, importedSurfaces)),
                List.of(),
                p.seaLevel,
                !p.breathable(),
                aquiferConfig,
                false,
                NoiseGeneratorSettings.DebugFunctions.EMPTY);
    }

    private static DensityFunction field(Planet p, long seed, String kind) {
        return new PlanetDensity(
                seed,
                PlanetLandforms.profile(p),
                p.seaLevel,
                channels(p),
                p.caves,
                kind,
                PlanetWatershed.enabled(p),
                p.gravity,
                PlanetGeology.enabled(p.generationVersion, PlanetLandforms.profile(p)));
    }

    private static final MaterialCondition ON_FLOOR = MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR);
    private static final MaterialCondition UNDER_FLOOR = MaterialRules.stoneDepthCheck(0, true, CaveSurface.FLOOR);

    private static MaterialRule state(Block b) {
        return MaterialRules.state(b.defaultBlockState());
    }

    private static MaterialRule biome(HolderGetter<Biome> biomes, String id, MaterialRule rule) {
        return MaterialRules.ifTrue(
                new BiomeCondition(biomes.get(ResourceKey.create(Registries.BIOME, BiomeMaterials.id(id)))
                        .<HolderSet<Biome>>map(holder -> HolderSet.direct(holder))
                        .orElse(HolderSet.empty())),
                rule);
    }

    private static MaterialRule patch(String main, String accent, double threshold) {
        return MaterialRules.sequence(
                MaterialRules.ifTrue(
                        MaterialRules.noiseCondition2d(Noises.SURFACE, threshold, 2),
                        state(BiomeMaterials.block(accent))),
                state(BiomeMaterials.block(main)));
    }

    public static MaterialRule surface(Planet p, HolderGetter<Biome> biomes) {
        return surface(p, biomes, List.of());
    }

    private static MaterialRule surface(Planet p, HolderGetter<Biome> biomes, List<MaterialRule> importedSurfaces) {
        List<MaterialRule> rules = new ArrayList<>();
        if (p.terrain != TerrainType.ASTEROID)
            rules.add(MaterialRules.ifTrue(
                    MaterialRules.verticalGradient(
                            "adv_rocketry:bedrock", VerticalAnchor.bottom(), VerticalAnchor.aboveBottom(5)),
                    state(Blocks.BEDROCK)));
        String profile = PlanetLandforms.profile(p);
        if (profile.equals("ice_shell") || profile.equals("hydrocarbon")) {
            var ground = profile.equals("ice_shell") ? Blocks.BLUE_ICE : BiomeMaterials.block("dark_regolith");
            rules.add(MaterialRules.ifTrue(ON_FLOOR, state(ground)));
            return MaterialRules.sequence(rules.toArray(MaterialRule[]::new));
        }
        if (PlanetLandforms.profile(p).equals("glacial"))
            rules.add(MaterialRules.ifTrue(
                    MaterialRules.yBlockCheck(VerticalAnchor.absolute(p.seaLevel - 12), 0),
                    MaterialRules.ifTrue(
                            MaterialRules.not(MaterialRules.yBlockCheck(VerticalAnchor.absolute(p.seaLevel + 7), 0)),
                            biome(biomes, "crystalchasms", state(Blocks.PACKED_ICE)))));
        List<MaterialRule> top = new ArrayList<>();
        top.add(biome(biomes, "moon", state(ProcessingRegistry.part("moon_turf"))));
        top.add(biome(biomes, "moondark", state(BiomeMaterials.block("dark_regolith"))));
        top.add(biome(biomes, "lunar_tubes", state(BiomeMaterials.block("lunar_breccia"))));
        top.add(biome(biomes, "hotdryrock", patch("banded_stone", "mineral_crust", .25)));
        top.add(biome(biomes, "volcanic", patch("cooling_crust", "volcanic_ash", .15)));
        top.add(biome(biomes, "volcanicbarren", patch("weathered_basalt", "porous_stone", .2)));
        top.add(biome(biomes, "lava_tubes", state(BiomeMaterials.block("weathered_basalt"))));
        top.add(biome(
                biomes,
                "crystalchasms",
                PlanetLandforms.profile(p).equals("glacial")
                        ? MaterialRules.sequence(
                                MaterialRules.ifTrue(MaterialRules.steep(), state(Blocks.PACKED_ICE)),
                                state(Blocks.SNOW_BLOCK))
                        : state(Blocks.SNOW_BLOCK)));
        top.add(biome(
                biomes,
                "subglacial_caves",
                MaterialRules.sequence(
                        MaterialRules.ifTrue(
                                MaterialRules.noiseCondition2d(Noises.SURFACE, .2, 2), state(Blocks.PACKED_ICE)),
                        state(BiomeMaterials.block("glacial_stone")))));
        top.add(biome(biomes, "mineral_caves", patch("banded_stone", "mineral_crust", .1)));
        top.add(biome(biomes, "root_caverns", patch("rooted_loam", "luminous_moss", .35)));
        top.add(biome(biomes, "fungal_caverns", state(Blocks.MYCELIUM)));
        top.add(biome(biomes, "alien_river", state(BiomeMaterials.block("alluvial_silt"))));
        top.add(biome(biomes, "oceanspires", state(BiomeMaterials.block("wet_slate"))));
        top.add(biome(
                biomes,
                "stormland",
                p.generationVersion >= 5 && PlanetLandforms.profile(p).equals("storm")
                        ? MaterialRules.sequence(
                                MaterialRules.ifTrue(MaterialRules.steep(), patch("banded_stone", "strike_glass", .65)),
                                state(BiomeMaterials.block("rooted_loam")))
                        : state(BiomeMaterials.block("rooted_loam"))));
        top.add(biome(biomes, "marsh", state(BiomeMaterials.block("alluvial_silt"))));
        top.add(biome(biomes, "deepswamp", state(Blocks.MUD)));
        top.addAll(importedSurfaces);
        top.add(MaterialRules.ifTrue(MaterialRules.steep(), state(BiomeMaterials.block("banded_stone"))));
        top.add(MaterialRules.ifTrue(MaterialRules.waterBlockCheck(-1, 0), state(Blocks.GRASS_BLOCK)));
        top.add(state(BiomeMaterials.block("alluvial_silt")));
        rules.add(MaterialRules.ifTrue(ON_FLOOR, MaterialRules.sequence(top.toArray(MaterialRule[]::new))));
        rules.add(MaterialRules.ifTrue(
                UNDER_FLOOR,
                MaterialRules.sequence(
                        biome(biomes, "moon", state(BiomeMaterials.block("lunar_breccia"))),
                        biome(biomes, "moondark", state(BiomeMaterials.block("lunar_breccia"))),
                        biome(biomes, "crystalchasms", state(Blocks.PACKED_ICE)),
                        biome(biomes, "volcanic", state(BiomeMaterials.block("weathered_basalt"))),
                        biome(biomes, "volcanicbarren", patch("weathered_basalt", "porous_stone", .2)),
                        biome(biomes, "alien_forest", state(BiomeMaterials.block("rooted_loam"))),
                        importedSurfaces.isEmpty()
                                ? state(p.fillerState().getBlock())
                                : MaterialRules.sequence(
                                        MaterialRules.sequence(importedSurfaces.toArray(MaterialRule[]::new)),
                                        state(p.fillerState().getBlock())))));
        return MaterialRules.sequence(rules.toArray(MaterialRule[]::new));
    }
}
