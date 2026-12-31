// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import advRocketry.client.Submit;
import advRocketry.client.effects.ShaderCompatibility;
import advRocketry.life.DevThrusters;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class DevFlames {
    private static final Identifier STARS =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/dev_thruster.png");
    private static final Identifier GLOW =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/dev_thruster_glow.png");
    private static final float NOZZLE_X = .21875f;
    private static final float NOZZLE_Y = .76f;
    private static final float NOZZLE_Z = .390625f;
    private static final int PUFFS = 40;
    private static final int SPARKS = 26;
    private static final float LIFE = 9;
    private static final float TRAIL = .3f;
    private static final int HOT = 0xFF7DFFE6;
    private static final int COOL = 0xFF8A4DFF;

    private final Matrix4f pose;
    private final Vector3f right;
    private final Vector3f up;
    private final Vector3f look;
    private final Vector3f drag;
    private final Vector3f flow;
    private final Vector3f side;
    private final float strength;
    private final float time;

    private DevFlames(Matrix4f pose, AbstractClientPlayer player, float strength, float time) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        this.pose = pose;
        this.strength = strength;
        this.time = time;
        right = new Vector3f(camera.leftVector()).negate();
        up = new Vector3f(camera.upVector());
        look = new Vector3f(camera.forwardVector());
        drag = new Vector3f((float) (player.xo - player.getX()), (float) (player.yo - player.getY()), (float)
                (player.zo - player.getZ()));
        if (drag.length() > 1) drag.normalize();
        drag.mul(TRAIL * LIFE);
        Vector3f stream = pose.transformDirection(new Vector3f(0, 1, 0)).add(drag);
        float across = stream.dot(right);
        float along = stream.dot(up);
        if (across * across + along * along < .0001f) along = -1;
        flow = new Vector3f(right).mul(across).add(new Vector3f(up).mul(along)).normalize();
        side = new Vector3f(flow).cross(look).normalize();
    }

    static void render(PoseStack pose, SubmitNodeCollector collector, AvatarRenderState state) {
        var level = Minecraft.getInstance().level;
        if (!AdvancedRocketryConfig.devThrusters() || state.isInvisible || level == null) return;
        if (!(level.getEntity(state.id) instanceof AbstractClientPlayer player)) return;
        float strength = DevThrusters.strength(player, state.partialTick);
        if (strength <= 0) return;
        DevFlames flames = new DevFlames(
                new Matrix4f(pose.last().pose()),
                player,
                strength,
                AdvancedRocketryConfig.reducedMotion() ? 0 : state.ageInTicks);
        if (ShaderCompatibility.shaderPackActive()) {
            Submit.draw(
                    collector, pose, RenderTypes.entityCutout(STARS), (last, vertices) -> flames.stars(vertices, 0));
            Submit.draw(
                    collector,
                    pose,
                    RenderTypes.entityTranslucentEmissive(STARS),
                    (last, vertices) -> flames.stars(vertices, -.004f));
        } else Submit.draw(collector, pose, RenderTypes.endPortal(), (last, vertices) -> flames.stars(vertices, 0));
        Submit.draw(collector, pose, RenderTypes.entityTranslucentEmissive(GLOW), (last, vertices) -> {
            flames.glow(vertices);
            flames.sparks(vertices);
        });
    }

    private void stars(VertexConsumer vertices, float depth) {
        for (int side = -1; side <= 1; side += 2)
            for (int i = 0; i < PUFFS; i++) {
                float phase = phase(i, PUFFS, 1);
                int seed = seed(side, i, PUFFS, 1);
                float width = size(phase / .8f, seed);
                Vector3f at = at(side, phase, seed, .1f);
                tongue(vertices, at, width, width * 3.2f, tilt(phase, seed), depth, -1, true);
            }
    }

    private void glow(VertexConsumer vertices) {
        for (int side = -1; side <= 1; side += 2)
            for (int i = 0; i < PUFFS; i++) {
                float phase = phase(i, PUFFS, 1);
                int seed = seed(side, i, PUFFS, 1);
                int color = ARGB.color((int) (190 * strength * (1 - phase * phase)), ARGB.srgbLerp(phase, HOT, COOL));
                float width = size(phase, seed) * 2 + .035f;
                Vector3f at = at(side, phase, seed, .1f);
                float depth = i % 3 == 0 && phase > .25f ? -.05f : .05f;
                sprite(vertices, at, width, width * 1.7f, tilt(phase, seed), depth, color);
            }
    }

    private void sparks(VertexConsumer vertices) {
        for (int side = -1; side <= 1; side += 2)
            for (int i = 0; i < SPARKS; i++) {
                float phase = phase(i, SPARKS, .7f);
                int seed = seed(side, i, SPARKS, .7f) ^ 0x5bd1e995;
                int color = ARGB.color((int) (255 * strength), ARGB.srgbLerp(random(seed, 4), 0xFFFFFFFF, HOT));
                float half = (.014f + .018f * random(seed, 5)) * (1 - phase * phase);
                sprite(
                        vertices,
                        at(side, phase * 1.2f, seed, i % 3 == 0 ? .26f : .08f),
                        half,
                        half,
                        .785f,
                        -.07f,
                        color);
            }
    }

    private float phase(int index, int count, float speed) {
        return Mth.frac(time * speed / LIFE + (float) index / count);
    }

    private int seed(int side, int index, int count, float speed) {
        int cycle = Mth.floor(time * speed / LIFE + (float) index / count);
        return (cycle * 7919 + index) * 31 + side;
    }

    private static float random(int seed, int salt) {
        int hash = seed * 0x9E3779B1 + salt * 0x85EBCA77;
        hash = (hash ^ hash >>> 15) * 0x2C1B3C6D;
        hash = (hash ^ hash >>> 12) * 0x297A2D39;
        return ((hash ^ hash >>> 15) & 0xFFFF) / 65535f;
    }

    private Vector3f at(int side, float phase, int seed, float spread) {
        float angle = random(seed, 0) * Mth.TWO_PI;
        float reach = random(seed, 1) * spread * (.25f + phase);
        float sway = Mth.sin(time * .55f + side - phase * 5) * .05f * phase;
        Vector3f point = pose.transformPosition(new Vector3f(
                side * NOZZLE_X + Mth.cos(angle) * reach + sway,
                NOZZLE_Y + phase * strength * (.75f + .3f * random(seed, 2)),
                NOZZLE_Z + Mth.sin(angle) * reach));
        return point.add(drag.x * phase * strength, drag.y * phase * strength, drag.z * phase * strength);
    }

    private static float size(float phase, int seed) {
        if (phase >= 1) return 0;
        float swell = phase < .2f ? Mth.lerp(phase / .2f, .045f, .075f) : Mth.lerp((phase - .2f) / .8f, .075f, 0);
        return swell * (.6f + .6f * random(seed, 3));
    }

    private float tilt(float phase, int seed) {
        return (random(seed, 6) - .5f) * .7f + Mth.sin(time * .7f + seed % 7) * .3f * phase;
    }

    private void tongue(
            VertexConsumer vertices,
            Vector3f at,
            float width,
            float length,
            float angle,
            float depth,
            int color,
            boolean window) {
        if (width <= 0) return;
        corner(vertices, at, 0, -width, angle, depth, color, 0, 0, window);
        corner(vertices, at, -width, 0, angle, depth, color, 0, 0, window);
        corner(vertices, at, 0, length, angle, depth, color, 0, 0, window);
        corner(vertices, at, width, 0, angle, depth, color, 0, 0, window);
    }

    private void sprite(
            VertexConsumer vertices, Vector3f at, float width, float length, float angle, float depth, int color) {
        corner(vertices, at, -width, -length, angle, depth, color, 0, 0, false);
        corner(vertices, at, -width, length, angle, depth, color, 0, 1, false);
        corner(vertices, at, width, length, angle, depth, color, 1, 1, false);
        corner(vertices, at, width, -length, angle, depth, color, 1, 0, false);
    }

    private void corner(
            VertexConsumer vertices,
            Vector3f at,
            float across,
            float along,
            float angle,
            float depth,
            int color,
            float u,
            float v,
            boolean window) {
        float x = across * Mth.cos(angle) - along * Mth.sin(angle);
        float y = across * Mth.sin(angle) + along * Mth.cos(angle);
        Vector3f point = new Vector3f(
                at.x + side.x * x + flow.x * y + look.x * depth,
                at.y + side.y * x + flow.y * y + look.y * depth,
                at.z + side.z * x + flow.z * y + look.z * depth);
        vertices.addVertex(point.x, point.y, point.z)
                .setColor(color)
                .setUv(window ? point.dot(right) * .5f : u, window ? time * .012f - point.dot(up) * .5f : v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(-look.x, -look.y, -look.z);
    }
}
