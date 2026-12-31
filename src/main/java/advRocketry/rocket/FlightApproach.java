package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.Station;
import advRocketry.orbit.StationLogic;
import advRocketry.space.DistantTerrain;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class FlightApproach {
    static final int LOOK_AHEAD = 300;
    static final int HOLD_LIMIT = 600;
    private static final double NEAR = 2000;
    private static final int LAPSE = 200;
    private static final int REST = 40;
    private static final int RENEW_TICKS = 20;
    private static final int TICKET_TICKS = 60;
    private static final int SURROUNDINGS = 8;
    private static final int SLOTS_AHEAD = 8;
    private static final int REQUEST_LIMIT = 64;
    private static final List<ChunkPos> NEAREST_FIRST = ChunkPos.rangeClosed(ChunkPos.ZERO, SURROUNDINGS)
            .filter(chunk -> chunk.distanceSquared(ChunkPos.ZERO) <= SURROUNDINGS * SURROUNDINGS)
            .sorted(Comparator.comparingInt(chunk -> chunk.distanceSquared(ChunkPos.ZERO)))
            .toList();
    private static final TicketType TICKET = new TicketType(TICKET_TICKS, TicketType.FLAG_LOADING);

    private static final class Approach {
        final SpaceNavigation.Arrival goal;
        final ServerLevel level;

        @Nullable
        final Station station;

        final boolean linked;
        final Vec3 anchor;
        final Set<ChunkPos> area = new HashSet<>();
        int began;
        int renewed;
        int next;
        int rest;
        int blocked = -1;

        Approach(RocketEntity rocket, SpaceNavigation.Arrival goal, ServerLevel level, @Nullable Station station) {
            this.goal = goal;
            this.level = level;
            this.station = station;
            linked = linked(rocket, goal);
            anchor = place(rocket);
            if (linked) cover(rocket, anchor.x, anchor.z);
            else coverSites(area, rocket, station, anchor);
        }

        boolean cover(RocketEntity rocket, double x, double z) {
            return FlightApproach.cover(area, rocket, x, z);
        }

        void request() {
            FlightApproach.request(level, area);
        }

        boolean loaded() {
            return FlightApproach.loaded(level, area);
        }

        boolean moved(RocketEntity rocket) {
            return linked != linked(rocket, goal) || (linked || station == null) && !anchor.equals(place(rocket));
        }

        private Vec3 place(RocketEntity rocket) {
            return linked
                    ? new Vec3(rocket.overrideX, 0, rocket.overrideZ)
                    : RocketTransfer.anchor(rocket, station, goal.planet());
        }
    }

    private final Map<UUID, Approach> approaches = new HashMap<>();
    private final LandingSites landings;

    FlightApproach(LandingSites landings) {
        this.landings = landings;
    }

    int count() {
        return approaches.size();
    }

    boolean active(UUID ship) {
        return approaches.containsKey(ship);
    }

    boolean loaded(UUID ship) {
        Approach approach = approaches.get(ship);
        return approach != null && approach.loaded();
    }

    void release(UUID ship) {
        if (approaches.remove(ship) != null) landings.release(ship);
    }

    boolean ready(RocketEntity rocket, ServerLevel from, SpaceNavigation.@Nullable Arrival arrival) {
        return ready(rocket, from, arrival, from.getServer().getTickCount());
    }

    boolean ready(RocketEntity rocket, ServerLevel from, SpaceNavigation.@Nullable Arrival arrival, int now) {
        boolean ready = prepare(rocket, from, arrival, now);
        if (rocket.navigation != null) rocket.navigation.site = site(rocket, now);
        return ready;
    }

    private FlightInstruments.Site site(RocketEntity rocket, int now) {
        Approach approach = approaches.get(rocket.getUUID());
        if (approach == null || approach.renewed != now) return FlightInstruments.Site.NONE;
        if (landings.reserved(rocket.getUUID())) return FlightInstruments.Site.READY;
        return approach.loaded() && landings.holds(rocket, now)
                ? FlightInstruments.Site.WAITING
                : FlightInstruments.Site.PREPARING;
    }

    private boolean prepare(RocketEntity rocket, ServerLevel from, SpaceNavigation.@Nullable Arrival arrival, int now) {
        UUID ship = rocket.getUUID();
        SpaceNavigation.Arrival goal = arrival == null ? expected(rocket.navigation) : arrival;
        if (!FlightOwnership.protects(rocket) || !AdvancedRocketryConfig.chunkLoading("rockets")) {
            release(ship);
            return true;
        }
        Approach approach = approaches.get(ship);
        if (approach != null
                && (goal != null && !goal.equals(approach.goal)
                        || approach.moved(rocket)
                        || now - approach.renewed > LAPSE)) {
            release(ship);
            approach = null;
        }
        if (goal == null) return true;
        if (approach == null) {
            approach = begin(rocket, from, goal, now);
            if (approach == null) return true;
        }
        approach.renewed = now;
        if (arrival == null && now - approach.began > HOLD_LIMIT) {
            landings.release(ship);
            approach.began = now;
            approach.rest = now + REST;
        }
        boolean renew = now >= approach.next;
        if (renew) {
            approach.request();
            approach.next = now + RENEW_TICKS;
        }
        boolean loaded = approach.loaded();
        if (renew && loaded) surround(rocket, approach.level, approach.anchor.x, approach.anchor.z);
        if (arrival != null) {
            if (loaded) return true;
            if (approach.blocked < 0) approach.blocked = now;
            if (now - approach.blocked > HOLD_LIMIT) return true;
            RocketTransfer.hold(rocket);
            RocketTransfer.tellPilot(rocket, "message.adv_rocketry.rocket.preparing_the_landing_site");
            return false;
        }
        approach.blocked = -1;
        if (!loaded || now < approach.rest || !renew && landings.reserved(ship)) return false;
        if (landings.waiting(rocket, now)) return false;
        LandingSites.Site site =
                landings.reserve(rocket, approach.level, approach.station, approach.anchor.x, approach.anchor.z, now);
        if (site != null && approach.cover(rocket, site.x(), site.z())) approach.request();
        return false;
    }

    static void tick(RocketEntity rocket, ServerLevel from) {
        if (from.getServer().getTickCount() % RENEW_TICKS == 0 && AdvancedRocketryConfig.chunkLoading("rockets"))
            preload(rocket, from);
    }

    static void preload(RocketEntity rocket, ServerLevel from) {
        GalaxyData galaxy = GalaxyData.get(from.getServer());
        if (rocket.navigation != null) {
            SpaceNavigation.Arrival near = OrbitalMotion.near(
                    rocket.navigation, galaxy, from.getServer().overworld().getGameTime(), NEAR);
            if (near == null) return;
            Station station = near.station() == 0 ? null : galaxy.stations.get(near.station());
            preload(
                    rocket,
                    from,
                    galaxy.planets.get(destination(near)),
                    station,
                    RocketTransfer.anchor(rocket, station, near.planet()));
        } else if (rocket.freeLaunch) {
            ServerLevel space = PlanetRuntime.create(from.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
            Set<ChunkPos> area = new HashSet<>();
            if (FlightOwnership.protects(rocket)) {
                long climbing = RocketEntity.loaded(from.getServer())
                        .filter(ship -> ship.flight() == 1 && ship.freeLaunch)
                        .count();
                for (BlockPos slot : FlightSlots.free(rocket, space, (int) Math.clamp(climbing, 1, SLOTS_AHEAD)))
                    area.add(ChunkPos.containing(slot));
            } else cover(area, rocket, rocket.getX(), rocket.getZ());
            request(space, area);
        } else {
            Planet target = galaxy.planets.get(rocket.structure.destination);
            Station station = null;
            if (target != null && target.id == GalaxyData.SPACE_ID) {
                station = StationLogic.target(
                        galaxy,
                        galaxy.planet(from).id,
                        rocket.structure.stationId,
                        AdvancedRocketryConfig.travelWithinStarSystem());
                if (station == null) return;
            }
            preload(
                    rocket,
                    from,
                    target,
                    station,
                    station == null ? rocket.position() : RocketTransfer.anchor(rocket, station, target.id));
        }
    }

    private static void preload(
            RocketEntity rocket, ServerLevel from, @Nullable Planet target, @Nullable Station station, Vec3 anchor) {
        if (target == null || !target.landable()) return;
        Set<ChunkPos> area = new HashSet<>();
        boolean linked = rocket.overridePlanet == target.id;
        double x = linked ? rocket.overrideX : anchor.x;
        double z = linked ? rocket.overrideZ : anchor.z;
        if (linked) cover(area, rocket, x, z);
        else coverSites(area, rocket, station, anchor);
        ServerLevel level = PlanetRuntime.create(from.getServer(), target);
        request(level, area);
        if (loaded(level, area)) surround(rocket, level, x, z);
    }

    private static boolean loaded(ServerLevel level, Set<ChunkPos> area) {
        for (ChunkPos chunk : area)
            if (level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) == null
                    || !level.areEntitiesLoaded(chunk.pack())) return false;
        return true;
    }

    private static void surround(RocketEntity rocket, ServerLevel level, double x, double z) {
        if (!seamless(rocket)) return;
        if (rocket.getPassengers().stream().noneMatch(ServerPlayer.class::isInstance)) return;
        showTerrain(rocket, level, x, z);
        int reach = Math.min(SURROUNDINGS, level.getServer().getPlayerList().getViewDistance());
        int centerX = SectionPos.blockToSectionCoord(x), centerZ = SectionPos.blockToSectionCoord(z);
        int missing = 0;
        for (ChunkPos offset : NEAREST_FIRST) {
            if (offset.distanceSquared(ChunkPos.ZERO) > reach * reach || missing == REQUEST_LIMIT) return;
            ChunkPos chunk = new ChunkPos(centerX + offset.x(), centerZ + offset.z());
            level.getChunkSource().addTicketWithRadius(TICKET, chunk, 0);
            if (level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) == null) missing++;
        }
    }

    static boolean seamless(RocketEntity rocket) {
        return AdvancedRocketryConfig.seamlessCrewedLaunches() || FlightOwnership.tracks(rocket);
    }

    static void showTerrain(RocketEntity rocket, ServerLevel level, double x, double z) {
        if (!seamless(rocket)) return;
        for (var passenger : rocket.getPassengers())
            if (passenger instanceof ServerPlayer player) DistantTerrain.want(player, level, x, z);
    }

    private static void request(ServerLevel level, Set<ChunkPos> area) {
        for (ChunkPos chunk : area) level.getChunkSource().addTicketWithRadius(TICKET, chunk, 0);
    }

    private static void coverSites(Set<ChunkPos> area, RocketEntity rocket, @Nullable Station station, Vec3 anchor) {
        cover(area, rocket, anchor.x, anchor.z);
        if (station != null)
            for (long saved : station.landingPads.keySet()) {
                BlockPos pad = BlockPos.of(saved);
                cover(area, rocket, pad.getX() + .5, pad.getZ() + .5);
            }
    }

    private static boolean cover(Set<ChunkPos> area, RocketEntity rocket, double x, double z) {
        int reach = LandingSites.reach(rocket);
        boolean added = false;
        for (int chunkX = SectionPos.blockToSectionCoord(x - reach);
                chunkX <= SectionPos.blockToSectionCoord(x + reach);
                chunkX++)
            for (int chunkZ = SectionPos.blockToSectionCoord(z - reach);
                    chunkZ <= SectionPos.blockToSectionCoord(z + reach);
                    chunkZ++) added |= area.add(new ChunkPos(chunkX, chunkZ));
        return added;
    }

    @Nullable
    private Approach begin(RocketEntity rocket, ServerLevel from, SpaceNavigation.Arrival goal, int now) {
        approaches.values().removeIf(approach -> now - approach.renewed > LAPSE);
        GalaxyData galaxy = GalaxyData.get(from.getServer());
        Station station = goal.station() == 0 ? null : galaxy.stations.get(goal.station());
        if (goal.station() != 0 && station == null) return null;
        Approach approach = new Approach(
                rocket, goal, PlanetRuntime.create(from.getServer(), galaxy.planets.get(destination(goal))), station);
        approach.began = now;
        approaches.put(rocket.getUUID(), approach);
        return approach;
    }

    private static boolean linked(RocketEntity rocket, SpaceNavigation.Arrival goal) {
        return rocket.overridePlanet == destination(goal);
    }

    private static int destination(SpaceNavigation.Arrival goal) {
        return goal.station() == 0 ? goal.planet() : GalaxyData.SPACE_ID;
    }

    private static SpaceNavigation.@Nullable Arrival expected(SpaceNavigation ship) {
        OrbitalMotion.Target target = ship.target;
        if (target == null || target.closing() < .5 || target.gap() > target.closing() * LOOK_AHEAD) return null;
        boolean falling = target.station() == 0
                && ship.orbit != null
                && ship.orbit.low() <= 0
                && ship.orbit.planet() == target.planet();
        return ship.aimed || falling ? new SpaceNavigation.Arrival(target.planet(), target.station()) : null;
    }
}
