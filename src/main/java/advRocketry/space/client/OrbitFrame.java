package advRocketry.space.client;

import advRocketry.rocket.OrbitalMotion;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.SpaceNavigation;
import advRocketry.space.GalaxySync;
import advRocketry.space.Planet;
import advRocketry.space.Star;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.jspecify.annotations.Nullable;

public record OrbitFrame(Planet body, Quaterniond upright, Vec3 outward, Vec3 sun) {
    @Nullable
    public static OrbitFrame of(RocketEntity rocket, double ticks) {
        SpaceNavigation ship = rocket.navigation();
        if (ship == null || !ship.orbital()) return null;
        Planet focus = GalaxySync.clientPlanet(ship.focus);
        Planet body = GalaxySync.clientPlanet(ship.reference());
        if (focus == null || body == null) return null;
        Star star = GalaxySync.clientStar(ship.star);
        Vec3 center = body.id == focus.id ? Vec3.ZERO : SpaceNavigation.bodyPosition(body, star, focus, ticks);
        Vec3 offset = ship.position.subtract(center);
        Vec3 sun = SpaceNavigation.bodyPosition(focus, star, null, ticks)
                .add(center)
                .scale(-1)
                .normalize();
        return new OrbitFrame(body, OrbitalMotion.upright(offset), offset, sun);
    }

    public double distance() {
        return outward.length();
    }
}
