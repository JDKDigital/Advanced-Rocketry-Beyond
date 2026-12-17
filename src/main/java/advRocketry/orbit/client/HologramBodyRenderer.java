// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import advRocketry.client.Submit;
import advRocketry.client.effects.EffectGeometry;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.client.effects.EffectRenderTypes;
import advRocketry.client.effects.HologramShader;
import advRocketry.client.effects.HologramSphere;
import advRocketry.client.effects.ShaderCompatibility;
import advRocketry.orbit.HologramBodyEntity;
import advRocketry.processing.client.ObjModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** Smooth procedural holograms with native entity picking and a legacy model fallback. */
public final class HologramBodyRenderer extends EntityRenderer<HologramBodyEntity, HologramBodyRenderer.State> {
    private static final Identifier MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/legacy/hologram_sphere.obj");
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/block/white_concrete.png");
    private static ObjModel model;

    public static final class State extends EntityRenderState {
        float radius;
        boolean selected;
        boolean showOrbit;
        double spin;
        Vec3 position = Vec3.ZERO;
        Vec3 projectionCenter = Vec3.ZERO;
    }

    public HologramBodyRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public static void clearModel() {
        model = null;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRender(
            HologramBodyEntity entity, Frustum frustum, double x, double y, double z, float partialTicks) {
        return entity.distanceToSqr(x, y, z) < 96 * 96
                && frustum.isVisible(entity.getBoundingBox().inflate(64));
    }

    @Override
    public void extractRenderState(HologramBodyEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.radius = entity.radius();
        state.selected = entity.selected();
        state.showOrbit = entity.showOrbit();
        state.position = entity.position();
        state.projectionCenter = entity.projectionCenter();
        state.spin = EffectGeometry.time(entity.level(), partialTick, EffectProfiles.get("hologram"));
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
    }

    @Override
    protected boolean shouldShowName(HologramBodyEntity entity, double distanceToCameraSq) {
        return entity.hasCustomName() && (entity.selected() || Minecraft.getInstance().crosshairPickEntity == entity);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (ShaderCompatibility.shadowPass()) return;
        pose.pushPose();
        float diameter = state.radius * 2;
        pose.scale(diameter, diameter, diameter);
        pose.rotate(Axis.YP.rotationDegrees((float) state.spin * .3f));
        var surface = HologramShader.surface(TEXTURE);
        int color = EffectProfiles.get("hologram").argb(state.selected ? 1 : .75f);
        if (ShaderCompatibility.shaderPackActive()) {
            submitWireSphere(pose, collector, color);
        } else if (HologramShader.active()) {
            Vec3 cameraPos = camera.pos;
            boolean largeNearby = state.radius > 1 && state.position.distanceToSqr(cameraPos) < 32 * 32;
            int detail = Math.min(AdvancedRocketryConfig.effectDetail(), largeNearby ? 2 : 1);
            Submit.draw(
                    collector,
                    pose,
                    surface,
                    (local, vertices) -> HologramSphere.render(local, vertices, detail, color));
        } else {
            if (model == null) model = new ObjModel(MODEL);
            model.submitAll(collector, surface, pose, 0xf000f0, OverlayTexture.NO_OVERLAY, color);
        }
        pose.popPose();
        submitProjection(state, pose, collector);
        super.submit(state, pose, collector, camera);
    }

    private static void submitWireSphere(PoseStack pose, SubmitNodeCollector collector, int color) {
        int segments = AdvancedRocketryConfig.effectDetail() > 1 ? 48 : 32;
        Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, vertices) -> {
            for (int latitude = -3; latitude <= 3; latitude++) {
                double angle = latitude * Math.PI / 8;
                EffectGeometry.ring(
                        local, vertices, .5 * Math.cos(angle), .5 * Math.sin(angle), .0025, color, segments);
            }
            for (int longitude = 0; longitude < 6; longitude++) {
                local.pushPose();
                local.rotate(Axis.YP.rotationDegrees(longitude * 30));
                local.rotate(Axis.XP.rotationDegrees(90));
                EffectGeometry.ring(local, vertices, .5, 0, .0025, color, segments);
                local.popPose();
            }
        });
    }

    private static void submitProjection(State state, PoseStack pose, SubmitNodeCollector collector) {
        var profile = EffectProfiles.get("hologram");
        if (!EffectGeometry.visible(state.position, profile)) return;
        if (!EffectGeometry.reserve()) return;
        double radius = Math.clamp(state.radius, .05, 8);
        Vec3 center = state.projectionCenter.subtract(state.position);
        double orbit = Math.sqrt(center.x * center.x + center.z * center.z);
        Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, vertices) -> {
            if (state.showOrbit && orbit > .1 && orbit < 64) {
                local.pushPose();
                local.translate(center.x, 0, center.z);
                EffectGeometry.ring(
                        local, vertices, orbit, 0, .02, profile.argb(.5f), EffectGeometry.segments(profile));
                local.popPose();
                if (state.selected) EffectGeometry.beam(local, vertices, Vec3.ZERO, center, .008, profile.argb(.6f));
            }
            if (state.selected)
                EffectGeometry.ring(
                        local,
                        vertices,
                        radius * 1.3,
                        -radius,
                        .014,
                        profile.argb(.8f),
                        EffectGeometry.segments(profile));
        });
    }
}
