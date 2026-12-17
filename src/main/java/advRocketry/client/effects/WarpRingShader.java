package advRocketry.client.effects;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.client.Submit;
import advRocketry.orbit.WarpCoreLighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

/** Draws soft, additive halos around the travelling rings without changing world light. */
public final class WarpRingShader {
    private static final int SEGMENTS = 24;
    private static final RenderType HALO = RenderType.create(
            "adv_rocketry_warp_ring",
            RenderSetup.builder(EffectPipelines.WARP_RING)
                    .setOitPipelines(EffectPipelines.OIT_WARP_RING)
                    .createRenderSetup());

    private WarpRingShader() {}

    public static void render(SubmitNodeCollector collector, PoseStack pose, double time, boolean moving) {
        if (ShaderCompatibility.shaderPackActive() || !AdvancedRocketryConfig.advancedVfx()) return;
        Submit.draw(collector, pose, HALO, (local, vertices) -> halo(local, vertices, time, moving));
    }

    private static void halo(PoseStack pose, VertexConsumer vertices, double time, boolean moving) {
        double spill = moving ? WarpCoreLighting.ringPulse(time, 2) : .5;
        int spillColor = (int) (24 + 64 * spill) << 24 | 0x258fd9;
        socketGlow(pose, vertices, .424, .48 + spill * .07, false, spillColor);
        socketGlow(pose, vertices, 4.316, .23 + spill * .03, true, spillColor);
        for (int ring = 0; ring < WarpCoreLighting.RING_COUNT; ring++) {
            double pulse = moving ? WarpCoreLighting.ringPulse(time, ring) : .5;
            double height = WarpCoreLighting.ringHeight(time, ring);
            double radius = .39 + pulse * .055;
            double spread = .16 + pulse * .21;
            int color = (int) (225 * pulse) << 24 | 0x47bcff;
            for (int segment = 0; segment < SEGMENTS; segment++) {
                double a = segment * Math.TAU / SEGMENTS;
                double b = (segment + 1) * Math.TAU / SEGMENTS;
                vertex(pose, vertices, a, radius, height - spread, 0, color);
                vertex(pose, vertices, a, radius, height + spread, 1, color);
                vertex(pose, vertices, b, radius, height + spread, 1, color);
                vertex(pose, vertices, b, radius, height - spread, 0, color);
            }
        }
    }

    private static void socketGlow(
            PoseStack pose, VertexConsumer vertices, double y, double radius, boolean downward, int color) {
        double step = (downward ? -Math.TAU : Math.TAU) / SEGMENTS;
        for (int segment = 0; segment < SEGMENTS; segment++) {
            double a = segment * step;
            double b = a + step;
            vertex(pose, vertices, a, 0, y, .5f, color);
            vertex(pose, vertices, b, radius, y, 0, color);
            vertex(pose, vertices, a, radius, y, 0, color);
            vertex(pose, vertices, a, 0, y, .5f, color);
        }
    }

    private static void vertex(
            PoseStack pose, VertexConsumer vertices, double angle, double radius, double y, float v, int color) {
        vertices.addVertex(
                        pose.last(), (float) (Math.cos(angle) * radius), (float) y, (float) (Math.sin(angle) * radius))
                .setUv((float) (angle / Math.TAU), v)
                .setColor(color);
    }
}
