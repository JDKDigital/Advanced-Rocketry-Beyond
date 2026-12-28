package advRocketry.rocket;

import advRocketry.orbit.Station;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("adv_rocketry")
public final class StationHopTests {
    private static final long TICK_NANOS = 50_000_000;

    private static boolean tracked(ServerLevel level, BlockPos pos) {
        ChunkPos chunk = ChunkPos.containing(pos);
        return level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null
                && level.entityManager.areEntitiesLoaded(chunk.pack());
    }

    private static void awaitTracked(GameTestHelper helper, ServerLevel level, BlockPos pos, String missing) {
        if (tracked(level, pos)) return;
        long end = System.nanoTime() + TICK_NANOS;
        level.getServer().managedBlock(() -> {
            while (System.nanoTime() < end && level.getChunkSource().pollTask()) {}
            return System.nanoTime() >= end;
        });
        helper.assertTrue(tracked(level, pos), missing);
    }

    private static Station station(GalaxyData galaxy, BlockPos center) {
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = center.getX();
        station.y = center.getY();
        station.z = center.getZ();
        galaxy.newStation(station);
        return station;
    }

    private static void hops(GameTestHelper helper, int site, boolean early) {
        MinecraftServer server = helper.getLevel().getServer();
        GalaxyData galaxy = GalaxyData.get(server);
        ServerLevel space = PlanetRuntime.create(server, galaxy.planets.get(GalaxyData.SPACE_ID));
        int row = space.getRandom().nextInt(4096) * 512 + 512;
        BlockPos start = new BlockPos(18000000 + site * 2048, 130, 16000000 + row), goal = start.east(1024);
        Station from = station(galaxy, start);
        Station to = station(galaxy, goal);
        ChunkPos home = ChunkPos.containing(start);
        space.setChunkForced(home.x(), home.z(), true);
        RocketStructure hull = new RocketStructure();
        hull.width = hull.depth = hull.height = 3;
        hull.destination = GalaxyData.SPACE_ID;
        hull.stationId = to.id;
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(space, EntitySpawnReason.COMMAND);
        rocket.initialize(hull, start.above());
        helper.startSequence()
                .thenWaitUntil(() -> awaitTracked(helper, space, start, "The first station was not loaded"))
                .thenExecute(() -> {
                    space.addFreshEntity(rocket);
                    rocket.navigation = SpaceNavigation.launch(galaxy.planets.get(GalaxyData.EARTH_ID), galaxy);
                    rocket.sync(RocketEntity.FLIGHT, 3);
                    rocket.transit.update();
                    helper.assertTrue(listed(rocket, server), "The rocket was not tracked before it left");
                    if (early) {
                        approach(rocket, galaxy, to);
                        LandingPreload.preload(rocket, space);
                    }
                })
                .thenWaitUntil(() -> {
                    if (early) awaitTracked(helper, space, goal, "The second station was not loaded early");
                })
                .thenExecute(() -> {
                    helper.assertTrue(early == tracked(space, goal), "The second station was already loaded");
                    RocketTransfer.transfer(rocket, space);
                    helper.assertTrue(
                            rocket.flight() == 2 && Math.abs(rocket.getX() - to.x) < 16,
                            "The rocket did not reach the second station");
                    helper.assertTrue(
                            listed(rocket, server), "The rocket was lost when it moved to the second station");
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(listed(rocket, server), "The rocket was lost after it had arrived");
                    helper.assertTrue(rocket.getY() < to.y + 95, "The rocket did not come down");
                    clean(galaxy, space, home, rocket, from, to);
                })
                .thenSucceed();
    }

    private static void approach(RocketEntity rocket, GalaxyData galaxy, Station to) {
        Planet earth = galaxy.planets.get(GalaxyData.EARTH_ID);
        List<Long> stations = SpaceNavigation.stations(galaxy, earth.id).stream()
                .map(Map.Entry::getKey)
                .toList();
        Vec3 dock = SpaceNavigation.stationPosition(earth, Vec3.ZERO, stations.indexOf(to.id), stations.size());
        rocket.navigation.position = dock.add(dock.normalize().scale(150));
    }

    private static boolean listed(RocketEntity rocket, MinecraftServer server) {
        return rocket.isAddedToLevel() && RocketEntity.loaded(server, rocket.getUUID()) == rocket;
    }

    private static void clean(
            GalaxyData galaxy, ServerLevel space, ChunkPos home, RocketEntity rocket, Station from, Station to) {
        rocket.discard();
        galaxy.stations.remove(from.id);
        galaxy.stations.remove(to.id);
        galaxy.setDirty();
        space.setChunkForced(home.x(), home.z(), false);
    }

    @GameTest(template = "empty", batch = "station_hop", timeoutTicks = 400)
    public static void shipsStayTrackedAtStationsLoadedEarly(GameTestHelper helper) {
        hops(helper, 0, true);
    }

    @GameTest(template = "empty", batch = "station_hop", timeoutTicks = 400)
    public static void shipsStayTrackedAtStationsNotLoadedYet(GameTestHelper helper) {
        hops(helper, 1, false);
    }
}
