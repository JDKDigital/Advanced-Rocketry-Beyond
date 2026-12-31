package advRocketry.rocket.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.client.Submit;
import advRocketry.client.effects.EffectGeometry;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.client.effects.EffectRenderTypes;
import advRocketry.client.effects.ShaderCompatibility;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.SpaceNavigation;
import advRocketry.space.AtmosphereVisuals;
import advRocketry.space.GalaxyData;
import advRocketry.space.GalaxySync;
import advRocketry.space.Planet;
import advRocketry.space.client.OrbitFrame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ReentryGlow {
    private static final int COLUMNS = 32;
    private static final int ROWS = 14;
    private static final float WIDEST = .4f;
    private static final float GAP = .7f;
    private static final float OPACITY = .55f;
    private static final float OUTSIDE = 1.8f;
    private static final float SHAKE = .3f;

    private ReentryGlow() {}

    public static float heat(RocketEntity rocket) {
        Level level = rocket.level();
        if (rocket.flight() == 3) {
            OrbitFrame frame = frame(rocket, 0);
            if (frame == null || !frame.body().landable()) return 0;
            return AtmosphereVisuals.orbitHeat(
                    frame.body().atmosphere, frame.distance() / SpaceNavigation.radius(frame.body(), false));
        }
        if (rocket.flight() != 2 || rocket.tilt() <= 0) return 0;
        Planet planet = GalaxySync.clientPlanet(level.dimension().identifier());
        if (planet == null || planet.id == GalaxyData.SPACE_ID) return 0;
        int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, rocket.getBlockX(), rocket.getBlockZ());
        return AtmosphereVisuals.descentHeat(planet.atmosphere, rocket.getY() - ground);
    }

    static float air(RocketEntity rocket) {
        if (!rocket.protectedFlight()) return 1;
        if (rocket.flight() == 3) {
            OrbitFrame frame = frame(rocket, 0);
            if (frame == null || !frame.body().landable()) return 0;
            return AtmosphereVisuals.orbitDensity(
                    frame.body().atmosphere, frame.distance() / SpaceNavigation.radius(frame.body(), false));
        }
        Planet planet = GalaxySync.clientPlanet(rocket.level().dimension().identifier());
        if (planet == null) return 1;
        if (planet.id == GalaxyData.SPACE_ID) return 0;
        return AtmosphereVisuals.densityAtHeight(planet.atmosphere, rocket.flight() == 2 ? 0 : rocket.getY());
    }

    @Nullable
    private static OrbitFrame frame(RocketEntity rocket, float partialTick) {
        return OrbitFrame.of(rocket, rocket.level().getGameTime() + (double) partialTick);
    }

    static float shake(RocketEntity rocket, float partialTick, int axis) {
        if (AdvancedRocketryConfig.reducedMotion()) return 0;
        double time = rocket.level().getGameTime() % 72000 + (double) partialTick;
        return heat(rocket) * SHAKE * (float) (Math.sin(time * (2.3 + axis * .7)) * Math.cos(time * 1.1 + axis));
    }

    static void render(RocketEntity rocket, float partialTick, PoseStack pose, SubmitNodeCollector collector) {
        var profile = EffectProfiles.get("rocket");
        if (ShaderCompatibility.shadowPass() || !EffectGeometry.visible(rocket.position(), profile)) return;
        float heat = heat(rocket);
        if (heat < .02f || !EffectGeometry.reserve()) return;
        boolean textured = ShaderCompatibility.shaderPackActive();
        double time = EffectGeometry.time(rocket.level(), partialTick, profile);
        var hull = rocket.getBoundingBox();
        float radius = (float) Math.hypot(hull.getXsize(), hull.getZsize()) / 2 + GAP;
        float height = (float) hull.getYsize() / 2 + GAP;
        var middle = hull.getCenter().subtract(rocket.position());
        pose.pushPose();
        pose.translate(middle.x, middle.y, middle.z);
        OrbitFrame frame = rocket.flight() == 3 ? frame(rocket, partialTick) : null;
        Vector3f eye = Minecraft.getInstance()
                .gameRenderer
                .getMainCamera()
                .position()
                .subtract(rocket.getPosition(partialTick).add(middle))
                .toVector3f();
        if (frame != null) {
            Quaternionf upright = new Quaternionf(frame.upright());
            pose.mulPose(upright);
            upright.conjugate().transform(eye);
        }
        if (Math.hypot(eye.x, eye.z) > radius || Math.abs(eye.y) > height) heat *= OUTSIDE;
        float strength = heat;
        Submit.draw(
                collector,
                pose,
                textured ? EffectRenderTypes.EMISSIVE_HAZE : EffectRenderTypes.GLOW,
                (local, vertices) -> {
                    for (int row = 0; row < ROWS; row++)
                        for (int column = 0; column < COLUMNS; column++) {
                            vertex(local, vertices, column, row, radius, height, strength, time, eye, textured);
                            vertex(local, vertices, column, row + 1, radius, height, strength, time, eye, textured);
                            vertex(local, vertices, column + 1, row + 1, radius, height, strength, time, eye, textured);
                            vertex(local, vertices, column + 1, row, radius, height, strength, time, eye, textured);
                        }
                });
        pose.popPose();
    }

    private static void vertex(
            PoseStack pose,
            VertexConsumer vertices,
            int column,
            int row,
            float radius,
            float height,
            float heat,
            double time,
            Vector3f eye,
            boolean textured) {
        float along = row / (float) ROWS;
        double around = (column % COLUMNS) * Math.PI * 2 / COLUMNS;
        float trail = Math.max(0, (along - WIDEST) / (1 - WIDEST));
        double front = Math.min(1, along / WIDEST) * Math.PI / 2;
        float flicker = (float) (.75
                + .15 * Math.sin(around * 3 + time * .9 - along * 9)
                + .1 * Math.sin(around * 7 - time * 1.7 - along * 14));
        double wide = radius * Math.sin(front) * (1 - .45 * trail);
        double y = trail > 0 ? trail * (height + radius * 1.6) * (.8 + .4 * flicker) : -height * Math.cos(front);
        Vector3f point = new Vector3f((float) (Math.cos(around) * wide), (float) y, (float) (Math.sin(around) * wide));
        Vector3f normal = new Vector3f((float) (Math.cos(around) * Math.sin(front)), (float) -Math.cos(front), (float)
                (Math.sin(around) * Math.sin(front)));
        float facing = Math.abs(normal.dot(new Vector3f(eye).sub(point).normalize()));
        float shape = trail > 0 ? (float) Math.pow(1 - trail, 1.5) : .45f + .55f * along / WIDEST;
        float alpha = heat * OPACITY * flicker * shape * facing * facing;
        float cool = Mth.clamp(along * 1.4f, 0, 1);
        vertices.addVertex(pose.last().pose(), point.x, point.y, point.z)
                .setColor(1, Mth.lerp(cool, .8f, .28f), Mth.lerp(cool, .5f, .06f), Mth.clamp(alpha, 0, 1));
        if (textured)
            vertices.setUv(.5f, .5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightCoordsUtil.FULL_BRIGHT)
                    .setNormal(pose.last(), normal.x, normal.y, normal.z);
    }
}
