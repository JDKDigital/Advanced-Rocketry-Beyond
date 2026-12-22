package advRocketry.orbit;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;

public final class Station {
    public static final int DEFAULT_RADIUS = 128;
    public static final float DEFAULT_ALTITUDE = 4;
    private static final String[] AXES = {"x", "y", "z"};

    public long id;
    public UUID owner;
    public boolean deployed;
    public Long attachedTo;
    public long deployedTime;
    public int orbitPlanet = -1;
    public int x;
    public int y;
    public int z;
    public int radius = DEFAULT_RADIUS;
    public float altitude = DEFAULT_ALTITUDE;
    public int targetAltitude = (int) DEFAULT_ALTITUDE;
    public Double gravity;
    public int targetGravity = 100;
    public boolean anchored;
    public final double[] rotationVelocity = new double[3];
    public final double[] rotationAngle = new double[3];
    public final int[] targetRotation = new int[3];
    public long rotationTime;
    public int fuel;
    public long[] warpCores = new long[0];
    public Integer warpTarget;
    public Long warpEta;
    public int warpSource;
    public int warpDestination;
    public int lastWarpCost;
    public long lastWarpTime;
    public int[] knownPlanets = new int[0];
    public final Map<Long, String> landingPads = new LinkedHashMap<>();
    public final Map<Long, String> dockingPorts = new LinkedHashMap<>();
    public CompoundTag structure;

    public boolean inWarp() {
        return warpEta != null;
    }

    public double warpProgress(double time) {
        if (warpEta == null) return 0;
        return Math.clamp((time - lastWarpTime) / Math.max(1, warpEta - lastWarpTime), 0, 1);
    }

    public boolean free() {
        return deployed && attachedTo == null;
    }

    public boolean orbits(int planet) {
        return free() && orbitPlanet == planet;
    }

    public Station copy() {
        return load(save());
    }

    public CompoundTag save() {
        CompoundTag tag = snapshot();
        if (owner != null) tag.store("owner", UUIDUtil.CODEC, owner);
        tag.putLong("deployed_time", deployedTime);
        tag.putInt("fuel", fuel);
        tag.putInt("target_altitude", targetAltitude);
        tag.putInt("target_gravity", targetGravity);
        if (gravity != null) tag.putDouble("gravity", gravity);
        for (int axis = 0; axis < 3; axis++) tag.putInt("target_rotation_" + AXES[axis], targetRotation[axis]);
        tag.putLongArray("warp_cores", warpCores);
        tag.putInt("last_warp_cost", lastWarpCost);
        tag.putLong("last_warp_time", lastWarpTime);
        tag.put("landing_pads", positions(landingPads));
        tag.put("docking_ports", positions(dockingPorts));
        if (structure != null) tag.put("structure", structure.copy());
        return tag;
    }

    public CompoundTag snapshot() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("station_id", id);
        tag.putBoolean("deployed", deployed);
        if (attachedTo != null) tag.putLong("attached_to", attachedTo);
        tag.putInt("station_x", x);
        tag.putInt("station_y", y);
        tag.putInt("station_z", z);
        tag.putInt("station_radius", radius);
        tag.putInt("orbit_planet", orbitPlanet);
        tag.putFloat("orbital_altitude", altitude);
        tag.putBoolean("anchored", anchored);
        tag.putIntArray("known_planets", knownPlanets);
        if (warpTarget != null) tag.putInt("warp_target", warpTarget);
        if (warpEta != null) {
            tag.putLong("warp_eta", warpEta);
            tag.putInt("warp_source", warpSource);
            tag.putInt("warp_destination", warpDestination);
            tag.putLong("last_warp_time", lastWarpTime);
        }
        tag.putLong("rotation_time", rotationTime);
        for (int axis = 0; axis < 3; axis++) {
            tag.putDouble("rotation_angle_" + AXES[axis], rotationAngle[axis]);
            tag.putDouble("rotation_velocity_" + AXES[axis], rotationVelocity[axis]);
        }
        return tag;
    }

    public static Station load(CompoundTag tag) {
        Station station = new Station();
        station.id = tag.getLongOr("station_id", 0L);
        station.owner = tag.read("owner", UUIDUtil.CODEC).orElse(null);
        station.deployed = tag.getBooleanOr("deployed", false);
        if (tag.contains("attached_to")) station.attachedTo = tag.getLongOr("attached_to", 0L);
        station.deployedTime = tag.getLongOr("deployed_time", 0L);
        if (tag.contains("orbit_planet")) station.orbitPlanet = tag.getIntOr("orbit_planet", 0);
        station.x = tag.getIntOr("station_x", 0);
        station.y = tag.getIntOr("station_y", 0);
        station.z = tag.getIntOr("station_z", 0);
        if (tag.contains("station_radius")) station.radius = tag.getIntOr("station_radius", 0);
        if (tag.contains("orbital_altitude")) station.altitude = tag.getFloatOr("orbital_altitude", 0F);
        if (tag.contains("target_altitude")) station.targetAltitude = tag.getIntOr("target_altitude", 0);
        if (tag.contains("gravity")) station.gravity = tag.getDoubleOr("gravity", 0D);
        if (tag.contains("target_gravity")) station.targetGravity = tag.getIntOr("target_gravity", 0);
        station.anchored = tag.getBooleanOr("anchored", false);
        for (int axis = 0; axis < 3; axis++) {
            station.rotationVelocity[axis] = tag.getDoubleOr("rotation_velocity_" + AXES[axis], 0D);
            station.rotationAngle[axis] = tag.getDoubleOr("rotation_angle_" + AXES[axis], 0D);
            station.targetRotation[axis] = tag.getIntOr("target_rotation_" + AXES[axis], 0);
        }
        station.rotationTime = tag.getLongOr("rotation_time", 0L);
        station.fuel = tag.getIntOr("fuel", 0);
        station.warpCores = tag.getLongArray("warp_cores").orElse(new long[0]);
        if (tag.contains("warp_target")) station.warpTarget = tag.getIntOr("warp_target", 0);
        if (tag.contains("warp_eta")) {
            station.warpEta = tag.getLongOr("warp_eta", 0L);
            station.warpSource = tag.getIntOr("warp_source", 0);
            station.warpDestination = tag.getIntOr("warp_destination", 0);
        }
        station.lastWarpCost = tag.getIntOr("last_warp_cost", 0);
        station.lastWarpTime = tag.getLongOr("last_warp_time", 0L);
        station.knownPlanets = tag.getIntArray("known_planets").orElse(new int[0]);
        read(tag.getCompoundOrEmpty("landing_pads"), station.landingPads);
        read(tag.getCompoundOrEmpty("docking_ports"), station.dockingPorts);
        if (tag.contains("structure"))
            station.structure = tag.getCompoundOrEmpty("structure").copy();
        return station;
    }

    public boolean knows(int planet) {
        return Arrays.stream(knownPlanets).anyMatch(known -> known == planet);
    }

    private static CompoundTag positions(Map<Long, String> entries) {
        CompoundTag tag = new CompoundTag();
        entries.forEach((pos, value) -> tag.putString(Long.toString(pos), value));
        return tag;
    }

    private static void read(CompoundTag tag, Map<Long, String> entries) {
        for (String key : tag.keySet()) entries.put(Long.parseLong(key), tag.getStringOr(key, ""));
    }
}
