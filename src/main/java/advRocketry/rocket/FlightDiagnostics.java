package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class FlightDiagnostics {
    private FlightDiagnostics() {}

    public static List<UUID> loaded(MinecraftServer server) {
        return RocketEntity.loaded(server).map(Entity::getUUID).sorted().toList();
    }

    public static List<String> report(MinecraftServer server) {
        return RocketEntity.loaded(server)
                .sorted(Comparator.comparing(Entity::getUUID))
                .map(FlightDiagnostics::describe)
                .toList();
    }

    @Nullable
    public static String report(MinecraftServer server, UUID id) {
        RocketEntity rocket = RocketEntity.loaded(server, id);
        if (rocket != null) return describe(rocket);
        FlightOwnership index = FlightOwnership.of(server);
        FlightRecord record = index.record(id);
        if (record != null) return id + " is not loaded. " + FlightRepair.describe(record);
        return index.problem(id) == null
                ? null
                : id + " is not loaded. stuck=" + index.problem(id) + index.evidence(id);
    }

    static String describe(RocketEntity rocket) {
        List<String> crew = rocket.getPassengers().stream()
                .filter(Player.class::isInstance)
                .map(Entity::getScoreboardName)
                .toList();
        String text = String.format(
                Locale.ROOT,
                "%s phase=%s mode=%s dimension=%s position=%.1f,%.1f,%.1f crew=%s awaiting=%s target=%s pending=%s",
                rocket.getUUID(),
                phase(rocket),
                rocket.seamless.present() ? "seamless" : "legacy",
                rocket.level().dimension().identifier(),
                rocket.getX(),
                rocket.getY(),
                rocket.getZ(),
                crew,
                rocket.awaitingCrew,
                target(rocket),
                pending(rocket));
        text += flying(rocket);
        List<String> problems = problems(rocket);
        return problems.isEmpty() ? text : text + " stuck=" + String.join("; ", problems);
    }

    private static String flying(RocketEntity rocket) {
        SpaceNavigation navigation = rocket.navigation;
        if (rocket.flight() != 3 || navigation == null) return "";
        MinecraftServer server = rocket.level().getServer();
        FlightOwnership index = FlightOwnership.of(server);
        String text = String.format(
                Locale.ROOT,
                " star=%d body=%d navigation=%.0f,%.0f,%.0f speed=%.1f ships_in_sight=%d destination_chunks=%s landing_site=%s",
                navigation.star,
                navigation.focus,
                navigation.position.x,
                navigation.position.y,
                navigation.position.z,
                navigation.velocity.length(),
                NearbyShips.inSight(rocket),
                !index.approaches.active(rocket.getUUID())
                        ? "none"
                        : index.approaches.loaded(rocket.getUUID()) ? "loaded" : "loading",
                index.landings.reserved(rocket.getUUID()) ? "reserved" : "none");
        if (navigation.route == null) return text;
        return text
                + String.format(
                        Locale.ROOT,
                        " autopilot=%s waited=%d/%d",
                        (navigation.route.returning() ? "returning_to_" : "to_")
                                + (navigation.route.dock() != 0
                                        ? "station#" + navigation.route.dock()
                                        : "planet#" + navigation.route.goal()),
                        navigation.waited,
                        RocketTransfer.DOCK_WAIT);
    }

    public static String summary(MinecraftServer server) {
        List<RocketEntity> rockets = RocketEntity.loaded(server).toList();
        FlightOwnership index = FlightOwnership.of(server);
        return "ascending=" + count(rockets, 1) + ", navigating=" + count(rockets, 3) + ", descending="
                + count(rockets, 2) + ", places in space used="
                + FlightSlots.used(space(server), null)
                + "/" + AdvancedRocketryConfig.maxSeamlessFlights() + ", approaches=" + index.approaches.count()
                + ", landing sites reserved=" + index.landings.leased() + ", waiting for a landing site="
                + index.landings.requested();
    }

    private static ServerLevel space(MinecraftServer server) {
        return PlanetRuntime.create(server, GalaxyData.get(server).planets.get(GalaxyData.SPACE_ID));
    }

    private static long count(List<RocketEntity> rockets, int flight) {
        return rockets.stream().filter(rocket -> rocket.flight() == flight).count();
    }

    private static String phase(RocketEntity rocket) {
        return switch (rocket.flight()) {
            case 0 -> rocket.asteroidRcs() ? "asteroid_rcs" : "landed";
            case 1 -> "ascending";
            case 2 -> "descending";
            case 3 -> "navigating";
            default -> "unknown(" + rocket.flight() + ")";
        };
    }

    private static String target(RocketEntity rocket) {
        int id = rocket.structure.destination;
        if (id == GalaxyData.SPACE_ID) return "station#" + rocket.structure.stationId;
        Planet planet = galaxy(rocket).planets.get(id);
        return planet == null ? "unknown#" + id : planet.name + "#" + id;
    }

    private static String pending(RocketEntity rocket) {
        if (rocket.flight() == 1) return (rocket.freeLaunch ? "free_flight@" : "transfer@") + rocket.transferHeight;
        return rocket.flight() == 2 ? "landing@" + rocket.landingY : "none";
    }

    private static List<String> problems(RocketEntity rocket) {
        List<String> problems = new ArrayList<>();
        String envelope = rocket.seamless.reason();
        if (envelope != null) problems.add(envelope);
        if (rocket.ownershipProblem != null) problems.add(rocket.ownershipProblem);
        if (FlightOwnership.holds(rocket)) problems.add("waiting for the last transfer to be saved");
        MinecraftServer server = rocket.level().getServer();
        if (FlightOwnership.of(server).landings.holds(rocket, server.getTickCount()))
            problems.add("waiting for a free landing site");
        if (rocket.flight() < 0 || rocket.flight() > 3) problems.add("flight state is not recognized");
        if (rocket.flight() != 0 && !rocket.awaitingCrew.isEmpty()) problems.add("waiting for offline crew");
        if (rocket.flight() == 3) {
            SpaceNavigation navigation = rocket.navigation;
            if (navigation == null) problems.add("navigation data is missing");
            else {
                GalaxyData galaxy = galaxy(rocket);
                if (!galaxy.stars.containsKey(navigation.star))
                    problems.add("navigation star " + navigation.star + " is missing");
                if (navigation.focus != -1 && !galaxy.planets.containsKey(navigation.focus))
                    problems.add("navigation body " + navigation.focus + " is missing");
            }
        }
        return problems;
    }

    private static GalaxyData galaxy(RocketEntity rocket) {
        return GalaxyData.get(rocket.level().getServer());
    }
}
