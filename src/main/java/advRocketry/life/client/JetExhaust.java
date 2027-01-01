package advRocketry.life.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import advRocketry.client.Submit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class JetExhaust {
    static final float NOZZLE_X = .738f;
    static final float NOZZLE_Y = .589f;
    static final float NOZZLE_Z = .269f;
    static final float TILT = .176f;

    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/jetpack_exhaust.png");
    private static final Sprite RING = new Sprite(0, 0, .5f, 1);
    private static final Sprite PUFF = new Sprite(.5f, 0, .75f, .5f);
    private static final Sprite BEAM = new Sprite(.75f, 0, 1, .5f);
    private static final int[] FIRE = {0xFFFCEB, 0xFFE28C, 0xFFA03C, 0xD65430, 0x5A3246};
    private static final int ION = 0xAA6CFE;
    private static final float RADIUS = .1f;
    private static final float FLAME_LENGTH = .68f;
    private static final float ION_LENGTH = .82f;
    private static final int PUFFS = 30;
    private static final float PUFF_TICKS = 9;
    private static final int CORES = 4;
    private static final int RINGS = 3;
    private static final float PULSE_TICKS = 10;
    private static final float TRAIL = 1;

    private record Sprite(float left, float top, float right, float bottom) {}

    private final VertexConsumer vertices;
    private final float strength;
    private final float time;
    private final Vector3f look;
    private final Vector3f drag;
    private final Vector3f nozzle;
    private final Vector3f axis;
    private final Vector3f across;
    private final Vector3f forward;
    private final Vector3f flow;
    private final Vector3f side;
    private final int seed;

    private JetExhaust(
            Matrix4f pose, VertexConsumer vertices, AbstractClientPlayer player, int wing, float strength, float time) {
        this.vertices = vertices;
        this.strength = strength;
        this.time = time;
        seed = wing;
        look = new Vector3f(Minecraft.getInstance().gameRenderer.getMainCamera().forwardVector());
        drag = new Vector3f((float) (player.xo - player.getX()), (float) (player.yo - player.getY()), (float)
                (player.zo - player.getZ()));
        if (drag.length() > 1) drag.normalize();
        drag.mul(TRAIL);
        nozzle = pose.transformPosition(new Vector3f(wing * NOZZLE_X, NOZZLE_Y, NOZZLE_Z));
        axis = pose.transformDirection(new Vector3f(wing * TILT, 1, 0)).normalize();
        across = pose.transformDirection(new Vector3f(1, -wing * TILT, 0)).normalize();
        forward = new Vector3f(axis).cross(across).normalize();
        flow = new Vector3f(axis).sub(new Vector3f(look).mul(axis.dot(look)));
        if (flow.lengthSquared() < .0001f) flow.set(across);
        flow.normalize();
        side = new Vector3f(flow).cross(look).normalize();
    }

    static void render(
            PoseStack pose,
            SubmitNodeCollector collector,
            AbstractClientPlayer player,
            float strength,
            float age,
            boolean electric,
            int secondary) {
        float time = AdvancedRocketryConfig.reducedMotion() ? 3 : age;
        Matrix4f place = new Matrix4f(pose.last().pose());
        Submit.draw(collector.order(2), pose, RenderTypes.entityTranslucentEmissive(TEXTURE), (last, vertices) -> {
            for (int wing = -1; wing <= 1; wing += 2) {
                JetExhaust exhaust = new JetExhaust(place, vertices, player, wing, strength, time);
                if (electric) exhaust.ion(secondary < 0 ? ION : secondary);
                else exhaust.flame();
            }
        });
    }

    private void flame() {
        for (int i = 0; i < PUFFS; i++) {
            float phase = time / PUFF_TICKS + (float) i / PUFFS;
            float age = Mth.frac(phase);
            int puff = (Mth.floor(phase) * 7919 + i) * 31 + seed;
            float angle = random(puff, 0) * Mth.TWO_PI;
            float reach = random(puff, 1) * RADIUS * .55f * (.3f + age);
            Vector3f at = at(age * (.8f + .3f * random(puff, 2)) * FLAME_LENGTH)
                    .add(new Vector3f(across).mul(Mth.cos(angle) * reach))
                    .add(new Vector3f(forward).mul(Mth.sin(angle) * reach));
            float width = RADIUS * (1.15f - .75f * age) * (.7f + .5f * random(puff, 3));
            sprite(PUFF, at, width, width * 1.5f, fire(age), .8f * (float) Math.pow(1 - age, .7));
        }
        for (int i = 0; i < CORES; i++) {
            float along = .1f + i * .17f + .015f * Mth.sin(time * 1.3f + i);
            float width = RADIUS * (.62f - .11f * i);
            sprite(PUFF, at(along * FLAME_LENGTH), width, width * .75f, 0xFFFAF0, .95f - .16f * i);
        }
    }

    private void ion(int color) {
        int hot = mix(color, 0xFFFFFF, .75f);
        float pulse = Mth.frac(time / PULSE_TICKS + (seed > 0 ? .5f : 0));
        float kick = Math.max(0, 1 - pulse * 3);
        beam(RADIUS * .85f, ION_LENGTH * .85f, color, .5f + .3f * kick);
        beam(RADIUS * .32f, ION_LENGTH * .65f, hot, .85f);
        for (int i = RINGS - 1; i >= 0; i--) {
            float age = (i + pulse) / RINGS;
            Vector3f at = at((1 - (float) Math.pow(1 - age, 1.5)) * ION_LENGTH);
            float width = RADIUS * (.85f + 1.05f * age);
            float opacity = (float) Math.pow(1 - age, .8);
            ring(at, width * 1.45f, color, opacity * .8f);
            ring(at, width, hot, opacity);
            sprite(PUFF, at, RADIUS * 1.5f * (1 - age * .5f), RADIUS * (1 - age * .5f), color, opacity * .55f);
            sprite(PUFF, at, RADIUS * .6f * (1 - age), RADIUS * .6f * (1 - age), hot, opacity);
        }
        float flare = RADIUS * (.9f + .7f * kick);
        sprite(PUFF, at(.02f), flare, flare, color, .55f + .4f * kick);
        sprite(PUFF, at(.02f), flare * .5f, flare * .5f, 0xFFFFFF, .8f);
    }

    private Vector3f at(float along) {
        return new Vector3f(nozzle)
                .add(new Vector3f(axis).mul(along * strength))
                .add(new Vector3f(drag).mul(along * strength));
    }

    private static int fire(float age) {
        float step = Math.min(age, .999f) * (FIRE.length - 1);
        int index = (int) step;
        return mix(FIRE[index], FIRE[index + 1], step - index);
    }

    private static int mix(int from, int to, float amount) {
        return ARGB.srgbLerp(amount, 0xFF000000 | from, 0xFF000000 | to) & 0xFFFFFF;
    }

    private static float random(int seed, int salt) {
        int hash = seed * 0x9E3779B1 + salt * 0x85EBCA77;
        hash = (hash ^ hash >>> 15) * 0x2C1B3C6D;
        hash = (hash ^ hash >>> 12) * 0x297A2D39;
        return ((hash ^ hash >>> 15) & 0xFFFF) / 65535f;
    }

    private void sprite(Sprite sprite, Vector3f at, float width, float length, int color, float opacity) {
        quad(
                sprite,
                new Vector3f(at).sub(new Vector3f(flow).mul(length)),
                new Vector3f(side).mul(width),
                new Vector3f(flow).mul(length * 2),
                color,
                opacity);
    }

    private void beam(float width, float length, int color, float opacity) {
        quad(BEAM, at(0), new Vector3f(side).mul(width), at(length).sub(at(0)), color, opacity);
    }

    private void ring(Vector3f at, float radius, int color, float opacity) {
        quad(
                RING,
                new Vector3f(at).sub(new Vector3f(forward).mul(radius)),
                new Vector3f(across).mul(radius),
                new Vector3f(forward).mul(radius * 2),
                color,
                opacity);
    }

    private void quad(Sprite sprite, Vector3f start, Vector3f half, Vector3f along, int color, float opacity) {
        int tint = ARGB.color((int) (255 * Mth.clamp(opacity * strength, 0, 1)), color);
        corner(start, half, -1, along, 0, tint, sprite.left, sprite.top);
        corner(start, half, -1, along, 1, tint, sprite.left, sprite.bottom);
        corner(start, half, 1, along, 1, tint, sprite.right, sprite.bottom);
        corner(start, half, 1, along, 0, tint, sprite.right, sprite.top);
    }

    private void corner(
            Vector3f start, Vector3f half, int across, Vector3f along, int end, int color, float u, float v) {
        vertices.addVertex(
                        start.x + half.x * across + along.x * end,
                        start.y + half.y * across + along.y * end,
                        start.z + half.z * across + along.z * end)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(0, 1, 0);
    }
}
