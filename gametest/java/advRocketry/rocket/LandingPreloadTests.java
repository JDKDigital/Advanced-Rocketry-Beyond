package advRocketry.rocket;

import advRocketry.orbit.Station;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.RemoteChunks;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("adv_rocketry")
public final class LandingPreloadTests {
    private static boolean present(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    private static boolean waitFor(ServerLevel level, BooleanSupplier done) {
        long end = System.nanoTime() + 20_000_000_000L;
        level.getServer().managedBlock(() -> {
            while (!done.getAsBoolean()
                    && System.nanoTime() < end
                    && level.getChunkSource().pollTask()) {}
            return done.getAsBoolean() || System.nanoTime() > end;
        });
        return done.getAsBoolean();
    }

    private static BlockPos somewhere(ServerLevel level) {
        return new BlockPos(
                2000000 + level.getRandom().nextInt(1000000),
                300,
                2000000 + level.getRandom().nextInt(1000000));
    }

    @GameTest(template = "empty", batch = "landing_preload", timeoutTicks = 600)
    public static void rocketsLoadTheirLandingAreaEarly(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        GalaxyData galaxy = GalaxyData.get(server);
        ServerLevel earth = server.overworld();
        Planet luna = galaxy.planets.values().stream()
                .filter(planet -> GalaxyData.LUNA.equals(planet.location))
                .findFirst()
                .orElseThrow();
        ServerLevel moon = PlanetRuntime.create(server, luna);
        ServerLevel space = PlanetRuntime.create(server, galaxy.planets.get(GalaxyData.SPACE_ID));
        RocketStructure hull = new RocketStructure();
        hull.width = hull.depth = hull.height = 3;
        hull.destination = luna.id;
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(earth, EntitySpawnReason.COMMAND);
        BlockPos start = somewhere(earth);
        rocket.initialize(hull, start);
        loads(helper, rocket, moon, start, "guided rocket");
        BlockPos linked = somewhere(earth);
        rocket.overridePlanet = luna.id;
        rocket.overrideX = linked.getX() + .5;
        rocket.overrideZ = linked.getZ() + .5;
        loads(helper, rocket, moon, linked, "linked rocket");
        rocket.overridePlanet = Integer.MIN_VALUE;
        rocket.freeLaunch = true;
        loads(helper, rocket, space, start, "free launch");
        rocket.freeLaunch = false;
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        BlockPos center = somewhere(earth), pad = center.east(200);
        station.x = center.getX();
        station.y = 130;
        station.z = center.getZ();
        station.landingPads.put(pad.asLong(), "Far");
        hull.stationId = galaxy.newStation(station);
        hull.destination = GalaxyData.SPACE_ID;
        rocket.structure.destination = hull.destination;
        rocket.structure.stationId = hull.stationId;
        loads(helper, rocket, space, center, "station flight");
        helper.assertTrue(waitFor(space, () -> present(space, pad)), "The station's landing pad was not loaded");
        galaxy.stations.remove(hull.stationId);
        galaxy.setDirty();
        BlockPos home = somewhere(earth);
        rocket.launchX = home.getX() + .5;
        rocket.launchZ = home.getZ() + .5;
        rocket.navigation = SpaceNavigation.launch(galaxy.planets.get(GalaxyData.EARTH_ID), galaxy);
        rocket.navigation.position = SpaceNavigation.bodyPosition(
                        luna, galaxy.stars.get(luna.star), galaxy.planets.get(GalaxyData.EARTH_ID), earth.getGameTime())
                .add(new Vec3(0, SpaceNavigation.radius(luna, false) + 100, 0));
        loads(helper, rocket, moon, home, "ship near Luna");
        helper.succeed();
    }

    private static void loads(
            GameTestHelper helper, RocketEntity rocket, ServerLevel level, BlockPos site, String name) {
        helper.assertTrue(!present(level, site), "The site of the " + name + " was already loaded");
        LandingPreload.preload(rocket, rocket.level().getServer().overworld());
        helper.assertTrue(waitFor(level, () -> present(level, site)), "The " + name + " did not load its landing area");
    }

    @GameTest(template = "empty", batch = "landing_preload", timeoutTicks = 600)
    public static void remoteWorkWaitsForGeneratedChunks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().overworld();
        BlockPos site = somewhere(level);
        BooleanSupplier ready = () -> RemoteChunks.ready(level, site, 1, "remoteTargets", "test");
        ready.getAsBoolean();
        boolean[] early = {false};
        boolean loaded = waitFor(level, () -> {
            boolean now = ready.getAsBoolean();
            early[0] |= now && !present(level, site);
            return now;
        });
        helper.assertTrue(
                loaded && !early[0] && present(level, site), "A chunk counted as ready before it was generated");
        helper.succeed();
    }
}
