package advRocketry.space;

import advRocketry.util.IdOrTag;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

public record PlanetDefinition(
        Identity identity,
        Physical physical,
        Orbit orbit,
        Sky sky,
        Terrain terrain,
        Features features,
        Resources resources,
        Habitats habitats) {
    private static final Codec<Integer> COLOR = Codec.withAlternative(
            Codec.STRING.comapFlatMap(
                    text -> {
                        String hex = text.startsWith("#") ? text.substring(1) : text;
                        try {
                            return hex.length() == 6
                                    ? DataResult.success(HexFormat.fromHexDigits(hex))
                                    : DataResult.error(() -> "Color must be #RRGGBB: " + text);
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(() -> "Color must be #RRGGBB: " + text);
                        }
                    },
                    color -> String.format("#%06x", color & 0xffffff)),
            Codec.intRange(0, 0xffffff));
    private static final Codec<Float> FREQUENCY = Codec.floatRange(0, Float.MAX_VALUE);

    public record Identity(
            String name,
            Identifier star,
            Optional<Identifier> parent,
            Optional<Identifier> dimension,
            boolean known,
            String icon,
            boolean home) {
        static final MapCodec<Identity> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Codec.STRING.fieldOf("name").forGetter(Identity::name),
                        Identifier.CODEC.fieldOf("star").forGetter(Identity::star),
                        Identifier.CODEC.optionalFieldOf("parent").forGetter(Identity::parent),
                        Identifier.CODEC.optionalFieldOf("dimension").forGetter(Identity::dimension),
                        Codec.BOOL.optionalFieldOf("known", true).forGetter(Identity::known),
                        Codec.STRING.optionalFieldOf("icon", "").forGetter(Identity::icon),
                        Codec.BOOL.optionalFieldOf("home", false).forGetter(Identity::home))
                .apply(instance, Identity::new));
    }

    public record Physical(
            boolean gasGiant,
            int atmosphere,
            boolean oxygen,
            Optional<Integer> temperature,
            float gravity,
            List<Identifier> gases) {
        static final MapCodec<Physical> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Codec.BOOL.optionalFieldOf("gas_giant", false).forGetter(Physical::gasGiant),
                        Codec.intRange(0, 1600)
                                .optionalFieldOf("atmosphere", 100)
                                .forGetter(Physical::atmosphere),
                        Codec.BOOL.optionalFieldOf("oxygen", true).forGetter(Physical::oxygen),
                        Codec.INT.optionalFieldOf("temperature").forGetter(Physical::temperature),
                        Codec.floatRange(Float.MIN_NORMAL, Float.MAX_VALUE)
                                .optionalFieldOf("gravity", 1f)
                                .forGetter(Physical::gravity),
                        Identifier.CODEC
                                .listOf()
                                .optionalFieldOf("gases", List.of())
                                .forGetter(Physical::gases))
                .apply(instance, Physical::new));
    }

    public record Orbit(int distance, double theta, double phi, long rotationPeriod, boolean retrograde) {
        static final MapCodec<Orbit> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        ExtraCodecs.POSITIVE_INT
                                .optionalFieldOf("orbital_distance", 100)
                                .forGetter(Orbit::distance),
                        Codec.DOUBLE.optionalFieldOf("orbital_theta", 0d).forGetter(Orbit::theta),
                        Codec.DOUBLE.optionalFieldOf("orbital_phi", 0d).forGetter(Orbit::phi),
                        Codec.LONG
                                .validate(value -> value > 0
                                        ? DataResult.success(value)
                                        : DataResult.error(() -> "Rotation period must be positive"))
                                .optionalFieldOf("rotation_period", 24000L)
                                .forGetter(Orbit::rotationPeriod),
                        Codec.BOOL.optionalFieldOf("retrograde", false).forGetter(Orbit::retrograde))
                .apply(instance, Orbit::new));
    }

    public record Sky(
            int skyColor,
            int fogColor,
            boolean rings,
            int ringColor,
            boolean renderOverride,
            boolean colorOverride,
            Optional<Boolean> shading,
            SkySettings settings) {
        public Sky(
                int skyColor,
                int fogColor,
                boolean rings,
                int ringColor,
                boolean renderOverride,
                boolean colorOverride,
                Optional<Boolean> shading) {
            this(skyColor, fogColor, rings, ringColor, renderOverride, colorOverride, shading, SkySettings.DEFAULT);
        }

        static final MapCodec<Sky> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        COLOR.optionalFieldOf("sky_color", 0xffffff).forGetter(Sky::skyColor),
                        COLOR.optionalFieldOf("fog_color", 0xc0d8ff).forGetter(Sky::fogColor),
                        Codec.BOOL.optionalFieldOf("rings", false).forGetter(Sky::rings),
                        COLOR.optionalFieldOf("ring_color", 0xffffff).forGetter(Sky::ringColor),
                        Codec.BOOL.optionalFieldOf("sky_render_override", false).forGetter(Sky::renderOverride),
                        Codec.BOOL.optionalFieldOf("color_override", false).forGetter(Sky::colorOverride),
                        Codec.BOOL.optionalFieldOf("shading").forGetter(Sky::shading),
                        SkySettings.CODEC
                                .optionalFieldOf("sky", SkySettings.DEFAULT)
                                .forGetter(Sky::settings))
                .apply(instance, Sky::new));
    }

    public record WeightedBiome(Identifier biome, Optional<Integer> weight) {
        private static final Codec<WeightedBiome> FULL = RecordCodecBuilder.create(instance -> instance.group(
                        Identifier.CODEC.fieldOf("biome").forGetter(WeightedBiome::biome),
                        Codec.intRange(1, 1000000).optionalFieldOf("weight").forGetter(WeightedBiome::weight))
                .apply(instance, WeightedBiome::new));
        static final Codec<WeightedBiome> CODEC = Codec.withAlternative(
                FULL, Identifier.CODEC.xmap(biome -> new WeightedBiome(biome, Optional.empty()), WeightedBiome::biome));
    }

    public record Terrain(
            TerrainType type,
            int seaLevel,
            Identifier filler,
            Identifier ocean,
            boolean caves,
            boolean structures,
            boolean forceRivers,
            boolean biomeFeatures,
            List<WeightedBiome> biomes,
            Map<Identifier, Integer> craterBiomes,
            String noiseProfile,
            int generationVersion,
            List<String> structureSets) {
        public Terrain(
                TerrainType type,
                int seaLevel,
                Identifier filler,
                Identifier ocean,
                boolean caves,
                boolean structures,
                boolean forceRivers,
                boolean biomeFeatures,
                List<WeightedBiome> biomes,
                Map<Identifier, Integer> craterBiomes) {
            this(
                    type,
                    seaLevel,
                    filler,
                    ocean,
                    caves,
                    structures,
                    forceRivers,
                    biomeFeatures,
                    biomes,
                    craterBiomes,
                    "auto",
                    Planet.CURRENT_GENERATION_VERSION,
                    List.of());
        }

        static final MapCodec<Terrain> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        TerrainType.DEFINITION_CODEC
                                .optionalFieldOf("terrain", TerrainType.TERRESTRIAL)
                                .forGetter(Terrain::type),
                        Codec.intRange(-63, 319)
                                .optionalFieldOf("sea_level", 63)
                                .forGetter(Terrain::seaLevel),
                        Identifier.CODEC
                                .optionalFieldOf("filler_block", Identifier.withDefaultNamespace("stone"))
                                .forGetter(Terrain::filler),
                        Identifier.CODEC
                                .optionalFieldOf("ocean_block", Identifier.withDefaultNamespace("water"))
                                .forGetter(Terrain::ocean),
                        Codec.BOOL.optionalFieldOf("caves", true).forGetter(Terrain::caves),
                        Codec.BOOL.optionalFieldOf("structures", false).forGetter(Terrain::structures),
                        Codec.BOOL.optionalFieldOf("force_rivers", false).forGetter(Terrain::forceRivers),
                        Codec.BOOL.optionalFieldOf("biome_features", false).forGetter(Terrain::biomeFeatures),
                        WeightedBiome.CODEC
                                .listOf()
                                .optionalFieldOf("biomes", List.of())
                                .forGetter(Terrain::biomes),
                        Codec.unboundedMap(Identifier.CODEC, Codec.intRange(0, 100))
                                .optionalFieldOf("crater_biomes", Map.of())
                                .forGetter(Terrain::craterBiomes),
                        Codec.STRING
                                .validate(value -> List.of(
                                                        "auto",
                                                        "temperate",
                                                        "volcanic",
                                                        "lunar",
                                                        "fractured",
                                                        "cavern",
                                                        "arid",
                                                        "storm",
                                                        "glacial",
                                                        "oceanic",
                                                        "ice_shell",
                                                        "hydrocarbon")
                                                .contains(value)
                                        ? DataResult.success(value)
                                        : DataResult.error(() -> "Unknown terrain profile: " + value))
                                .optionalFieldOf("noise_profile", "auto")
                                .forGetter(Terrain::noiseProfile),
                        Codec.intRange(1, Planet.CURRENT_GENERATION_VERSION)
                                .optionalFieldOf("generation_version", Planet.CURRENT_GENERATION_VERSION)
                                .forGetter(Terrain::generationVersion),
                        Codec.STRING
                                .listOf()
                                .optionalFieldOf("structure_sets", List.of())
                                .forGetter(Terrain::structureSets))
                .apply(instance, Terrain::new));
    }

    public record Habitats(
            List<Identifier> caveBiomes,
            Optional<Identifier> riverBiome,
            Optional<Identifier> frozenRiverBiome,
            Optional<Identifier> surfaceRules) {
        static final Habitats DEFAULT = new Habitats(List.of(), Optional.empty(), Optional.empty(), Optional.empty());
        static final MapCodec<Habitats> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Identifier.CODEC
                                .listOf()
                                .optionalFieldOf("cave_biomes", List.of())
                                .forGetter(Habitats::caveBiomes),
                        Identifier.CODEC.optionalFieldOf("river_biome").forGetter(Habitats::riverBiome),
                        Identifier.CODEC.optionalFieldOf("frozen_river_biome").forGetter(Habitats::frozenRiverBiome),
                        Identifier.CODEC.optionalFieldOf("surface_rules").forGetter(Habitats::surfaceRules))
                .apply(instance, Habitats::new));
    }

    public record Features(
            boolean craters,
            float craterFrequency,
            boolean volcanoes,
            float volcanoFrequency,
            boolean geodes,
            float geodeFrequency,
            List<PlanetReservoirs.Entry> reservoirs,
            List<IdOrTag> excludedFeatures) {
        public Features(
                boolean craters,
                float craterFrequency,
                boolean volcanoes,
                float volcanoFrequency,
                boolean geodes,
                float geodeFrequency) {
            this(craters, craterFrequency, volcanoes, volcanoFrequency, geodes, geodeFrequency, List.of(), List.of());
        }

        static final MapCodec<Features> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Codec.BOOL.optionalFieldOf("craters", false).forGetter(Features::craters),
                        FREQUENCY.optionalFieldOf("crater_frequency", 1f).forGetter(Features::craterFrequency),
                        Codec.BOOL.optionalFieldOf("volcanoes", false).forGetter(Features::volcanoes),
                        FREQUENCY.optionalFieldOf("volcano_frequency", 1f).forGetter(Features::volcanoFrequency),
                        Codec.BOOL.optionalFieldOf("geodes", false).forGetter(Features::geodes),
                        FREQUENCY.optionalFieldOf("geode_frequency", 1f).forGetter(Features::geodeFrequency),
                        PlanetReservoirs.Entry.CODEC
                                .listOf()
                                .optionalFieldOf("reservoirs", List.of())
                                .forGetter(Features::reservoirs),
                        IdOrTag.CODEC
                                .listOf()
                                .optionalFieldOf("excluded_features", List.of())
                                .forGetter(Features::excludedFeatures))
                .apply(instance, Features::new));
    }

    public record Resources(
            List<PlanetOres.Entry> ores,
            List<PlanetSpawns.Entry> spawns,
            List<IdOrTag> laserDrillOres,
            boolean laserDrillable,
            List<IdOrTag> geodeOres,
            List<IdOrTag> craterOres,
            List<IdOrTag> warpArtifacts,
            List<IdOrTag> excludedSpawns,
            List<IdOrTag> atmosphereImmune) {
        public Resources(
                List<PlanetOres.Entry> ores,
                List<PlanetSpawns.Entry> spawns,
                List<IdOrTag> laserDrillOres,
                boolean laserDrillable,
                List<IdOrTag> geodeOres,
                List<IdOrTag> craterOres,
                List<IdOrTag> artifacts) {
            this(ores, spawns, laserDrillOres, laserDrillable, geodeOres, craterOres, artifacts, List.of(), List.of());
        }

        static final MapCodec<Resources> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        PlanetOres.Entry.CODEC
                                .listOf()
                                .optionalFieldOf("ores", List.of())
                                .forGetter(Resources::ores),
                        PlanetSpawns.Entry.CODEC
                                .listOf()
                                .optionalFieldOf("spawns", List.of())
                                .forGetter(Resources::spawns),
                        IdOrTag.CODEC
                                .listOf()
                                .optionalFieldOf("laser_drill_ores", List.of())
                                .forGetter(Resources::laserDrillOres),
                        Codec.BOOL.optionalFieldOf("laser_drillable", true).forGetter(Resources::laserDrillable),
                        IdOrTag.CODEC
                                .listOf()
                                .optionalFieldOf("geode_ores", List.of())
                                .forGetter(Resources::geodeOres),
                        IdOrTag.CODEC
                                .listOf()
                                .optionalFieldOf("crater_ores", List.of())
                                .forGetter(Resources::craterOres),
                        IdOrTag.CODEC
                                .listOf()
                                .optionalFieldOf("warp_artifacts", List.of())
                                .forGetter(Resources::warpArtifacts),
                        IdOrTag.CODEC
                                .listOf()
                                .optionalFieldOf("excluded_spawns", List.of())
                                .forGetter(Resources::excludedSpawns),
                        IdOrTag.CODEC
                                .listOf()
                                .optionalFieldOf("atmosphere_immune", List.of())
                                .forGetter(Resources::atmosphereImmune))
                .apply(instance, Resources::new));
    }

    public PlanetDefinition(
            Identity identity,
            Physical physical,
            Orbit orbit,
            Sky sky,
            Terrain terrain,
            Features features,
            Resources resources) {
        this(identity, physical, orbit, sky, terrain, features, resources, Habitats.DEFAULT);
    }

    public static final Codec<PlanetDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    Identity.CODEC.forGetter(PlanetDefinition::identity),
                    Physical.CODEC.forGetter(PlanetDefinition::physical),
                    Orbit.CODEC.forGetter(PlanetDefinition::orbit),
                    Sky.CODEC.forGetter(PlanetDefinition::sky),
                    Terrain.CODEC.forGetter(PlanetDefinition::terrain),
                    Features.CODEC.forGetter(PlanetDefinition::features),
                    Resources.CODEC.forGetter(PlanetDefinition::resources),
                    Habitats.CODEC.forGetter(PlanetDefinition::habitats))
            .apply(instance, PlanetDefinition::new));

    public Planet create(int id, Identifier key, int star, int parent) {
        Planet planet = new Planet(id, identity.name());
        planet.location = key;
        planet.dimension = key;
        planet.star = star;
        planet.parent = parent;
        identity.dimension().ifPresent(dimension -> planet.dimension = dimension);
        planet.known = identity.known();
        planet.customIcon = identity.icon();
        planet.gasGiant = physical.gasGiant();
        planet.atmosphere = physical.atmosphere();
        planet.oxygen = physical.oxygen();
        physical.temperature().ifPresent(temperature -> planet.temperature = temperature);
        planet.gravity = physical.gravity();
        planet.gases.addAll(physical.gases());
        planet.orbitalDistance = orbit.distance();
        planet.orbitalTheta = Math.toRadians(orbit.theta());
        planet.orbitalPhi = orbit.phi();
        planet.rotationPeriod = orbit.rotationPeriod();
        planet.retrograde = orbit.retrograde();
        planet.sky = sky.settings();
        planet.skyColor = sky.skyColor();
        planet.fogColor = sky.fogColor();
        planet.rings = sky.rings();
        planet.ringColor = sky.ringColor();
        planet.skyRenderOverride = sky.renderOverride();
        planet.colorOverride = sky.colorOverride();
        planet.shading = sky.shading().orElse(null);
        planet.terrain = terrain.type();
        planet.noiseProfile = terrain.noiseProfile();
        planet.generationVersion = terrain.generationVersion();
        planet.seaLevel = terrain.seaLevel();
        planet.filler = terrain.filler();
        planet.ocean = terrain.ocean();
        planet.caves = terrain.caves();
        planet.structures = terrain.structures();
        planet.structureSets.addAll(terrain.structureSets());
        planet.forceRivers = terrain.forceRivers();
        planet.biomeFeatures = terrain.biomeFeatures();
        planet.caveBiomes.addAll(habitats.caveBiomes());
        planet.riverBiome = habitats.riverBiome().orElse(null);
        planet.frozenRiverBiome = habitats.frozenRiverBiome().orElse(null);
        planet.surfaceRules = habitats.surfaceRules().orElse(null);
        planet.excludedFeatures.addAll(features.excludedFeatures());
        planet.excludedSpawns.addAll(resources.excludedSpawns());
        planet.atmosphereImmune.addAll(resources.atmosphereImmune());
        for (WeightedBiome biome : terrain.biomes()) {
            if (!planet.biomes.contains(biome.biome())) planet.biomes.add(biome.biome());
            biome.weight().ifPresent(weight -> planet.biomeWeights.merge(biome.biome(), weight, Integer::sum));
        }
        planet.craterBiomeWeights.putAll(terrain.craterBiomes());
        planet.craters = features.craters();
        planet.craterFrequency = features.craterFrequency();
        planet.volcanoes = features.volcanoes();
        planet.volcanoFrequency = features.volcanoFrequency();
        planet.geodes = features.geodes();
        planet.geodeFrequency = features.geodeFrequency();
        planet.reservoirs.addAll(features.reservoirs());
        planet.ores.addAll(resources.ores());
        planet.spawns.addAll(resources.spawns());
        planet.laserOres.addAll(resources.laserDrillOres());
        planet.laserDrillable = resources.laserDrillable();
        planet.geodeOres.addAll(resources.geodeOres());
        planet.craterOres.addAll(resources.craterOres());
        planet.artifacts.addAll(resources.warpArtifacts());
        if (planet.atmosphere == 0 && planet.terrain == TerrainType.TERRESTRIAL) planet.terrain = TerrainType.MOON;
        if (planet.volcanoes) planet.terrain = TerrainType.VOLCANIC;
        return planet;
    }
}
