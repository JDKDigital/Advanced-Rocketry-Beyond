// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.space;

import advRocketry.Main;
import advRocketry.util.IdOrTag;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Native counterpart of the original DimensionProperties; values retain their original units. */
public final class Planet {
    public static final int CURRENT_GENERATION_VERSION = 9;
    public final int id;
    public String name;
    public Identifier location;
    public Identifier dimension;
    public int star;
    public int parent = -1;
    public int temperature = 286;
    public int atmosphere = 100;
    public Integer originalAtmosphere;
    public final List<PlanetOres.Entry> ores = new ArrayList<>();
    public final List<PlanetSpawns.Entry> spawns = new ArrayList<>();
    public float gravity = 1;
    public int orbitalDistance = 100;
    public double orbitalTheta;
    public double orbitalPhi;
    public long rotationPeriod = 24000;
    public long dayTimeOffset;
    public int seaLevel = 63;
    public boolean oxygen = true;
    public boolean gasGiant;
    public boolean known = true;
    public boolean rings;
    public boolean retrograde;
    public boolean skyRenderOverride;
    public boolean colorOverride;
    public boolean forceRivers;
    public boolean biomeFeatures;
    public Boolean shading;
    public String customIcon = "";
    public SkySettings sky = SkySettings.DEFAULT;
    public int skyColor = 0xffffff;
    public int fogColor = 0xc0d8ff;
    public int ringColor = 0xffffff;
    public TerrainType terrain = TerrainType.TERRESTRIAL;
    public Identifier filler = Identifier.withDefaultNamespace("stone");
    public Identifier ocean = Identifier.withDefaultNamespace("water");
    public boolean craters;
    public boolean volcanoes;
    public boolean geodes;
    public boolean caves = true;
    public int generationVersion = CURRENT_GENERATION_VERSION;
    public String noiseProfile = "auto";
    public boolean structures = true;
    public final List<String> structureSets = new ArrayList<>();
    public final List<PlanetReservoirs.Entry> reservoirs = new ArrayList<>();
    public float craterFrequency = 1;
    public float volcanoFrequency = 1;
    public float geodeFrequency = 1;
    public final List<Identifier> biomes = new ArrayList<>();
    public final List<Identifier> caveBiomes = new ArrayList<>();
    public Identifier riverBiome;
    public Identifier frozenRiverBiome;
    public Identifier surfaceRules;
    public final List<IdOrTag> excludedFeatures = new ArrayList<>();
    public final List<IdOrTag> excludedSpawns = new ArrayList<>();
    public final List<IdOrTag> atmosphereImmune = new ArrayList<>();
    public final Map<Identifier, Integer> biomeWeights = new LinkedHashMap<>();
    public final Map<Identifier, Integer> craterBiomeWeights = new LinkedHashMap<>();
    public final List<Identifier> terraformedBiomes = new ArrayList<>();
    public final List<Identifier> gases = new ArrayList<>();
    public final List<IdOrTag> artifacts = new ArrayList<>();
    public final List<IdOrTag> laserOres = new ArrayList<>();
    public final List<IdOrTag> geodeOres = new ArrayList<>();
    public final List<IdOrTag> craterOres = new ArrayList<>();
    public boolean laserDrillable = true;

    public Planet(int id, String name) {
        this.id = id;
        this.name = name;
        dimension = Identifier.fromNamespaceAndPath(Main.MODID, "planet_" + id);
    }

    public ResourceKey<Level> key() {
        return ResourceKey.create(Registries.DIMENSION, dimension);
    }

    public boolean breathable() {
        return oxygen && atmosphere > 75 && atmosphere <= 200 && temperature <= 450;
    }

    public boolean landable() {
        return !gasGiant;
    }

    public boolean hasRivers() {
        int pressure = originalAtmosphere == null ? atmosphere : originalAtmosphere;
        return forceRivers || pressure > 25 && temperature > 250 && temperature <= 450;
    }

    public boolean hasShading() {
        return shading == null ? terrain != TerrainType.ASTEROID : shading;
    }

    public Planet root(IntFunction<Planet> lookup) {
        Planet root = this;
        Set<Integer> visited = new HashSet<>();
        while (root.parent >= 0 && visited.add(root.id)) {
            Planet parent = lookup.apply(root.parent);
            if (parent == null) break;
            root = parent;
        }
        return root;
    }

    public BlockState fillerState() {
        return BuiltInRegistries.BLOCK.containsKey(filler)
                ? BuiltInRegistries.BLOCK.getValue(filler).defaultBlockState()
                : Blocks.STONE.defaultBlockState();
    }

    /** Original AstronomicalBodyHelper periods: 48-day years and eight-day lunar months. */
    public double orbitalAngle(double ticks, Star primaryStar, Planet parentPlanet) {
        double distance = Math.max(1, orbitalDistance) / 100d;
        double days = parentPlanet == null
                ? 48 * Math.pow(distance / (primaryStar == null ? 1 : primaryStar.size()), 1.5)
                : 8 * Math.sqrt(Math.pow(distance, 3) / Math.max(.001f, parentPlanet.gravity));
        double period = 24000 * days;
        double phase = ticks % period / period * Math.PI * 2;
        return (orbitalTheta + phase) * (retrograde ? -1 : 1);
    }

    /** Original DimensionProperties icon selection, using its strict climate boundaries. */
    public Identifier icon() {
        if (!customIcon.isBlank()) {
            String path = customIcon.toLowerCase(Locale.ROOT);
            if (path.contains(":")) return Identifier.parse(path);
            return Identifier.fromNamespaceAndPath(Main.MODID, "textures/planets/" + path + ".png");
        }
        String name;
        if (gasGiant) name = "gasgiantblue";
        else if (terrain == TerrainType.ASTEROID) name = "asteroid";
        else if (temperature > 450) name = "marslike";
        else if (atmosphere > 25 && temperature > 250) name = "earthlike";
        else if (temperature <= 250) name = atmosphere <= 25 ? "moon" : "iceworld";
        else if (atmosphere <= 25) name = temperature > 275 ? "marslike" : "moon";
        else name = "lava";
        return Identifier.fromNamespaceAndPath(Main.MODID, "textures/legacy/advancedrocketry/planets/" + name + ".png");
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", id);
        tag.putString("name", name);
        if (location != null) tag.putString("location", location.toString());
        tag.putString("dimension", dimension.toString());
        tag.putInt("star", star);
        tag.putInt("parent", parent);
        tag.putInt("temperature", temperature);
        tag.putInt("atmosphere", atmosphere);
        if (originalAtmosphere != null) tag.putInt("original_atmosphere", originalAtmosphere);
        tag.put("ores", PlanetOres.save(ores));
        tag.put("spawns", PlanetSpawns.save(spawns));
        tag.putFloat("gravity", gravity);
        tag.putInt("orbital_distance", orbitalDistance);
        tag.putDouble("orbital_theta", orbitalTheta);
        tag.putDouble("orbital_phi", orbitalPhi);
        tag.putLong("rotation_period", rotationPeriod);
        tag.putLong("day_time_offset", dayTimeOffset);
        tag.putInt("sea_level", seaLevel);
        tag.putBoolean("oxygen", oxygen);
        tag.putBoolean("gas_giant", gasGiant);
        tag.putBoolean("known", known);
        tag.putBoolean("rings", rings);
        tag.putBoolean("retrograde", retrograde);
        tag.putBoolean("sky_render_override", skyRenderOverride);
        tag.putBoolean("color_override", colorOverride);
        tag.putBoolean("force_rivers", forceRivers);
        tag.putBoolean("biome_features", biomeFeatures);
        if (shading != null) tag.putBoolean("shading", shading);
        tag.putString("custom_icon", customIcon);
        tag.put("sky", SkySettings.CODEC.encodeStart(NbtOps.INSTANCE, sky).getOrThrow());
        tag.putInt("sky_color", skyColor);
        tag.putInt("fog_color", fogColor);
        tag.putInt("ring_color", ringColor);
        tag.putString("terrain", terrain.getSerializedName());
        tag.putString("filler", filler.toString());
        tag.putString("ocean", ocean.toString());
        tag.putBoolean("craters", craters);
        tag.putBoolean("volcanoes", volcanoes);
        tag.putBoolean("geodes", geodes);
        tag.putBoolean("caves", caves);
        tag.putInt("generation_version", generationVersion);
        tag.putString("noise_profile", noiseProfile);
        tag.putBoolean("structures", structures);
        putStrings(tag, "structure_sets", structureSets);
        tag.put(
                "reservoirs",
                PlanetReservoirs.Entry.CODEC
                        .listOf()
                        .encodeStart(NbtOps.INSTANCE, reservoirs)
                        .getOrThrow());
        tag.putFloat("crater_frequency", craterFrequency);
        tag.putFloat("volcano_frequency", volcanoFrequency);
        tag.putFloat("geode_frequency", geodeFrequency);
        putStrings(tag, "biomes", biomes.stream().map(Identifier::toString).toList());
        var caves = caveBiomes.stream().map(Identifier::toString).toList();
        putStrings(tag, "cave_biomes", caves);
        if (riverBiome != null) tag.putString("river_biome", riverBiome.toString());
        if (frozenRiverBiome != null) tag.putString("frozen_river_biome", frozenRiverBiome.toString());
        if (surfaceRules != null) tag.putString("surface_rules", surfaceRules.toString());
        tag.put("excluded_features", IdOrTag.save(excludedFeatures));
        tag.put("excluded_spawns", IdOrTag.save(excludedSpawns));
        tag.put("atmosphere_immune", IdOrTag.save(atmosphereImmune));
        CompoundTag weights = new CompoundTag();
        biomeWeights.forEach((biome, weight) -> weights.putInt(biome.toString(), weight));
        tag.put("biome_weights", weights);
        CompoundTag craterWeights = new CompoundTag();
        craterBiomeWeights.forEach((biome, weight) -> craterWeights.putInt(biome.toString(), weight));
        tag.put("crater_biome_weights", craterWeights);
        putStrings(
                tag,
                "terraformed_biomes",
                terraformedBiomes.stream().map(Identifier::toString).toList());
        putStrings(tag, "gases", gases.stream().map(Identifier::toString).toList());
        tag.put("artifacts", IdOrTag.save(artifacts));
        tag.put("laser_ores", IdOrTag.save(laserOres));
        tag.put("geode_ores", IdOrTag.save(geodeOres));
        tag.put("crater_ores", IdOrTag.save(craterOres));
        tag.putBoolean("laser_drillable", laserDrillable);
        return tag;
    }

    public static Planet load(CompoundTag tag) {
        Planet planet = new Planet(tag.getIntOr("id", 0), tag.getStringOr("name", ""));
        if (tag.contains("location")) planet.location = Identifier.parse(tag.getStringOr("location", ""));
        planet.dimension = Identifier.parse(tag.getStringOr("dimension", ""));
        planet.star = tag.getIntOr("star", 0);
        planet.parent = tag.getIntOr("parent", 0);
        planet.temperature = tag.getIntOr("temperature", 0);
        planet.atmosphere = tag.getIntOr("atmosphere", 0);
        if (tag.contains("original_atmosphere")) planet.originalAtmosphere = tag.getIntOr("original_atmosphere", 0);
        planet.ores.addAll(PlanetOres.load(tag.getListOrEmpty("ores")));
        for (var spawn : tag.getListOrEmpty("spawns")) planet.spawns.add(PlanetSpawns.Entry.load((CompoundTag) spawn));
        planet.gravity = tag.getFloatOr("gravity", 0F);
        planet.orbitalDistance = tag.getIntOr("orbital_distance", 0);
        planet.orbitalTheta = tag.getDoubleOr("orbital_theta", 0D);
        planet.orbitalPhi = tag.getDoubleOr("orbital_phi", 0D);
        planet.rotationPeriod = Math.max(1, tag.getLongOr("rotation_period", 0L));
        planet.dayTimeOffset = tag.getLongOr("day_time_offset", 0L);
        planet.seaLevel = tag.getIntOr("sea_level", 0);
        planet.oxygen = tag.getBooleanOr("oxygen", false);
        planet.gasGiant = tag.getBooleanOr("gas_giant", false);
        planet.known = tag.getBooleanOr("known", false);
        planet.rings = tag.getBooleanOr("rings", false);
        planet.retrograde = tag.getBooleanOr("retrograde", false);
        planet.skyRenderOverride = tag.getBooleanOr("sky_render_override", false);
        planet.colorOverride = tag.getBooleanOr("color_override", false);
        if (tag.contains("shading")) planet.shading = tag.getBooleanOr("shading", false);
        planet.customIcon = tag.getStringOr("custom_icon", "");
        planet.forceRivers = tag.getBooleanOr("force_rivers", false);
        planet.biomeFeatures = tag.getBooleanOr("biome_features", false);
        if (tag.contains("sky"))
            planet.sky = SkySettings.CODEC
                    .parse(NbtOps.INSTANCE, tag.get("sky"))
                    .result()
                    .orElse(SkySettings.DEFAULT);
        planet.skyColor = tag.getIntOr("sky_color", 0);
        planet.fogColor = tag.getIntOr("fog_color", 0);
        planet.ringColor = tag.getIntOr("ring_color", 0);
        planet.terrain = TerrainType.byId(tag.getStringOr("terrain", ""));
        planet.filler = Identifier.parse(tag.getStringOr("filler", ""));
        planet.ocean = Identifier.parse(tag.getStringOr("ocean", ""));
        planet.craters = tag.getBooleanOr("craters", false);
        planet.volcanoes = tag.getBooleanOr("volcanoes", false);
        planet.geodes = tag.getBooleanOr("geodes", false);
        planet.caves = tag.getBooleanOr("caves", false);
        planet.generationVersion = tag.contains("generation_version") ? tag.getIntOr("generation_version", 0) : 1;
        planet.noiseProfile = tag.contains("noise_profile") ? tag.getStringOr("noise_profile", "") : "auto";
        planet.structures = tag.getBooleanOr("structures", false);
        planet.structureSets.addAll(strings(tag, "structure_sets"));
        if (tag.contains("reservoirs"))
            PlanetReservoirs.Entry.CODEC
                    .listOf()
                    .parse(NbtOps.INSTANCE, tag.get("reservoirs"))
                    .result()
                    .ifPresent(planet.reservoirs::addAll);
        planet.craterFrequency = tag.getFloatOr("crater_frequency", 0F);
        planet.volcanoFrequency = tag.getFloatOr("volcano_frequency", 0F);
        planet.geodeFrequency = tag.getFloatOr("geode_frequency", 0F);
        strings(tag, "biomes").stream().map(Identifier::parse).forEach(planet.biomes::add);
        strings(tag, "cave_biomes").stream().map(Identifier::parse).forEach(planet.caveBiomes::add);
        planet.riverBiome = identifier(tag, "river_biome");
        planet.frozenRiverBiome = identifier(tag, "frozen_river_biome");
        planet.surfaceRules = identifier(tag, "surface_rules");
        planet.excludedFeatures.addAll(IdOrTag.load(tag.getListOrEmpty("excluded_features")));
        planet.excludedSpawns.addAll(IdOrTag.load(tag.getListOrEmpty("excluded_spawns")));
        planet.atmosphereImmune.addAll(IdOrTag.load(tag.getListOrEmpty("atmosphere_immune")));
        CompoundTag weights = tag.getCompoundOrEmpty("biome_weights");
        for (String biome : weights.keySet())
            planet.biomeWeights.put(Identifier.parse(biome), weights.getIntOr(biome, 0));
        CompoundTag craterWeights = tag.getCompoundOrEmpty("crater_biome_weights");
        for (String biome : craterWeights.keySet())
            planet.craterBiomeWeights.put(Identifier.parse(biome), craterWeights.getIntOr(biome, 0));
        strings(tag, "terraformed_biomes").stream().map(Identifier::parse).forEach(planet.terraformedBiomes::add);
        strings(tag, "gases").stream().map(Identifier::parse).forEach(planet.gases::add);
        planet.artifacts.addAll(IdOrTag.load(tag.getListOrEmpty("artifacts")));
        planet.laserOres.addAll(IdOrTag.load(tag.getListOrEmpty("laser_ores")));
        planet.geodeOres.addAll(IdOrTag.load(tag.getListOrEmpty("geode_ores")));
        planet.craterOres.addAll(IdOrTag.load(tag.getListOrEmpty("crater_ores")));
        planet.laserDrillable = !tag.contains("laser_drillable") || tag.getBooleanOr("laser_drillable", false);
        return planet;
    }

    private static void putStrings(CompoundTag tag, String key, List<String> values) {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(StringTag.valueOf(value)));
        tag.put(key, list);
    }

    private static Identifier identifier(CompoundTag tag, String key) {
        return tag.getString(key).map(Identifier::parse).orElse(null);
    }

    private static List<String> strings(CompoundTag tag, String key) {
        return tag.getListOrEmpty(key).stream()
                .map(entry -> entry.asString().orElse(""))
                .toList();
    }
}
