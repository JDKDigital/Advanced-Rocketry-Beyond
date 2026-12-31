package advRocketry.rocket;

import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class HullClearance {
    private static final double SUBSTEP = .5;
    private static final double TOLERANCE = .02;
    private static final double BLOCK_RADIUS = Math.sqrt(3);

    private final int width;
    private final int height;
    private final int depth;
    private final BitSet cells;
    private final AABB hull;
    final double radius;

    record Pose(Vec3 position, float tilt, float yaw) {
        private Vec3 rotate(Vec3 local) {
            return RocketAttitude.rotate(local, tilt, RocketAttitude.heading(yaw, tilt));
        }

        private Pose toward(Pose end, double share) {
            return new Pose(position.lerp(end.position, share), (float) Mth.lerp(share, tilt, end.tilt), (float)
                    Mth.lerp(share, yaw, end.yaw));
        }
    }

    HullClearance(RocketStructure structure) {
        int width = structure.width, height = structure.height, depth = structure.depth;
        for (RocketStructure.Cell cell : structure.cells) {
            width = Math.max(width, cell.position().getX() + 1);
            height = Math.max(height, cell.position().getY() + 1);
            depth = Math.max(depth, cell.position().getZ() + 1);
        }
        this.width = width;
        this.height = height;
        this.depth = depth;
        cells = new BitSet(width * height * depth);
        for (RocketStructure.Cell cell : structure.cells) {
            BlockPos pos = cell.position();
            if (pos.getX() >= 0 && pos.getY() >= 0 && pos.getZ() >= 0)
                cells.set(index(pos.getX(), pos.getY(), pos.getZ()));
        }
        double left = -structure.width / 2d, back = -structure.depth / 2d;
        hull = new AABB(left, 0, back, left + width, height, back + depth);
        radius = Math.sqrt(
                square(Math.max(-hull.minX, hull.maxX)) + square(height) + square(Math.max(-hull.minZ, hull.maxZ)));
    }

    boolean strikes(ServerLevel level, Pose from, Pose to) {
        AABB reach = bounds(from).minmax(bounds(to)).inflate(arc(from, to));
        if (!nearBlocks(level, reach)) return false;
        int steps = Math.max(1, Mth.ceil((arc(from, to) + from.position.distanceTo(to.position)) / SUBSTEP));
        for (int step = 1; step <= steps; step++)
            if (overlaps(level, from.toward(to, (double) step / steps))) return true;
        return false;
    }

    boolean overlaps(ServerLevel level, Pose pose) {
        AABB bounds = bounds(pose);
        Vec3 right = pose.rotate(new Vec3(1, 0, 0));
        Vec3 up = pose.rotate(new Vec3(0, 1, 0));
        Vec3 forward = pose.rotate(new Vec3(0, 0, 1));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(bounds.minX); x <= Mth.floor(bounds.maxX); x++)
            for (int z = Mth.floor(bounds.minZ); z <= Mth.floor(bounds.maxZ); z++) {
                LevelChunk chunk = chunk(level, x, z);
                if (chunk == null) continue;
                int top = Math.min(
                        Mth.floor(bounds.maxY), chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15));
                for (int y = Math.max(level.getMinY(), Mth.floor(bounds.minY)); y <= top; y++) {
                    Vec3 center = local(new Vec3(x + .5, y + .5, z + .5), pose, right, up, forward);
                    if (hull.distanceToSqr(center) > .75) continue;
                    if (!occupied(center, BLOCK_RADIUS / 2, BLOCK_RADIUS / 2, BLOCK_RADIUS / 2)) continue;
                    pos.set(x, y, z);
                    var state = chunk.getBlockState(pos);
                    if (state.isAir()) continue;
                    for (AABB box : state.getCollisionShape(level, pos).toAabbs())
                        if (touches(box.move(pos), pose, right, up, forward)) return true;
                }
            }
        return false;
    }

    private boolean touches(AABB box, Pose pose, Vec3 right, Vec3 up, Vec3 forward) {
        Vec3 center = local(box.getCenter(), pose, right, up, forward);
        Vec3 half = new Vec3(box.getXsize() / 2, box.getYsize() / 2, box.getZsize() / 2);
        double reachX = spread(right, half), reachY = spread(up, half), reachZ = spread(forward, half);
        for (int x = low(center.x - reachX - hull.minX); x <= high(center.x + reachX - hull.minX, width); x++)
            for (int y = low(center.y - reachY); y <= high(center.y + reachY, height); y++)
                for (int z = low(center.z - reachZ - hull.minZ); z <= high(center.z + reachZ - hull.minZ, depth); z++) {
                    if (!cells.get(index(x, y, z))) continue;
                    Vec3 offset = center.subtract(hull.minX + x + .5, y + .5, hull.minZ + z + .5);
                    if (!separated(offset, half, right, up, forward)) return true;
                }
        return false;
    }

    private boolean occupied(Vec3 center, double reachX, double reachY, double reachZ) {
        for (int x = low(center.x - reachX - hull.minX); x <= high(center.x + reachX - hull.minX, width); x++)
            for (int y = low(center.y - reachY); y <= high(center.y + reachY, height); y++)
                for (int z = low(center.z - reachZ - hull.minZ); z <= high(center.z + reachZ - hull.minZ, depth); z++)
                    if (cells.get(index(x, y, z))) return true;
        return false;
    }

    private static boolean separated(Vec3 offset, Vec3 half, Vec3 right, Vec3 up, Vec3 forward) {
        Vec3[] block = {
            new Vec3(right.x, up.x, forward.x), new Vec3(right.y, up.y, forward.y), new Vec3(right.z, up.z, forward.z)
        };
        Vec3[] cell = {new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)};
        for (Vec3 axis : cell) if (separated(axis, offset, half, block)) return true;
        for (Vec3 axis : block) if (separated(axis, offset, half, block)) return true;
        for (Vec3 first : cell)
            for (Vec3 second : block) {
                Vec3 axis = first.cross(second);
                if (axis.lengthSqr() > 1e-6 && separated(axis.normalize(), offset, half, block)) return true;
            }
        return false;
    }

    private static boolean separated(Vec3 axis, Vec3 offset, Vec3 half, Vec3[] block) {
        double cell = (Math.abs(axis.x) + Math.abs(axis.y) + Math.abs(axis.z)) / 2;
        double box = Math.abs(axis.dot(block[0])) * half.x
                + Math.abs(axis.dot(block[1])) * half.y
                + Math.abs(axis.dot(block[2])) * half.z;
        return Math.abs(axis.dot(offset)) >= cell + box - TOLERANCE;
    }

    private boolean nearBlocks(ServerLevel level, AABB reach) {
        if (reach.minY > level.getMaxY() + 1) return false;
        for (int x = Mth.floor(reach.minX); x <= Mth.floor(reach.maxX); x++)
            for (int z = Mth.floor(reach.minZ); z <= Mth.floor(reach.maxZ); z++) {
                LevelChunk chunk = chunk(level, x, z);
                if (chunk != null && chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) + 1 >= reach.minY)
                    return true;
            }
        return false;
    }

    private AABB bounds(Pose pose) {
        return RocketAttitude.bounds(hull, pose::rotate).move(pose.position);
    }

    private double arc(Pose from, Pose to) {
        double heading = RocketAttitude.heading(to.yaw, to.tilt) - RocketAttitude.heading(from.yaw, from.tilt);
        return Math.toRadians(Math.abs(to.tilt - from.tilt) + Math.abs(heading)) * radius;
    }

    private static LevelChunk chunk(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
    }

    private static Vec3 local(Vec3 world, Pose pose, Vec3 right, Vec3 up, Vec3 forward) {
        Vec3 offset = world.subtract(pose.position);
        return new Vec3(offset.dot(right), offset.dot(up), offset.dot(forward));
    }

    private static double spread(Vec3 axis, Vec3 half) {
        return Math.abs(axis.x) * half.x + Math.abs(axis.y) * half.y + Math.abs(axis.z) * half.z;
    }

    private int index(int x, int y, int z) {
        return (y * depth + z) * width + x;
    }

    private static int low(double value) {
        return Math.max(0, Mth.floor(value));
    }

    private static int high(double value, int size) {
        return Math.min(size - 1, Mth.floor(value));
    }

    private static double square(double value) {
        return value * value;
    }
}
