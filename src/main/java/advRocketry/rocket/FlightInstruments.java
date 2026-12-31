package advRocketry.rocket;

import advRocketry.space.Planet;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record FlightInstruments(double height, double climb, int heading) {
    private static final double EASY_SPEED = OrbitalMotion.MIN_APPROACH + 1;

    public enum Site {
        NONE,
        PREPARING,
        WAITING,
        READY;

        static Site of(int saved) {
            return saved >= 0 && saved < values().length ? values()[saved] : NONE;
        }
    }

    public static FlightInstruments read(SpaceNavigation ship, Planet body, Vec3 outward) {
        double distance = outward.length();
        double climb = distance < 1e-6 ? 0 : ship.velocity.dot(outward) / distance;
        return new FlightInstruments(
                Math.max(0, distance - OrbitalMotion.surface(body)),
                climb,
                Mth.floor(Mth.positiveModulo(ship.yaw + 180, 360)));
    }

    public static double stopping(double speed) {
        if (speed <= 0) return 0;
        double ticks = Math.ceil(speed / OrbitalMotion.BRAKE);
        return Math.max(0, (ticks - 1) * (speed - OrbitalMotion.BRAKE * ticks / 2));
    }

    public static boolean tooFast(OrbitalMotion.@Nullable Target target) {
        return target != null && target.closing() > EASY_SPEED && stopping(target.closing()) >= target.gap();
    }

    static int fuel(RocketEntity rocket) {
        int capacity = rocket.structure == null ? 0 : rocket.structure.capacity;
        return capacity <= 0 ? -1 : Math.clamp(Math.round(rocket.propellant * 100d / capacity), 0, 100);
    }
}
