// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.space;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import com.mojang.serialization.MapCodec;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.level.storage.LevelData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Owns native server levels; no external dimension library or copied fork infrastructure. */
public final class PlanetRuntime {
    private static final Set<MinecraftServer> PENDING_RESETS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, Main.MODID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOMES =
            DeferredRegister.create(Registries.BIOME_SOURCE, Main.MODID);

    static {
        GENERATORS.register("planet", () -> PlanetTerrain.CODEC);
        BIOMES.register("planet", () -> PlanetBiomeSource.CODEC);
    }

    private PlanetRuntime() {}

    public static void register(IEventBus bus) {
        GENERATORS.register(bus);
        BIOMES.register(bus);
        NeoForge.EVENT_BUS.addListener(PlanetRuntime::starting);
        NeoForge.EVENT_BUS.addListener(PlanetRuntime::started);
    }

    private static void starting(ServerStartingEvent event) {
        MinecraftServer server = event.getServer();
        PlanetClock.reset();
        GalaxyData galaxy = GalaxyData.get(server);
        long seed = server.getWorldGenSettings().options().seed();
        var definitions = GalaxyDefinitions.Definitions.of(server.registryAccess());
        if (AdvancedRocketryConfig.resetPlanetsFromDefinitions()) {
            GalaxyDefinitions.reset(galaxy, definitions, seed);
            if (AdvancedRocketryConfig.resetPlanetsOnlyOnce()) PENDING_RESETS.add(server);
        } else GalaxyDefinitions.addMissing(galaxy, definitions, seed);
        // Reopen saved surfaces before player data resolves its login and respawn dimensions.
        // Unvisited planets remain lazy.
        for (Planet planet : galaxy.planets.values())
            if (planet.landable()
                    && (GalaxyData.LUNA.equals(planet.location)
                            || planet.id == GalaxyData.SPACE_ID
                            || Files.isDirectory(server.storageSource.getDimensionPath(planet.key())))
                    && server.getLevel(planet.key()) == null) create(server, planet);
    }

    private static void started(ServerStartedEvent event) {
        if (!PENDING_RESETS.remove(event.getServer())) return;
        // Persist the replacement before consuming the one-shot option.
        event.getServer().overworld().getDataStorage().saveAndJoin();
        AdvancedRocketryConfig.consumePlanetReset();
    }

    public static ServerLevel create(MinecraftServer server, Planet planet) {
        ServerLevel existing = server.getLevel(planet.key());
        if (existing != null) return existing;
        if (!planet.landable()) throw new IllegalArgumentException("Cannot create a surface on a gas giant");
        var registries = server.registryAccess();
        var type = registries
                .lookupOrThrow(Registries.DIMENSION_TYPE)
                .getOrThrow(ResourceKey.create(
                        Registries.DIMENSION_TYPE,
                        Identifier.fromNamespaceAndPath(
                                Main.MODID,
                                planet.terrain == TerrainType.SPACE ? "space" : PlanetClock.claimType(planet.id))));
        var biomeRegistry = registries.lookupOrThrow(Registries.BIOME);
        List<Holder<Biome>> biomes = new ArrayList<>();
        for (Identifier id : planet.terraformedBiomes)
            biomeRegistry.get(ResourceKey.create(Registries.BIOME, id)).ifPresent(biomes::add);
        boolean terraformed = !biomes.isEmpty();
        if (!terraformed)
            for (Identifier id : planet.biomes)
                biomeRegistry.get(ResourceKey.create(Registries.BIOME, id)).ifPresent(biomes::add);
        if (biomes.isEmpty()) {
            List<Identifier> defaults =
                    switch (planet.terrain) {
                        case MOON -> List.of(Identifier.fromNamespaceAndPath(Main.MODID, "moon"));
                        case SPACE -> List.of(Identifier.fromNamespaceAndPath(Main.MODID, "space"));
                        case VOLCANIC -> List.of(Identifier.fromNamespaceAndPath(Main.MODID, "volcanic"));
                        default ->
                            planet.breathable()
                                    ? List.of("plains", "forest", "taiga", "desert").stream()
                                            .map(Identifier::withDefaultNamespace)
                                            .toList()
                                    : List.of(Identifier.withDefaultNamespace("stony_shore"));
                    };
            for (Identifier id : defaults)
                biomes.add(biomeRegistry.getOrThrow(ResourceKey.create(Registries.BIOME, id)));
        }
        var noiseKey = planet.terrain == TerrainType.ASTEROID
                ? NoiseGeneratorSettings.FLOATING_ISLANDS
                : planet.terrain == TerrainType.CAVE ? NoiseGeneratorSettings.CAVES : NoiseGeneratorSettings.OVERWORLD;
        var base = registries
                .lookupOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(noiseKey)
                .value();
        BlockState filler = planet.fillerState();
        BlockState ocean = planet.atmosphere == 0
                ? Blocks.AIR.defaultBlockState()
                : BuiltInRegistries.BLOCK.getValue(planet.ocean).defaultBlockState();
        NoiseGeneratorSettings settings = new NoiseGeneratorSettings(
                base.noiseSettings(),
                filler,
                ocean,
                base.noiseRouter(),
                PlanetOres.select(planet).isEmpty()
                        ? base.materialRule()
                        : Holder.direct(PlanetOres.withoutOreVeins(base.materialRule())),
                base.spawnTarget(),
                planet.seaLevel,
                !planet.breathable(),
                planet.atmosphere > 0 ? base.aquifers() : Optional.empty(),
                base.useLegacyRandomSource(),
                base.debugFunctions());
        long seed = PlanetSeeds.planet(server.getWorldGenSettings().options().seed(), planet.id);
        if (planet.generationVersion >= 2) {
            planet.noiseProfile = PlanetLandforms.profile(planet);
        }
        List<Integer> biomeWeights = planet.biomeWeights.isEmpty() || terraformed
                ? List.of()
                : biomes.stream()
                        .map(biome -> biome.unwrapKey()
                                .map(key -> planet.biomeWeights.getOrDefault(key.identifier(), 30))
                                .orElse(30))
                        .toList();
        PlanetBiomeSource source = PlanetBiomeSource.forPlanet(biomes, biomeWeights, seed, planet, biomeRegistry);
        if (planet.generationVersion >= 2)
            settings = PlanetNoise.settings(
                    planet,
                    seed,
                    registries.lookupOrThrow(Registries.BIOME),
                    PlanetBiomeSurfaces.rules(registries, List.copyOf(source.possibleBiomes())));
        PlanetTerrain terrain = new PlanetTerrain(source, Holder.direct(settings), planet, seed);
        PlanetLevelData levelData = new PlanetLevelData(server.getWorldData(), planet.key());
        Runnable changed = GalaxyData.get(server)::setDirty;
        ServerLevel level =
                new ServerLevel(
                        server,
                        Util.backgroundExecutor(),
                        server.storageSource,
                        levelData,
                        planet.key(),
                        new LevelStem(type, terrain, OptionalLong.of(seed)),
                        false,
                        seed,
                        List.of(),
                        false) {
                    private final WeatherData weather = new WeatherData();

                    @Override
                    public void tick(BooleanSupplier haveTime) {
                        PlanetWeather.follow(server.getWeatherData(), weather, planet);
                        super.tick(haveTime);
                        PlanetClock.tick(this, planet, changed);
                    }

                    @Override
                    public WeatherData getWeatherData() {
                        return weather;
                    }

                    @Override
                    public boolean isRaining() {
                        return planet.breathable() && super.isRaining();
                    }

                    @Override
                    public boolean isThundering() {
                        return planet.atmosphere > 200 && super.isThundering();
                    }

                    @Override
                    public LevelData.RespawnData getRespawnData() {
                        return levelData.getRespawnData();
                    }

                    @Override
                    public void setRespawnData(LevelData.RespawnData respawnData) {
                        levelData.setSpawn(respawnData);
                    }
                };
        WorldBorder border = server.overworld().getWorldBorder();
        WorldBorder planetBorder = level.getWorldBorder();
        planetBorder.setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
        mirror(border, planetBorder);
        border.addListener(new BorderMirror(planetBorder));
        server.getPlayerList().addWorldborderListener(level);
        Map<ResourceKey<Level>, ServerLevel> levels = new LinkedHashMap<>(server.levels);
        levels.put(planet.key(), level);
        server.levels = levels;
        PlanetClock.sync(level, planet, changed);
        TicketStorage tickets = level.getDataStorage().get(TicketStorage.TYPE);
        if (tickets != null) {
            tickets.activateAllDeactivatedTickets();
            ForcedChunkManager.activateAllDeactivatedTickets(level, tickets);
        }
        NeoForge.EVENT_BUS.post(new LevelEvent.Load(level));
        return level;
    }

    private static void mirror(WorldBorder from, WorldBorder to) {
        to.setCenter(from.getCenterX(), from.getCenterZ());
        to.setDamagePerBlock(from.getDamagePerBlock());
        to.setSafeZone(from.getSafeZone());
        to.setWarningBlocks(from.getWarningBlocks());
        to.setWarningTime(from.getWarningTime());
        if (from.getLerpTime() > 0L) to.lerpSizeBetween(from.getSize(), from.getLerpTarget(), from.getLerpTime(), 0L);
        else to.setSize(from.getSize());
    }

    private record BorderMirror(WorldBorder target) implements BorderChangeListener {
        @Override
        public void onSetSize(WorldBorder border, double newSize) {
            target.setSize(newSize);
        }

        @Override
        public void onLerpSize(WorldBorder border, double fromSize, double targetSize, long ticks, long gameTime) {
            target.lerpSizeBetween(fromSize, targetSize, ticks, gameTime);
        }

        @Override
        public void onSetCenter(WorldBorder border, double x, double z) {
            target.setCenter(x, z);
        }

        @Override
        public void onSetWarningTime(WorldBorder border, int time) {
            target.setWarningTime(time);
        }

        @Override
        public void onSetWarningBlocks(WorldBorder border, int blocks) {
            target.setWarningBlocks(blocks);
        }

        @Override
        public void onSetDamagePerBlock(WorldBorder border, double damagePerBlock) {
            target.setDamagePerBlock(damagePerBlock);
        }

        @Override
        public void onSetSafeZone(WorldBorder border, double safeZone) {
            target.setSafeZone(safeZone);
        }
    }
}
