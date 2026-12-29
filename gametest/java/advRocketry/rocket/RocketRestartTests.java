package advRocketry.rocket;

import advRocketry.ModComponents;
import advRocketry.orbit.AsteroidChipItem;
import advRocketry.orbit.MiningMission;
import advRocketry.orbit.OrbitalInventory;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.Satellite;
import advRocketry.orbit.SatelliteProperties;
import advRocketry.orbit.SatelliteType;
import advRocketry.orbit.Station;
import advRocketry.orbit.StationLink;
import advRocketry.processing.ProcessingFluids;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.EntityTags;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestPlayers;
import advRocketry.util.TagIo;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;

@GameTestHolder("adv_rocketry")
public final class RocketRestartTests {
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void crewedLunarAscentSurvivesReconnect(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        Planet luna = galaxy.planets.values().stream()
                .filter(planet -> GalaxyData.LUNA.equals(planet.location))
                .findFirst()
                .orElseThrow();
        var moon = PlanetRuntime.create(server, luna);
        BlockPos pad = new BlockPos(9000, 120, 9000);
        moon.getChunkAt(pad);
        moon.setBlock(pad.below(), Blocks.STONE.defaultBlockState(), 2);
        RocketStructure structure = new RocketStructure();
        structure.seats = 1;
        structure.height = 2;
        structure.thrust = 1000;
        structure.destination = GalaxyData.EARTH_ID;
        structure.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO,
                RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(),
                new CompoundTag()));
        structure.cells.add(new RocketStructure.Cell(
                new BlockPos(0, 1, 0), RocketRegistry.PARTS.get("seat").get().defaultBlockState(), new CompoundTag()));
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(moon, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, pad);
        moon.addFreshEntity(rocket);
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "restart-test"), false);
        var pilot = new ServerPlayer(server, moon, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, pilot, cookie);
        pilot.setGameMode(GameType.CREATIVE);
        if (pilot.level() != moon)
            pilot.teleportTo(moon, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
        helper.assertTrue(pilot.startRiding(rocket), "Pilot could not board");
        helper.assertTrue(rocket.launch(pilot), "Lunar launch rejected");
        for (int i = 0; i < 20; i++) rocket.tick();
        UUID rocketId = rocket.getUUID();
        System.out.println("RESTART_TEST before flight=" + rocket.flight() + " y=" + rocket.getY()
                + " level=" + rocket.level().dimension().identifier()
                + " playerLevel=" + pilot.level().dimension().identifier());
        server.getPlayerList().saveAll();
        server.getPlayerList().remove(pilot);
        channel.finishAndReleaseAll();
        System.out.println("RESTART_TEST removed=" + rocket.isRemoved() + " reason=" + rocket.getRemovalReason());
        connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        var returning = TestPlayers.reconnect(server, connection, cookie);
        var vehicle = returning.getVehicle();
        System.out.println("RESTART_TEST after vehicle=" + vehicle + " playerLevel="
                + returning.level().dimension().identifier() + " rocketInLevel="
                + (moon.getEntity(rocketId) != null));
        helper.assertTrue(
                vehicle instanceof RocketEntity restored && restored.getUUID().equals(rocketId),
                "Reconnect lost the rocket");
        server.getPlayerList().remove(returning);
        channel.finishAndReleaseAll();
        helper.succeed();
    }

    private static RocketEntity lunarRocket(GameTestHelper helper, BlockPos pad) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        Planet luna = galaxy.planets.values().stream()
                .filter(planet -> GalaxyData.LUNA.equals(planet.location))
                .findFirst()
                .orElseThrow();
        var moon = PlanetRuntime.create(server, luna);
        moon.getChunkAt(pad);
        moon.setBlock(pad.below(), Blocks.STONE.defaultBlockState(), 2);
        RocketStructure structure = new RocketStructure();
        structure.seats = 1;
        structure.height = 2;
        structure.thrust = 1000;
        structure.destination = GalaxyData.EARTH_ID;
        structure.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO,
                RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(),
                new CompoundTag()));
        structure.cells.add(new RocketStructure.Cell(
                new BlockPos(0, 1, 0), RocketRegistry.PARTS.get("seat").get().defaultBlockState(), new CompoundTag()));
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(moon, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, pad);
        moon.addFreshEntity(rocket);
        return rocket;
    }

    private static ServerPlayer join(GameTestHelper helper, CommonListenerCookie cookie) {
        var server = helper.getLevel().getServer();
        var player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.CREATIVE);
        return player;
    }

    private static ServerPlayer rejoin(GameTestHelper helper, CommonListenerCookie cookie) {
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        ServerPlayer player = TestPlayers.reconnect(helper.getLevel().getServer(), connection, cookie);
        player.setGameMode(GameType.CREATIVE);
        return player;
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void crashedCrewedRocketWaitsForAndReboardsItsPilot(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, new BlockPos(9100, 120, 9100));
        var moon = (ServerLevel) rocket.level();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "crash-test"), false);
        ServerPlayer pilot = join(helper, cookie);
        pilot.teleportTo(moon, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
        helper.assertTrue(pilot.startRiding(rocket), "Pilot could not board");
        helper.assertTrue(rocket.launch(pilot), "Lunar launch rejected");
        for (int i = 0; i < 10; i++) rocket.tick();
        helper.assertTrue(rocket.shouldBeSaved(), "Piloted rocket is still excluded from chunk saves");
        CompoundTag chunkCopy = new CompoundTag();
        helper.assertTrue(
                EntityTags.saveInto(rocket, chunkCopy, rocket.level().registryAccess()),
                "Piloted rocket refused to serialize");
        server.getPlayerList().saveAll();
        server.getPlayerList().remove(pilot);
        helper.assertTrue(rocket.isRemoved(), "Logout left the rocket loaded");
        RocketEntity restored = (RocketEntity) EntityTags.loadEntity(chunkCopy, moon);
        helper.assertTrue(restored != null && moon.addFreshEntity(restored), "Chunk copy failed to load");
        double heldY = restored.getY();
        for (int i = 0; i < 20; i++) restored.tick();
        helper.assertTrue(
                restored.getY() == heldY && restored.flight() == 1 && !restored.isRemoved(),
                "Crewless reloaded rocket kept flying; y " + heldY + " -> " + restored.getY());
        var returningConnection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(returningConnection);
        TestPlayers.mockConnection(returningConnection);
        ServerPlayer returning = TestPlayers.reconnect(server, returningConnection, cookie);
        returning.setGameMode(GameType.CREATIVE);
        helper.assertTrue(
                !(returning.getVehicle() instanceof RocketEntity other) || other == restored,
                "Login created a second rocket");
        restored.tick();
        helper.assertTrue(
                returning.getVehicle() == restored && returning.level() == moon,
                "Returning pilot was not put back in the held rocket");
        restored.tick();
        helper.assertTrue(restored.getY() > heldY, "Rocket did not resume its ascent with the pilot");
        server.getPlayerList().remove(returning);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void rolledBackCrewElsewhereLandsTheRocket(GameTestHelper helper) {
        RocketEntity rocket = lunarRocket(helper, new BlockPos(9200, 120, 9200));
        var moon = (ServerLevel) rocket.level();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "rollback-test"), false);
        CompoundTag tag = EntityTags.saveWithoutId(rocket, rocket.level().registryAccess());
        tag.putInt("flight", 1);
        ListTag crew = new ListTag();
        crew.add(new IntArrayTag(UUIDUtil.uuidToIntArray(cookie.gameProfile().id())));
        tag.put("crew", crew);
        EntityTags.load(rocket, rocket.level().registryAccess(), tag);
        rocket.tick();
        helper.assertTrue(rocket.flight() == 1, "Rocket did not hold while its crew was offline");
        ServerPlayer member = join(helper, cookie);
        helper.assertTrue(member.level() != moon, "Test player unexpectedly joined on the Moon");
        rocket.tick();
        helper.assertTrue(
                rocket.flight() == 2 && rocket.getPassengers().isEmpty(),
                "Rocket with crew in another level did not land");
        helper.getLevel().getServer().getPlayerList().remove(member);
        rocket.discard();
        helper.succeed();
    }

    private static void addSecondSeat(RocketEntity rocket) {
        rocket.structure.seats = 2;
        rocket.structure.height = 3;
        rocket.structure.cells.add(new RocketStructure.Cell(
                new BlockPos(0, 2, 0), RocketRegistry.PARTS.get("seat").get().defaultBlockState(), new CompoundTag()));
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void everyRiderIsSeatedAfterReconnectInAnyOrder(GameTestHelper helper) {
        var players = helper.getLevel().getServer().getPlayerList();
        for (boolean pilotFirst : new boolean[] {true, false}) {
            RocketEntity rocket = lunarRocket(helper, new BlockPos(pilotFirst ? 9400 : 9500, 120, 9100));
            addSecondSeat(rocket);
            var moon = (ServerLevel) rocket.level();
            List<CommonListenerCookie> crew = List.of(
                    CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "crew-pilot"), false),
                    CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "crew-second"), false));
            List<ServerPlayer> riders = new ArrayList<>();
            for (var cookie : crew) {
                ServerPlayer rider = join(helper, cookie);
                rider.teleportTo(moon, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
                helper.assertTrue(rider.startRiding(rocket), "Rider could not board");
                riders.add(rider);
            }
            helper.assertTrue(rocket.launch(riders.getFirst()), "Lunar launch rejected");
            for (int i = 0; i < 10; i++) rocket.tick();
            for (ServerPlayer rider : riders) players.remove(rider);
            helper.assertTrue(rocket.isRemoved(), "Logout left the rocket loaded");
            ServerPlayer last = rejoin(helper, crew.get(1));
            RocketEntity restored = last.getVehicle() instanceof RocketEntity vehicle ? vehicle : null;
            helper.assertTrue(
                    restored != null && restored.getUUID().equals(rocket.getUUID()), "Last rider lost the rocket");
            if (!pilotFirst) for (int i = 0; i < 5; i++) restored.tick();
            ServerPlayer first = rejoin(helper, crew.get(0));
            restored.tick();
            helper.assertTrue(
                    restored.getPassengers().size() == 2
                            && first.getVehicle() == restored
                            && last.getVehicle() == restored,
                    "Rider was not seated again: " + restored.getPassengers());
            players.remove(first);
            double height = restored.getY();
            restored.tick();
            helper.assertTrue(restored.getY() > height, "Rocket stopped while one rider was offline");
            first = rejoin(helper, crew.get(0));
            restored.tick();
            helper.assertTrue(first.getVehicle() == restored, "Rider was not seated after a single reconnect");
            players.remove(first);
            players.remove(last);
            restored.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void uncrewedArrivalIsOnDiskBeforeItsDeparture(GameTestHelper helper) throws IOException {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, new BlockPos(9600, 120, 9100));
        rocket.structure.seats = 0;
        helper.assertTrue(rocket.launchFromMonitor(), "Uncrewed launch rejected");
        rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
        rocket.tick();
        RocketEntity arrived = RocketEntity.loaded(server, rocket.getUUID());
        helper.assertTrue(arrived != null && arrived.level() == server.overworld(), "Rocket did not reach Earth");
        TransferSaves.flush(server);
        helper.assertTrue(
                !arrived.isRemoved() && RocketEntity.loaded(server, rocket.getUUID()) == arrived,
                "Saving the arrival unloaded the rocket");
        helper.assertTrue(onDisk(server.overworld(), arrived), "Arrived rocket is not on disk");
        arrived.discard();
        helper.succeed();
    }

    private static boolean onDisk(ServerLevel level, RocketEntity rocket) throws IOException {
        ChunkPos chunk = rocket.chunkPosition();
        Path folder = level.getServer()
                .storageSource
                .getDimensionPath(level.dimension())
                .resolve("entities");
        Path region = folder.resolve("r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca");
        if (!Files.exists(region)) return false;
        try (RegionFile file = new RegionFile(
                        new RegionStorageInfo("transfer-test", level.dimension(), "entities"), region, folder, false);
                var input = file.getChunkDataInputStream(chunk)) {
            return input != null
                    && NbtIo.read(input).getListOrEmpty("Entities").stream()
                            .anyMatch(entity ->
                                    TagIo.uuid((CompoundTag) entity, "UUID").equals(rocket.getUUID()));
        }
    }

    private static CompoundTag shipOnDisk(ServerLevel level, RocketEntity rocket) throws IOException {
        ChunkPos chunk = rocket.chunkPosition();
        Path folder = level.getServer()
                .storageSource
                .getDimensionPath(level.dimension())
                .resolve("entities");
        Path region = folder.resolve("r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca");
        if (!Files.exists(region)) return null;
        try (RegionFile file = new RegionFile(
                        new RegionStorageInfo("transfer-test", level.dimension(), "entities"), region, folder, false);
                var input = file.getChunkDataInputStream(chunk)) {
            if (input == null) return null;
            for (var entry : NbtIo.read(input).getListOrEmpty("Entities"))
                if (entry instanceof CompoundTag entity
                        && TagIo.uuid(entity, "UUID").equals(rocket.getUUID()))
                    return entity.getCompoundOrEmpty("ship");
            return null;
        }
    }

    private static boolean missionOnDisk(ServerLevel level, UUID rocket) throws IOException {
        Path file = level.getServer()
                .storageSource
                .getDimensionPath(Level.OVERWORLD)
                .resolve("data")
                .resolve("adv_rocketry")
                .resolve("galaxy.dat");
        CompoundTag data =
                NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data");
        return GalaxyData.load(data, level.registryAccess()).miningMissions.values().stream()
                .anyMatch(mission -> rocket.equals(mission.sourceRocket()));
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void missionShipIsAlwaysOnDiskOnce(GameTestHelper helper) throws IOException {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, new BlockPos(9700, 120, 9100));
        var moon = (ServerLevel) rocket.level();
        rocket.structure.seats = 0;
        rocket.structure.drillingPower = .01f;
        ItemStack chip = new ItemStack(OrbitalRegistry.ASTEROID_CHIP.get());
        AsteroidChipItem.program(chip, "adv_rocketry:small", 12345);
        helper.assertTrue(rocket.setGuidanceChip(chip), "Rocket rejected the asteroid chip");
        helper.assertTrue(rocket.launchFromMonitor(), "Mining launch rejected");
        CompoundTag stale = new CompoundTag();
        EntityTags.saveInto(rocket, stale, moon.registryAccess());
        rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
        rocket.tick();
        helper.assertTrue(
                rocket.isRemoved() && MiningMission.active(moon, rocket.getUUID()), "Mining mission did not start");
        TransferSaves.flush(server);
        helper.assertTrue(missionOnDisk(moon, rocket.getUUID()), "Departed ship has no mission on disk");
        helper.assertTrue(!onDisk(moon, rocket), "Departed ship is still in its launch chunk on disk");
        RocketEntity copy = (RocketEntity) EntityTags.loadEntity(stale, moon);
        moon.addFreshEntity(copy);
        copy.tick();
        helper.assertTrue(copy.isRemoved(), "Old copy of a ship on a mission survived");
        GalaxyData galaxy = GalaxyData.get(server);
        var entry = galaxy.miningMissions.entrySet().stream()
                .filter(e -> rocket.getUUID().equals(e.getValue().sourceRocket()))
                .findFirst()
                .orElseThrow();
        moon.getChunkAt(rocket.blockPosition());
        helper.assertTrue(MiningMission.finish(moon, entry.getValue()), "Mining mission did not return");
        galaxy.miningMissions.remove(entry.getKey());
        galaxy.setDirty();
        RocketEntity returned = RocketEntity.returning(server, rocket.getUUID());
        TransferSaves.flush(server);
        helper.assertTrue(!missionOnDisk(moon, rocket.getUUID()), "Finished mission is still on disk");
        helper.assertTrue(!returned.isRemoved() && onDisk(moon, returned), "Returned ship is not on disk");
        CompoundTag second = new CompoundTag();
        EntityTags.saveInto(returned, second, moon.registryAccess());
        TagIo.putUuid(second, "UUID", UUID.randomUUID());
        RocketEntity repeat = (RocketEntity) EntityTags.loadEntity(second, moon);
        moon.addFreshEntity(repeat);
        repeat.tick();
        helper.assertTrue(
                repeat.isRemoved() && !returned.isRemoved(), "The same mission returned two ships after a crash");
        returned.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void blockedArrivalTurnsTheRocketBackWithItsCrew(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (boolean blockRider : new boolean[] {true, false}) {
            RocketEntity rocket = lunarRocket(helper, new BlockPos(blockRider ? 9800 : 9900, 120, 9100));
            addSecondSeat(rocket);
            var moon = (ServerLevel) rocket.level();
            List<ServerPlayer> riders = new ArrayList<>();
            for (String name : List.of("blocked-pilot", "blocked-second")) {
                ServerPlayer rider = join(
                        helper, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false));
                rider.teleportTo(moon, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
                helper.assertTrue(rider.startRiding(rocket), "Rider could not board");
                riders.add(rider);
            }
            helper.assertTrue(rocket.launch(riders.getFirst()), "Lunar launch rejected");
            Consumer<EntityTravelToDimensionEvent> travel = event -> {
                if (blockRider && event.getEntity() == riders.get(1)) event.setCanceled(true);
            };
            Consumer<EntityJoinLevelEvent> join = event -> {
                if (!blockRider
                        && event.getLevel() == server.overworld()
                        && event.getEntity().getUUID().equals(rocket.getUUID())) event.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(EntityTravelToDimensionEvent.class, travel);
            NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, join);
            try {
                rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
                rocket.tick();
            } finally {
                NeoForge.EVENT_BUS.unregister(travel);
                NeoForge.EVENT_BUS.unregister(join);
            }
            helper.assertTrue(
                    !rocket.isRemoved() && rocket.level() == moon && rocket.flight() == 2,
                    "Blocked rocket did not turn back");
            helper.assertTrue(rocket.getPassengers().equals(riders), "Blocked rocket lost a rider");
            helper.assertTrue(rocket.structure.destination == GalaxyData.EARTH_ID, "Blocked rocket lost its route");
            for (ServerPlayer rider : riders) server.getPlayerList().remove(rider);
            rocket.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void duplicateRocketUuidIsDiscarded(GameTestHelper helper) {
        RocketEntity rocket = lunarRocket(helper, new BlockPos(9300, 120, 9300));
        CompoundTag tag = new CompoundTag();
        EntityTags.saveInto(rocket, tag, rocket.level().registryAccess());
        RocketEntity copy = (RocketEntity) EntityTags.loadEntity(tag, helper.getLevel());
        helper.getLevel().addFreshEntity(copy);
        copy.tick();
        helper.assertTrue(copy.isRemoved(), "Duplicate rocket UUID in another level survived");
        helper.assertTrue(
                !rocket.isRemoved() && RocketEntity.loaded(helper.getLevel().getServer(), rocket.getUUID()) == rocket,
                "Original rocket was displaced by its duplicate");
        rocket.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void riderWhoLeftBeforeTheDimensionChangeRejoinsTheRocket(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var players = server.getPlayerList();
        for (boolean parked : new boolean[] {false, true}) {
            RocketEntity rocket = lunarRocket(helper, new BlockPos(parked ? 10100 : 10000, 120, 9100));
            addSecondSeat(rocket);
            var moon = (ServerLevel) rocket.level();
            var pilotCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "stay"), false);
            var otherCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "leave"), false);
            ServerPlayer pilot = join(helper, pilotCookie);
            ServerPlayer other = join(helper, otherCookie);
            for (ServerPlayer rider : List.of(pilot, other)) {
                rider.teleportTo(moon, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
                helper.assertTrue(rider.startRiding(rocket), "Rider could not board");
            }
            helper.assertTrue(rocket.launch(pilot), "Lunar launch rejected");
            rocket.tick();
            players.remove(other);
            rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
            rocket.tick();
            helper.assertTrue(
                    pilot.getVehicle() instanceof RocketEntity vehicle && vehicle.level() == server.overworld(),
                    "Rocket did not reach Earth");
            RocketEntity arrived = (RocketEntity) pilot.getVehicle();
            CompoundTag saved = EntityTags.saveWithoutId(arrived, arrived.registryAccess());
            arrived.load(TagIo.input(arrived.registryAccess(), saved));
            if (parked) arrived.sync(RocketEntity.FLIGHT, 0);
            other = reconnect(server, otherCookie);
            helper.assertTrue(other.level() == moon, "The second rider did not come back where they left");
            arrived.tick();
            helper.assertTrue(
                    other.getVehicle() == arrived && other.level() == server.overworld(),
                    "The rider who left before the rocket changed dimension was not put back in it");
            players.remove(other);
            players.remove(pilot);
            arrived.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void assembledRocketAndItsMissingBlocksAreOnDiskTogether(GameTestHelper helper) throws IOException {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 3, 2));
        level.setBlock(origin, Blocks.EMERALD_BLOCK.defaultBlockState(), 2);
        var map = level.getChunkSource().chunkMap;
        map.save(level.getChunkAt(origin));
        map.synchronize(true).join();
        helper.assertTrue(blocksOnDisk(level, origin).contains("emerald_block"), "The built block was not on disk");
        BlockPos aside = origin.offset(32, -1, 0);
        level.setBlock(aside, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
        var builder = new RocketBlockEntity(
                aside, RocketRegistry.PARTS.get("rocket_builder").get().defaultBlockState());
        builder.setLevel(level);
        RocketStructure structure = new RocketStructure();
        structure.width = structure.depth = structure.height = 1;
        structure.cells.add(
                new RocketStructure.Cell(BlockPos.ZERO, Blocks.EMERALD_BLOCK.defaultBlockState(), new CompoundTag()));
        RocketEntity rocket = RocketAssembly.commit(
                builder,
                level,
                structure,
                origin,
                created -> created.initialize(structure, origin),
                net.minecraft.network.chat.Component.literal("Rocket"));
        var galaxy = GalaxyData.get(level.getServer());
        long packed = galaxy.newStation(new Station());
        TransferSaves.flush(level.getServer());
        boolean recorded = galaxyOnDisk(level).stations.containsKey(packed);
        galaxy.stations.remove(packed);
        galaxy.setDirty();
        boolean ship = onDisk(level, rocket);
        boolean blocks = blocksOnDisk(level, origin).contains("emerald_block");
        boolean beside = blocksOnDisk(level, aside).contains("gold_block");
        level.setBlock(aside, Blocks.AIR.defaultBlockState(), 2);
        rocket.discard();
        helper.assertTrue(beside, "The rocket builder's own chunk was not on disk");
        helper.assertTrue(recorded, "A station packed before the assembly was not on disk with the rocket");
        helper.assertTrue(ship, "A newly assembled rocket was not on disk");
        helper.assertTrue(!blocks, "The blocks of an assembled rocket were still on disk");
        helper.succeed();
    }

    private static String blocksOnDisk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource()
                .chunkMap
                .read(ChunkPos.containing(pos))
                .join()
                .orElseThrow()
                .toString();
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "failed_mission_save")
    public static void missionStaysOnDiskUntilItsShipIsSaved(GameTestHelper helper)
            throws IOException, ReflectiveOperationException {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, new BlockPos(10200, 120, 9100));
        var moon = (ServerLevel) rocket.level();
        rocket.structure.seats = 0;
        rocket.structure.drillingPower = .01f;
        ItemStack chip = new ItemStack(OrbitalRegistry.ASTEROID_CHIP.get());
        AsteroidChipItem.program(chip, "adv_rocketry:small", 12345);
        helper.assertTrue(rocket.setGuidanceChip(chip), "Rocket rejected the asteroid chip");
        helper.assertTrue(rocket.launchFromMonitor(), "Mining launch rejected");
        rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
        rocket.tick();
        TransferSaves.flush(server);
        helper.assertTrue(missionOnDisk(moon, rocket.getUUID()), "Departed ship has no mission on disk");
        GalaxyData galaxy = GalaxyData.get(server);
        var entry = galaxy.miningMissions.entrySet().stream()
                .filter(e -> rocket.getUUID().equals(e.getValue().sourceRocket()))
                .findFirst()
                .orElseThrow();
        entry.getValue().duration = 0;
        moon.getChunkAt(rocket.blockPosition());
        helper.assertTrue(MiningMission.finish(moon, entry.getValue()), "Mining mission did not return");
        RocketEntity returned = RocketEntity.returning(server, rocket.getUUID());
        var field = net.minecraft.world.level.entity.PersistentEntitySectionManager.class.getDeclaredField(
                "chunkLoadStatuses");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var statuses = (it.unimi.dsi.fastutil.longs.Long2ObjectMap<Object>) field.get(moon.entityManager);
        long chunk = returned.chunkPosition().pack();
        Object loaded = statuses.get(chunk);
        Object pending = java.util.Arrays.stream(loaded.getClass().getEnumConstants())
                .filter(status -> status.toString().equals("PENDING"))
                .findFirst()
                .orElseThrow();
        statuses.put(chunk, pending);
        boolean kept;
        try {
            TransferSaves.flush(server);
            MiningMission.tick(server);
            kept = missionOnDisk(moon, rocket.getUUID()) && galaxy.miningMissions.containsKey(entry.getKey());
        } finally {
            statuses.put(chunk, loaded);
        }
        helper.assertTrue(kept, "A mission was removed from disk although its ship could not be saved");
        helper.succeedWhen(() -> {
            try {
                helper.assertTrue(
                        !missionOnDisk(moon, rocket.getUUID())
                                && !galaxy.miningMissions.containsKey(entry.getKey())
                                && onDisk(moon, returned),
                        "The returned ship was not saved after the failure passed");
            } catch (IOException error) {
                throw new java.io.UncheckedIOException(error);
            }
            returned.discard();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "repeated_mission_return")
    public static void missionDoesNotReturnTwiceWhileItsSaveFails(GameTestHelper helper)
            throws IOException, ReflectiveOperationException {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, new BlockPos(10220, 120, 9700));
        var moon = (ServerLevel) rocket.level();
        rocket.structure.seats = 0;
        rocket.structure.drillingPower = .01f;
        ItemStack chip = new ItemStack(OrbitalRegistry.ASTEROID_CHIP.get());
        AsteroidChipItem.program(chip, "adv_rocketry:small", 12345);
        helper.assertTrue(rocket.setGuidanceChip(chip), "Rocket rejected the asteroid chip");
        helper.assertTrue(rocket.launchFromMonitor(), "Mining launch rejected");
        rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
        rocket.tick();
        TransferSaves.flush(server);
        helper.assertTrue(missionOnDisk(moon, rocket.getUUID()), "Departed ship has no mission on disk");
        GalaxyData galaxy = GalaxyData.get(server);
        var entry = galaxy.miningMissions.entrySet().stream()
                .filter(e -> rocket.getUUID().equals(e.getValue().sourceRocket()))
                .findFirst()
                .orElseThrow();
        entry.getValue().duration = 0;
        moon.getChunkAt(rocket.blockPosition());
        helper.assertTrue(MiningMission.finish(moon, entry.getValue()), "Mining mission did not return");
        RocketEntity returned = RocketEntity.returning(server, rocket.getUUID());
        var field = net.minecraft.world.level.entity.PersistentEntitySectionManager.class.getDeclaredField(
                "chunkLoadStatuses");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var statuses = (it.unimi.dsi.fastutil.longs.Long2ObjectMap<Object>) field.get(moon.entityManager);
        RocketEntity blocker = lunarRocket(helper, new BlockPos(10240, 120, 9400));
        loadEntities(moon, blocker.chunkPosition());
        TransferSaves.missionReturned(blocker);
        long chunk = blocker.chunkPosition().pack();
        Object loaded = statuses.get(chunk);
        Object pending = java.util.Arrays.stream(loaded.getClass().getEnumConstants())
                .filter(status -> status.toString().equals("PENDING"))
                .findFirst()
                .orElseThrow();
        statuses.put(chunk, pending);
        TransferSaves.flush(server);
        returned.sync(RocketEntity.FLIGHT, 0);
        returned.disassemble(null);
        CompoundTag saved = EntityTags.saveWithoutId(returned, moon.registryAccess());
        RocketEntity reloaded = RocketRegistry.ROCKET.get().create(moon, EntitySpawnReason.COMMAND);
        EntityTags.load(reloaded, moon.registryAccess(), saved);
        reloaded.disassemble(null);
        boolean refused = !returned.isRemoved() && !reloaded.isRemoved();
        returned.discard();
        helper.runAfterDelay(80, () -> {
            RocketEntity second = RocketEntity.returning(server, rocket.getUUID());
            boolean repeated = second != null, kept;
            if (repeated) second.discard();
            try {
                kept = missionOnDisk(moon, rocket.getUUID()) && galaxy.miningMissions.containsKey(entry.getKey());
            } catch (IOException error) {
                throw new java.io.UncheckedIOException(error);
            } finally {
                statuses.put(chunk, loaded);
            }
            helper.assertTrue(refused, "A rocket whose save keeps failing was taken apart");
            helper.assertTrue(!repeated, "A mission returned a second ship while its first one was not saved");
            helper.assertTrue(kept, "A mission was removed from disk although its ship could not be saved");
            helper.succeedWhen(() -> {
                try {
                    helper.assertTrue(
                            !missionOnDisk(moon, rocket.getUUID())
                                    && !galaxy.miningMissions.containsKey(entry.getKey()),
                            "The mission did not end after the failure passed");
                } catch (IOException error) {
                    throw new java.io.UncheckedIOException(error);
                }
                blocker.discard();
            });
        });
    }

    private static RocketEntity crewLeftOnTheWay(
            GameTestHelper helper, BlockPos pad, CommonListenerCookie otherCookie, List<ServerPlayer> online) {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, pad);
        addSecondSeat(rocket);
        var moon = (ServerLevel) rocket.level();
        ServerPlayer pilot =
                join(helper, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "stay"), false));
        ServerPlayer other = join(helper, otherCookie);
        for (ServerPlayer rider : List.of(pilot, other)) {
            rider.teleportTo(moon, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
            helper.assertTrue(rider.startRiding(rocket), "Rider could not board");
        }
        helper.assertTrue(rocket.launch(pilot), "Lunar launch rejected");
        rocket.setPos(rocket.getX(), 280, rocket.getZ());
        rocket.tick();
        rocket.positionRider(other);
        server.getPlayerList().remove(other);
        rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
        rocket.tick();
        online.add(pilot);
        return (RocketEntity) pilot.getVehicle();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void riderWhoCannotRejoinIsSetDownOnTheGround(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (boolean unloaded : new boolean[] {false, true}) {
            var otherCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "left"), false);
            List<ServerPlayer> online = new ArrayList<>();
            BlockPos pad = new BlockPos(unloaded ? 10400 : 10300, 120, 9100);
            RocketEntity arrived = crewLeftOnTheWay(helper, pad, otherCookie, online);
            helper.assertTrue(arrived != null, "Rocket did not reach Earth");
            if (unloaded) arrived.discard();
            else arrived.structure.seats = 1;
            ServerPlayer other = reconnect(server, otherCookie);
            online.add(other);
            helper.assertTrue(other.getY() > 200, "The rider came back at height " + other.getY());
            var moon = other.level();
            BlockPos lava = BlockPos.containing(other.getX(), 120, other.getZ());
            var ground = (ServerLevel) moon;
            if (unloaded)
                for (BlockPos pos : BlockPos.betweenClosed(lava.offset(-2, 0, -2), lava.offset(2, 0, 2)))
                    ground.setBlock(pos, Blocks.LAVA.defaultBlockState(), 2);
            if (!unloaded) arrived.tick();
            RocketEntity.tickUnscheduled(server);
            double height = other.getY();
            boolean riding = other.isPassenger(), moved = other.level() != moon;
            online.forEach(server.getPlayerList()::remove);
            arrived.discard();
            boolean solid = ground.getBlockState(BlockPos.containing(other.getX(), height - 1, other.getZ()))
                    .is(RocketRegistry.LANDING_FLOAT.get());
            if (unloaded)
                for (BlockPos pos : BlockPos.betweenClosed(lava.offset(-4, 0, -4), lava.offset(4, 0, 4)))
                    ground.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            helper.assertTrue(!unloaded || solid, "The rider was set down on lava");
            helper.assertTrue(!riding && !moved, "The rider was taken to a rocket without a seat for them");
            helper.assertTrue(height <= 121, "The rider was left in the air at height " + height);
        }
        helper.succeed();
    }

    private static GalaxyData galaxyOnDisk(ServerLevel level) throws IOException {
        Path file = level.getServer()
                .storageSource
                .getDimensionPath(Level.OVERWORLD)
                .resolve("data/adv_rocketry/galaxy.dat");
        return GalaxyData.load(
                NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data"),
                level.registryAccess());
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void rocketThatTurnsBackIsOnDiskWithoutItsDeployedCargo(GameTestHelper helper) throws IOException {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        RocketEntity rocket = lunarRocket(helper, new BlockPos(10500, 120, 9100));
        var moon = (ServerLevel) rocket.level();
        var record = new Satellite(SatelliteType.OPTICAL, 0, 0, 0);
        long satellite = galaxy.newSatellite(record);
        ItemStack satelliteItem = new ItemStack(OrbitalRegistry.SATELLITE.get());
        satelliteItem.set(ModComponents.SATELLITE, SatelliteProperties.of(record));
        var module = new RocketStructure();
        module.width = module.depth = module.height = 1;
        module.cells.add(
                new RocketStructure.Cell(BlockPos.ZERO, Blocks.IRON_BLOCK.defaultBlockState(), new CompoundTag()));
        var stored = new Station();
        stored.structure = module.save(true);
        long station = galaxy.newStation(stored);
        ItemStack stationItem = new ItemStack(OrbitalRegistry.STATION.get());
        stationItem.set(ModComponents.STATION_LINK, new StationLink(station));
        for (ItemStack payload : List.of(satelliteItem, stationItem)) {
            var hatch = new RocketStructure.Cell(
                    new BlockPos(0, rocket.structure.cells.size(), 0),
                    OrbitalRegistry.HATCH.get().defaultBlockState(),
                    new CompoundTag());
            OrbitalInventory.setHatchPayload(hatch, moon.registryAccess(), payload);
            rocket.structure.cells.add(hatch);
        }
        rocket.structure.destination = GalaxyData.SPACE_ID;
        rocket.structure.stationId = Long.MAX_VALUE;
        rocket.sync(RocketEntity.FLIGHT, 1);
        rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
        rocket.tick();
        TransferSaves.flush(server);
        boolean turnedBack = !rocket.isRemoved() && rocket.flight() == 2;
        var saved = galaxyOnDisk(moon);
        CompoundTag ship = shipOnDisk(moon, rocket);
        rocket.discard();
        galaxy.stations.remove(station);
        galaxy.satellites.remove(satellite);
        galaxy.setDirty();
        helper.assertTrue(turnedBack, "The rocket did not turn back");
        helper.assertTrue(
                saved.stations.get(station).deployed && saved.satellites.get(satellite).deployed,
                "Deployed cargo was not recorded on disk");
        helper.assertTrue(ship != null, "The rocket that turned back is not on disk");
        for (var cell : RocketStructure.load(ship).cells)
            if (cell.state().is(OrbitalRegistry.HATCH.get()))
                helper.assertTrue(
                        OrbitalInventory.hatchPayload(cell, moon.registryAccess())
                                .isEmpty(),
                        "The rocket on disk still holds the cargo it deployed");
        helper.succeed();
    }

    private static ServerPlayer reconnect(MinecraftServer server, CommonListenerCookie cookie) {
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        return TestPlayers.reconnect(server, connection, cookie);
    }

    private static String chunkOnDisk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource()
                .chunkMap
                .read(ChunkPos.containing(pos))
                .join()
                .map(CompoundTag::toString)
                .orElse("");
    }

    private static void loadEntities(ServerLevel level, ChunkPos chunk) {
        var entities = level.entityManager;
        entities.storeChunkSections(chunk.pack(), entity -> {});
        for (int attempt = 0; attempt < 100 && !entities.areEntitiesLoaded(chunk.pack()); attempt++) {
            entities.permanentStorage.flush(false);
            entities.processPendingLoads();
        }
        if (!entities.areEntitiesLoaded(chunk.pack())) throw new IllegalStateException("Entities were not loaded");
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "failed_transfer_save")
    public static void transferIsSavedAgainWhenItsArrivalCouldNotBeSaved(GameTestHelper helper)
            throws IOException, ReflectiveOperationException {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, new BlockPos(10600, 120, 9100));
        var moon = (ServerLevel) rocket.level();
        loadEntities(moon, rocket.chunkPosition());
        moon.entityManager.storeChunkSections(rocket.chunkPosition().pack(), entity -> {});
        moon.entityManager.permanentStorage.flush(true);
        helper.assertTrue(onDisk(moon, rocket), "The rocket was not saved before its launch");
        rocket.structure.seats = 0;
        helper.assertTrue(rocket.launchFromMonitor(), "Uncrewed launch rejected");
        rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
        rocket.tick();
        RocketEntity arrived = RocketEntity.loaded(server, rocket.getUUID());
        helper.assertTrue(arrived != null && arrived.level() == server.overworld(), "Rocket did not reach Earth");
        var field = net.minecraft.world.level.entity.PersistentEntitySectionManager.class.getDeclaredField(
                "chunkLoadStatuses");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var statuses = (it.unimi.dsi.fastutil.longs.Long2ObjectMap<Object>) field.get(server.overworld().entityManager);
        long chunk = arrived.chunkPosition().pack();
        loadEntities(server.overworld(), arrived.chunkPosition());
        Object loaded = statuses.get(chunk);
        Object pending = java.util.Arrays.stream(loaded.getClass().getEnumConstants())
                .filter(status -> status.toString().equals("PENDING"))
                .findFirst()
                .orElseThrow();
        RocketEntity neighbour = lunarRocket(helper, new BlockPos(10600, 120, 9100));
        TransferSaves.missionReturned(neighbour);
        BlockPos site = new BlockPos(10680, 120, 9100);
        moon.setBlock(site, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
        TransferSaves.assembled(moon, rocket, List.of(site));
        statuses.put(chunk, pending);
        boolean source;
        try {
            TransferSaves.flush(server);
            source = onDisk(moon, rocket);
        } finally {
            statuses.put(chunk, loaded);
        }
        helper.assertTrue(source, "A rocket was removed from its departure on disk before its arrival was saved");
        var retry = TransferSaves.class.getDeclaredField("retryAt");
        retry.setAccessible(true);
        retry.setInt(null, 0);
        TransferSaves.flush(server);
        boolean cleared = chunkOnDisk(moon, site).contains("gold_block");
        boolean saved = onDisk(server.overworld(), arrived) && !onDisk(moon, rocket);
        arrived.discard();
        neighbour.discard();
        helper.assertTrue(cleared, "The site of a rocket that had already left was not saved");
        helper.assertTrue(saved, "The transfer was not saved after the failure passed");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void riderIsHelpedWhenTheirParkedRocketDoesNotTick(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (boolean full : new boolean[] {false, true}) {
            var otherCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "parked"), false);
            List<ServerPlayer> online = new ArrayList<>();
            RocketEntity arrived =
                    crewLeftOnTheWay(helper, new BlockPos(full ? 10800 : 10700, 120, 9100), otherCookie, online);
            helper.assertTrue(arrived != null, "Rocket did not reach Earth");
            var earth = (ServerLevel) arrived.level();
            arrived.setPos(arrived.getX(), arrived.findLandingHeight(earth), arrived.getZ());
            arrived.sync(RocketEntity.FLIGHT, 0);
            if (full) arrived.structure.seats = 1;
            ServerPlayer other = reconnect(server, otherCookie);
            online.add(other);
            RocketEntity.tickUnscheduled(server);
            double height = other.getY();
            boolean riding = other.getVehicle() == arrived, there = other.level() == earth;
            online.forEach(server.getPlayerList()::remove);
            arrived.discard();
            helper.assertTrue(
                    there != full,
                    full ? "The rider was taken to a full rocket" : "The rider was not brought to their parked rocket");
            helper.assertTrue(riding != full, "The rider's seat is wrong when the rocket is full: " + full);
            helper.assertTrue(!full || height <= 121, "The rider was left in the air at height " + height);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void riderAboveTheVoidOfAStationGetsAFloor(GameTestHelper helper) {
        BlockState air = Blocks.AIR.defaultBlockState(), sign = Blocks.OAK_WALL_SIGN.defaultBlockState();
        floorAboveTheVoid(helper, 17000000, List.of(air), 121);
        floorAboveTheVoid(helper, 17010000, List.of(Blocks.WALL_TORCH.defaultBlockState()), 122);
        floorAboveTheVoid(helper, 17020000, List.of(sign), 122);
        floorAboveTheVoid(
                helper,
                17030000,
                List.of(Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true)),
                122);
        floorAboveTheVoid(
                helper, 17040000, List.of(Blocks.VINE.defaultBlockState().setValue(VineBlock.EAST, true)), 122);
        floorAboveTheVoid(
                helper,
                17050000,
                List.of(
                        Blocks.WALL_TORCH.defaultBlockState(),
                        air,
                        air,
                        Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)),
                124);
        floorAboveTheVoid(helper, 17060000, List.of(gas()), 122);
        floorAboveTheVoid(helper, 17080000, List.of(sign.setValue(WallSignBlock.WATERLOGGED, true)), 122);
        floorAboveTheVoid(helper, 17070000, Collections.nCopies((space(helper).getMaxY() + 1) - 120, sign), 0);
        helper.succeed();
    }

    private static BlockState gas() {
        return ProcessingFluids.oxygen().getSource().defaultFluidState().createLegacyBlock();
    }

    private static ServerLevel space(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        return PlanetRuntime.create(server, GalaxyData.get(server).planets.get(GalaxyData.SPACE_ID));
    }

    private static void floorAboveTheVoid(GameTestHelper helper, int x, List<BlockState> column, int expected) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var space = PlanetRuntime.create(server, galaxy.planets.get(GalaxyData.SPACE_ID));
        var station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = x;
        station.y = 120;
        station.z = 17000000;
        long id = galaxy.newStation(station);
        BlockPos seat = new BlockPos(station.x + 20, 300, station.z + 20);
        space.getChunkAt(seat);
        var otherCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "void"), false);
        ServerPlayer other = join(helper, otherCookie);
        var structure = new RocketStructure();
        structure.width = structure.depth = 1;
        structure.height = structure.seats = 2;
        for (BlockPos place : List.of(BlockPos.ZERO, BlockPos.ZERO.above()))
            structure.cells.add(new RocketStructure.Cell(
                    place, RocketRegistry.PARTS.get("seat").get().defaultBlockState(), new CompoundTag()));
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(space, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, seat);
        rocket.sync(RocketEntity.FLIGHT, 1);
        helper.assertTrue(space.addFreshEntity(rocket), "The rocket was not added");
        ServerPlayer pilot =
                join(helper, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "stays"), false));
        for (ServerPlayer rider : List.of(pilot, other)) {
            rider.teleportTo(space, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
            helper.assertTrue(rider.startRiding(rocket, true, true), "The rider could not board");
        }
        server.getPlayerList().remove(other);
        rocket.discard();
        server.getPlayerList().remove(pilot);
        other = reconnect(server, otherCookie);
        BlockPos base = seat.below(180);
        space.setBlock(base.east(), Blocks.STONE.defaultBlockState(), 2);
        for (int up = 0; up < column.size(); up++) space.setBlock(base.above(up), column.get(up), 2);
        RocketEntity.tickUnscheduled(server);
        double height = other.getY();
        boolean stayed = other.level() == space;
        BlockPos under = BlockPos.containing(other.getX(), height - 1, other.getZ());
        BlockState beneath = space.getBlockState(under);
        boolean floor = stayed
                && (beneath.is(RocketRegistry.LANDING_FLOAT.get()) || beneath.is(Blocks.OAK_LEAVES) && expected == 124);
        boolean kept = true;
        for (int up = 0; up < column.size(); up++)
            kept &= column.get(up).isAir()
                    || space.getBlockState(base.above(up)).equals(column.get(up));
        server.getPlayerList().remove(other);
        for (BlockPos pos : BlockPos.betweenClosed(seat.offset(-4, -180, -4), seat.offset(4, -174, 4)))
            space.removeBlock(pos, false);
        for (int up = 0; up < column.size(); up++) space.setBlock(base.above(up), Blocks.AIR.defaultBlockState(), 2);
        galaxy.stations.remove(id);
        galaxy.setDirty();
        helper.assertTrue(
                expected == 0 ? !stayed : height == expected && floor,
                "The rider has no floor at height " + height + " with " + column.getFirst());
        helper.assertTrue(kept, "The rescue floor replaced " + column.getFirst());
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void riderBelowAStationIsLiftedOntoAFloor(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var space = PlanetRuntime.create(server, galaxy.planets.get(GalaxyData.SPACE_ID));
        var station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = 17200000;
        station.y = 120;
        station.z = 17200000;
        long id = galaxy.newStation(station);
        BlockPos seat = new BlockPos(station.x + 20, 100, station.z + 20);
        space.getChunkAt(seat);
        var otherCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "below"), false);
        ServerPlayer other = join(helper, otherCookie);
        var structure = new RocketStructure();
        structure.width = structure.depth = 1;
        structure.height = structure.seats = 2;
        for (BlockPos place : List.of(BlockPos.ZERO, BlockPos.ZERO.above()))
            structure.cells.add(new RocketStructure.Cell(
                    place, RocketRegistry.PARTS.get("seat").get().defaultBlockState(), new CompoundTag()));
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(space, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, seat);
        rocket.sync(RocketEntity.FLIGHT, 1);
        helper.assertTrue(space.addFreshEntity(rocket), "The rocket was not added");
        ServerPlayer pilot =
                join(helper, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "lower"), false));
        for (ServerPlayer rider : List.of(pilot, other)) {
            rider.teleportTo(space, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
            helper.assertTrue(rider.startRiding(rocket, true, true), "The rider could not board");
        }
        server.getPlayerList().remove(other);
        rocket.discard();
        server.getPlayerList().remove(pilot);
        space.setBlock(seat.below(5), Blocks.WALL_TORCH.defaultBlockState(), 2);
        for (BlockPos pos : BlockPos.betweenClosed(seat.offset(-1, 20, -1), seat.offset(1, 20, 1)))
            space.setBlock(pos, RocketRegistry.LANDING_FLOAT.get().defaultBlockState(), 2);
        other = reconnect(server, otherCookie);
        RocketEntity.tickUnscheduled(server);
        double height = other.getY();
        boolean floor = !space.getBlockState(BlockPos.containing(other.getX(), height - 1, other.getZ()))
                .isAir();
        server.getPlayerList().remove(other);
        for (BlockPos pos : BlockPos.betweenClosed(seat.offset(-4, 20, -4), seat.offset(4, 20, 4)))
            space.removeBlock(pos, false);
        galaxy.stations.remove(id);
        galaxy.setDirty();
        helper.assertTrue(height == 121 && floor, "The rider stayed below the station at height " + height);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void riderInsideTheFloorIsLiftedOntoIt(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var space = PlanetRuntime.create(server, galaxy.planets.get(GalaxyData.SPACE_ID));
        var station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = 17300000;
        station.y = 120;
        station.z = 17300000;
        long id = galaxy.newStation(station);
        BlockPos seat = new BlockPos(station.x + 20, 120, station.z + 20);
        space.getChunkAt(seat);
        var otherCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "inside"), false);
        ServerPlayer other = join(helper, otherCookie);
        var structure = new RocketStructure();
        structure.width = structure.depth = 1;
        structure.height = structure.seats = 2;
        for (BlockPos place : List.of(BlockPos.ZERO, BlockPos.ZERO.above()))
            structure.cells.add(new RocketStructure.Cell(
                    place, RocketRegistry.PARTS.get("seat").get().defaultBlockState(), new CompoundTag()));
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(space, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, seat);
        rocket.sync(RocketEntity.FLIGHT, 1);
        helper.assertTrue(space.addFreshEntity(rocket), "The rocket was not added");
        ServerPlayer pilot =
                join(helper, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "pilot"), false));
        for (ServerPlayer rider : List.of(pilot, other)) {
            rider.teleportTo(space, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
            helper.assertTrue(rider.startRiding(rocket, true, true), "The rider could not board");
        }
        server.getPlayerList().remove(other);
        rocket.discard();
        server.getPlayerList().remove(pilot);
        other = reconnect(server, otherCookie);
        RocketEntity.tickUnscheduled(server);
        double height = other.getY();
        boolean floor = !space.getBlockState(BlockPos.containing(other.getX(), height - 1, other.getZ()))
                .isAir();
        server.getPlayerList().remove(other);
        for (BlockPos pos : BlockPos.betweenClosed(seat.offset(-4, 0, -4), seat.offset(4, 0, 4)))
            space.removeBlock(pos, false);
        galaxy.stations.remove(id);
        galaxy.setDirty();
        helper.assertTrue(height == 121 && floor, "The rider stayed inside the floor at height " + height);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void riderLeftInOpenSpaceReturnsHome(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var space = PlanetRuntime.create(server, galaxy.planets.get(GalaxyData.SPACE_ID));
        var station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = 17100000;
        station.y = 120;
        station.z = 17100000;
        long id = galaxy.newStation(station);
        BlockPos seat = new BlockPos(station.x + 2000, 1030, station.z);
        space.getChunkAt(seat);
        var otherCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "adrift"), false);
        ServerPlayer other = join(helper, otherCookie);
        var structure = new RocketStructure();
        structure.width = structure.depth = 1;
        structure.height = structure.seats = 2;
        for (BlockPos place : List.of(BlockPos.ZERO, BlockPos.ZERO.above()))
            structure.cells.add(new RocketStructure.Cell(
                    place, RocketRegistry.PARTS.get("seat").get().defaultBlockState(), new CompoundTag()));
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(space, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, seat);
        rocket.sync(RocketEntity.FLIGHT, 1);
        helper.assertTrue(space.addFreshEntity(rocket), "The rocket was not added");
        ServerPlayer pilot =
                join(helper, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "goes"), false));
        for (ServerPlayer rider : List.of(pilot, other)) {
            rider.teleportTo(space, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0F, 0F, true);
            helper.assertTrue(rider.startRiding(rocket, true, true), "The rider could not board");
        }
        server.getPlayerList().remove(other);
        rocket.discard();
        server.getPlayerList().remove(pilot);
        other = reconnect(server, otherCookie);
        RocketEntity.tickUnscheduled(server);
        boolean waited = other.level() == space;
        server.getPlayerList().remove(other);
        other = reconnect(server, otherCookie);
        RocketEntity.tickUnscheduled(server);
        other.tickCount = 150;
        RocketEntity.tickUnscheduled(server);
        boolean home = other.level() == server.overworld();
        server.getPlayerList().remove(other);
        galaxy.stations.remove(id);
        galaxy.setDirty();
        helper.assertTrue(waited, "The rider was sent home before their rocket could load");
        helper.assertTrue(home, "The rider was left in open space");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void laterLaunchDoesNotFetchAnEarlierRider(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var otherCookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "earlier"), false);
        List<ServerPlayer> online = new ArrayList<>();
        RocketEntity arrived = crewLeftOnTheWay(helper, new BlockPos(10900, 120, 9100), otherCookie, online);
        helper.assertTrue(arrived != null && !arrived.awaitingCrew.isEmpty(), "The rocket is not waiting for a rider");
        var earth = (ServerLevel) arrived.level();
        arrived.sync(RocketEntity.FLIGHT, 0);
        List<UUID> waiting = List.copyOf(arrived.awaitingCrew);
        ServerPlayer pilot = online.getFirst();
        pilot.stopRiding();
        CompoundTag saved = EntityTags.saveWithoutId(arrived, earth.registryAccess());
        arrived.discard();
        ServerPlayer other = reconnect(server, otherCookie);
        RocketEntity.tickUnscheduled(server);
        double height = other.getY();
        server.getPlayerList().remove(other);
        RocketEntity later = RocketRegistry.ROCKET.get().create(earth, EntitySpawnReason.COMMAND);
        EntityTags.load(later, earth.registryAccess(), saved);
        boolean still = later.awaitingCrew.containsAll(waiting);
        later.sync(RocketEntity.FLIGHT, 1);
        other = reconnect(server, otherCookie);
        later.tick();
        RocketEntity.tickUnscheduled(server);
        boolean fetched = other.isPassenger() || other.level() == earth;
        online.add(other);
        online.forEach(server.getPlayerList()::remove);
        ServerPlayer again = reconnect(server, otherCookie);
        again.teleportTo(earth, later.getX(), later.getY(), later.getZ(), Set.of(), 0F, 0F, true);
        later.structure.seats = 2;
        boolean boarded = again.startRiding(later, true, true);
        boolean welcome = !later.gaveUp(again);
        server.getPlayerList().remove(again);
        later.discard();
        helper.assertTrue(height <= 121, "The rider was left in the air at height " + height);
        helper.assertTrue(still, "The saved rocket lost its list of riders");
        helper.assertTrue(!fetched, "A later flight took a rider who had been set down");
        helper.assertTrue(boarded && welcome, "A rider who boarded again is still refused by the rocket");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void disassembledHarvestIsOnDiskWhereItFell(GameTestHelper helper) throws IOException {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, new BlockPos(11100, 120, 9100));
        var moon = (ServerLevel) rocket.level();
        var structure = new RocketStructure();
        structure.width = 6;
        structure.depth = structure.height = 1;
        structure.cells.add(new RocketStructure.Cell(
                new BlockPos(2, 0, 0), Blocks.GOLD_BLOCK.defaultBlockState(), new CompoundTag()));
        rocket.initialize(structure, new BlockPos(11118, 250, 9100));
        rocket.missionCargo.add(new ItemStack(Items.EMERALD, 5));
        BlockPos origin = rocket.origin();
        ChunkPos fallen = ChunkPos.containing(origin);
        loadEntities(moon, rocket.chunkPosition());
        moon.getChunkAt(origin);
        moon.entityManager.addNewEntity(new ItemEntity(
                moon, origin.getX() + .5, origin.getY() + 3, origin.getZ() + .5, new ItemStack(Items.DIAMOND)));
        loadEntities(moon, fallen);
        boolean apart = !fallen.equals(rocket.chunkPosition());
        moon.setBlock(rocket.origin().offset(2, 0, 0), Blocks.AIR.defaultBlockState(), 2);
        rocket.disassemble(null);
        TransferSaves.flush(server);
        String stored = moon.entityManager.permanentStorage instanceof EntityStorage storage
                ? storage.simpleRegionStorage
                        .read(fallen)
                        .join()
                        .map(CompoundTag::toString)
                        .orElse("")
                : "";
        helper.assertTrue(apart, "The harvest does not fall into another chunk");
        helper.assertTrue(rocket.isRemoved(), "The rocket was not disassembled");
        helper.assertTrue(stored.contains("minecraft:emerald"), "The harvest that fell out was not on disk");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void disassembledRocketIsRemovedFromItsOwnChunkOnDisk(GameTestHelper helper) throws IOException {
        var server = helper.getLevel().getServer();
        RocketEntity rocket = lunarRocket(helper, new BlockPos(11000, 120, 9100));
        var moon = (ServerLevel) rocket.level();
        var structure = new RocketStructure();
        structure.width = 6;
        structure.depth = structure.height = 1;
        structure.cells.add(new RocketStructure.Cell(
                new BlockPos(1, 0, 0), Blocks.GOLD_BLOCK.defaultBlockState(), new CompoundTag()));
        rocket.initialize(structure, new BlockPos(11021, 250, 9100));
        loadEntities(moon, rocket.chunkPosition());
        moon.entityManager.storeChunkSections(rocket.chunkPosition().pack(), entity -> {});
        moon.entityManager.permanentStorage.flush(true);
        BlockPos block = rocket.origin().offset(1, 0, 0);
        boolean before = onDisk(moon, rocket);
        boolean apart = !ChunkPos.containing(block).equals(rocket.chunkPosition());
        moon.setBlock(rocket.origin().offset(1, 0, 0), Blocks.AIR.defaultBlockState(), 2);
        rocket.disassemble(null);
        TransferSaves.flush(server);
        boolean restored = chunkOnDisk(moon, block).contains("gold_block"), after = onDisk(moon, rocket);
        helper.assertTrue(before && apart, "The rocket does not reach over a chunk border");
        helper.assertTrue(rocket.isRemoved(), "The rocket was not disassembled");
        helper.assertTrue(restored, "The disassembled blocks were not on disk");
        helper.assertTrue(!after, "The disassembled rocket was still on disk");
        helper.succeed();
    }
}
