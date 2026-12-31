package advRocketry.space;

import java.util.function.DoubleBinaryOperator;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class GroundSight {
    private static final int STEPS = 600;
    private static final int HALVINGS = 24;
    private static final double LEAST_STEP = 4;
    private static final double SHARE = .4;
    private static final double CLIMBING = 1000;

    private GroundSight() {}

    public static Vec3 place(double east, double height, double south, double radius) {
        double along = Math.hypot(east, south);
        double angle = along / radius, dip = Math.sin(angle / 2);
        double reach = along == 0 ? 0 : Math.sin(angle) * radius / along;
        return new Vec3(east * reach, height - 2 * radius * dip * dip, south * reach);
    }

    @Nullable
    public static Vec3 ground(Vec3 look, double radius, DoubleBinaryOperator heights) {
        Vec3 ray = look.normalize();
        double above = 0, gap = clearance(ray, 0, radius, heights);
        if (!(gap > 0)) return null;
        for (int step = 0; step < STEPS; step++) {
            double next = above + Math.max(LEAST_STEP, gap * SHARE);
            double left = clearance(ray, next, radius, heights);
            if (!Double.isFinite(left)) return null;
            if (left <= 0) return between(ray, above, next, radius, heights);
            if (left > gap && left > CLIMBING && ray.y >= 0) return null;
            above = next;
            gap = left;
        }
        return null;
    }

    private static Vec3 between(Vec3 ray, double above, double under, double radius, DoubleBinaryOperator heights) {
        for (int halving = 0; halving < HALVINGS; halving++) {
            double middle = (above + under) / 2;
            if (clearance(ray, middle, radius, heights) > 0) above = middle;
            else under = middle;
        }
        Vec3 flat = flat(ray.scale(under), radius);
        return new Vec3(flat.x, heights.applyAsDouble(flat.x, flat.z), flat.z);
    }

    private static double clearance(Vec3 ray, double length, double radius, DoubleBinaryOperator heights) {
        Vec3 point = ray.scale(length), flat = flat(point, radius);
        if (flat == null) return Double.NaN;
        return point.y - place(flat.x, heights.applyAsDouble(flat.x, flat.z), flat.z, radius).y;
    }

    @Nullable
    private static Vec3 flat(Vec3 point, double radius) {
        double reach = point.horizontalDistance();
        if (reach >= radius) return null;
        double scale = reach == 0 ? 0 : Math.asin(reach / radius) * radius / reach;
        return new Vec3(point.x * scale, 0, point.z * scale);
    }
}
