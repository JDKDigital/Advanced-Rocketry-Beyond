package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.OrbitalInventory;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.SatelliteLogic;
import advRocketry.orbit.StationLogic;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.util.TagIo;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class FlightOwnership {
    enum Step {
        PREPARED,
        MOVED,
        COMMITTED,
        SAVED,
        SETTLED
    }

    private record Settlement(ServerLevel source, ChunkPos departure) {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DIRECTORY = "data/adv_rocketry_flights";
    private static final int RETRY_TICKS = 20;
    private static final int REFUSAL_TICKS = 100;
    static Consumer<Step> observer = step -> {};

    @Nullable
    private static FlightOwnership current;

    private final MinecraftServer server;
    final FlightJournal journal;
    private final Map<UUID, FlightRecord> records = new HashMap<>();
    private final Map<UUID, Long> generations = new HashMap<>();
    private final Map<UUID, String> unverifiable = new HashMap<>();
    private final Map<UUID, Settlement> settling = new HashMap<>();
    private final Map<UUID, Integer> departAfter = new HashMap<>();
    private final Map<UUID, Integer> settleAfter = new HashMap<>();
    private final Set<UUID> destroyed = new HashSet<>();
    final LandingSites landings = new LandingSites();
    final FlightApproach approaches = new FlightApproach(landings);

    FlightOwnership(MinecraftServer server) {
        this.server = server;
        journal = new FlightJournal(server.getWorldPath(LevelResource.ROOT).resolve(DIRECTORY));
        try {
            journal.readAll().forEach(this::index);
        } catch (IOException error) {
            throw new IllegalStateException("Could not read the rocket flight records in " + DIRECTORY, error);
        }
    }

    private void index(UUID ship, FlightJournal.Reading reading) {
        String problem = reading.problem();
        if (reading.entry() != null)
            try {
                records.put(ship, FlightRecord.load(ship, reading.entry().data()));
                generations.put(ship, reading.entry().generation());
            } catch (IOException | RuntimeException error) {
                problem = error.getMessage();
            }
        if (problem == null) return;
        unverifiable.put(ship, problem);
        LOGGER.error("Rocket {} is suspended: {}", ship, problem);
    }

    static FlightOwnership of(MinecraftServer server) {
        if (current == null || current.server != server) current = new FlightOwnership(server);
        return current;
    }

    static void replace(@Nullable FlightOwnership index) {
        current = index;
    }

    @Nullable
    FlightRecord record(UUID ship) {
        return records.get(ship);
    }

    boolean outdated(UUID ship, long epoch) {
        FlightRecord record = records.get(ship);
        return record != null
                && (record.state() == FlightRecord.State.RETIRED || destroyed.contains(ship) || epoch < record.epoch());
    }

    List<BlockPos> shipsIn(ServerLevel level, UUID except) {
        List<BlockPos> positions = new ArrayList<>();
        Set<UUID> loaded = new HashSet<>();
        RocketEntity.loaded(server).forEach(ship -> {
            loaded.add(ship.getUUID());
            if (ship.level() == level && !ship.getUUID().equals(except)) positions.add(ship.blockPosition());
        });
        Identifier dimension = level.dimension().identifier();
        for (FlightRecord record : records.values())
            if (record.state() != FlightRecord.State.RETIRED
                    && !record.vacant()
                    && record.dimension().equals(dimension)
                    && !record.ship().equals(except)
                    && !loaded.contains(record.ship())
                    && !destroyed.contains(record.ship())) positions.add(record.berth());
        return positions;
    }

    private void write(FlightRecord record) throws IOException {
        long generation = generations.getOrDefault(record.ship(), 0L) + 1;
        journal.write(record.ship(), new FlightJournal.Entry(generation, record.save()));
        generations.put(record.ship(), generation);
        records.put(record.ship(), record);
    }

    static boolean protects(RocketEntity rocket) {
        return AdvancedRocketryConfig.seamlessCrewedLaunches()
                && (AdvancedRocketryConfig.experimentalSpaceFlight()
                        || AdvancedRocketryConfig.guidedSeamlessFlights()
                        || AdvancedRocketryConfig.stationSeamlessFlights())
                && rocket.getFirstPassenger() instanceof Player;
    }

    static boolean tracks(RocketEntity rocket) {
        return protects(rocket)
                || rocket.navigation != null
                        && rocket.navigation.orbital
                        && rocket.level() instanceof ServerLevel level
                        && of(level.getServer()).records.containsKey(rocket.getUUID());
    }

    static boolean holds(RocketEntity rocket) {
        return current != null && current.settling.containsKey(rocket.getUUID());
    }

    @Nullable
    static Move begin(RocketEntity rocket, ServerLevel source) {
        return of(source.getServer()).prepare(rocket, source);
    }

    @Nullable
    private Move prepare(RocketEntity rocket, ServerLevel source) {
        UUID id = rocket.getUUID();
        if (rocket.suspended() || holds(rocket) || server.getTickCount() < departAfter.getOrDefault(id, 0)) return null;
        SeamlessFlight before = rocket.seamless;
        FlightRecord known = records.get(id);
        rocket.seamless = before.owned(Math.max(1, Math.max(before.epoch(), known == null ? 0 : known.epoch())));
        rocket.claimSeats();
        FlightRecord prepared = FlightRecord.of(rocket, FlightRecord.State.PREPARED, snapshot(rocket), null);
        try {
            write(prepared);
            observer.accept(Step.PREPARED);
        } catch (IOException | RuntimeException error) {
            LOGGER.error("Rocket {} did not leave because its flight record could not be saved", id, error);
            departAfter.put(id, server.getTickCount() + REFUSAL_TICKS);
            if (error instanceof FlightJournal.UnconfirmedException) records.put(id, prepared);
            if (records.get(id) == prepared) cancelled(rocket, source);
            else rocket.seamless = before;
            return null;
        }
        departAfter.remove(id);
        return new Move(rocket, source);
    }

    private void cancelled(RocketEntity rocket, ServerLevel source) {
        settling.put(rocket.getUUID(), new Settlement(source, rocket.chunkPosition()));
        TransferSaves.request(source, rocket.chunkPosition(), rocket);
    }

    static CompoundTag snapshot(RocketEntity rocket) {
        CompoundTag tag = TagIo.save(rocket).copy();
        tag.putString("id", EntityType.getKey(rocket.getType()).toString());
        return tag;
    }

    static CompoundTag deployment(RocketEntity rocket, ServerLevel level) {
        CompoundTag tag = new CompoundTag();
        tag.put("ship", rocket.structure.save(true).copy());
        tag.putString("dimension", level.dimension().identifier().toString());
        tag.putLong("position", rocket.blockPosition().asLong());
        return tag;
    }

    final class Move {
        private final RocketEntity rocket;
        private final ServerLevel source;
        private final ChunkPos departure;
        private final List<Entity> riders;
        private final CompoundTag checkpoint;
        private RocketEntity owner;

        private Move(RocketEntity rocket, ServerLevel source) {
            this.rocket = rocket;
            this.source = source;
            departure = rocket.chunkPosition();
            riders = List.copyOf(rocket.getPassengers());
            checkpoint = records.get(rocket.getUUID()).snapshot();
            owner = rocket;
            rocket.seamless = rocket.seamless.owned(rocket.seamless.epoch() + 1);
        }

        RocketEntity owner() {
            return owner;
        }

        @Nullable
        RocketEntity commit(@Nullable Entity transferred, @Nullable CompoundTag deployment) {
            if (!(transferred instanceof RocketEntity arrived)) {
                rocket.seamless = rocket.seamless.owned(rocket.seamless.epoch() - 1);
                cancelled(rocket, source);
                return null;
            }
            String problem = verify(arrived);
            if (problem == null)
                try {
                    observer.accept(Step.MOVED);
                    write(FlightRecord.of(arrived, FlightRecord.State.COMMITTED, snapshot(arrived), deployment));
                    settling.put(arrived.getUUID(), new Settlement(source, departure));
                    owner = arrived;
                    observer.accept(Step.COMMITTED);
                    return arrived;
                } catch (IOException | RuntimeException error) {
                    problem = error.toString();
                }
            LOGGER.error("Rocket {} was sent back to {}: {}", rocket.getUUID(), source.dimension(), problem);
            owner = rollBack(arrived);
            return null;
        }

        @Nullable
        private String verify(RocketEntity arrived) {
            if (arrived != rocket && !rocket.isRemoved()) return "the departing ship is still active";
            if (arrived.isRemoved()
                    || !arrived.isAddedToLevel()
                    || !(arrived.level() instanceof ServerLevel level)
                    || !level.entityManager.isLoaded(arrived.getUUID())) return "the arriving ship is not in its level";
            List<UUID> expected = riders.stream()
                    .filter(rider -> !(rider instanceof ServerPlayer player) || !player.hasDisconnected())
                    .map(Entity::getUUID)
                    .toList();
            List<UUID> seated =
                    arrived.getPassengers().stream().map(Entity::getUUID).toList();
            if (!new HashSet<>(expected).equals(new HashSet<>(seated))) return "a rider did not reach their seat";
            return expected.isEmpty() || expected.getFirst().equals(seated.getFirst())
                    ? null
                    : "the pilot lost the first seat";
        }

        private RocketEntity rollBack(RocketEntity arrived) {
            long epoch = arrived.seamless.epoch() + 1;
            List<Entity> moved = new ArrayList<>();
            for (Entity rider : riders) {
                Entity live = live(rider, arrived);
                if (live != null) moved.add(live);
            }
            ServerLevel destination = (ServerLevel) arrived.level();
            arrived.unRide();
            arrived.supersede();
            CompoundTag tag = checkpoint.copy();
            tag.remove("Passengers");
            tag.put("ship", rocket.structure.save(true).copy());
            RocketEntity restored = load(source, tag, epoch);
            source.getChunkAt(restored.blockPosition());
            restored.enter(source);
            records.put(
                    restored.getUUID(),
                    FlightRecord.of(restored, FlightRecord.State.PREPARED, snapshot(restored), null));
            settling.put(restored.getUUID(), new Settlement(source, departure));
            for (Entity rider : moved) {
                Entity back = rider.level() == source
                        ? rider
                        : rider.teleport(new TeleportTransition(
                                source,
                                restored.position(),
                                Vec3.ZERO,
                                rider.getYRot(),
                                rider.getXRot(),
                                TeleportTransition.DO_NOTHING));
                if (back != null) back.startRiding(restored, true, false);
                else
                    rider.teleportTo(
                            rider.getX(),
                            restored.findLandingHeight(destination, rider.getX(), rider.getZ()),
                            rider.getZ());
            }
            TransferSaves.request(source, departure, restored);
            return restored;
        }

        @Nullable
        private Entity live(Entity rider, RocketEntity arrived) {
            if (rider instanceof ServerPlayer player) return player.hasDisconnected() ? null : player;
            for (Entity passenger : arrived.getPassengers())
                if (passenger.getUUID().equals(rider.getUUID())) return passenger;
            if (!rider.isRemoved()) return rider;
            return ((ServerLevel) arrived.level()).getEntity(rider.getUUID());
        }
    }

    private static RocketEntity load(ServerLevel level, CompoundTag snapshot, long epoch) {
        if (EntityType.loadEntityRecursive(snapshot.copy(), level, EntitySpawnReason.LOAD, entity -> entity)
                instanceof RocketEntity ship) {
            ship.seamless = ship.seamless.owned(epoch);
            return ship;
        }
        throw new IllegalStateException("The saved rocket could not be loaded");
    }

    public static void settle(MinecraftServer server) {
        if (current == null || current.server != server || current.settling.isEmpty()) return;
        for (UUID id : List.copyOf(current.settling.keySet())) current.settle(id);
    }

    private void settle(UUID id) {
        if (server.getTickCount() < settleAfter.getOrDefault(id, 0)) return;
        Settlement settlement = settling.get(id);
        RocketEntity ship = RocketEntity.loaded(server, id);
        if (ship == null) return;
        ServerLevel level = (ServerLevel) ship.level();
        ChunkPos berth = ship.chunkPosition();
        boolean sameChunk = level == settlement.source && berth.equals(settlement.departure);
        try {
            if (TransferSaves.savedEpoch(level, berth, id) != ship.seamless.epoch()
                    || !sameChunk && TransferSaves.savedEpoch(settlement.source, settlement.departure, id) >= 0)
                throw new IOException("the ship is not saved yet");
            observer.accept(Step.SAVED);
            write(FlightRecord.stable(ship));
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Rocket {} is waiting for its save to finish: {}", id, error.toString());
            settleAfter.put(id, server.getTickCount() + RETRY_TICKS);
            TransferSaves.request(settlement.source, settlement.departure, ship);
            return;
        }
        settling.remove(id);
        settleAfter.remove(id);
        observer.accept(Step.SETTLED);
    }

    public static void started(ServerStartedEvent event) {
        of(event.getServer()).recover();
    }

    void recover() {
        for (FlightRecord record : List.copyOf(records.values()))
            if (record.unsettled() && !settling.containsKey(record.ship()))
                try {
                    restore(record);
                } catch (RuntimeException error) {
                    LOGGER.error("Rocket {} could not be restored. Its record was kept", record.ship(), error);
                }
    }

    Set<UUID> ships() {
        Set<UUID> ships = new HashSet<>(records.keySet());
        ships.addAll(unverifiable.keySet());
        RocketEntity.loaded(server).map(Entity::getUUID).forEach(ships::add);
        return ships;
    }

    @Nullable
    String problem(UUID ship) {
        return unverifiable.get(ship);
    }

    String evidence(UUID ship) {
        if (problem(ship) == null) return "";
        StringBuilder text = new StringBuilder();
        for (CompoundTag data : journal.readable(ship))
            text.append(" One readable record says ")
                    .append(data.getStringOr("state", ""))
                    .append(" epoch=")
                    .append(data.getLongOr("epoch", 0L))
                    .append(" dimension=")
                    .append(data.getStringOr("dimension", ""))
                    .append(" position=")
                    .append(BlockPos.of(data.getLongOr("berth", 0L)).toShortString());
        return text.toString();
    }

    boolean occupiesSlot(FlightRecord record) {
        return record.state() == FlightRecord.State.STABLE
                && !record.vacant()
                && !destroyed.contains(record.ship())
                && record.dimension().equals(GalaxyData.get(server).planets.get(GalaxyData.SPACE_ID).location)
                && FlightSlots.contains(record.berth());
    }

    boolean pending(UUID ship) {
        return settling.containsKey(ship);
    }

    void release(UUID ship) throws IOException {
        write(records.get(ship).vacated());
    }

    void accept(RocketEntity ship) throws IOException {
        UUID id = ship.getUUID();
        FlightRecord known = records.get(id);
        SeamlessFlight before = ship.seamless;
        String problem = unverifiable.get(id);
        if (problem != null) {
            journal.setRecordAside(id, server.overworld().getGameTime());
            generations.remove(id);
        }
        ship.seamless = before.owned(Math.max(before.epoch(), known == null ? 0 : known.epoch()) + 1);
        try {
            write(FlightRecord.of(ship, FlightRecord.State.COMMITTED, snapshot(ship), null));
        } catch (FlightJournal.UnconfirmedException error) {
            LOGGER.warn("The flight record of rocket {} could not be confirmed", id, error);
            records.put(id, FlightRecord.of(ship, FlightRecord.State.COMMITTED, snapshot(ship), null));
        } catch (IOException | RuntimeException error) {
            ship.seamless = before;
            throw error;
        }
        unverifiable.remove(id);
        ship.ownershipProblem = null;
        cancelled(ship, (ServerLevel) ship.level());
        LOGGER.warn(
                "An operator accepted rocket {} in {}",
                id,
                ship.level().dimension().identifier());
    }

    void restore(FlightRecord record) {
        ServerLevel level = level(record.dimension());
        if (level == null) throw new IllegalStateException("Dimension " + record.dimension() + " is missing");
        RocketEntity ship = load(level, record.snapshot(), record.epoch() + 2);
        if (record.deployment() != null) finishDeployment(record.deployment(), ship);
        clearDeployed(ship);
        level.getChunkAt(ship.blockPosition());
        if (!ship.enter(level)) throw new IllegalStateException("The restored rocket was not accepted");
        records.put(
                record.ship(),
                FlightRecord.of(ship, FlightRecord.State.COMMITTED, record.snapshot(), record.deployment()));
        settling.put(record.ship(), new Settlement(level, ship.chunkPosition()));
        for (Entity passenger : ship.getPassengers()) level.addFreshEntityWithPassengers(passenger);
        TransferSaves.request(level, ship.chunkPosition(), ship);
        LOGGER.warn(
                "Restored rocket {} in {} after an interrupted {} transfer",
                record.ship(),
                record.dimension(),
                record.state());
    }

    private void clearDeployed(RocketEntity ship) {
        GalaxyData galaxy = GalaxyData.get(server);
        for (RocketStructure.Cell cell : ship.structure.cells) {
            if (!cell.state().is(OrbitalRegistry.HATCH.get())) continue;
            var payload = OrbitalInventory.hatchPayload(cell, server.registryAccess());
            if (SatelliteLogic.deployed(galaxy, payload) || StationLogic.deployed(galaxy, payload))
                OrbitalInventory.setHatchPayload(cell, server.registryAccess(), ItemStack.EMPTY);
        }
    }

    private void finishDeployment(CompoundTag deployment, RocketEntity ship) {
        Identifier dimension = Identifier.tryParse(deployment.getStringOr("dimension", ""));
        ServerLevel level = dimension == null ? null : level(dimension);
        if (level == null) return;
        BlockPos position = BlockPos.of(deployment.getLongOr("position", 0L));
        RocketStructure cargo = RocketStructure.load(deployment.getCompoundOrEmpty("ship"));
        SatelliteLogic.deployCargo(level, cargo, position);
        StationLogic.deployCargo(level, cargo, position, true);
        GalaxyData galaxy = GalaxyData.get(server);
        for (RocketStructure.Cell cell : cargo.cells) {
            if (!cell.state().is(OrbitalRegistry.HATCH.get())) continue;
            var payload = OrbitalInventory.hatchPayload(cell, server.registryAccess());
            if (payload.isEmpty() || SatelliteLogic.deployed(galaxy, payload) || StationLogic.deployed(galaxy, payload))
                continue;
            for (RocketStructure.Cell hatch : ship.structure.cells)
                if (hatch.position().equals(cell.position())
                        && OrbitalInventory.hatchPayload(hatch, server.registryAccess())
                                .isEmpty()) OrbitalInventory.setHatchPayload(hatch, server.registryAccess(), payload);
        }
    }

    @Nullable
    ServerLevel level(Identifier dimension) {
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (level != null) return level;
        Planet planet = GalaxyData.get(server).byDimension(dimension);
        return planet == null || !planet.landable() ? null : PlanetRuntime.create(server, planet);
    }

    public static void joining(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || event.getEntity() instanceof Player
                || !(event.getEntity().getRootVehicle() instanceof RocketEntity ship)
                || ship.arriving) return;
        FlightOwnership index = of(level.getServer());
        String problem = index.unverifiable.get(ship.getUUID());
        FlightRecord record = index.records.get(ship.getUUID());
        if (problem != null) ship.ownershipProblem = problem;
        else if (record != null && index.stale(ship, record)) {
            if (event.getEntity() == ship && !index.ignore(ship, level)) {
                ship.ownershipProblem = "this old copy could not be set aside";
                return;
            }
            ship.reject();
            event.setCanceled(true);
        } else if (record != null && ship.seamless.epoch() > record.epoch())
            ship.ownershipProblem = "this copy is newer than the last saved flight record";
    }

    private boolean ignore(RocketEntity ship, ServerLevel level) {
        String kept = "";
        if (ship.seamless.epoch() == 0)
            try {
                kept = ". It was kept in "
                        + journal.setAside(ship.getUUID(), server.overworld().getGameTime(), snapshot(ship));
            } catch (IOException error) {
                LOGGER.error("Could not set aside an old copy of rocket {}", ship.getUUID(), error);
                return false;
            }
        LOGGER.warn(
                "Ignored an old copy of rocket {} in {}{}",
                ship.getUUID(),
                level.dimension().identifier(),
                kept);
        return true;
    }

    private boolean stale(RocketEntity ship, FlightRecord record) {
        if (record.state() == FlightRecord.State.RETIRED || destroyed.contains(record.ship())) return true;
        if (record.unsettled()) return !settling.containsKey(record.ship()) || ship.seamless.epoch() != record.epoch();
        return !ship.seamless.suspended() && ship.seamless.epoch() < record.epoch();
    }

    static void destroyed(RocketEntity ship) {
        if (current == null || !current.records.containsKey(ship.getUUID())) return;
        current.destroyed.add(ship.getUUID());
        current.approaches.release(ship.getUUID());
        current.landings.release(ship.getUUID());
        current.settling.remove(ship.getUUID());
    }

    private void findShip(UUID rider) {
        for (FlightRecord record : List.copyOf(records.values())) {
            if (record.state() != FlightRecord.State.STABLE
                    || !record.crew().contains(rider)
                    || destroyed.contains(record.ship())
                    || RocketEntity.loaded(server, record.ship()) != null) continue;
            ServerLevel level = level(record.dimension());
            ChunkPos berth = ChunkPos.containing(record.berth());
            if (level != null
                    && TransferSaves.savedShip(
                            level, berth, ship -> ship.id().equals(record.ship()) && ship.flight() != 0))
                TransferSaves.loadShips(level, berth);
        }
    }

    public static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isPassenger() || !player.isAlive()) return;
        of(player.level().getServer()).findShip(player.getUUID());
        RocketEntity.loaded(player.level().getServer())
                .filter(ship -> ship.flight() != 0
                        && ship.seamless.epoch() > 0
                        && ship.awaitingCrew.contains(player.getUUID())
                        && !ship.gaveUp(player)
                        && ship.getPassengers().size() < ship.structure().seats)
                .findFirst()
                .ifPresent(ship -> {
                    player.teleportTo(
                            (ServerLevel) ship.level(),
                            ship.getX(),
                            ship.getY(),
                            ship.getZ(),
                            Set.of(),
                            player.getYRot(),
                            player.getXRot(),
                            true);
                    if (player.level() == ship.level()) player.startRiding(ship, true, false);
                });
    }

    public static void serverStopped(ServerStoppedEvent event) {
        if (current == null || current.server != event.getServer()) return;
        for (UUID id : current.destroyed)
            try {
                current.write(current.records.get(id).retired());
            } catch (IOException error) {
                LOGGER.error("Could not retire the flight record of rocket {}", id, error);
            }
        current = null;
    }
}
