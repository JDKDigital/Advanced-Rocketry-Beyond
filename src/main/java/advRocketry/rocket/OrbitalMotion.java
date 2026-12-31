package advRocketry.rocket;

import advRocketry.orbit.Station;
import advRocketry.space.AtmosphereVisuals;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.Star;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

public final class OrbitalMotion {
    static final double SOLAR_SCALE = 10;
    private static final double LAUNCH_RADII = 1.1;
    private static final double EDGE_RADII = 16;
    static final double ENTRY_SHARE = .75;
    private static final double FOLLOW_RADII = 6;
    private static final double RELEASE_RADII = 8;
    private static final double SURFACE_SHARE = Math.sqrt(.5);
    static final double STATION_RANGE = 100;
    private static final double DEPARTURE_GAP = 200;
    static final double MAX_SPEED = 100;
    private static final double MAIN_THRUST = 2;
    private static final double SIDE_THRUST = .5;
    private static final double DAMPING = .98;
    static final double MAX_SPIN = 3;
    static final double SPIN_STEP = .5;
    static final double BRAKE = 2;
    private static final double APPROACH_BRAKE = 1;
    private static final double ASSIST_FORCE = 4;
    static final double MIN_APPROACH = 8;
    private static final double AIM_RADII = 1.5;
    private static final double MATCH_SHARE = 3;
    private static final double SURFACE_PULL = .2;
    private static final double MAX_ORBIT_SPEED = 60;
    private static final int MAX_STEPS = 16;
    private static final double AIR_DRAG = 18;
    private static final double AIR_STEP = .02;
    private static final double LEAST_BURN = .01;

    public record Input(int thrust, int strafe, int vertical, int pitch, int yaw, int roll, boolean brake) {
        public static final Input NONE = new Input(0, 0, 0, 0, 0, 0);

        public Input(int thrust, int strafe, int vertical, int pitch, int yaw, int roll) {
            this(thrust, strafe, vertical, pitch, yaw, roll, false);
        }

        boolean moves() {
            return pushes() || brake;
        }

        boolean pushes() {
            return thrust != 0 || strafe != 0 || vertical != 0;
        }

        boolean valid() {
            return valid(thrust) && valid(strafe) && valid(vertical) && valid(pitch) && valid(yaw) && valid(roll);
        }

        private static boolean valid(int value) {
            return value >= -1 && value <= 1;
        }
    }

    public record Target(int planet, long station, double gap, double closing, boolean slowing) {}

    public record Orbit(int planet, double low, double high) {}

    private record Goal(int planet, long station, Vec3 position, double range) {}

    private OrbitalMotion() {}

    static SpaceNavigation launch(Planet origin, GalaxyData galaxy, long ticks) {
        SpaceNavigation ship = SpaceNavigation.launch(origin, galaxy);
        ship.orbital = true;
        ship.tick = ticks;
        ship.reference = ship.focus;
        Planet center = galaxy.planets.get(ship.focus);
        if (origin.id == ship.focus || origin.parent != ship.focus) return ship;
        Vec3 body = local(origin, center, galaxy, ticks);
        ship.reference = origin.id;
        ship.position = body.add(body.normalize().scale(SpaceNavigation.radius(origin, false) * LAUNCH_RADII));
        return ship;
    }

    static SpaceNavigation.@Nullable Arrival tick(
            SpaceNavigation ship, GalaxyData galaxy, long ticks, Input input, boolean piloted) {
        if (ship.focus != -1 && !galaxy.planets.containsKey(ship.focus)) {
            ship.velocity = ship.spin = Vec3.ZERO;
            ship.burning = false;
            ship.target = null;
            ship.orbit = null;
            ship.circling = false;
            ship.tick = ticks;
            return null;
        }
        long previous = ship.tick;
        follow(ship, galaxy, ticks);
        Vec3 start = ship.position;
        if (ship.route == null) steer(ship, galaxy, ticks, input, piloted);
        else {
            Autopilot.fly(ship, galaxy, ticks, piloted);
            heading(ship, galaxy, ticks);
        }
        if (ship.focus == -1) {
            ship.orbit = null;
            enterPlanet(ship, galaxy, ticks);
            return null;
        }
        Planet center = galaxy.planets.get(ship.focus);
        SpaceNavigation.Arrival arrival = arrival(ship, start, center, galaxy, previous, ticks);
        if (ship.route != null) arrival = Autopilot.arrival(ship, arrival, galaxy, ticks);
        if (arrival != null) return arrival;
        if (ship.position.length() > edge(center, galaxy)) leavePlanet(ship, center, galaxy, ticks);
        else chooseReference(ship, center, galaxy, ticks);
        ship.orbit = ship.rcs ? null : orbit(ship, galaxy, ticks);
        return null;
    }

    private static void steer(SpaceNavigation ship, GalaxyData galaxy, long ticks, Input input, boolean piloted) {
        Vec3 before = ship.velocity;
        ship.burning = false;
        if (!piloted) ship.rcs = true;
        if (!piloted || !ship.rcs || ship.focus == -1 || input.moves()) ship.circling = false;
        if (ship.rcs) {
            ship.spin = new Vec3(
                    spin(ship.spin.x, input.pitch), spin(ship.spin.y, input.yaw), spin(ship.spin.z, input.roll));
            Vec3 thrust =
                    new Vec3(-input.strafe * SIDE_THRUST, input.vertical * SIDE_THRUST, input.thrust * MAIN_THRUST);
            boolean corrects = input.brake || !piloted || ship.circling;
            if (input.brake || !piloted) brake(ship, galaxy, ticks);
            else if (ship.circling) circle(ship, galaxy, ticks);
            else
                ship.velocity = thrust.equals(Vec3.ZERO)
                        ? ship.velocity.scale(DAMPING)
                        : ship.velocity.add(rotate(ship.attitude, thrust));
            ship.burning = corrects ? ship.velocity.distanceTo(before) > LEAST_BURN : input.pushes();
        }
        if (!ship.spin.equals(Vec3.ZERO)) {
            ship.attitude
                    .rotateY(-Math.toRadians(ship.spin.y))
                    .rotateX(-Math.toRadians(ship.spin.x))
                    .rotateZ(Math.toRadians(ship.spin.z))
                    .normalize();
        }
        heading(ship, galaxy, ticks);
        if (ship.velocity.length() > MAX_SPEED)
            ship.velocity = ship.velocity.normalize().scale(MAX_SPEED);
        approach(ship, before, galaxy, ticks, piloted);
        ship.burning |= ship.target != null && ship.target.slowing;
        move(ship, galaxy, ticks);
    }

    private static void heading(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        Quaterniond level = upright(outward(ship, galaxy, ticks)).conjugate();
        Vec3 nose = rotate(level.mul(ship.attitude), new Vec3(0, 0, 1));
        if (nose.horizontalDistanceSqr() > 1e-4) ship.yaw = (float) Math.toDegrees(Math.atan2(-nose.x, nose.z));
    }

    static void move(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        if (ship.focus == -1 || ship.rcs && !entersAir(ship, galaxy, ticks))
            ship.position = ship.position.add(ship.velocity);
        else coast(ship, galaxy, ticks);
    }

    private static boolean entersAir(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        Planet body = galaxy.planets.get(ship.reference);
        Vec3 origin = local(body, galaxy.planets.get(ship.focus), galaxy, ticks);
        return drag(body, distance(ship.position, ship.position.add(ship.velocity), origin)) > 0;
    }

    private static double drag(Planet body, double distance) {
        if (!body.landable()) return 0;
        double radius = SpaceNavigation.radius(body, false);
        return AIR_DRAG * AtmosphereVisuals.orbitDensity(body.atmosphere, distance / radius) / radius;
    }

    private static Vec3 slow(Vec3 velocity, double drag, double step) {
        double speed = velocity.length(), excess = speed - MIN_APPROACH;
        if (drag <= 0 || excess <= 0) return velocity;
        return velocity.scale((MIN_APPROACH + excess / (1 + drag * excess * step)) / speed);
    }

    static double surface(Planet body) {
        return SpaceNavigation.radius(body, false) * SURFACE_SHARE;
    }

    private static double strength(Planet body) {
        double radius = SpaceNavigation.radius(body, false);
        double pull = Math.min(SURFACE_PULL * Math.max(0, body.gravity), MAX_ORBIT_SPEED * MAX_ORBIT_SPEED / radius);
        return pull * radius * radius;
    }

    private static Vec3 pull(Vec3 offset, double strength, double least) {
        double distance = offset.length();
        if (distance < 1e-6) return Vec3.ZERO;
        return offset.scale(-strength / (distance * Math.pow(Math.max(distance, least), 2)));
    }

    private static void coast(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        Planet body = galaxy.planets.get(ship.reference);
        Vec3 origin = local(body, galaxy.planets.get(ship.focus), galaxy, ticks);
        double radius = SpaceNavigation.radius(body, false), least = radius * SURFACE_SHARE;
        double strength = ship.rcs ? 0 : strength(body);
        Vec3 offset = ship.position.subtract(origin), velocity = ship.velocity;
        int steps = Math.clamp(
                (long) Math.ceil(velocity.length() * MAX_STEPS / Math.max(offset.length(), least)), 1, MAX_STEPS);
        if (entersAir(ship, galaxy, ticks))
            steps = Math.clamp((long) Math.ceil(velocity.length() / (radius * AIR_STEP)), steps, MAX_STEPS);
        double step = 1d / steps;
        for (int count = 0; count < steps; count++) {
            velocity = velocity.add(pull(offset, strength, least).scale(step / 2));
            offset = offset.add(velocity.scale(step));
            velocity = velocity.add(pull(offset, strength, least).scale(step / 2));
            double before = velocity.length();
            velocity = slow(velocity, drag(body, offset.length()), step);
            ship.strain += ReentryHazard.strain(before, velocity.length());
        }
        ship.position = origin.add(offset);
        ship.velocity = velocity.length() > MAX_SPEED ? velocity.normalize().scale(MAX_SPEED) : velocity;
    }

    private static void circle(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        Planet body = galaxy.planets.get(ship.reference);
        Vec3 offset = ship.position.subtract(local(body, galaxy.planets.get(ship.focus), galaxy, ticks));
        double strength = strength(body);
        if (strength <= 0 || offset.length() < 1) {
            ship.circling = false;
            return;
        }
        Vec3 up = offset.normalize();
        Vec3 course = level(ship.velocity, up);
        if (course.length() < 1) course = level(rotate(ship.attitude, new Vec3(0, 0, 1)), up);
        if (course.length() < .1) course = level(rotate(ship.attitude, new Vec3(0, 1, 0)), up);
        Vec3 wanted = course.normalize().scale(Math.sqrt(strength / offset.length()));
        Vec3 change = wanted.subtract(ship.velocity);
        if (change.length() > BRAKE) {
            ship.velocity = ship.velocity.add(change.normalize().scale(BRAKE));
            return;
        }
        ship.velocity = wanted;
        ship.circling = ship.rcs = false;
    }

    private static Vec3 level(Vec3 value, Vec3 up) {
        return value.subtract(up.scale(value.dot(up)));
    }

    @Nullable
    private static Orbit orbit(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        if (ship.focus == -1) return null;
        Planet body = galaxy.planets.get(ship.reference);
        double strength = strength(body);
        if (strength <= 0) return null;
        Vec3 offset = ship.position.subtract(local(body, galaxy.planets.get(ship.focus), galaxy, ticks));
        double energy = ship.velocity.lengthSqr() / 2 - strength / offset.length();
        double sweep = offset.cross(ship.velocity).lengthSqr();
        double stretch = Math.sqrt(Math.max(0, 1 + 2 * energy * sweep / (strength * strength)));
        double ground = SpaceNavigation.radius(body, false) * SURFACE_SHARE;
        double low = sweep / (strength * (1 + stretch));
        double high = -strength * (1 + stretch) / (2 * energy);
        return new Orbit(body.id, Math.max(0, low - ground), energy < 0 ? high - ground : -1);
    }

    static void brake(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        Vec3 rest = Vec3.ZERO;
        if (ship.focus == -1) {
            double nearest = MATCH_SHARE;
            for (Planet planet : galaxy.planets.values()) {
                if (planet.id < 0 || planet.parent >= 0 || planet.star != ship.star) continue;
                double share =
                        ship.position.distanceTo(solar(planet, galaxy, ticks)) * SOLAR_SCALE / edge(planet, galaxy);
                if (share >= nearest) continue;
                nearest = share;
                rest = solarVelocity(planet, galaxy, ticks);
            }
        }
        Vec3 excess = ship.velocity.subtract(rest);
        ship.velocity = excess.length() <= BRAKE
                ? rest
                : ship.velocity.subtract(excess.normalize().scale(BRAKE));
    }

    private static void approach(SpaceNavigation ship, Vec3 before, GalaxyData galaxy, long ticks, boolean piloted) {
        ship.target = null;
        ship.aimed = false;
        if (ship.focus == -1) return;
        Planet center = galaxy.planets.get(ship.focus);
        Vec3 own = ship.velocity.add(velocity(ship.reference, center, galaxy, ticks));
        Goal ahead = null, nearest = null;
        double first = Double.MAX_VALUE, least = Double.MAX_VALUE;
        for (Goal goal : goals(center, galaxy, ticks)) {
            Vec3 offset = goal.position.subtract(ship.position);
            double gap = offset.length() - goal.range;
            if (gap < least) {
                least = gap;
                nearest = goal;
            }
            Vec3 course = own.subtract(velocity(goal.planet, center, galaxy, ticks));
            if (course.length() < 1) course = rotate(ship.attitude, new Vec3(0, 0, 1));
            course = course.normalize();
            double along = offset.dot(course);
            if (along <= 0
                    || gap >= first
                    || offset.subtract(course.scale(along)).length() > goal.range * AIM_RADII) continue;
            first = gap;
            ahead = goal;
        }
        Goal goal = ahead == null ? nearest : ahead;
        if (goal == null) return;
        Vec3 towards = goal.position.subtract(ship.position).normalize();
        double gap = Math.max(0, goal.position.distanceTo(ship.position) - goal.range);
        double closing =
                own.subtract(velocity(goal.planet, center, galaxy, ticks)).dot(towards);
        double limit = Math.max(MIN_APPROACH, Math.sqrt(2 * APPROACH_BRAKE * gap));
        double held = closing + before.subtract(ship.velocity).dot(towards) - ASSIST_FORCE;
        double excess = closing - Math.max(limit, held);
        boolean slowing = ahead != null && piloted && ship.rcs && ship.assist && excess > 0;
        if (slowing) {
            ship.velocity = ship.velocity.subtract(towards.scale(excess));
            closing -= excess;
        }
        ship.aimed = ahead != null;
        ship.target = new Target(goal.planet, goal.station, gap, closing, slowing);
    }

    static SpaceNavigation.@Nullable Arrival near(SpaceNavigation ship, GalaxyData galaxy, long ticks, double range) {
        Planet center = galaxy.planets.get(ship.focus);
        if (center == null) return null;
        Goal nearest = null;
        double least = range;
        for (Goal goal : goals(center, galaxy, ticks)) {
            double gap = goal.position.distanceTo(ship.position) - goal.range;
            if (gap >= least) continue;
            least = gap;
            nearest = goal;
        }
        return nearest == null ? null : new SpaceNavigation.Arrival(nearest.planet, nearest.station);
    }

    private static List<Goal> goals(Planet center, GalaxyData galaxy, long ticks) {
        List<Goal> goals = new ArrayList<>();
        for (Planet planet : galaxy.planets.values()) {
            if (planet.id != center.id && planet.parent != center.id) continue;
            Vec3 body = local(planet, center, galaxy, ticks);
            if (planet.landable())
                goals.add(new Goal(planet.id, 0, body, SpaceNavigation.radius(planet, false) * SURFACE_SHARE));
            List<Map.Entry<Long, Station>> stations = SpaceNavigation.stations(galaxy, planet.id);
            for (int index = 0; index < stations.size(); index++)
                goals.add(new Goal(
                        planet.id,
                        stations.get(index).getKey(),
                        SpaceNavigation.stationPosition(planet, body, index, stations.size()),
                        STATION_RANGE));
        }
        return goals;
    }

    private static double spin(double current, int input) {
        return current + Math.clamp(input * MAX_SPIN - current, -SPIN_STEP, SPIN_STEP);
    }

    static void face(SpaceNavigation ship, float yaw) {
        ship.yaw = yaw;
        ship.attitude = attitude(0, 0, 0, 0, yaw);
    }

    static void startOver(SpaceNavigation ship, GalaxyData galaxy, long ticks, float dayAngle) {
        Planet center = galaxy.planets.get(ship.focus);
        Planet body = galaxy.planets.get(ship.reference);
        if (center == null || body == null) return;
        Vec3 place = local(body, center, galaxy, ticks);
        Vec3 sun = SpaceNavigation.bodyPosition(center, galaxy.stars.get(ship.star), null, ticks)
                .add(place)
                .scale(-1);
        if (sun.lengthSqr() < 1e-6) return;
        double height = ship.position.distanceTo(place);
        Quaterniond turn = new Quaterniond().rotateY(dayAngle * Math.PI * 2);
        ship.position = place.add(rotate(turn, sun.normalize()).scale(height));
    }

    static void startBeside(SpaceNavigation ship, GalaxyData galaxy, long ticks, long station) {
        Planet center = galaxy.planets.get(ship.focus);
        Planet body = galaxy.planets.get(ship.reference);
        if (center == null || body == null) return;
        Vec3 place = local(body, center, galaxy, ticks);
        List<Map.Entry<Long, Station>> stations = SpaceNavigation.stations(galaxy, body.id);
        for (int index = 0; index < stations.size(); index++) {
            if (stations.get(index).getKey() != station) continue;
            Vec3 dock = SpaceNavigation.stationPosition(body, place, index, stations.size());
            ship.position = dock.add(dock.subtract(place).normalize().scale(DEPARTURE_GAP));
            return;
        }
    }

    static void faceAbove(SpaceNavigation ship, float yaw, GalaxyData galaxy, long ticks) {
        face(ship, yaw);
        ship.attitude.premul(upright(outward(ship, galaxy, ticks)));
    }

    static Vec3 outward(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        Planet center = galaxy.planets.get(ship.focus);
        Planet body = galaxy.planets.get(ship.reference);
        if (center == null || body == null) return new Vec3(0, 1, 0);
        return ship.position.subtract(local(body, center, galaxy, ticks));
    }

    public static Quaterniond upright(Vec3 outward) {
        if (outward.lengthSqr() < 1e-6) return new Quaterniond();
        return new Quaterniond().rotationTo(0, 1, 0, outward.x, outward.y, outward.z);
    }

    public static Vector3d view(Quaterniondc attitude, float yaw, float pitch) {
        Vector3d angles = new Quaterniond(attitude)
                .rotateYXZ(Math.PI - Math.toRadians(yaw), -Math.toRadians(pitch), 0)
                .getEulerAnglesYXZ(new Vector3d());
        return new Vector3d(180 - Math.toDegrees(angles.y), -Math.toDegrees(angles.x), -Math.toDegrees(angles.z));
    }

    static Vec3 rotate(Quaterniondc attitude, Vec3 local) {
        Vector3d rotated = attitude.transform(new Vector3d(local.x, local.y, local.z));
        return new Vec3(rotated.x, rotated.y, rotated.z);
    }

    static Quaterniond attitude(double x, double y, double z, double w, float yaw) {
        Quaterniond attitude = new Quaterniond(x, y, z, w);
        double length = attitude.lengthSquared();
        if (!Double.isFinite(length) || length < 1e-6) return new Quaterniond().rotateY(-Math.toRadians(yaw));
        return attitude.normalize();
    }

    private static void follow(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        long last = ship.tick;
        ship.tick = ticks;
        if (ship.focus == -1 || ship.reference == ship.focus) return;
        Planet center = galaxy.planets.get(ship.focus);
        Planet body = galaxy.planets.get(ship.reference);
        if (body == null || body.parent != ship.focus) {
            ship.reference = ship.focus;
            ship.velocity = Vec3.ZERO;
            return;
        }
        ship.position =
                ship.position.add(local(body, center, galaxy, ticks)).subtract(local(body, center, galaxy, last));
    }

    private static SpaceNavigation.@Nullable Arrival arrival(
            SpaceNavigation ship, Vec3 start, Planet center, GalaxyData galaxy, long previous, long ticks) {
        SpaceNavigation.Arrival station = null;
        double nearest = STATION_RANGE;
        Vec3 carried = drift(ship.reference, center, galaxy, previous, ticks);
        for (Planet planet : galaxy.planets.values()) {
            if (planet.id != center.id && planet.parent != center.id) continue;
            Vec3 body = local(planet, center, galaxy, ticks);
            Vec3 from = start.subtract(carried).add(drift(planet.id, center, galaxy, previous, ticks));
            if (planet.landable()
                    && distance(from, ship.position, body) < SpaceNavigation.radius(planet, false) * SURFACE_SHARE)
                return new SpaceNavigation.Arrival(planet.id, 0);
            List<Map.Entry<Long, Station>> stations = SpaceNavigation.stations(galaxy, planet.id);
            for (int index = 0; index < stations.size(); index++) {
                double distance = distance(
                        from, ship.position, SpaceNavigation.stationPosition(planet, body, index, stations.size()));
                if (distance >= nearest) continue;
                nearest = distance;
                station = new SpaceNavigation.Arrival(
                        planet.id, stations.get(index).getKey());
            }
        }
        return station;
    }

    private static Vec3 drift(int planet, Planet center, GalaxyData galaxy, long previous, long ticks) {
        Planet body = galaxy.planets.get(planet);
        if (body == null || body.id == center.id || ticks - previous != 1) return Vec3.ZERO;
        return local(body, center, galaxy, ticks).subtract(local(body, center, galaxy, previous));
    }

    private static double distance(Vec3 from, Vec3 to, Vec3 point) {
        Vec3 path = to.subtract(from);
        double length = path.lengthSqr();
        double share = length < 1e-9 ? 0 : Math.clamp(point.subtract(from).dot(path) / length, 0, 1);
        return from.add(path.scale(share)).distanceTo(point);
    }

    private static void chooseReference(SpaceNavigation ship, Planet center, GalaxyData galaxy, long ticks) {
        int chosen = center.id;
        double nearest = Double.MAX_VALUE;
        for (Planet planet : galaxy.planets.values()) {
            if (planet.parent != center.id) continue;
            double radii = ship.position.distanceTo(local(planet, center, galaxy, ticks))
                    / SpaceNavigation.radius(planet, false);
            if (radii >= nearest || radii > (planet.id == ship.reference ? RELEASE_RADII : FOLLOW_RADII)) continue;
            nearest = radii;
            chosen = planet.id;
        }
        if (chosen == ship.reference) return;
        ship.velocity = ship.velocity
                .add(velocity(ship.reference, center, galaxy, ticks))
                .subtract(velocity(chosen, center, galaxy, ticks));
        ship.reference = chosen;
    }

    private static void leavePlanet(SpaceNavigation ship, Planet center, GalaxyData galaxy, long ticks) {
        ship.position = solar(center, galaxy, ticks).add(ship.position.scale(1 / SOLAR_SCALE));
        ship.velocity = ship.velocity
                .add(velocity(ship.reference, center, galaxy, ticks))
                .scale(1 / SOLAR_SCALE)
                .add(solarVelocity(center, galaxy, ticks));
        ship.focus = ship.reference = -1;
    }

    private static void enterPlanet(SpaceNavigation ship, GalaxyData galaxy, long ticks) {
        Planet chosen = null;
        double nearest = ENTRY_SHARE;
        for (Planet planet : galaxy.planets.values()) {
            if (planet.id < 0 || planet.parent >= 0 || planet.star != ship.star) continue;
            double share = ship.position.distanceTo(solar(planet, galaxy, ticks)) * SOLAR_SCALE / edge(planet, galaxy);
            if (share >= nearest) continue;
            nearest = share;
            chosen = planet;
        }
        if (chosen == null) return;
        ship.position = ship.position.subtract(solar(chosen, galaxy, ticks)).scale(SOLAR_SCALE);
        ship.velocity =
                ship.velocity.subtract(solarVelocity(chosen, galaxy, ticks)).scale(SOLAR_SCALE);
        if (ship.velocity.length() > MAX_SPEED)
            ship.velocity = ship.velocity.normalize().scale(MAX_SPEED);
        ship.focus = ship.reference = chosen.id;
    }

    static double edge(Planet center, GalaxyData galaxy) {
        double edge = SpaceNavigation.radius(center, false) * EDGE_RADII;
        for (Planet moon : galaxy.planets.values())
            if (moon.parent == center.id)
                edge = Math.max(
                        edge,
                        SpaceNavigation.bodyPosition(moon, galaxy.stars.get(center.star), center, 0)
                                        .length()
                                + SpaceNavigation.radius(moon, false) * RELEASE_RADII);
        return edge;
    }

    static Vec3 local(Planet planet, Planet center, GalaxyData galaxy, long ticks) {
        return planet.id == center.id ? Vec3.ZERO : bodyPosition(planet, center, galaxy, ticks);
    }

    static Vec3 velocity(int planet, Planet center, GalaxyData galaxy, long ticks) {
        Planet body = galaxy.planets.get(planet);
        if (body == null || body.id == center.id) return Vec3.ZERO;
        return local(body, center, galaxy, ticks + 1).subtract(local(body, center, galaxy, ticks));
    }

    static Vec3 solar(Planet planet, GalaxyData galaxy, long ticks) {
        return bodyPosition(planet, null, galaxy, ticks);
    }

    static Vec3 solarVelocity(Planet planet, GalaxyData galaxy, long ticks) {
        return solar(planet, galaxy, ticks + 1).subtract(solar(planet, galaxy, ticks));
    }

    private static Vec3 bodyPosition(Planet planet, @Nullable Planet center, GalaxyData galaxy, long ticks) {
        Star star = galaxy.stars.get(planet.star);
        return SpaceNavigation.bodyPosition(planet, star, center, ticks);
    }
}
