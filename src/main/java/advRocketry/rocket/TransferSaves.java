package advRocketry.rocket;

import advRocketry.space.GalaxyData;
import advRocketry.util.TagIo;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class TransferSaves {
    private record Transfer(ServerLevel source, ChunkPos departure, RocketEntity rocket) {}

    private record MissionDeparture(ServerLevel source, ChunkPos chunk) {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LOAD_ATTEMPTS = 20;
    private static final int RETRY_TICKS = 100;
    private static final List<Transfer> PENDING = new ArrayList<>();
    private static final List<MissionDeparture> MISSIONS = new ArrayList<>();
    private static final List<RocketEntity> RETURNS = new ArrayList<>();
    private static final Map<ServerLevel, Set<ChunkPos>> BLOCKS = new LinkedHashMap<>();

    private static int retryAt;

    private TransferSaves() {}

    static void request(ServerLevel source, ChunkPos departure, RocketEntity arrived) {
        PENDING.add(new Transfer(source, departure, arrived));
    }

    static void missionStarted(ServerLevel source, ChunkPos... chunks) {
        for (ChunkPos chunk : chunks) MISSIONS.add(new MissionDeparture(source, chunk));
    }

    public static void missionReturned(RocketEntity rocket) {
        RETURNS.add(rocket);
    }

    public static void blocksPlaced(ServerLevel level, BlockPos position) {
        BLOCKS.computeIfAbsent(level, ignored -> new LinkedHashSet<>()).add(ChunkPos.containing(position));
    }

    private static void saveBlocks() {
        BLOCKS.forEach((level, chunks) -> {
            var storage = level.getChunkSource().chunkMap;
            for (ChunkPos chunk : chunks) storage.save(level.getChunk(chunk.x(), chunk.z()));
            storage.synchronize(true).join();
        });
        BLOCKS.clear();
    }

    public static void flush(MinecraftServer server) {
        if (server.getTickCount() < retryAt) return;
        List<Transfer> transfers = List.copyOf(PENDING);
        List<MissionDeparture> missions = List.copyOf(MISSIONS);
        List<RocketEntity> returns = List.copyOf(RETURNS);
        try {
            saveBlocks();
            if (!transfers.isEmpty() || !missions.isEmpty() || !returns.isEmpty())
                save(server, transfers, missions, returns);
        } catch (RuntimeException error) {
            retryAt = server.getTickCount() + RETRY_TICKS;
            LOGGER.error("Could not save rocket transfers. Trying again in {} ticks", RETRY_TICKS, error);
            return;
        }
        PENDING.removeAll(transfers);
        MISSIONS.removeAll(missions);
        RETURNS.removeAll(returns);
    }

    private static void save(
            MinecraftServer server,
            List<Transfer> transfers,
            List<MissionDeparture> missions,
            List<RocketEntity> returns) {
        Set<ServerLevel> written = new LinkedHashSet<>();
        for (RocketEntity rocket : returns) if (!rocket.isRemoved()) saveArrival(rocket, written);
        sync(written);
        Set<ServerLevel> levels = new LinkedHashSet<>();
        for (Transfer transfer : transfers) {
            levels.add(transfer.source);
            levels.add((ServerLevel) transfer.rocket.level());
        }
        for (MissionDeparture mission : missions) levels.add(mission.source);
        for (RocketEntity rocket : returns) levels.add((ServerLevel) rocket.level());
        saveData(server.overworld(), GalaxyData.TYPE);
        for (ServerLevel level : levels) saveData(level, TicketStorage.TYPE);
        List<Transfer> saved = transfers.stream()
                .filter(transfer -> !transfer.rocket.isRemoved() && saveArrival(transfer.rocket, written))
                .toList();
        sync(written);
        for (Transfer transfer : transfers)
            for (Entity passenger : transfer.rocket.getPassengers())
                if (passenger instanceof ServerPlayer player)
                    server.getPlayerList().save(player);
        if (!transfers.isEmpty()) syncFolder(server.getWorldPath(LevelResource.PLAYER_DATA_DIR));
        for (Transfer transfer : saved) saveEntities(transfer.source, transfer.departure, written);
        for (MissionDeparture mission : missions) saveEntities(mission.source, mission.chunk, written);
        sync(written);
    }

    private static <T extends SavedData> void saveData(ServerLevel level, SavedDataType<T> type) {
        var storage = level.getDataStorage();
        T data = storage.get(type);
        if (data == null) return;
        storage.pendingWriteFuture.join();
        storage.tryWrite(
                type,
                storage.encodeUnchecked(
                        type, data, level.registryAccess().createSerializationContext(NbtOps.INSTANCE)));
        syncFolder(storage.getDataFile(type.id()).getParent());
    }

    private static boolean saveArrival(RocketEntity rocket, Set<ServerLevel> written) {
        return saveEntities((ServerLevel) rocket.level(), rocket.chunkPosition(), written);
    }

    private static void sync(Set<ServerLevel> written) {
        for (ServerLevel level : written) {
            level.entityManager.permanentStorage.flush(true);
            syncFolder(folder(level, "entities"));
        }
        written.clear();
    }

    private static Path folder(ServerLevel level, String name) {
        return level.getServer()
                .storageSource
                .getDimensionPath(level.dimension())
                .resolve(name);
    }

    private static void syncFolder(Path folder) {
        if (!Files.isDirectory(folder)
                || !folder.getFileSystem().supportedFileAttributeViews().contains("posix")) return;
        try (FileChannel channel = FileChannel.open(folder, StandardOpenOption.READ)) {
            channel.force(true);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    public static boolean savedRocketIn(ServerLevel level, AABB column, @Nullable RocketEntity requester) {
        if (!(level.entityManager.permanentStorage instanceof EntityStorage storage)) return false;
        String type = EntityType.getKey(RocketRegistry.ROCKET.get()).toString();
        double reach = LaunchPad.ROCKET_SIZE / 2d;
        List<ChunkPos> chunks = ChunkPos.rangeClosed(
                        ChunkPos.containing(BlockPos.containing(column.minX - reach, 0, column.minZ - reach)),
                        ChunkPos.containing(BlockPos.containing(column.maxX + reach, 0, column.maxZ + reach)))
                .toList();
        for (ChunkPos chunk : chunks) {
            if (level.entityManager.areEntitiesLoaded(chunk.pack())) continue;
            CompoundTag saved = storage.simpleRegionStorage.read(chunk).join().orElse(null);
            if (saved == null) continue;
            for (Tag entry : saved.getListOrEmpty("Entities")) {
                if (!(entry instanceof CompoundTag entity)
                        || !type.equals(entity.getStringOr("id", ""))
                        || !TagIo.hasUuid(entity, "UUID")) continue;
                UUID id = TagIo.uuid(entity, "UUID");
                if (requester != null && id.equals(requester.getUUID())
                        || RocketEntity.loaded(level.getServer(), id) != null) continue;
                ListTag position = entity.getListOrEmpty("Pos");
                CompoundTag ship = entity.getCompoundOrEmpty("ship");
                double half = Math.max(ship.getIntOr("width", 0), ship.getIntOr("depth", 0)) / 2d;
                double x = position.getDoubleOr(0, 0), z = position.getDoubleOr(2, 0);
                if (x + half > column.minX
                        && x - half < column.maxX
                        && z + half > column.minZ
                        && z - half < column.maxZ) return true;
            }
        }
        return false;
    }

    private static boolean saveEntities(ServerLevel level, ChunkPos chunk, Set<ServerLevel> written) {
        var entities = level.entityManager;
        for (int attempt = 0; attempt < LOAD_ATTEMPTS; attempt++) {
            if (entities.storeChunkSections(chunk.pack(), entity -> {})) {
                written.add(level);
                return true;
            }
            entities.permanentStorage.flush(false);
            entities.processPendingLoads();
        }
        LOGGER.error(
                "Could not save entities in chunk {} of {} after a rocket transfer",
                chunk,
                level.dimension().identifier());
        return false;
    }

    static void clear() {
        PENDING.clear();
        MISSIONS.clear();
        RETURNS.clear();
        BLOCKS.clear();
        retryAt = 0;
    }
}
