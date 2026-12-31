package advRocketry.rocket;

import advRocketry.space.GalaxyData;
import advRocketry.util.TagIo;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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

    private record Assembly(ServerLevel level, @Nullable RocketEntity rocket, Set<ChunkPos> site) {
        private boolean undone() {
            return rocket != null
                    && rocket.getRemovalReason() != null
                    && rocket.getRemovalReason().shouldDestroy()
                    && !rocket.leftForMission;
        }
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LOAD_ATTEMPTS = 20;
    private static final int RETRY_TICKS = 100;
    private static final List<Transfer> PENDING = new ArrayList<>();
    private static final List<MissionDeparture> MISSIONS = new ArrayList<>();
    private static final List<RocketEntity> RETURNS = new ArrayList<>();
    private static final List<Assembly> ASSEMBLIES = new ArrayList<>();
    private static final Map<ServerLevel, Set<ChunkPos>> BLOCKS = new LinkedHashMap<>();

    private static final Set<ServerPlayer> PLAYERS = new LinkedHashSet<>();
    private static final List<RocketEntity> CARRIERS = new ArrayList<>();
    private static int retryAt;

    private TransferSaves() {}

    static void request(ServerLevel source, ChunkPos departure, RocketEntity arrived) {
        Transfer transfer = new Transfer(source, departure, arrived);
        if (!PENDING.contains(transfer)) PENDING.add(transfer);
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

    public static void inventoryChanged(ServerPlayer player) {
        PLAYERS.add(player);
    }

    static void cargoDeployed(RocketEntity rocket) {
        CARRIERS.add(rocket);
    }

    static boolean retrying(RocketEntity rocket) {
        return rocket.level().getServer() != null
                && rocket.level().getServer().getTickCount() <= retryAt
                && waiting().anyMatch(ship -> ship.getUUID().equals(rocket.getUUID()));
    }

    private static Stream<RocketEntity> waiting() {
        return Stream.of(
                        PENDING.stream().map(Transfer::rocket),
                        RETURNS.stream(),
                        CARRIERS.stream(),
                        ASSEMBLIES.stream().map(Assembly::rocket))
                .flatMap(Function.identity())
                .filter(Objects::nonNull);
    }

    private static void requireLoaded(ServerLevel level, ChunkPos chunk) {
        var entities = level.entityManager;
        long position = chunk.pack();
        for (int attempt = 0; attempt < LOAD_ATTEMPTS; attempt++) {
            if (entities.areEntitiesLoaded(position) || entities.storeChunkSections(position, entity -> {})) return;
            entities.permanentStorage.flush(false);
            entities.processPendingLoads();
        }
        if (!entities.areEntitiesLoaded(position))
            throw new IllegalStateException("Entities in chunk " + chunk + " are not loaded");
    }

    private static void requireLoaded() {
        waiting()
                .filter(rocket -> !rocket.isRemoved())
                .forEach(rocket -> requireLoaded((ServerLevel) rocket.level(), rocket.chunkPosition()));
        BLOCKS.forEach((level, chunks) -> chunks.forEach(chunk -> requireLoaded(level, chunk)));
        for (Assembly assembly : ASSEMBLIES)
            if (!assembly.undone()) assembly.site.forEach(chunk -> requireLoaded(assembly.level, chunk));
    }

    private static void savePlayers(MinecraftServer server, Stream<ServerPlayer> players) {
        players.forEach(server.getPlayerList()::save);
        syncFolder(server.getWorldPath(LevelResource.PLAYER_DATA_DIR));
    }

    public static boolean savesReturnOf(@Nullable UUID source) {
        return source != null && RETURNS.stream().anyMatch(rocket -> rocket.returnedFrom(source));
    }

    private static void saveCarriers(List<RocketEntity> carriers) {
        Set<ServerLevel> written = new LinkedHashSet<>();
        for (RocketEntity rocket : carriers) if (!rocket.isRemoved()) requireArrival(rocket, written);
        sync(written);
    }

    private static void finishMissions(MinecraftServer server, List<RocketEntity> returns) {
        GalaxyData galaxy = GalaxyData.get(server);
        if (galaxy.miningMissions.values().removeIf(mission -> {
            UUID source = mission.sourceRocket();
            return source != null && returns.stream().anyMatch(rocket -> rocket.returnedFrom(source));
        })) galaxy.setDirty();
    }

    static void assembled(ServerLevel level, RocketEntity rocket, List<BlockPos> removed) {
        ASSEMBLIES.add(new Assembly(level, rocket, chunks(removed)));
    }

    public static void stationPacked(ServerLevel level, BlockPos builder, List<BlockPos> removed) {
        Set<ChunkPos> site = chunks(removed);
        site.addAll(chunks(List.of(builder)));
        ASSEMBLIES.add(new Assembly(level, null, site));
    }

    public static Stream<BlockPos> launchSite(BlockPos origin, int width, int depth) {
        return BlockPos.betweenClosedStream(origin.offset(-1, 0, -1), origin.offset(width, 0, depth))
                .map(BlockPos::immutable);
    }

    private static Set<ChunkPos> chunks(List<BlockPos> positions) {
        Set<ChunkPos> chunks = new LinkedHashSet<>();
        for (BlockPos position : positions) chunks.add(ChunkPos.containing(position));
        return chunks;
    }

    private static void saveBlocks(ServerLevel level, Set<ChunkPos> chunks) {
        var storage = level.getChunkSource().chunkMap;
        for (ChunkPos chunk : chunks) storage.save(level.getChunk(chunk.x(), chunk.z()));
        storage.synchronize(true).join();
    }

    private static void saveAssemblies(List<Assembly> assemblies) {
        Set<ServerLevel> written = new LinkedHashSet<>();
        for (Assembly assembly : assemblies)
            if (assembly.rocket != null && !assembly.rocket.isRemoved()) requireArrival(assembly.rocket, written);
        sync(written);
        Map<ServerLevel, Set<ChunkPos>> sites = new LinkedHashMap<>();
        for (Assembly assembly : assemblies)
            if (!assembly.undone())
                sites.computeIfAbsent(assembly.level, ignored -> new LinkedHashSet<>())
                        .addAll(assembly.site);
        saveEntities(sites);
        sites.forEach(TransferSaves::saveBlocks);
    }

    private static void saveEntities(Map<ServerLevel, Set<ChunkPos>> sites) {
        Set<ServerLevel> written = new LinkedHashSet<>();
        sites.forEach((level, chunks) -> chunks.forEach(chunk -> {
            if (!saveEntities(level, chunk, written))
                throw new IllegalStateException("Entities in chunk " + chunk + " could not be saved");
        }));
        sync(written);
    }

    private static void saveRecords(MinecraftServer server) {
        saveData(server.overworld(), GalaxyData.TYPE);
    }

    public static void flush(MinecraftServer server) {
        if (server.getTickCount() < retryAt) return;
        List<Transfer> transfers = List.copyOf(PENDING);
        List<MissionDeparture> missions = List.copyOf(MISSIONS);
        List<RocketEntity> returns = List.copyOf(RETURNS);
        try {
            requireLoaded();
            BLOCKS.forEach(TransferSaves::saveBlocks);
            if (!transfers.isEmpty() || !missions.isEmpty() || !returns.isEmpty())
                save(server, transfers, missions, returns);
            else if (!CARRIERS.isEmpty() || !ASSEMBLIES.isEmpty() || !BLOCKS.isEmpty()) saveRecords(server);
            saveCarriers(CARRIERS);
            saveAssemblies(ASSEMBLIES);
            saveEntities(BLOCKS);
            if (!PLAYERS.isEmpty()) savePlayers(server, PLAYERS.stream().filter(player -> !player.hasDisconnected()));
        } catch (RuntimeException error) {
            retryAt = server.getTickCount() + RETRY_TICKS;
            LOGGER.error("Could not save rocket transfers. Trying again in {} ticks", RETRY_TICKS, error);
            return;
        }
        PENDING.removeAll(transfers);
        MISSIONS.removeAll(missions);
        RETURNS.removeAll(returns);
        ASSEMBLIES.clear();
        BLOCKS.clear();
        CARRIERS.clear();
        PLAYERS.clear();
    }

    private static void save(
            MinecraftServer server,
            List<Transfer> transfers,
            List<MissionDeparture> missions,
            List<RocketEntity> returns) {
        Set<ServerLevel> written = new LinkedHashSet<>();
        for (RocketEntity rocket : returns) if (!rocket.isRemoved()) requireArrival(rocket, written);
        sync(written);
        finishMissions(server, returns);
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
                .filter(transfer -> !transfer.rocket.isRemoved())
                .toList();
        for (Transfer transfer : saved) requireArrival(transfer.rocket, written);
        sync(written);
        savePlayers(
                server,
                transfers.stream()
                        .flatMap(transfer -> transfer.rocket.getPassengers().stream())
                        .filter(ServerPlayer.class::isInstance)
                        .map(ServerPlayer.class::cast));
        for (Transfer transfer : transfers) saveEntities(transfer.source, transfer.departure, written);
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

    private static void requireArrival(RocketEntity rocket, Set<ServerLevel> written) {
        if (!saveArrival(rocket, written))
            throw new IllegalStateException("Rocket " + rocket.getUUID() + " could not be saved");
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
        if (!Files.isDirectory(folder)) return;
        try {
            FlightJournal.syncDirectory(folder);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    static void loadShips(ServerLevel level, ChunkPos chunk) {
        level.getChunk(chunk.x(), chunk.z());
        var entities = level.entityManager;
        entities.ensureChunkQueuedForLoad(chunk.pack());
        for (int attempt = 0; attempt < LOAD_ATTEMPTS && !entities.areEntitiesLoaded(chunk.pack()); attempt++) {
            entities.permanentStorage.flush(false);
            entities.processPendingLoads();
        }
    }

    static long savedEpoch(ServerLevel level, ChunkPos chunk, UUID ship) {
        for (CompoundTag entity : savedEntities(level, chunk))
            if (TagIo.hasUuid(entity, "UUID") && TagIo.uuid(entity, "UUID").equals(ship))
                return SeamlessFlight.read(entity).epoch();
        return -1;
    }

    record SavedShip(UUID id, int flight, double x, double z, RocketStructure structure) {}

    static boolean savedShip(ServerLevel level, ChunkPos chunk, Predicate<SavedShip> wanted) {
        try {
            return savedShips(level, chunk).stream().anyMatch(wanted);
        } catch (RuntimeException error) {
            LOGGER.error(
                    "Could not check chunk {} in {} for rockets, so it counts as taken",
                    chunk,
                    level.dimension().identifier(),
                    error);
            return true;
        }
    }

    static List<SavedShip> savedShips(ServerLevel level, ChunkPos chunk) {
        if (level.entityManager.areEntitiesLoaded(chunk.pack())) return List.of();
        String type = EntityType.getKey(RocketRegistry.ROCKET.get()).toString();
        FlightOwnership index = FlightOwnership.of(level.getServer());
        List<SavedShip> ships = new ArrayList<>();
        for (CompoundTag entity : savedEntities(level, chunk)) {
            if (!type.equals(entity.getStringOr("id", "")) || !TagIo.hasUuid(entity, "UUID")) continue;
            UUID id = TagIo.uuid(entity, "UUID");
            if (RocketEntity.loaded(level.getServer(), id) != null
                    || index.outdated(id, SeamlessFlight.read(entity).epoch())) continue;
            ListTag position = entity.getListOrEmpty("Pos");
            ships.add(new SavedShip(
                    id,
                    entity.getIntOr("flight", 0),
                    position.getDoubleOr(0, 0),
                    position.getDoubleOr(2, 0),
                    RocketStructure.load(entity.getCompoundOrEmpty("ship"))));
        }
        return ships;
    }

    private static List<CompoundTag> savedEntities(ServerLevel level, ChunkPos chunk) {
        if (!(level.entityManager.permanentStorage instanceof EntityStorage storage))
            throw new IllegalStateException("Entity storage cannot be checked");
        CompoundTag saved = storage.simpleRegionStorage.read(chunk).join().orElse(null);
        List<CompoundTag> entities = new ArrayList<>();
        if (saved != null)
            for (Tag entry : saved.getListOrEmpty("Entities"))
                if (entry instanceof CompoundTag entity) entities.add(entity);
        return entities;
    }

    public static boolean savedRocketIn(ServerLevel level, AABB column, @Nullable RocketEntity requester) {
        double reach = LaunchPad.ROCKET_SIZE / 2d;
        List<ChunkPos> chunks = ChunkPos.rangeClosed(
                        ChunkPos.containing(BlockPos.containing(column.minX - reach, 0, column.minZ - reach)),
                        ChunkPos.containing(BlockPos.containing(column.maxX + reach, 0, column.maxZ + reach)))
                .toList();
        for (ChunkPos chunk : chunks) {
            for (SavedShip ship : savedShips(level, chunk)) {
                AABB hull = RocketEntity.cellBounds(ship.structure).move(ship.x, 0, ship.z);
                if ((requester == null || !ship.id.equals(requester.getUUID()))
                        && hull.maxX > column.minX
                        && hull.minX < column.maxX
                        && hull.maxZ > column.minZ
                        && hull.minZ < column.maxZ) return true;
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
        ASSEMBLIES.clear();
        BLOCKS.clear();
        CARRIERS.clear();
        PLAYERS.clear();
        retryAt = 0;
    }
}
