package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.Station;
import advRocketry.orbit.StationLogic;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;

@GameTestHolder("adv_rocketry")
public final class TravelTests {
    private static final String TRANS_BODY = "message.adv_rocketry.rocket.this_flight_requires_a_trans_body";
    private static final String NO_STATION = "message.adv_rocketry.rocket.no_space_station_orbits_this_planet";
    private static final String UNAVAILABLE = "message.adv_rocketry.rocket.the_target_station_is_not_available";
    private static final String INTERSTELLAR =
            "message.adv_rocketry.rocket.interstellar_travel_requires_a_warp_capable";
    private static final String OUT_OF_WINDOW = "message.adv_rocketry.rocket.destination_is_beyond_guidance_range";

    private static Planet planet(GalaxyData galaxy, String location) {
        return galaxy.planets.values().stream()
                .filter(planet -> Identifier.parse(location).equals(planet.location))
                .findFirst()
                .orElseThrow();
    }

    private static long station(GalaxyData galaxy, Planet orbit, List<Long> created) {
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = orbit.id;
        long id = galaxy.newStation(station);
        created.add(id);
        return id;
    }

    private static String key(RocketLaunch.Route route) {
        if (route.error() == null) return "";
        return route.error().getContents() instanceof TranslatableContents translatable
                ? translatable.getKey()
                : route.error().getString();
    }

    private static RocketEntity headingFor(GameTestHelper helper, long stationId) {
        var structure = new RocketStructure();
        structure.destination = GalaxyData.SPACE_ID;
        structure.stationId = stationId;
        var rocket = RocketRegistry.ROCKET.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
        if (rocket == null) throw new IllegalStateException("Rocket entity is missing");
        rocket.initialize(structure, helper.absolutePos(new BlockPos(5, 4, 5)));
        helper.getLevel().addFreshEntity(rocket);
        return rocket;
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void arrivalFindsAStationOverAnotherPlanetOnlyWithTheSetting(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        List<Long> created = new ArrayList<>();
        long overRime = station(galaxy, planet(galaxy, "adv_rocketry:rime"), created);
        Station target = galaxy.stations.get(overRime);
        target.x = 8_100_000;
        target.y = 120;
        target.z = 8_100_000;
        var refused = headingFor(helper, overRime);
        RocketTransfer.transfer(refused, level, false);
        helper.assertTrue(
                !refused.isRemoved() && refused.level() == level && refused.flight() == 2,
                "A rocket reached a station over another planet with the setting off");
        refused.discard();
        var rocket = headingFor(helper, overRime);
        var id = rocket.getUUID();
        RocketTransfer.transfer(rocket, level, true);
        helper.assertTrue(rocket.isRemoved(), "The rocket stayed on the planet with the setting on");
        var space = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        // The arriving rocket becomes visible in space once its chunk ticket is processed.
        helper.succeedWhen(() -> {
            var entity = space.getEntity(id);
            helper.assertTrue(entity instanceof RocketEntity, "The rocket has not arrived in space yet");
            if (!(entity instanceof RocketEntity arrived)) return;
            helper.assertTrue(
                    Math.abs(arrived.getX() - (target.x + .5)) < 1 && Math.abs(arrived.getZ() - (target.z + .5)) < 1,
                    "The rocket did not arrive above the station over another planet");
            arrived.discard();
            created.forEach(galaxy.stations::remove);
            galaxy.setDirty();
        });
    }

    @GameTest(template = "empty")
    public static void travelWithinStarSystemOpensPlanetsAndStations(GameTestHelper helper) {
        var galaxy = GalaxyData.get(helper.getLevel().getServer());
        Planet earth = galaxy.planets.get(GalaxyData.EARTH_ID);
        Planet space = galaxy.planets.get(GalaxyData.SPACE_ID);
        Planet luna = planet(galaxy, "adv_rocketry:luna");
        Planet rime = planet(galaxy, "adv_rocketry:rime");
        Planet otherStar = galaxy.planets.values().stream()
                .filter(planet -> planet.id >= 0 && planet.landable() && planet.star != earth.star)
                .findFirst()
                .orElseThrow();
        var any = RocketPartStats.Guidance.DEFAULT;
        var moonOnly = new RocketPartStats.Guidance(Optional.empty(), Optional.of(0));
        List<Long> created = new ArrayList<>();
        try {
            long overEarth = station(galaxy, earth, created);
            long overRime = station(galaxy, rime, created);
            long warping = station(galaxy, rime, created);
            galaxy.stations.get(warping).warpEta = 1000L;
            long beyond = station(galaxy, otherStar, created);
            Station fromEarthOrbit = galaxy.stations.get(overEarth);

            helper.assertTrue(
                    !AdvancedRocketryConfig.travelWithinStarSystem(), "Travel within a star system is on by default");
            helper.assertTrue(
                    key(RocketLaunch.route(galaxy, earth, null, rime, 0, any, false))
                            .equals(TRANS_BODY),
                    "A surface launch reached another planet with the setting off");
            helper.assertTrue(
                    key(RocketLaunch.route(galaxy, earth, null, space, overRime, any, false))
                            .equals(NO_STATION),
                    "A surface launch reached a station over another planet with the setting off");
            helper.assertTrue(
                    key(RocketLaunch.route(galaxy, space, fromEarthOrbit, space, overRime, any, false))
                            .equals(NO_STATION),
                    "A station launch reached another station with the setting off");
            var moon = RocketLaunch.route(galaxy, earth, null, luna, 0, any, false);
            var ownStation = RocketLaunch.route(galaxy, earth, null, space, overEarth, any, false);
            var fromStation = RocketLaunch.route(galaxy, space, fromEarthOrbit, rime, 0, any, false);
            helper.assertTrue(
                    moon.error() == null
                            && ownStation.error() == null
                            && ownStation.body() == earth
                            && fromStation.error() == null
                            && fromStation.body() == rime,
                    "The existing routes changed with the setting off");

            var planetToPlanet = RocketLaunch.route(galaxy, earth, null, rime, 0, any, true);
            helper.assertTrue(
                    planetToPlanet.error() == null && planetToPlanet.body() == rime,
                    "A surface launch could not reach another planet: " + key(planetToPlanet));
            var planetToStation = RocketLaunch.route(galaxy, earth, null, space, overRime, any, true);
            helper.assertTrue(
                    planetToStation.error() == null && planetToStation.body() == rime,
                    "A surface launch could not reach a station over another planet: " + key(planetToStation));
            var stationToStation = RocketLaunch.route(galaxy, space, fromEarthOrbit, space, overRime, any, true);
            helper.assertTrue(
                    stationToStation.error() == null && stationToStation.body() == rime,
                    "A station launch could not reach another station: " + key(stationToStation));
            int stationBurn = RocketTrajectory.injectionBurn(earth, fromStation.body(), false, 100, 1, 10);
            helper.assertTrue(
                    stationBurn > 0
                            && RocketTrajectory.injectionBurn(earth, planetToPlanet.body(), false, 100, 1, 10)
                                    == stationBurn
                            && RocketTrajectory.injectionBurn(earth, planetToStation.body(), false, 100, 1, 10)
                                    == stationBurn,
                    "A direct trip did not pay the same trans-body burn as a station launch to that planet");
            helper.assertTrue(
                    key(RocketLaunch.route(galaxy, space, fromEarthOrbit, space, overEarth, any, true))
                            .equals(UNAVAILABLE),
                    "A station launch targeted its own station");
            helper.assertTrue(
                    key(RocketLaunch.route(galaxy, earth, null, space, warping, any, true))
                                    .equals(UNAVAILABLE)
                            && StationLogic.available(galaxy, warping) == null,
                    "A station in warp transit was a valid target");
            helper.assertTrue(
                    key(RocketLaunch.route(galaxy, earth, null, otherStar, 0, any, true))
                                    .equals(INTERSTELLAR)
                            && key(RocketLaunch.route(galaxy, earth, null, space, beyond, any, true))
                                    .equals(INTERSTELLAR),
                    "A rocket reached another star system without a warp");
            helper.assertTrue(
                    key(RocketLaunch.route(galaxy, earth, null, rime, 0, moonOnly, true))
                                    .equals(OUT_OF_WINDOW)
                            && key(RocketLaunch.route(galaxy, earth, null, space, overRime, moonOnly, true))
                                    .equals(OUT_OF_WINDOW),
                    "The guidance window did not limit trips within the star system");
        } finally {
            created.forEach(galaxy.stations::remove);
            galaxy.setDirty();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rocketTurnsBackWhenItsStationLeftTheStarSystem(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        int star = galaxy.planets.get(GalaxyData.EARTH_ID).star;
        Planet beyond = galaxy.planets.values().stream()
                .filter(planet -> planet.id >= 0 && planet.landable() && planet.star != star)
                .findFirst()
                .orElseThrow();
        List<Long> created = new ArrayList<>();
        long id = station(galaxy, beyond, created);
        Station target = galaxy.stations.get(id);
        target.x = 8_200_000;
        target.y = 120;
        target.z = 8_200_000;
        var rocket = headingFor(helper, id);
        try {
            RocketTransfer.transfer(rocket, level, true);
            helper.assertTrue(
                    !rocket.isRemoved() && rocket.level() == level && rocket.flight() == 2,
                    "A rocket reached a station that had warped to another star");
        } finally {
            rocket.discard();
            created.forEach(galaxy.stations::remove);
            galaxy.setDirty();
        }
        helper.succeed();
    }
}
