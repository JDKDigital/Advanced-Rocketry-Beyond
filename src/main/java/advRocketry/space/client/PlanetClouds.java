package advRocketry.space.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.client.effects.EffectPipelines;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.space.Planet;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Sphere-projected procedural cloud bands, independent of the surface texture. */
public final class PlanetClouds {
    private PlanetClouds() {}

    public static void render(PoseStack pose, Planet planet, float size, float alpha) {
        var profile = EffectProfiles.get("planet");
        if (!profile.enabled() || size < 1 || AdvancedRocketryConfig.effectDetail() == 0) return;
        var state = PlanetSkyState.resolve(planet, 80, 0, 0, 0, .8f);
        if (state.coverage() <= .001) return;
        var tint = planet.sky.clouds().color() < 0
                ? state.cloudColor()
                : SkyDraw.rgb(planet.sky.clouds().color());
        float coverage = state.coverage();
        float seed = (float) Math.floorMod(planet.id + planet.sky.seed(), 997);
        float motion = AdvancedRocketryConfig.reducedMotion()
                ? 0f
                : planet.sky.clouds().speed();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(pose.last().pose(), -size, 99.85f, -size).setUv(0, 0);
        buffer.addVertex(pose.last().pose(), size, 99.85f, -size).setUv(1, 0);
        buffer.addVertex(pose.last().pose(), size, 99.85f, size).setUv(1, 1);
        buffer.addVertex(pose.last().pose(), -size, 99.85f, size).setUv(0, 1);
        SkyDraw.color(1, 1, 1, alpha * profile.opacity() * .4f);
        SkyDraw.with(EffectPipelines.PLANET_CLOUDS)
                .uniform(
                        "CloudData",
                        32,
                        builder -> builder.putVec4((float) tint.x, (float) tint.y, (float) tint.z, 0)
                                .putVec4(coverage, seed, motion, 0))
                .draw(buffer.buildOrThrow());
        SkyDraw.reset();
    }
}
