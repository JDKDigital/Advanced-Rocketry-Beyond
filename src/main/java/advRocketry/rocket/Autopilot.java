package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.OrbitalInventory;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.SatelliteItem;
import advRocketry.orbit.Station;
import advRocketry.orbit.StationLogic;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

final class Autopilot {
    private static final double THRUST = 4;
    private static final double SLOWING = 1;
    private static final double SOLAR_SLOWING = .5;
    private static final double SOLAR_ENTRY_SPEED = 8;
    private static final double CLEAR_RADII = 1.5;
    private static final double ROUND_RADII = 1.9;
    private static final double LEVEL_RADII = 3;
    private static final double TURN = Math.toRadians(3);
    private static final double LEAST_BURN = .01;

    private Autopilot() {}

    static boolean takes(
            RocketEntity rocket, ServerLevel level, @Nullable Planet from, @Nullable Planet to, boolean station) {
        if (!AdvancedRocketryConfig.seamlessCrewedLaunches()
                || !(station
                        ? AdvancedRocketryConfig.stationSeamlessFlights()
                        : AdvancedRocketryConfig.guidedSeamlessFlights())) return false;
        RocketStructure ship = rocket.structure;
        if (from == null
                || to == null
                || rocket.deployable
                || ship.seats <= 0
                || ship.intakePower > 0
                || ship.drillingPower > 0) return false;
        if (rocket.guidanceCell() == null || rocket.guidanceChip().is(OrbitalRegistry.SATELLITE_CHIP.get()))
            return false;
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        if (from.id == GalaxyData.SPACE_ID || to.id == GalaxyData.SPACE_ID) return false;
        if (from.star != to.star || center(from, galaxy) == null || center(to, galaxy) == null) return false;
        for (RocketStructure.Cell cell : ship.cells) {
            if (!cell.state().is(OrbitalRegistry.HATCH.get())) continue;
            ItemStack payload = OrbitalInventory.hatchPayload(cell, level.registryAccess());
            if (SatelliteItem.assembled(payload) || payload.is(OrbitalRegistry.STATION.get())) return false;
        }
        return true;
    }

    @Nullable
    private static Planet center(Planet planet, GalaxyData galaxy) {
        if (planet.parent < 0) return planet;
        Planet parent = galaxy.planets.get(planet.parent);
        return parent == null || parent.parent >= 0 ? null : parent;
    }

    static void fly(SpaceNavigation ship, GalaxyData galaxy, long ticks, boolean piloted) {
        ship.rcs = true;
        ship.circling = ship.aimed = ship.burning = false;
        ship.spin = Vec3.ZERO;
        ship.target = null;
        Vec3 before = ship.velocity;
        Planet goal = goal(ship, galaxy);
        if (!piloted || goal == null) OrbitalMotion.brake(ship, galaxy, ticks);
        else if (ship.focus == -1) cross(ship, center(goal, galaxy), galaxy, ticks);
        else if (center(goal, galaxy).id == ship.focus) approach(ship, goal, galaxy, ticks);
        else leave(ship, center(goal, galaxy), galaxy, ticks);
        ship.burning = ship.velocity.distanceTo(before) > LEAST_BURN;
        OrbitalMotion.move(ship, galaxy, ticks);
    }

    @Nullable
    private static Planet goal(SpaceNavigation ship, GalaxyData galaxy) {
        for (int tries = 0; tries < 2 && !reachable(ship, galaxy); tries++) ship.route = ship.route.back();
        if (reachable(ship, galaxy)) return galaxy.planets.get(ship.route.goal());
        ship.route = null;
        return null;
    }

    static boolean reachable(SpaceNavigation ship, GalaxyData galaxy) {
        Planet planet = galaxy.planets.get(ship.route.goal());
        if (planet == null || planet.star != ship.star || center(planet, galaxy) == null) return false;
        if (ship.route.dock() == 0) return planet.landable();
        Station station = StationLogic.available(galaxy, ship.route.dock());
        return station != null && station.orbitPlanet == planet.id;
    }

    static SpaceNavigation.@Nullable Arrival arrival(
            SpaceNavigation ship, SpaceNavigation.@Nullable Arrival found, GalaxyData galaxy, long ticks) {
        SpaceNavigation.Route route = ship.route;
        if (route.dock() == 0)
            return found != null && found.station() == 0 && found.planet() == route.goal() ? found : null;
        Planet goal = galaxy.planets.get(route.goal());
        if (!reachable(ship, galaxy) || center(goal, galaxy).id != ship.focus) return null;
        return place(ship, goal, galaxy, ticks).distanceTo(ship.position) <= OrbitalMotion.STATION_RANGE
                ? new SpaceNavigation.Arrival(goal.id, route.dock())
                : null;
    }

    private static Vec3 place(SpaceNavigation ship, Planet goal, GalaxyData galaxy, long ticks) {
        Vec3 body = OrbitalMotion.local(goal, galaxy.planets.get(ship.focus), galaxy, ticks);
        if (ship.route.dock() == 0) return body;
        var stations = SpaceNavigation.stations(galaxy, goal.id);
        for (int index = 0; index < stations.size(); index++)
            if (stations.get(index).getKey() == ship.route.dock())
                return SpaceNavigation.stationPosition(goal, body, index, stations.size());
        return body;
    }

    private static void approach(SpaceNavigation ship, Planet goal, GalaxyData galaxy, long ticks) {
        Planet center = galaxy.planets.get(ship.focus);
        long dock = ship.route.dock();
        Vec3 offset = place(ship, goal, galaxy, ticks).subtract(ship.position);
        double gap =
                Math.max(0, offset.length() - (dock == 0 ? OrbitalMotion.surface(goal) : OrbitalMotion.STATION_RANGE));
        double left = Math.max(
                0,
                offset.add(ship.lane).length()
                        - (dock == 0
                                ? OrbitalMotion.surface(goal)
                                : OrbitalMotion.STATION_RANGE - NearbyShips.WIDEST_LANE));
        double limit = Math.clamp(Math.sqrt(2 * SLOWING * left), OrbitalMotion.MIN_APPROACH, OrbitalMotion.MAX_SPEED);
        Vec3 carried = OrbitalMotion.velocity(goal.id, center, galaxy, ticks)
                .subtract(OrbitalMotion.velocity(ship.reference, center, galaxy, ticks));
        double before = ship.velocity.subtract(carried).dot(offset.normalize());
        if (gap <= 0) push(ship, carried);
        else steer(ship, dock == 0 ? goal.id : -1, offset.add(ship.lane), limit, carried, galaxy, ticks);
        double closing = ship.velocity.subtract(carried).dot(offset.normalize());
        ship.aimed = true;
        ship.target = new OrbitalMotion.Target(goal.id, dock, gap, closing, closing < before - LEAST_BURN);
        if (dock == 0 && gap < SpaceNavigation.radius(goal, false) * LEVEL_RADII && ship.reference == goal.id)
            turn(
                    ship,
                    OrbitalMotion.upright(OrbitalMotion.outward(ship, galaxy, ticks))
                            .mul(OrbitalMotion.attitude(0, 0, 0, 0, ship.yaw)));
        else point(ship, ship.velocity.subtract(carried), galaxy, ticks);
    }

    private static void leave(SpaceNavigation ship, Planet next, GalaxyData galaxy, long ticks) {
        Planet center = galaxy.planets.get(ship.focus);
        Vec3 way = OrbitalMotion.solar(next, galaxy, ticks).subtract(OrbitalMotion.solar(center, galaxy, ticks));
        Vec3 offset = way.normalize()
                .scale(OrbitalMotion.edge(center, galaxy) * 2)
                .add(ship.lane)
                .subtract(ship.position);
        Vec3 carried =
                OrbitalMotion.velocity(ship.reference, center, galaxy, ticks).scale(-1);
        steer(ship, -1, offset, OrbitalMotion.MAX_SPEED, carried, galaxy, ticks);
        point(ship, ship.velocity.subtract(carried), galaxy, ticks);
    }

    private static void cross(SpaceNavigation ship, Planet next, GalaxyData galaxy, long ticks) {
        Vec3 offset = OrbitalMotion.solar(next, galaxy, ticks).subtract(ship.position);
        double gap = Math.max(
                0,
                offset.length()
                        - OrbitalMotion.edge(next, galaxy) * OrbitalMotion.ENTRY_SHARE / OrbitalMotion.SOLAR_SCALE);
        double limit = Math.min(OrbitalMotion.MAX_SPEED, SOLAR_ENTRY_SPEED + Math.sqrt(2 * SOLAR_SLOWING * gap));
        Vec3 carried = OrbitalMotion.solarVelocity(next, galaxy, ticks);
        push(ship, offset.normalize().scale(limit).add(carried));
        point(ship, ship.velocity.subtract(carried), galaxy, ticks);
    }

    private static void steer(
            SpaceNavigation ship, int goal, Vec3 offset, double limit, Vec3 carried, GalaxyData galaxy, long ticks) {
        Planet center = galaxy.planets.get(ship.focus);
        Vec3 position = ship.position.subtract(ship.lane);
        double length = offset.length(), first = length;
        Vec3 course = offset.normalize(), way = course;
        double speed = limit;
        for (Planet body : galaxy.planets.values()) {
            if (body.id == goal || body.id < 0 || body.id != center.id && body.parent != center.id) continue;
            Vec3 middle = OrbitalMotion.local(body, center, galaxy, ticks).subtract(position);
            double radius = SpaceNavigation.radius(body, false), along = middle.dot(course);
            if (along <= 0 || along >= first) continue;
            Vec3 aside = course.scale(along).subtract(middle);
            if (aside.length() >= radius * CLEAR_RADII) continue;
            first = along;
            if (aside.length() < radius * 1e-3)
                aside = course.cross(Math.abs(course.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0));
            way = middle.add(aside.normalize().scale(radius * ROUND_RADII)).normalize();
            double distance = middle.length(), near = 1 - distance / (radius * CLEAR_RADII);
            if (near > 0) way = way.subtract(middle.scale(2 * near / distance)).normalize();
            speed = Math.min(limit, Math.sqrt(THRUST * distance));
        }
        push(ship, way.scale(speed).add(carried));
    }

    private static void push(SpaceNavigation ship, Vec3 wanted) {
        if (wanted.length() > OrbitalMotion.MAX_SPEED)
            wanted = wanted.normalize().scale(OrbitalMotion.MAX_SPEED);
        Vec3 change = wanted.subtract(ship.velocity);
        ship.velocity = change.length() <= THRUST
                ? wanted
                : ship.velocity.add(change.normalize().scale(THRUST));
    }

    private static void point(SpaceNavigation ship, Vec3 course, GalaxyData galaxy, long ticks) {
        if (course.length() < 1) return;
        Vec3 nose = course.normalize();
        Vec3 up = ship.focus == -1
                ? new Vec3(0, 1, 0)
                : OrbitalMotion.outward(ship, galaxy, ticks).normalize();
        if (Math.abs(up.dot(nose)) > .95) up = OrbitalMotion.rotate(ship.attitude, new Vec3(0, 1, 0));
        if (Math.abs(up.dot(nose)) > .95) up = OrbitalMotion.rotate(ship.attitude, new Vec3(1, 0, 0));
        Vec3 side = up.cross(nose).normalize(), top = nose.cross(side);
        turn(
                ship,
                new Quaterniond()
                        .setFromNormalized(new Matrix3d(
                                new Vector3d(side.x, side.y, side.z),
                                new Vector3d(top.x, top.y, top.z),
                                new Vector3d(nose.x, nose.y, nose.z))));
    }

    private static void turn(SpaceNavigation ship, Quaterniond wanted) {
        double angle = 2 * Math.acos(Math.min(1, Math.abs(ship.attitude.dot(wanted))));
        ship.attitude.slerp(wanted, angle <= TURN ? 1 : TURN / angle).normalize();
    }
}
