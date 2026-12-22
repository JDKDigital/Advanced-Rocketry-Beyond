// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.ModTags;
import advRocketry.transport.TransportBlock;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Bounded original vent flood-fill: unloaded chunks and open boundaries are leaks. */
public final class SealedRooms {
    private static final Map<Level, VentIndex> VENTS = new WeakHashMap<>();
    private static final Map<Level, ScanQueue> SCANS = new WeakHashMap<>();
    static final int CELLS_PER_TICK = 4096;

    private static final class ScanQueue {
        final LinkedHashSet<OxygenBlockEntity> vents = new LinkedHashSet<>();
        long tick = Long.MIN_VALUE;
        int remaining;
    }

    static void advance(OxygenBlockEntity vent) {
        Level level = vent.getLevel();
        var queue = SCANS.computeIfAbsent(level, ignored -> new ScanQueue());
        long now = level.getGameTime();
        vent.lastScanRequest = now;
        // A block entity can stop ticking at simulation distance before its chunk unloads.
        while (!queue.vents.isEmpty() && now - queue.vents.getFirst().lastScanRequest > 1) {
            queue.vents.removeFirst().abandonScan();
        }
        queue.vents.add(vent);
        if (queue.tick != level.getGameTime()) {
            queue.tick = level.getGameTime();
            queue.remaining = CELLS_PER_TICK;
        }
        if (queue.vents.getFirst() != vent || queue.remaining == 0) return;
        queue.remaining -= vent.advanceScan(queue.remaining);
        if (!vent.scanning()) queue.vents.remove(vent);
    }

    static void cancel(OxygenBlockEntity vent) {
        var queue = SCANS.get(vent.getLevel());
        if (queue != null) queue.vents.remove(vent);
    }

    private static void invalidateScan(LevelAccessor level, long chunk) {
        var queue = SCANS.get(level);
        if (queue != null && !queue.vents.isEmpty()) {
            var vent = queue.vents.getFirst();
            if (vent.invalidateScan(chunk)) queue.vents.addLast(vent);
        }
    }

    private static final Set<Holder<GameEvent>> BLOCK_EVENTS = Set.of(
            GameEvent.BLOCK_OPEN,
            GameEvent.BLOCK_CLOSE,
            GameEvent.BLOCK_CHANGE,
            GameEvent.BLOCK_PLACE,
            GameEvent.BLOCK_DESTROY,
            GameEvent.FLUID_PLACE,
            GameEvent.FLUID_PICKUP);
    private static final Direction[] DIRECTIONS = Direction.values();

    private SealedRooms() {}

    public record Scan(LongOpenHashSet room, BoundingBox explored, BlockPos escape, BlockPos gap, int visited) {
        public boolean leaked() {
            return escape != null;
        }

        public BlockPos leak() {
            return gap != null ? gap : escape;
        }
    }

    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel) {
            VENTS.remove(event.getLevel());
            SCANS.remove(event.getLevel());
        }
    }

    private static final class VentIndex {
        final Long2ObjectOpenHashMap<Set<OxygenBlockEntity>> byChunk = new Long2ObjectOpenHashMap<>();
        final Map<OxygenBlockEntity, LongSet> footprints = new IdentityHashMap<>();

        void remove(OxygenBlockEntity vent) {
            LongSet old = footprints.remove(vent);
            if (old == null) return;
            for (long chunk : old) {
                var bucket = byChunk.get(chunk);
                bucket.remove(vent);
                if (bucket.isEmpty()) byChunk.remove(chunk);
            }
        }

        void put(OxygenBlockEntity vent, LongSet chunks) {
            if (chunks.equals(footprints.get(vent))) return;
            remove(vent);
            footprints.put(vent, chunks);
            for (long chunk : chunks)
                byChunk.computeIfAbsent(chunk, ignored -> new HashSet<>()).add(vent);
        }
    }

    public static void register(OxygenBlockEntity vent) {
        if (!(vent.getLevel() instanceof ServerLevel level)) return;
        VENTS.computeIfAbsent(level, ignored -> new VentIndex()).put(vent, vent.watchedChunks());
    }

    public static void remove(OxygenBlockEntity vent) {
        if (!(vent.getLevel() instanceof ServerLevel level)) return;
        var index = VENTS.get(level);
        if (index == null) return;
        index.remove(vent);
        if (index.footprints.isEmpty()) VENTS.remove(level);
    }

    private static Set<OxygenBlockEntity> candidates(LevelAccessor level, long chunk) {
        var index = VENTS.get(level);
        return index == null ? null : index.byChunk.get(chunk);
    }

    public static boolean breathable(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel)) return false;
        var vents = candidates(level, ChunkPos.asLong(pos));
        if (vents == null) return false;
        long key = pos.asLong();
        for (OxygenBlockEntity vent : vents) if (!vent.isRemoved() && vent.supplies(pos, key)) return true;
        return false;
    }

    public static BlockPos breathingPosition(Entity entity) {
        BlockPos position = entity.blockPosition();
        Entity vehicle = entity.getVehicle();
        return vehicle == null || breathable(entity.level(), position) ? position : vehicle.blockPosition();
    }

    public static void neighborChanged(BlockEvent.NeighborNotifyEvent event) {
        changed(event.getLevel(), event.getPos());
    }

    public static void gameEvent(VanillaGameEvent event) {
        if (BLOCK_EVENTS.contains(event.getVanillaEvent()))
            changed(event.getLevel(), BlockPos.containing(event.getEventPosition()));
    }

    public static void chunkLoaded(ChunkEvent.Load event) {
        chunkChanged(event, true);
    }

    public static void chunkUnloaded(ChunkEvent.Unload event) {
        chunkChanged(event, false);
    }

    private static void chunkChanged(ChunkEvent event, boolean loaded) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        long chunk = event.getChunk().getPos().toLong();
        level.getServer().execute(() -> {
            invalidateScan(level, chunk);
            var vents = candidates(level, chunk);
            if (vents != null) for (var vent : vents) vent.chunkChanged(loaded);
        });
    }

    private static void changed(LevelAccessor level, BlockPos pos) {
        if (level.isClientSide()) return;
        long chunk = ChunkPos.asLong(pos);
        invalidateScan(level, chunk);
        var vents = candidates(level, chunk);
        if (vents != null) for (var vent : vents) vent.blockChanged(pos);
    }

    public static boolean seals(Level level, BlockPos pos) {
        return new Reader(level).seals(pos.mutable(), level.getBlockState(pos));
    }

    public static Set<BlockPos> scan(Level level, BlockPos origin) {
        return scan(level, origin, origin);
    }

    public static Set<BlockPos> scan(Level level, BlockPos origin, BlockPos center) {
        return scan(
                level,
                origin,
                center,
                AdvancedRocketryConfig.oxygenVentSize(),
                AdvancedRocketryConfig.oxygenVentVolumeBased());
    }

    static Set<BlockPos> scan(Level level, BlockPos origin, BlockPos center, int radius, boolean volumeBased) {
        FaceScan scan = new FaceScan(new Reader(level), origin, center, radius, volumeBased, List.of());
        scan.advance(Integer.MAX_VALUE);
        return positions(scan.result.room());
    }

    static Set<BlockPos> positions(LongSet keys) {
        Set<BlockPos> result = new HashSet<>(keys.size());
        for (long key : keys) result.add(BlockPos.of(key));
        return result;
    }

    static final class FaceScan {
        final Reader reader;
        final BlockPos center;
        final boolean volumeBased;
        final int maximumVolume;
        final double radiusSquared;
        final long start;
        final LongOpenHashSet room = new LongOpenHashSet();
        final Long2ByteOpenHashMap parent = new Long2ByteOpenHashMap();
        final LongArrayFIFOQueue pending = new LongArrayFIFOQueue();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final List<LongSet> knownLeaks;
        int minX, minY, minZ, maxX, maxY, maxZ, visited;
        Scan result;

        FaceScan(
                Reader reader,
                BlockPos origin,
                BlockPos center,
                int radius,
                boolean volumeBased,
                List<LongSet> knownLeaks) {
            this.reader = reader;
            this.center = center;
            this.volumeBased = volumeBased;
            this.knownLeaks = knownLeaks;
            maximumVolume = (int) (4d / 3d * Math.PI * radius * radius * radius);
            radiusSquared = (double) radius * radius;
            start = origin.asLong();
            parent.put(start, (byte) -1);
            pending.enqueue(start);
            minX = maxX = origin.getX();
            minY = maxY = origin.getY();
            minZ = maxZ = origin.getZ();
        }

        int advance(int budget) {
            int before = visited;
            Level level = reader.level;
            while (!pending.isEmpty() && visited - before < budget) {
                long key = pending.dequeueLong();
                visited++;
                cursor.set(key);
                int x = cursor.getX(), y = cursor.getY(), z = cursor.getZ();
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                minZ = Math.min(minZ, z);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
                maxZ = Math.max(maxZ, z);
                LevelChunk chunk = level.isInWorldBounds(cursor) ? reader.chunk(x >> 4, z >> 4) : null;
                boolean escaped = chunk == null;
                if (!escaped) {
                    BlockState state = chunk.getBlockState(cursor);
                    if (reader.seals(cursor, state)) continue;
                    escaped =
                            !volumeBased && cursor.distSqr(center) > radiusSquared || reader.openAbove(chunk, x, y, z);
                }
                if (!escaped) {
                    room.add(key);
                    escaped = volumeBased && room.size() > maximumVolume;
                }
                if (escaped || knownLeak(key)) {
                    room.add(key);
                    result = new Scan(new LongOpenHashSet(), bounds(), BlockPos.of(key), gap(key), visited);
                    return visited - before;
                }
                for (Direction direction : DIRECTIONS) {
                    long neighbor = BlockPos.offset(key, direction);
                    byte back = (byte) (1 + direction.getOpposite().ordinal());
                    if (parent.putIfAbsent(neighbor, back) == 0) pending.enqueue(neighbor);
                }
            }
            if (pending.isEmpty()) result = new Scan(room, bounds(), null, null, visited);
            return visited - before;
        }

        private BoundingBox bounds() {
            return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        }

        private boolean knownLeak(long key) {
            for (int i = 0; i < knownLeaks.size(); i++) if (knownLeaks.get(i).contains(key)) return true;
            return false;
        }

        private BlockPos gap(long escape) {
            LongArrayList path = new LongArrayList();
            long step = escape;
            // The marker searches near the escape. Keep its diagnostic work bounded on long tunnels.
            while (path.size() < 256) {
                path.add(step);
                if (step == start) break;
                step = BlockPos.offset(step, DIRECTIONS[parent.get(step) - 1]);
            }
            return SealedRooms.gap(reader, path);
        }
    }

    private static BlockPos gap(Reader reader, LongArrayList path) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos side = new BlockPos.MutableBlockPos();
        long edge = Long.MIN_VALUE;
        for (int index = 0; index < path.size(); index++) {
            long key = path.getLong(index);
            cursor.set(key);
            Direction.Axis axis = index + 1 < path.size()
                    ? axis(key, path.getLong(index + 1))
                    : index > 0 ? axis(path.getLong(index - 1), key) : Direction.Axis.Y;
            int sealed = 0;
            for (Direction direction : DIRECTIONS) {
                if (direction.getAxis() == axis) continue;
                if (reader.seals(side.setWithOffset(cursor, direction))) sealed++;
            }
            if (sealed >= 3) return cursor.immutable();
            if (sealed >= 1 && edge == Long.MIN_VALUE) edge = key;
        }
        return edge == Long.MIN_VALUE ? null : BlockPos.of(edge);
    }

    private static Direction.Axis axis(long from, long to) {
        if (BlockPos.getX(from) != BlockPos.getX(to)) return Direction.Axis.X;
        if (BlockPos.getY(from) != BlockPos.getY(to)) return Direction.Axis.Y;
        return Direction.Axis.Z;
    }

    static final class Reader {
        private final Level level;
        private final Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
        private long lastChunkKey = Long.MIN_VALUE;
        private LevelChunk lastChunk;
        private final Long2IntOpenHashMap roofHeights = new Long2IntOpenHashMap();
        private final BlockPos.MutableBlockPos column = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

        Reader(Level level) {
            this.level = level;
        }

        boolean touched(long chunk) {
            return chunks.containsKey(chunk);
        }

        boolean checkedSky() {
            return !roofHeights.isEmpty();
        }

        LongSet watchedChunks() {
            // The index keeps keys only, never chunk or section references.
            return new LongOpenHashSet(chunks.keySet());
        }

        LevelChunk chunk(int chunkX, int chunkZ) {
            long key = ChunkPos.asLong(chunkX, chunkZ);
            if (key == lastChunkKey) return lastChunk;
            LevelChunk chunk = chunks.get(key);
            if (chunk == null && !chunks.containsKey(key)) {
                chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                chunks.put(key, chunk);
            }
            lastChunkKey = key;
            lastChunk = chunk;
            return chunk;
        }

        BlockState state(BlockPos pos) {
            if (!level.isInWorldBounds(pos)) return null;
            LevelChunk chunk = chunk(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk == null ? null : chunk.getBlockState(pos);
        }

        boolean seals(BlockPos pos) {
            BlockState state = state(pos);
            return state != null && seals(pos, state);
        }

        boolean seals(BlockPos pos, BlockState state) {
            if (state.is(ModTags.UNSEALABLE)) return false;
            if (state.is(ModTags.SEALABLE)) return true;
            if (state.isCollisionShapeFullBlock(level, pos)) return true;
            if (state.is(LifeSupportRegistry.AIRLOCK.get())) return !state.getValue(BlockStateProperties.OPEN);
            if (!state.isAir() && !(state.getBlock() instanceof TransportBlock)) return false;
            boolean vertical = sealer(pos, Direction.DOWN) && sealer(pos, Direction.UP);
            boolean northSouth = sealer(pos, Direction.NORTH) && sealer(pos, Direction.SOUTH);
            if (vertical && northSouth) return true;
            return (vertical || northSouth) && sealer(pos, Direction.EAST) && sealer(pos, Direction.WEST);
        }

        private boolean sealer(BlockPos center, Direction side) {
            BlockState state = state(probe.setWithOffset(center, side));
            return state != null && state.is(LifeSupportRegistry.PIPE_SEALER.get());
        }

        boolean openAbove(LevelChunk chunk, int x, int y, int z) {
            int surface = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
            if (y <= surface) return false;
            // Non-motion-blocking roofs can still seal. Resolve the highest one once per column per scan.
            long key = ChunkPos.asLong(x, z);
            int roof = roofHeights.getOrDefault(key, Integer.MIN_VALUE);
            if (roof == Integer.MIN_VALUE) {
                roof = surface;
                column.set(x, y, z);
                for (int height = level.getMaxBuildHeight() - 1; height > surface; height--) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(height));
                    if (section.hasOnlyAir()) {
                        height &= ~15;
                        continue;
                    }
                    BlockState state = section.getBlockState(x & 15, height & 15, z & 15);
                    if (seals(column.setY(height), state)) {
                        roof = height;
                        break;
                    }
                }
                roofHeights.put(key, roof);
            }
            return y >= roof;
        }
    }
}
