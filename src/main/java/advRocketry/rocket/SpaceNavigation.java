// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.orbit.Station;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.Star;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;

/** Original experimental rocket navigation, with authoritative server integration. */
public final class SpaceNavigation {
    public int star;
    public int focus = -1;
    public Vec3 position = Vec3.ZERO;
    public Vec3 velocity = Vec3.ZERO;
    public float yaw;
    public boolean rcs = true;
    boolean orbital;
    boolean assist = true;
    boolean circling;
    boolean aimed;
    boolean burning;
    int fuel = -1;
    FlightInstruments.Site site = FlightInstruments.Site.NONE;

    OrbitalMotion.@Nullable Target target;

    OrbitalMotion.@Nullable Orbit orbit;

    @Nullable
    Landing landing;

    @Nullable
    Route route;

    int waited;
    double strain;
    Vec3 lane = Vec3.ZERO;

    int reference = -1;
    long tick;
    Vec3 spin = Vec3.ZERO;
    Quaterniond attitude = new Quaterniond();

    public boolean orbital() {
        return orbital;
    }

    public int reference() {
        return reference;
    }

    public boolean assist() {
        return assist;
    }

    public boolean circling() {
        return circling;
    }

    public boolean burning() {
        return burning;
    }

    public int fuel() {
        return fuel;
    }

    public FlightInstruments.Site site() {
        return site;
    }

    public OrbitalMotion.@Nullable Orbit orbit() {
        return orbit;
    }

    public OrbitalMotion.@Nullable Target target() {
        return target;
    }

    @Nullable
    public Landing landing() {
        return landing;
    }

    @Nullable
    public Route route() {
        return route;
    }

    public record Arrival(int planet, long station) {}

    public record Landing(int planet, double x, double z) {}

    public record Route(int origin, long home, int planet, long station, boolean returning) {
        Route(int origin, int planet) {
            this(origin, 0, planet, 0, false);
        }

        public int goal() {
            return returning ? origin : planet;
        }

        public long dock() {
            return returning ? home : station;
        }

        Route back() {
            return new Route(origin, returning ? 0 : home, planet, station, true);
        }
    }

    public static SpaceNavigation launch(Planet origin, GalaxyData galaxy) {
        while (origin.parent >= 0 && galaxy.planets.containsKey(origin.parent))
            origin = galaxy.planets.get(origin.parent);
        SpaceNavigation result = new SpaceNavigation();
        result.star = origin.star;
        result.focus = origin.id;
        result.position = new Vec3(radius(origin, false) * 1.1, 0, 0);
        return result;
    }

    public static double radius(Planet planet, boolean solar) {
        return (solar ? planet.parent < 0 ? 1 : .2 : planet.parent < 0 ? 10 : 8)
                * Math.max(planet.gravity * planet.gravity, .5)
                * 100;
    }

    public static Vec3 bodyPosition(Planet planet, Star star, Planet parent, double ticks) {
        double angle = planet.orbitalAngle(ticks, star, parent);
        double distance = (parent == null ? 100 : 75) * planet.orbitalDistance + (parent == null ? 0 : 100);
        return new Vec3(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
    }

    public void move(int forward, int turn, int vertical) {
        yaw = (yaw + (rcs ? turn * 5 : 0)) % 360;
        double acceleration = rcs ? forward * 2 : 0;
        double angle = Math.toRadians(yaw);
        velocity =
                velocity.add(-Math.sin(angle) * acceleration, rcs ? vertical * .02 : 0, Math.cos(angle) * acceleration);
        if (acceleration == 0) velocity = velocity.scale(.98);
        // The original damping gives a natural idle stop; bound sustained thrust to prevent tunneling.
        if (velocity.lengthSqr() > 10000) velocity = velocity.normalize().scale(100);
        position = position.add(velocity);
    }

    public Arrival navigate(GalaxyData galaxy, long ticks) {
        Planet center = galaxy.planets.get(focus);
        if (center == null) {
            focus = -1;
            for (Planet planet : galaxy.planets.values()) {
                if (planet.id < 0 || planet.parent >= 0 || planet.star != star) continue;
                Vec3 body = bodyPosition(planet, galaxy.stars.get(star), null, ticks);
                if (position.distanceToSqr(body) < Math.pow(radius(planet, true), 2) * 8) {
                    focus = planet.id;
                    Vec3 direction = velocity.lengthSqr() > .001
                            ? velocity.normalize().scale(-1)
                            : position.subtract(body).normalize();
                    position = direction.scale(radius(planet, false) * 16);
                    return null;
                }
            }
            return null;
        }
        Arrival stationArrival = null;
        double stationDistance = 10000;
        for (Planet planet : galaxy.planets.values()) {
            if (planet.id != center.id && planet.parent != center.id) continue;
            Vec3 body =
                    planet.id == center.id ? Vec3.ZERO : bodyPosition(planet, galaxy.stars.get(star), center, ticks);
            if (planet.landable() && position.distanceToSqr(body) < .5 * Math.pow(radius(planet, false), 2))
                return new Arrival(planet.id, 0);
            List<Map.Entry<Long, Station>> stations = stations(galaxy, planet.id);
            for (int index = 0; index < stations.size(); index++) {
                Vec3 stationPosition = stationPosition(planet, body, index, stations.size());
                double distance = position.distanceToSqr(stationPosition);
                if (distance < stationDistance) {
                    stationDistance = distance;
                    stationArrival = new Arrival(planet.id, stations.get(index).getKey());
                }
            }
        }
        if (stationArrival != null) return stationArrival;
        if (position.lengthSqr() > Math.pow(radius(center, false) * 16, 2)) {
            Vec3 direction = velocity.lengthSqr() > .001 ? velocity.normalize() : position.normalize();
            position = bodyPosition(center, galaxy.stars.get(star), null, ticks)
                    .add(direction.scale(radius(center, true) * 10));
            velocity = Vec3.ZERO;
            focus = -1;
        }
        return null;
    }

    public static List<Map.Entry<Long, Station>> stations(GalaxyData galaxy, int planet) {
        return galaxy.stations.entrySet().stream()
                .filter(entry -> entry.getValue().deployed
                        && entry.getValue().attachedTo == null
                        && entry.getValue().warpEta == null
                        && entry.getValue().orbitPlanet == planet)
                .sorted(Map.Entry.comparingByKey())
                .toList();
    }

    public static Vec3 stationPosition(Planet planet, Vec3 body, int index, int count) {
        double angle = index * Math.PI * 2 / Math.max(1, count);
        return body.add(Math.cos(angle) * radius(planet, false) * 2, 0, Math.sin(angle) * radius(planet, false) * 2);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("star", star);
        tag.putInt("focus", focus);
        tag.putDouble("x", position.x);
        tag.putDouble("y", position.y);
        tag.putDouble("z", position.z);
        tag.putDouble("vx", velocity.x);
        tag.putDouble("vy", velocity.y);
        tag.putDouble("vz", velocity.z);
        tag.putFloat("yaw", yaw);
        tag.putBoolean("rcs", rcs);
        if (orbital) {
            tag.putBoolean("orbital", true);
            tag.putInt("reference", reference);
            tag.putLong("tick", tick);
            tag.putDouble("qx", attitude.x);
            tag.putDouble("qy", attitude.y);
            tag.putDouble("qz", attitude.z);
            tag.putDouble("qw", attitude.w);
            tag.putDouble("spin_pitch", spin.x);
            tag.putDouble("spin_yaw", spin.y);
            tag.putDouble("spin_roll", spin.z);
            tag.putBoolean("assist", assist);
            tag.putBoolean("circling", circling);
            tag.putBoolean("burning", burning);
            if (fuel >= 0) tag.putInt("fuel", fuel);
            if (site != FlightInstruments.Site.NONE) tag.putInt("site", site.ordinal());
            if (route != null) {
                CompoundTag course = new CompoundTag();
                course.putInt("origin", route.origin());
                course.putInt("planet", route.planet());
                if (route.home() != 0) course.putLong("home", route.home());
                if (route.station() != 0) course.putLong("station", route.station());
                if (route.returning()) course.putBoolean("returning", true);
                if (!lane.equals(Vec3.ZERO)) {
                    course.putDouble("lane_x", lane.x);
                    course.putDouble("lane_y", lane.y);
                    course.putDouble("lane_z", lane.z);
                }
                tag.put("route", course);
            }
            if (landing != null) {
                CompoundTag spot = new CompoundTag();
                spot.putInt("planet", landing.planet());
                spot.putDouble("x", landing.x());
                spot.putDouble("z", landing.z());
                tag.put("landing", spot);
            }
            if (orbit != null) {
                CompoundTag path = new CompoundTag();
                path.putInt("planet", orbit.planet());
                path.putDouble("low", orbit.low());
                path.putDouble("high", orbit.high());
                tag.put("orbit", path);
            }
            if (target != null) {
                CompoundTag goal = new CompoundTag();
                goal.putInt("planet", target.planet());
                goal.putLong("station", target.station());
                goal.putDouble("gap", target.gap());
                goal.putDouble("closing", target.closing());
                goal.putBoolean("slowing", target.slowing());
                tag.put("target", goal);
            }
        }
        return tag;
    }

    public static SpaceNavigation load(CompoundTag tag) {
        SpaceNavigation result = new SpaceNavigation();
        result.star = tag.getIntOr("star", 0);
        result.focus = tag.getIntOr("focus", 0);
        result.position = new Vec3(tag.getDoubleOr("x", 0D), tag.getDoubleOr("y", 0D), tag.getDoubleOr("z", 0D));
        result.velocity = new Vec3(tag.getDoubleOr("vx", 0D), tag.getDoubleOr("vy", 0D), tag.getDoubleOr("vz", 0D));
        result.yaw = tag.getFloatOr("yaw", 0F);
        result.rcs = tag.getBooleanOr("rcs", false);
        result.orbital = tag.getBooleanOr("orbital", false);
        if (result.orbital) {
            result.reference = tag.getIntOr("reference", 0);
            result.tick = tag.getLongOr("tick", 0L);
            result.attitude = OrbitalMotion.attitude(
                    tag.getDoubleOr("qx", 0D),
                    tag.getDoubleOr("qy", 0D),
                    tag.getDoubleOr("qz", 0D),
                    tag.getDoubleOr("qw", 0D),
                    result.yaw);
            result.spin = new Vec3(
                    tag.getDoubleOr("spin_pitch", 0D),
                    tag.getDoubleOr("spin_yaw", 0D),
                    tag.getDoubleOr("spin_roll", 0D));
            result.assist = !tag.contains("assist") || tag.getBooleanOr("assist", false);
            result.circling = tag.getBooleanOr("circling", false);
            result.burning = tag.getBooleanOr("burning", false);
            result.fuel = tag.contains("fuel") ? tag.getIntOr("fuel", 0) : -1;
            result.site = FlightInstruments.Site.of(tag.getIntOr("site", 0));
            if (tag.contains("route")) {
                CompoundTag course = tag.getCompoundOrEmpty("route");
                result.route = new Route(
                        course.getIntOr("origin", 0),
                        course.getLongOr("home", 0L),
                        course.getIntOr("planet", 0),
                        course.getLongOr("station", 0L),
                        course.getBooleanOr("returning", false));
                result.lane = new Vec3(
                        course.getDoubleOr("lane_x", 0D),
                        course.getDoubleOr("lane_y", 0D),
                        course.getDoubleOr("lane_z", 0D));
            }
            if (tag.contains("landing")) {
                CompoundTag spot = tag.getCompoundOrEmpty("landing");
                result.landing =
                        new Landing(spot.getIntOr("planet", 0), spot.getDoubleOr("x", 0D), spot.getDoubleOr("z", 0D));
            }
            if (tag.contains("orbit")) {
                CompoundTag path = tag.getCompoundOrEmpty("orbit");
                result.orbit = new OrbitalMotion.Orbit(
                        path.getIntOr("planet", 0), path.getDoubleOr("low", 0D), path.getDoubleOr("high", 0D));
            }
            if (tag.contains("target")) {
                CompoundTag goal = tag.getCompoundOrEmpty("target");
                result.target = new OrbitalMotion.Target(
                        goal.getIntOr("planet", 0),
                        goal.getLongOr("station", 0L),
                        goal.getDoubleOr("gap", 0D),
                        goal.getDoubleOr("closing", 0D),
                        goal.getBooleanOr("slowing", false));
            }
        }
        return result;
    }
}
