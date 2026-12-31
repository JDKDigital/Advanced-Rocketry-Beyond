package advRocketry.rocket;

import java.util.function.UnaryOperator;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RocketAttitude {
    public static final float FLAT = 90;
    static final double MIN_UPRIGHT_HEIGHT = 14;
    static final double FLIP_DISTANCE = 45;
    static final float MAX_STEP = 4;
    private static final double ASCENT_DISTANCE = 160;

    private RocketAttitude() {}

    static float ascent(double y, double launchY, double transferY) {
        double span = Math.max(1, Math.min(ASCENT_DISTANCE, (transferY - launchY) * .6));
        return FLAT * smooth((y - transferY + span) / span);
    }

    static float descent(double height, double uprightHeight) {
        return FLAT * smooth((height - Math.max(MIN_UPRIGHT_HEIGHT, uprightHeight)) / FLIP_DISTANCE);
    }

    static float step(float current, float target) {
        return current + Mth.clamp(target - current, -MAX_STEP, MAX_STEP);
    }

    static double landingSpeed(double height) {
        return Math.min(1, .05 + Math.sqrt(.04 * Math.max(0, height)));
    }

    static float heading(float yaw, float tilt) {
        return tilt <= 0 ? 0 : Mth.wrapDegrees(yaw) * Math.min(1, tilt / FLAT);
    }

    static Vec3 rotate(Vec3 local, float tilt, float heading) {
        return local.xRot((float) -Math.toRadians(tilt)).yRot((float) -Math.toRadians(heading));
    }

    static AABB bounds(AABB local, float tilt, float heading) {
        return bounds(local, corner -> rotate(corner, tilt, heading));
    }

    static AABB bounds(AABB local, UnaryOperator<Vec3> rotation) {
        AABB result = null;
        for (double x : new double[] {local.minX, local.maxX})
            for (double y : new double[] {local.minY, local.maxY})
                for (double z : new double[] {local.minZ, local.maxZ}) {
                    Vec3 corner = rotation.apply(new Vec3(x, y, z));
                    AABB point = new AABB(corner, corner);
                    result = result == null ? point : result.minmax(point);
                }
        return result;
    }

    private static float smooth(double value) {
        double t = Mth.clamp(value, 0, 1);
        return (float) (t * t * (3 - 2 * t));
    }
}
