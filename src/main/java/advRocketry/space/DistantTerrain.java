package advRocketry.space;

import advRocketry.space.client.DistantTerrainView;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.placement.MiscOverworldPlacements;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jspecify.annotations.Nullable;

public final class DistantTerrain {
    private static final int GRID = 16;
    private static final int KEPT_AREAS = 8;
    private static final int LAPSE = 100;
    private static final int REFRESH = 100;
    private static final Map<Key, Area> AREAS = new LinkedHashMap<>(16, .75f, true);
    private static final Map<Viewer, View> VIEWS = new HashMap<>();

    private record Viewer(UUID player, ResourceKey<Level> level) {}

    record Key(ResourceKey<Level> level, int x, int z) {}

    private static final class View {
        Key area;
        int wanted;
        final int[] sent = new int[DistantTerrainRing.RINGS];
    }

    record Samples(short[] heights, BlockState[] blocks, List<Holder<Biome>> biomes) {}

    static final class Area {
        final ServerLevel level;
        final int x;
        final int z;
        final Samples[] formula = new Samples[DistantTerrainRing.RINGS];
        final DistantTerrainRing[] rings = new DistantTerrainRing[DistantTerrainRing.RINGS];
        final int[] versions = new int[DistantTerrainRing.RINGS];
        final CompletableFuture<Void> work;
        volatile boolean cancelled;
        int refreshed;

        Area(ServerLevel level, int x, int z) {
            this.level = level;
            this.x = x;
            this.z = z;
            Sampler sampler = new Sampler(
                    level,
                    level.getChunkSource().getGenerator(),
                    level.getChunkSource().randomState());
            work = CompletableFuture.runAsync(() -> sample(sampler), Util.backgroundExecutor());
        }

        private void sample(Sampler sampler) {
            try {
                sampler.compare(x, z);
                for (int ring = 0; ring < DistantTerrainRing.RINGS; ring++) {
                    Samples samples = sampler.ring(this, ring);
                    if (samples == null) return;
                    synchronized (formula) {
                        formula[ring] = samples;
                    }
                }
            } catch (RuntimeException error) {
                LogUtils.getLogger()
                        .warn(
                                "Cannot sample distant terrain in {}",
                                level.dimension().identifier(),
                                error);
            }
        }

        void update(int now) {
            boolean refresh = now - refreshed >= REFRESH;
            if (refresh) refreshed = now;
            for (int ring = 0; ring < DistantTerrainRing.RINGS; ring++) {
                Samples samples;
                synchronized (formula) {
                    samples = formula[ring];
                }
                if (samples == null || rings[ring] != null && !refresh) continue;
                DistantTerrainRing made = make(ring, samples);
                if (made == null || rings[ring] != null && same(made, rings[ring])) continue;
                rings[ring] = made;
                versions[ring]++;
            }
        }

        private @Nullable DistantTerrainRing make(int ring, Samples samples) {
            int spacing = DistantTerrainRing.spacing(ring);
            int reach = Math.min(
                    DistantTerrainRing.CELLS / 2,
                    level.getServer().getPlayerList().getViewDistance() * 16 / spacing);
            short[] heights = samples.heights.clone();
            byte[] surfaces = new byte[DistantTerrainRing.COUNT];
            Registry<Biome> biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
            var palette = new Object2IntOpenHashMap<DistantTerrainRing.Surface>();
            List<DistantTerrainRing.Surface> entries = new ArrayList<>();
            for (int point = 0; point < DistantTerrainRing.COUNT; point++) {
                int column = point % DistantTerrainRing.POINTS - DistantTerrainRing.CELLS / 2;
                int row = point / DistantTerrainRing.POINTS - DistantTerrainRing.CELLS / 2;
                BlockState block = samples.blocks[point];
                Holder<Biome> biome = samples.biomes.get(point);
                if (Math.abs(column) <= reach && Math.abs(row) <= reach) {
                    int blockX = x + column * spacing, blockZ = z + row * spacing;
                    var chunk = level.getChunkSource()
                            .getChunkNow(
                                    SectionPos.blockToSectionCoord(blockX), SectionPos.blockToSectionCoord(blockZ));
                    if (chunk != null) {
                        BlockPos pos = new BlockPos(
                                blockX, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, blockX, blockZ), blockZ);
                        BlockState top = chunk.getBlockState(pos);
                        while (pos.getY() > level.getMinY() && passable(chunk, pos, top)) {
                            pos = pos.below();
                            top = chunk.getBlockState(pos);
                        }
                        if (top.isAir()) heights[point] = DistantTerrainRing.EMPTY;
                        else {
                            heights[point] = (short) (pos.getY() + 1);
                            block = top;
                            biome = level.getBiome(pos);
                        }
                    }
                }
                var surface = new DistantTerrainRing.Surface(Block.getId(block), biomes.getId(biome.value()));
                int index = palette.getOrDefault(surface, -1);
                if (index < 0) {
                    index = Math.min(entries.size(), DistantTerrainRing.PALETTE_LIMIT - 1);
                    if (entries.size() < DistantTerrainRing.PALETTE_LIMIT) entries.add(surface);
                    palette.put(surface, index);
                }
                surfaces[point] = (byte) index;
            }
            return new DistantTerrainRing(level.dimension().identifier(), x, z, ring, heights, surfaces, entries);
        }

        private static boolean passable(BlockGetter chunk, BlockPos pos, BlockState block) {
            return !block.is(Blocks.SNOW)
                    && block.getFluidState().isEmpty()
                    && block.getCollisionShape(chunk, pos).isEmpty();
        }

        private static boolean same(DistantTerrainRing first, DistantTerrainRing second) {
            return Arrays.equals(first.heights(), second.heights())
                    && Arrays.equals(first.surfaces(), second.surfaces())
                    && first.palette().equals(second.palette());
        }
    }

    static final class Sampler {
        private static final int CHECKS = 8;
        private static final int CHECK_SPACING = 509;
        private static final int GRADIENT = 64;
        private static final double TRUSTED = 10;
        private final ServerLevel level;
        private final ChunkGenerator generator;
        private final RandomState random;
        private final Registry<Biome> biomes;
        private final Map<Holder<Biome>, BlockState> ground = new HashMap<>();
        private final Map<Holder<Biome>, Boolean> snowy = new HashMap<>();
        private double correction = Double.NaN;

        Sampler(ServerLevel level, ChunkGenerator generator, RandomState random) {
            this.level = level;
            this.generator = generator;
            this.random = random;
            biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        }

        boolean compare(int centerX, int centerZ) {
            if (generator instanceof PlanetTerrain || !(generator instanceof NoiseBasedChunkGenerator)) return false;
            double[] errors = new double[CHECKS * CHECKS];
            for (int check = 0; check < errors.length; check++) {
                int x = centerX + (check % CHECKS - CHECKS / 2) * CHECK_SPACING;
                int z = centerZ + (check / CHECKS - CHECKS / 2) * CHECK_SPACING;
                errors[check] =
                        generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random) - level(x, z);
                if (!Double.isFinite(errors[check])) return false;
            }
            Arrays.sort(errors);
            double middle = errors[errors.length / 2];
            for (int check = 0; check < errors.length; check++) errors[check] = Math.abs(errors[check] - middle);
            Arrays.sort(errors);
            if (errors[errors.length / 2] > TRUSTED) return false;
            correction = middle;
            return true;
        }

        private double level(int x, int z) {
            DensityFunction depth = random.router().depth();
            int from = generator.getSeaLevel();
            double low = depth.compute(new DensityFunction.SinglePointContext(x, from, z));
            double high = depth.compute(new DensityFunction.SinglePointContext(x, from + GRADIENT, z));
            return low - high < 1e-4 ? Double.NaN : from + low * GRADIENT / (low - high);
        }

        int height(int x, int z) {
            if (generator instanceof PlanetTerrain planet) return (int) Math.floor(planet.surfaceHeight(x, z)) + 1;
            if (Double.isNaN(correction))
                return generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
            return (int) Math.round(Math.clamp(level(x, z) + correction, level.getMinY(), level.getMaxY() + 1));
        }

        @Nullable
        Samples ring(Area area, int ring) {
            int spacing = DistantTerrainRing.spacing(ring);
            short[] heights = new short[DistantTerrainRing.COUNT];
            BlockState[] blocks = new BlockState[DistantTerrainRing.COUNT];
            List<Holder<Biome>> found = new ArrayList<>(DistantTerrainRing.COUNT);
            for (int point = 0; point < DistantTerrainRing.COUNT; point++) {
                if (area.cancelled) return null;
                int x = area.x + (point % DistantTerrainRing.POINTS - DistantTerrainRing.CELLS / 2) * spacing;
                int z = area.z + (point / DistantTerrainRing.POINTS - DistantTerrainRing.CELLS / 2) * spacing;
                int top = height(x, z);
                BlockState fluid = generator instanceof NoiseBasedChunkGenerator noise
                        ? noise.generatorSettings().value().defaultFluid()
                        : Blocks.AIR.defaultBlockState();
                boolean flooded = !fluid.isAir() && top <= generator.getSeaLevel();
                if (flooded) top = generator.getSeaLevel();
                Holder<Biome> biome =
                        generator.getBiomeSource().getNoiseBiome(x >> 2, top >> 2, z >> 2, random.sampler());
                boolean empty = !flooded && generator instanceof PlanetTerrain && top <= level.getMinY() + 1;
                heights[point] = empty
                        ? DistantTerrainRing.EMPTY
                        : (short) Math.clamp(top, Short.MIN_VALUE + 1, Short.MAX_VALUE);
                BlockPos pos = new BlockPos(x, top, z);
                if (snowy(biome) && biome.value().coldEnoughToSnow(pos, generator.getSeaLevel()))
                    blocks[point] = flooded ? Blocks.ICE.defaultBlockState() : Blocks.SNOW_BLOCK.defaultBlockState();
                else blocks[point] = flooded ? fluid : ground(biome, x, top - 1, z);
                found.add(biome);
            }
            return new Samples(heights, blocks, found);
        }

        private BlockState ground(Holder<Biome> biome, int x, int y, int z) {
            BlockState known = ground.get(biome);
            if (known == null) {
                known = find(biome, x, y, z);
                ground.put(biome, known);
            }
            return known;
        }

        private boolean snowy(Holder<Biome> biome) {
            return snowy.computeIfAbsent(
                    biome,
                    known -> generator.getBiomeGenerationSettings(known).features().stream()
                            .flatMap(HolderSet::stream)
                            .anyMatch(feature -> feature.is(MiscOverworldPlacements.FREEZE_TOP_LAYER)));
        }

        private @Nullable BlockState canopy(Holder<Biome> biome) {
            var features = generator.getBiomeGenerationSettings(biome).features();
            int plants = GenerationStep.Decoration.VEGETAL_DECORATION.ordinal();
            if (features.size() <= plants || features.get(plants).size() == 0) return null;
            if (biome.is(BiomeTags.IS_JUNGLE)) return Blocks.JUNGLE_LEAVES.defaultBlockState();
            if (biome.is(BiomeTags.IS_TAIGA)) return Blocks.SPRUCE_LEAVES.defaultBlockState();
            return biome.is(BiomeTags.IS_FOREST) ? Blocks.OAK_LEAVES.defaultBlockState() : null;
        }

        private BlockState find(Holder<Biome> biome, int x, int y, int z) {
            BlockState trees = canopy(biome);
            if (trees != null) return trees;
            if (!(generator instanceof NoiseBasedChunkGenerator noise)) {
                BlockState block = generator.getBaseColumn(x, z, level, random).getBlock(y);
                return block.isAir() ? Blocks.STONE.defaultBlockState() : block;
            }
            NoiseGeneratorSettings settings = noise.generatorSettings().value();
            var chunk = new ProtoChunk(
                    ChunkPos.containing(new BlockPos(x, y, z)),
                    UpgradeData.EMPTY,
                    level,
                    level.palettedContainerFactory(),
                    null);
            Aquifer.FluidStatus sea = new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());
            NoiseChunk shape = chunk.getOrCreateNoiseChunk(access -> NoiseChunk.forChunk(
                    access,
                    random,
                    DensityFunctions.BeardifierMarker.INSTANCE,
                    settings,
                    (blockX, blockY, blockZ) -> sea,
                    Blender.empty()));
            var context =
                    new CarvingContext(noise, level.registryAccess(), level, shape, random, settings.surfaceRule());
            Optional<BlockState> surface = random.surfaceSystem()
                    .topMaterial(
                            settings.surfaceRule(), context, pos -> biome, chunk, shape, new BlockPos(x, y, z), false);
            return surface.orElse(settings.defaultBlock());
        }
    }

    private DistantTerrain() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .optional()
                .playToClient(
                        DistantTerrainRing.TYPE,
                        DistantTerrainRing.CODEC,
                        (payload, context) -> DistantTerrainView.receive(payload));
    }

    public static void want(ServerPlayer player, ServerLevel level, double x, double z) {
        if (!player.connection.hasChannel(DistantTerrainRing.TYPE)
                || GalaxyData.get(level.getServer()).planet(level).id == GalaxyData.SPACE_ID) return;
        Key key = new Key(level.dimension(), (int) Math.floor(x / GRID) * GRID, (int) Math.floor(z / GRID) * GRID);
        View view = VIEWS.computeIfAbsent(new Viewer(player.getUUID(), level.dimension()), viewer -> new View());
        if (!key.equals(view.area)) {
            view.area = key;
            Arrays.fill(view.sent, 0);
        }
        view.wanted = level.getServer().getTickCount();
        area(level, key);
    }

    static Area area(ServerLevel level, Key key) {
        Area area = AREAS.get(key);
        if (area != null && area.level == level) return area;
        if (area != null) area.cancelled = true;
        area = new Area(level, key.x, key.z);
        AREAS.put(key, area);
        if (AREAS.size() > KEPT_AREAS) {
            var oldest = AREAS.entrySet().iterator();
            while (oldest.hasNext()) {
                var kept = oldest.next();
                if (kept.getValue() == area
                        || VIEWS.values().stream()
                                .anyMatch(view -> kept.getKey().equals(view.area))) continue;
                kept.getValue().cancelled = true;
                oldest.remove();
                break;
            }
        }
        return area;
    }

    public static void tick(MinecraftServer server) {
        if (VIEWS.isEmpty()) return;
        int now = server.getTickCount();
        VIEWS.values().removeIf(view -> now - view.wanted > LAPSE);
        for (var entry : VIEWS.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey().player);
            View view = entry.getValue();
            Area area = AREAS.get(view.area);
            if (player == null || area == null) continue;
            area.update(now);
            for (int ring = 0; ring < DistantTerrainRing.RINGS; ring++) {
                if (area.rings[ring] == null || view.sent[ring] == area.versions[ring]) continue;
                view.sent[ring] = area.versions[ring];
                PacketDistributor.sendToPlayer(player, area.rings[ring]);
                break;
            }
        }
    }

    public static void stopping(ServerStoppingEvent event) {
        for (Area area : AREAS.values()) area.cancelled = true;
        AREAS.clear();
        VIEWS.clear();
    }
}
