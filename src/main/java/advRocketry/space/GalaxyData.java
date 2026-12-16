// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.space;

import advRocketry.Main;
import advRocketry.orbit.Mission;
import advRocketry.orbit.Satellite;
import advRocketry.orbit.Station;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;

/** World-scoped galaxy state, replacing the original singleton and dimension.dat file. */
public final class GalaxyData extends SavedData {
    public static final int EARTH_ID = 0;
    public static final int SPACE_ID = -2;
    public static final Identifier LUNA = Identifier.fromNamespaceAndPath(Main.MODID, "luna");
    public final Map<Integer, Star> stars = new LinkedHashMap<>();
    public final Map<Identifier, Integer> starDefinitions = new LinkedHashMap<>();
    public final Map<Identifier, Integer> planetIds = new LinkedHashMap<>();
    public final Map<Integer, Planet> planets = new LinkedHashMap<>() {
        @Override
        public Planet put(Integer key, Planet value) {
            dimensionIndex = null;
            return super.put(key, value);
        }

        @Override
        public void putAll(Map<? extends Integer, ? extends Planet> map) {
            dimensionIndex = null;
            super.putAll(map);
        }

        @Override
        public Planet putIfAbsent(Integer key, Planet value) {
            dimensionIndex = null;
            return super.putIfAbsent(key, value);
        }

        @Override
        public Planet remove(Object key) {
            dimensionIndex = null;
            return super.remove(key);
        }

        @Override
        public boolean remove(Object key, Object value) {
            dimensionIndex = null;
            return super.remove(key, value);
        }

        @Override
        public Planet replace(Integer key, Planet value) {
            dimensionIndex = null;
            return super.replace(key, value);
        }

        @Override
        public boolean replace(Integer key, Planet oldValue, Planet newValue) {
            dimensionIndex = null;
            return super.replace(key, oldValue, newValue);
        }

        @Override
        public void replaceAll(BiFunction<? super Integer, ? super Planet, ? extends Planet> function) {
            dimensionIndex = null;
            super.replaceAll(function);
        }

        @Override
        public Planet computeIfAbsent(Integer key, Function<? super Integer, ? extends Planet> function) {
            dimensionIndex = null;
            return super.computeIfAbsent(key, function);
        }

        @Override
        public Planet computeIfPresent(
                Integer key, BiFunction<? super Integer, ? super Planet, ? extends Planet> function) {
            dimensionIndex = null;
            return super.computeIfPresent(key, function);
        }

        @Override
        public Planet compute(Integer key, BiFunction<? super Integer, ? super Planet, ? extends Planet> function) {
            dimensionIndex = null;
            return super.compute(key, function);
        }

        @Override
        public Planet merge(
                Integer key, Planet value, BiFunction<? super Planet, ? super Planet, ? extends Planet> function) {
            dimensionIndex = null;
            return super.merge(key, value, function);
        }

        @Override
        public void clear() {
            dimensionIndex = null;
            super.clear();
        }
    };
    private volatile Map<Identifier, Planet> dimensionIndex;
    public final Map<Long, Satellite> satellites = new LinkedHashMap<>();
    public final Map<String, String> pendingElevatorUnlinks = new LinkedHashMap<>();
    public final Map<Long, Station> stations = new LinkedHashMap<>();
    public final Map<Long, Mission> miningMissions = new LinkedHashMap<>();
    public final Map<Identifier, Set<Long>> beacons = new LinkedHashMap<>();
    public final Map<String, Long> wirelessNetworks = new LinkedHashMap<>();
    private long nextSatellite = 1;
    private long nextStation = 1;
    private long nextMiningMission = 1;
    private long nextWirelessNetwork = 1;

    public long wirelessNetwork(String position) {
        return wirelessNetworks.getOrDefault(position, 0L);
    }

    public long linkWireless(String first, String second) {
        long left = wirelessNetwork(first), right = wirelessNetwork(second);
        long selected = left != 0 ? left : right != 0 ? right : nextWirelessNetwork++;
        if (right != 0 && right != selected)
            wirelessNetworks.replaceAll((position, network) -> network == right ? selected : network);
        wirelessNetworks.put(first, selected);
        wirelessNetworks.put(second, selected);
        setDirty();
        return selected;
    }

    public void removeWireless(String position) {
        if (wirelessNetworks.remove(position) != null) setDirty();
    }

    public boolean reachedMoon;
    public boolean reachedWarp;

    public static final SavedDataType<GalaxyData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Main.MODID, "galaxy"),
            level -> GalaxyDefinitions.create(
                    GalaxyDefinitions.Definitions.of(level.registryAccess()),
                    level.getServer().getWorldGenSettings().options().seed()),
            level -> CompoundTag.CODEC.xmap(
                    tag -> load(tag, level.registryAccess()),
                    galaxy -> galaxy.save(new CompoundTag(), level.registryAccess())));

    private static final Set<MinecraftServer> MIGRATED = Collections.newSetFromMap(new WeakHashMap<>());

    public static GalaxyData get(MinecraftServer server) {
        if (MIGRATED.add(server)) migrateLegacyFile(server);
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    private static void migrateLegacyFile(MinecraftServer server) {
        copyLegacyFile(server.getWorldPath(LevelResource.ROOT).resolve("data"), overworldData(server));
    }

    static Path overworldData(MinecraftServer server) {
        return server.storageSource.getDimensionPath(Level.OVERWORLD).resolve("data");
    }

    static Path file(Path data) {
        return TYPE.id().withSuffix(".dat").resolveAgainst(data);
    }

    static boolean copyLegacyFile(Path legacyData, Path overworldData) {
        Path legacy = legacyData.resolve("advanced_rocketry_galaxy.dat");
        Path current = file(overworldData);
        if (!Files.exists(legacy) || Files.exists(current)) return false;
        try {
            Files.createDirectories(current.getParent());
            Files.copy(legacy, current);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return true;
    }

    public Planet planet(Level level) {
        Planet planet = byDimension(level.dimension().identifier());
        return planet != null ? planet : planets.get(EARTH_ID);
    }

    public Planet find(Level level) {
        return byDimension(level.dimension().identifier());
    }

    public Planet byDimension(Identifier key) {
        Map<Identifier, Planet> index = dimensionIndex;
        if (index == null) {
            index = new HashMap<>();
            for (Planet planet : planets.values()) index.putIfAbsent(planet.dimension, planet);
            dimensionIndex = index;
        }
        return index.get(key);
    }

    public Planet ensureExternalPlanet(ServerLevel level) {
        Planet existing = byDimension(level.dimension().identifier());
        if (existing != null) return existing;
        int id = -3;
        while (planets.containsKey(id)) id--;
        Planet external = new Planet(id, level.dimension().identifier().toString());
        external.location = level.dimension().identifier();
        external.dimension = level.dimension().identifier();
        planets.put(id, external);
        setDirty();
        return external;
    }

    public long newSatellite(Satellite satellite) {
        long id = nextSatellite++;
        satellite.id = id;
        satellites.put(id, satellite);
        setDirty();
        return id;
    }

    public long newStation(Station station) {
        long id = nextStation++;
        station.id = id;
        stations.put(id, station);
        setDirty();
        return id;
    }

    public long newMiningMission(Mission mission) {
        long id = nextMiningMission++;
        miningMissions.put(id, mission);
        setDirty();
        return id;
    }

    public int planetId(Identifier key) {
        Integer existing = planetIds.get(key);
        if (existing != null) return existing;
        int id = Math.max(
                        planets.keySet().stream()
                                .mapToInt(Integer::intValue)
                                .max()
                                .orElse(0),
                        planetIds.values().stream()
                                .mapToInt(Integer::intValue)
                                .max()
                                .orElse(0))
                + 1;
        planetIds.put(key, id);
        return id;
    }

    public int starId(Identifier key) {
        Integer existing = starDefinitions.get(key);
        if (existing != null) return existing;
        int id = Math.max(
                        stars.keySet().stream()
                                .mapToInt(Integer::intValue)
                                .max()
                                .orElse(-1),
                        starDefinitions.values().stream()
                                .mapToInt(Integer::intValue)
                                .max()
                                .orElse(-1))
                + 1;
        starDefinitions.put(key, id);
        return id;
    }

    public void generate(Identifier starKey, Star star, int terrestrial, int giants, Random random) {
        for (int i = 0; i < giants; i++) {
            Planet giant = randomPlanet(starKey.withSuffix("/giant_" + i), star, 150, 180, 125, 100, 100, 75, random);
            giant.gasGiant = true;
            giant.gases.addAll(GasGiantGases.select(giant.gravity, random));
            moons(star, giant, 8, random);
        }
        for (int i = 0; i < terrestrial; i++) {
            int atmosphere = i % 4 == 0 ? 0 : i != 6 && (i + 2) % 4 == 0 ? 120 : 75;
            int distance = i % 3 == 0 ? 170 : (i + 1) % 3 == 0 ? 30 : 100;
            // Keep the original call's atmosphere/distance ordering for legacy generation parity.
            Planet planet = randomPlanet(
                    starKey.withSuffix("/planet_" + i), star, distance, atmosphere, 125, 100, 100, 75, random);
            moons(star, planet, 4, random);
        }
        setDirty();
    }

    private void moons(Star star, Planet parent, int limit, Random random) {
        if (parent.gravity < 1) return;
        int count = random.nextInt(limit);
        for (int i = 0; i < count; i++) {
            Planet moon = randomPlanet(
                    parent.location.withSuffix("/moon_" + i),
                    star,
                    25,
                    100,
                    (int) (parent.gravity / .02f),
                    25,
                    100,
                    50,
                    random);
            moon.parent = parent.id;
            moon.name = parent.name + ": " + i;
            moon.temperature = averageTemperature(star, parent.orbitalDistance, moon.atmosphere);
        }
    }

    private Planet randomPlanet(
            Identifier key,
            Star star,
            int atmosphere,
            int distance,
            int gravity,
            int atmosphereFactor,
            int distanceFactor,
            int gravityFactor,
            Random random) {
        int id = planetId(key);
        Planet planet = new Planet(id, star.name() + " " + id);
        planet.location = key;
        planet.dimension = key;
        planet.star = star.id();
        planet.known = false;
        planet.atmosphere = Math.clamp(atmosphere + random.nextInt(atmosphereFactor) - atmosphereFactor / 2, 0, 1600);
        planet.orbitalDistance = Math.max(1, distance + random.nextInt(distanceFactor));
        planet.gravity = Math.clamp((gravity + random.nextInt(gravityFactor) - gravityFactor / 2f) / 100f, .05f, 1.3f);
        // Bounded outward search avoids the original orbit walk's potential infinite loop.
        while (planets.values().stream()
                .anyMatch(other -> other.star == star.id()
                        && other.parent < 0
                        && Math.abs(other.orbitalDistance - planet.orbitalDistance) < 4)) planet.orbitalDistance++;
        planet.orbitalTheta = random.nextInt(360) * Math.PI / 180;
        planet.orbitalPhi = (random.nextGaussian() - .5) * 180;
        planet.temperature = averageTemperature(star, planet.orbitalDistance, planet.atmosphere);
        if (random.nextInt(10) == 0) planet.seaLevel = 43 + random.nextInt(40);
        float red = 1 - Math.clamp(random.nextFloat() * .1f + (70 - planet.temperature / 3f) / 100f, .2f, 1f);
        float green = 1 - random.nextFloat() * .5f;
        float blue = 1 - Math.clamp(random.nextFloat() * .1f + (planet.temperature / 3f - 70) / 100f, 0f, 1f);
        planet.skyColor = ((int) (red * 255) << 16) | ((int) (green * 255) << 8) | (int) (blue * 255);
        planet.rings = random.nextInt(50) == 0;
        planet.ringColor = planet.skyColor;
        planet.rotationPeriod = (long) (Math.pow(1 / planet.gravity, 3) * 24000);
        planet.craters = planet.atmosphere < 75;
        planet.volcanoes = planet.temperature > 450;
        planet.geodes = planet.atmosphere > 125;
        planet.structures = planet.breathable();
        planet.terrain = planet.volcanoes
                ? TerrainType.VOLCANIC
                : planet.atmosphere <= 25 ? TerrainType.MOON : TerrainType.TERRESTRIAL;
        if (planet.volcanoes) planet.ocean = Identifier.withDefaultNamespace("lava");
        selectBiomes(planet, random);
        planets.put(id, planet);
        return planet;
    }

    static void selectBiomes(Planet planet, Random random) {
        planet.biomes.addAll(PlanetBiomeCatalog.select(planet, random));
    }

    public static int averageTemperature(Star star, int distance, int atmosphere) {
        double temperature = 58
                * star.temperature()
                * Math.sqrt((star.size() / 215d) / (2 * Math.max(1, distance) / 100d))
                * Math.pow(.7, .25);
        return (int) (temperature * Math.max(1, 1.125 * Math.pow(atmosphere / 100d, .25)));
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag starTags = new ListTag();
        stars.values().forEach(star -> starTags.add(star.save()));
        tag.put("stars", starTags);
        CompoundTag starKeys = new CompoundTag();
        starDefinitions.forEach((key, id) -> starKeys.putInt(key.toString(), id));
        tag.put("star_definitions", starKeys);
        CompoundTag planetKeys = new CompoundTag();
        planetIds.forEach((key, id) -> planetKeys.putInt(key.toString(), id));
        tag.put("planet_ids", planetKeys);
        ListTag planetTags = new ListTag();
        planets.values().forEach(planet -> planetTags.add(planet.save()));
        tag.put("planets", planetTags);
        tag.putLong("next_satellite", nextSatellite);
        tag.putLong("next_station", nextStation);
        tag.putLong("next_mining_mission", nextMiningMission);
        tag.putLong("next_wireless_network", nextWirelessNetwork);
        tag.putBoolean("reached_moon", reachedMoon);
        tag.putBoolean("reached_warp", reachedWarp);
        CompoundTag satelliteTags = new CompoundTag();
        satellites.forEach((id, satellite) -> satelliteTags.put(Long.toString(id), satellite.save()));
        tag.put("satellites", satelliteTags);
        CompoundTag stationTags = new CompoundTag();
        stations.forEach((id, station) -> stationTags.put(Long.toString(id), station.save()));
        tag.put("stations", stationTags);
        CompoundTag unlinks = new CompoundTag();
        pendingElevatorUnlinks.forEach(unlinks::putString);
        tag.put("elevator_unlinks", unlinks);
        CompoundTag missionTags = new CompoundTag();
        miningMissions.forEach((id, mission) -> missionTags.put(Long.toString(id), mission.save()));
        tag.put("mining_missions", missionTags);
        CompoundTag beaconTags = new CompoundTag();
        beacons.forEach((dimension, positions) -> beaconTags.putLongArray(
                dimension.toString(),
                positions.stream().mapToLong(Long::longValue).toArray()));
        tag.put("beacons", beaconTags);
        CompoundTag wirelessTags = new CompoundTag();
        wirelessNetworks.forEach(wirelessTags::putLong);
        tag.put("wireless_networks", wirelessTags);
        return tag;
    }

    public static GalaxyData load(CompoundTag tag, HolderLookup.Provider registries) {
        GalaxyData galaxy = new GalaxyData();
        for (Tag entry : tag.getListOrEmpty("stars")) {
            Star star = Star.load((CompoundTag) entry);
            galaxy.stars.put(star.id(), star);
        }
        CompoundTag starKeys = tag.getCompoundOrEmpty("star_definitions");
        for (String key : starKeys.keySet())
            galaxy.starDefinitions.put(Identifier.parse(key), starKeys.getIntOr(key, 0));
        CompoundTag planetKeys = tag.getCompoundOrEmpty("planet_ids");
        for (String key : planetKeys.keySet()) galaxy.planetIds.put(Identifier.parse(key), planetKeys.getIntOr(key, 0));
        for (Tag entry : tag.getListOrEmpty("planets")) {
            Planet planet = Planet.load((CompoundTag) entry);
            galaxy.planets.put(planet.id, planet);
        }
        galaxy.nextSatellite = Math.max(1, tag.getLongOr("next_satellite", 0L));
        galaxy.nextStation = Math.max(1, tag.getLongOr("next_station", 0L));
        galaxy.nextMiningMission = Math.max(1, tag.getLongOr("next_mining_mission", 0L));
        galaxy.nextWirelessNetwork = Math.max(1, tag.getLongOr("next_wireless_network", 0L));
        galaxy.reachedMoon = tag.getBooleanOr("reached_moon", false);
        galaxy.reachedWarp = tag.getBooleanOr("reached_warp", false);
        CompoundTag satellites = tag.getCompoundOrEmpty("satellites");
        satellites.keySet().forEach(key -> {
            Satellite satellite = Satellite.load(satellites.getCompoundOrEmpty(key));
            satellite.id = Long.parseLong(key);
            galaxy.satellites.put(satellite.id, satellite);
        });
        CompoundTag unlinks = tag.getCompoundOrEmpty("elevator_unlinks");
        for (String key : unlinks.keySet()) galaxy.pendingElevatorUnlinks.put(key, unlinks.getStringOr(key, ""));
        CompoundTag stations = tag.getCompoundOrEmpty("stations");
        stations.keySet()
                .forEach(key ->
                        galaxy.stations.put(Long.parseLong(key), Station.load(stations.getCompoundOrEmpty(key))));
        CompoundTag missions = tag.getCompoundOrEmpty("mining_missions");
        missions.keySet().forEach(key -> {
            Mission mission = Mission.load(missions.getCompoundOrEmpty(key));
            if (mission != null) galaxy.miningMissions.put(Long.parseLong(key), mission);
        });
        CompoundTag beaconTags = tag.getCompoundOrEmpty("beacons");
        for (String key : beaconTags.keySet()) {
            Set<Long> positions = new LinkedHashSet<>();
            for (long pos : beaconTags.getLongArray(key).orElse(new long[0])) positions.add(pos);
            galaxy.beacons.put(Identifier.parse(key), positions);
        }
        CompoundTag wirelessTags = tag.getCompoundOrEmpty("wireless_networks");
        for (String key : wirelessTags.keySet()) galaxy.wirelessNetworks.put(key, wirelessTags.getLongOr(key, 0L));
        return galaxy;
    }
}
