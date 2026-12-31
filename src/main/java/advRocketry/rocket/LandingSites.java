package advRocketry.rocket;

import advRocketry.orbit.LandingPadBlockEntity;
import advRocketry.orbit.Station;
import advRocketry.space.GalaxyData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

final class LandingSites {
    record Site(double x, double z, @Nullable BlockPos pad) {}

    private record Request(long station, int since, int renewed, int next) {}

    private record Lease(ResourceKey<Level> level, Station station, Site site, double half, int until) {}

    private static final int CHECK_TICKS = 20;
    private static final int LEASE_TICKS = 40;
    private static final int SITE_TICKS = 200;
    private static final int RINGS = 4;
    private static final int GAP = 2;

    private final Map<UUID, Request> requests = new HashMap<>();
    private final Map<UUID, Lease> leases = new HashMap<>();

    boolean waiting(RocketEntity rocket, int now) {
        Request request = requests.get(rocket.getUUID());
        if (request == null || now - request.renewed > LEASE_TICKS || now >= request.next) return false;
        requests.put(rocket.getUUID(), new Request(request.station, request.since, now, request.next));
        return true;
    }

    boolean holds(RocketEntity rocket, int now) {
        Request request = requests.get(rocket.getUUID());
        return request != null && now - request.renewed <= LEASE_TICKS;
    }

    void release(UUID ship) {
        requests.remove(ship);
        leases.remove(ship);
    }

    int leased() {
        return leases.size();
    }

    int requested() {
        return requests.size();
    }

    boolean reserved(UUID ship) {
        return leases.containsKey(ship);
    }

    @Nullable
    Site reserve(RocketEntity rocket, ServerLevel level, @Nullable Station station, double x, double z, int now) {
        Site site = choose(rocket, level, station, x, z, now);
        if (site != null)
            leases.put(
                    rocket.getUUID(),
                    new Lease(level.dimension(), station, site, half(rocket.structure), now + SITE_TICKS));
        return site;
    }

    @Nullable
    Site choose(RocketEntity rocket, ServerLevel level, @Nullable Station station, double x, double z, int now) {
        requests.values().removeIf(request -> now - request.renewed > LEASE_TICKS);
        leases.values().removeIf(lease -> now > lease.until);
        boolean linked = linked(rocket, level);
        if (linked) {
            x = rocket.overrideX;
            z = rocket.overrideZ;
        }
        Lease own = leases.get(rocket.getUUID());
        Site site = own != null
                        && own.level == level.dimension()
                        && own.station == station
                        && (!linked || own.site.x == x && own.site.z == z)
                        && (own.site.pad == null
                                || level.getChunkAt(own.site.pad).getBlockEntity(own.site.pad)
                                        instanceof LandingPadBlockEntity)
                        && clear(rocket, level, own.site.x, own.site.z)
                ? own.site
                : linked
                        ? clear(rocket, level, x, z) ? new Site(x, z, null) : null
                        : station == null ? ground(rocket, level, x, z) : station(rocket, level, station, x, z, now);
        if (site != null) release(rocket.getUUID());
        else {
            leases.remove(rocket.getUUID());
            Request request = requests.get(rocket.getUUID());
            long target = station == null || linked ? 0 : station.id;
            int since = request == null || request.station != target ? now : request.since;
            requests.put(rocket.getUUID(), new Request(target, since, now, now + CHECK_TICKS));
        }
        return site;
    }

    private static boolean linked(RocketEntity rocket, ServerLevel level) {
        return rocket.overridePlanet == GalaxyData.get(level.getServer()).planet(level).id;
    }

    @Nullable
    private Site station(RocketEntity rocket, ServerLevel level, Station station, double x, double z, int now) {
        BlockPos center = new BlockPos(station.x, station.y, station.z);
        List<BlockPos> pads = new ArrayList<>();
        for (long saved : station.landingPads.keySet()) {
            BlockPos pad = BlockPos.of(saved);
            level.getChunkAt(pad);
            if (level.getBlockEntity(pad) instanceof LandingPadBlockEntity) pads.add(pad);
        }
        BlockPos chosen = rocket.navigation == null || rocket.navigation.route == null
                ? null
                : rocket.selectedLandingPad(station.id);
        pads.sort(Comparator.comparing((BlockPos pad) -> !pad.equals(chosen))
                .thenComparingDouble(pad -> pad.distSqr(center)));
        List<Site> free = new ArrayList<>();
        if (pads.isEmpty()) free.add(new Site(x, z, null));
        for (BlockPos pad : pads) free.add(new Site(pad.getX() + .5, pad.getZ() + .5, pad));
        free.removeIf(site -> !clear(rocket, level, site.x, site.z));
        return free.size() > ahead(rocket.getUUID(), station.id, now) ? free.getFirst() : null;
    }

    private long ahead(UUID ship, long station, int now) {
        Request own = requests.get(ship);
        int since = own == null || own.station != station ? now : own.since;
        return requests.entrySet().stream()
                .filter(entry -> entry.getValue().station == station
                        && !entry.getKey().equals(ship)
                        && (entry.getValue().since < since
                                || entry.getValue().since == since
                                        && entry.getKey().compareTo(ship) < 0))
                .count();
    }

    @Nullable
    private Site ground(RocketEntity rocket, ServerLevel level, double x, double z) {
        if (clear(rocket, level, x, z)) return new Site(x, z, null);
        int step = Math.max(rocket.structure.width, rocket.structure.depth) + GAP;
        List<Site> sites = new ArrayList<>();
        for (int east = -RINGS; east <= RINGS; east++)
            for (int south = -RINGS; south <= RINGS; south++)
                if (east != 0 || south != 0) sites.add(new Site(x + east * step, z + south * step, null));
        sites.sort(Comparator.comparingDouble(site -> Math.hypot(site.x - x, site.z - z)));
        for (Site site : sites)
            if (level.getWorldBorder().isWithinBounds(site.x, site.z) && clear(rocket, level, site.x, site.z))
                return site;
        return null;
    }

    boolean clear(RocketEntity rocket, ServerLevel level, double x, double z) {
        double half = half(rocket.structure);
        if (leases.entrySet().stream()
                .anyMatch(entry -> !entry.getKey().equals(rocket.getUUID())
                        && entry.getValue().level == level.dimension()
                        && overlaps(
                                entry.getValue().site.x, entry.getValue().site.z, entry.getValue().half, x, z, half)))
            return false;
        if (RocketEntity.loaded(level.getServer())
                .anyMatch(ship -> ship != rocket
                        && ship.level() == level
                        && ship.flight() != 3
                        && overlaps(ship.getX(), ship.getZ(), half(ship.structure), x, z, half))) return false;
        int reach = reach(rocket);
        for (int chunkX = SectionPos.blockToSectionCoord(x - reach);
                chunkX <= SectionPos.blockToSectionCoord(x + reach);
                chunkX++)
            for (int chunkZ = SectionPos.blockToSectionCoord(z - reach);
                    chunkZ <= SectionPos.blockToSectionCoord(z + reach);
                    chunkZ++)
                if (TransferSaves.savedShip(
                        level,
                        new ChunkPos(chunkX, chunkZ),
                        ship -> !ship.id().equals(rocket.getUUID())
                                && ship.flight() != 3
                                && overlaps(ship.x(), ship.z(), half(ship.structure()), x, z, half))) return false;
        return true;
    }

    static int reach(RocketEntity rocket) {
        return (int) Math.ceil(half(rocket.structure) + LaunchPad.ROCKET_SIZE);
    }

    private static double half(RocketStructure ship) {
        return Math.max(ship.width, ship.depth) / 2d;
    }

    private static boolean overlaps(double shipX, double shipZ, double shipHalf, double x, double z, double half) {
        double reach = half + shipHalf;
        return Math.abs(shipX - x) < reach && Math.abs(shipZ - z) < reach;
    }
}
