package advRocketry.rocket;

import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.Station;
import advRocketry.space.GalaxyData;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestPlayers;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;

@GameTestHolder("adv_rocketry")
public final class LandingRefusalTests {
    private static final String PREFIX = "message.adv_rocketry.rocket.";

    private static ServerPlayer rider(ServerLevel level, List<String> messages) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "refused"), false);
        var player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public void sendOverlayMessage(Component message) {
                record("bar ", message);
            }

            @Override
            public void sendSystemMessage(Component message) {
                record("chat ", message);
            }

            private void record(String place, Component message) {
                if (message.getContents() instanceof TranslatableContents text) messages.add(place + text.getKey());
            }
        };
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static RocketEntity rocket(ServerLevel level, BlockPos pos, long station) {
        RocketStructure structure = new RocketStructure();
        structure.seats = 1;
        structure.width = structure.depth = structure.height = 3;
        structure.destination = GalaxyData.SPACE_ID;
        structure.stationId = station;
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, pos);
        level.addFreshEntity(rocket);
        return rocket;
    }

    private static void turnsBack(GameTestHelper helper, int site, boolean pad, boolean linked, String reason) {
        ServerLevel level = helper.getLevel();
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        ServerLevel space = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        int row = space.getRandom().nextInt(4096) * 512 + 512;
        BlockPos center = new BlockPos(16000000 + site * 1024, 130, 16000000 + row);
        space.getChunkAt(center);
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = galaxy.planet(level).id;
        station.x = center.getX();
        station.y = center.getY();
        station.z = center.getZ();
        if (pad) {
            space.setBlock(center, OrbitalRegistry.LANDING_PAD.get().defaultBlockState(), 2);
            station.landingPads.put(center.asLong(), "Only");
        }
        long id = galaxy.newStation(station);
        RocketEntity parked = rocket(space, center.above(), 0);
        RocketEntity guest = rocket(level, helper.absolutePos(new BlockPos(5, 4, 5)), id);
        List<String> messages = new ArrayList<>();
        ServerPlayer player = rider(level, messages);
        try {
            player.teleportTo(guest.getX(), guest.getY(), guest.getZ());
            helper.assertTrue(player.startRiding(guest, true, true), "The player could not board");
            messages.clear();
            if (linked) {
                guest.overridePlanet = GalaxyData.SPACE_ID;
                guest.overrideX = parked.getX();
                guest.overrideZ = parked.getZ();
            }
            guest.sync(RocketEntity.FLIGHT, 1);
            RocketTransfer.transfer(guest, level);
            helper.assertTrue(
                    !guest.isRemoved()
                            && guest.level() == level
                            && guest.flight() == 2
                            && guest.getPassengers().contains(player),
                    "The rocket did not turn back with its rider");
            helper.assertTrue(
                    messages.equals(List.of("bar " + PREFIX + "no_room_to_land", "chat " + PREFIX + reason)),
                    "The rider was told " + messages);
            parked.discard();
            if (linked) {
                guest.overridePlanet = GalaxyData.SPACE_ID;
                guest.overrideX = center.getX() + 1.5;
                guest.overrideZ = center.getZ() + 1.5;
            }
            guest.sync(RocketEntity.FLIGHT, 1);
            messages.clear();
            RocketTransfer.transfer(guest, level);
            helper.assertTrue(
                    player.getVehicle() instanceof RocketEntity arrived
                            && arrived.level() == space
                            && messages.isEmpty(),
                    "The rocket did not fly to the free station: " + messages);
            RocketEntity landed = (RocketEntity) player.getVehicle();
            TransferSaves.flush(level.getServer());
            space.entityManager.autoSave();
            helper.assertTrue(
                    !landed.isRemoved() && !player.isRemoved() && player.getVehicle() == landed,
                    "An autosave right after the arrival unloaded the rocket and its rider");
        } finally {
            if (player.getVehicle() instanceof RocketEntity ridden) {
                player.stopRiding();
                ridden.discard();
            }
            guest.discard();
            parked.discard();
            level.getServer().getPlayerList().remove(player);
            galaxy.stations.remove(id);
            galaxy.setDirty();
            space.removeBlock(center, false);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rocketTurnsBackFromAnOccupiedStationWithoutPads(GameTestHelper helper) {
        turnsBack(helper, 0, false, false, "turned_back_no_landing_pad");
    }

    @GameTest(template = "empty")
    public static void rocketTurnsBackWhenEveryPadIsTaken(GameTestHelper helper) {
        turnsBack(helper, 1, true, false, "turned_back_landing_pads_taken");
    }

    @GameTest(template = "empty")
    public static void rocketTurnsBackFromAnOccupiedLinkedSpot(GameTestHelper helper) {
        turnsBack(helper, 2, false, true, "turned_back_linked_spot_taken");
    }

    @GameTest(template = "empty")
    public static void rocketTurnsBackAndExplainsWhenItsStationWarpedAway(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        int star = galaxy.planet(level).star;
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = galaxy.planets.values().stream()
                .filter(planet -> planet.id >= 0 && planet.landable() && planet.star != star)
                .findFirst()
                .orElseThrow()
                .id;
        long id = galaxy.newStation(station);
        List<String> expected = List.of(
                "bar " + PREFIX + "interstellar_travel_requires_a_warp_capable",
                "chat " + PREFIX + "interstellar_travel_requires_a_warp_capable");
        RocketEntity guest = rocket(level, helper.absolutePos(new BlockPos(5, 4, 5)), id);
        List<String> messages = new ArrayList<>();
        ServerPlayer player = rider(level, messages);
        boolean stayed;
        try {
            player.teleportTo(guest.getX(), guest.getY(), guest.getZ());
            helper.assertTrue(player.startRiding(guest, true, false), "The player could not board");
            messages.clear();
            guest.sync(RocketEntity.FLIGHT, 1);
            RocketTransfer.transfer(guest, level, true);
            stayed = !guest.isRemoved()
                    && guest.level() == level
                    && guest.flight() == 2
                    && guest.getPassengers().contains(player);
        } finally {
            player.stopRiding();
            guest.discard();
            level.getServer().getPlayerList().remove(player);
            galaxy.stations.remove(id);
            galaxy.setDirty();
        }
        helper.assertTrue(stayed, "The rocket did not turn back with its rider");
        helper.assertTrue(messages.equals(expected), "The rider was told " + messages);
        helper.succeed();
    }
}
