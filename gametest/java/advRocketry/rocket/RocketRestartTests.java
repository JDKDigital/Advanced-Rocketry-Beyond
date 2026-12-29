package advRocketry.rocket;

import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestPlayers;
import advRocketry.util.TagIo;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;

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

    private static ServerPlayer reconnect(MinecraftServer server, CommonListenerCookie cookie) {
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        return TestPlayers.reconnect(server, connection, cookie);
    }
}
