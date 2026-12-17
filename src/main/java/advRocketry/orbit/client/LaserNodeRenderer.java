// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit.client;

import advRocketry.client.Submit;
import advRocketry.client.effects.EffectGeometry;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.client.effects.EffectRenderTypes;
import advRocketry.orbit.LaserNodeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A precision lance with focusing rings and a concentrated impact. */
public final class LaserNodeRenderer extends EntityRenderer<LaserNodeEntity, LaserNodeRenderer.State> {
    public static final class State extends EntityRenderState {
        Vec3 position = Vec3.ZERO;
    }

    public LaserNodeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(LaserNodeEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.position = entity.position();
    }

    @Override
    public boolean shouldRender(
            LaserNodeEntity entity, Frustum frustum, double x, double y, double z, float partialTicks) {
        return Math.abs(entity.getX() - x) < 128
                && Math.abs(entity.getZ() - z) < 128
                && frustum.isVisible(new AABB(
                        entity.getX() - 1,
                        entity.getY(),
                        entity.getZ() - 1,
                        entity.getX() + 1,
                        entity.getY() + 200,
                        entity.getZ() + 1));
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var profile = EffectProfiles.get("laser");
        if (!profile.enabled()) return;
        boolean detailed = EffectGeometry.visible(state.position, profile) && EffectGeometry.reserve();
        Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, vertices) -> {
            EffectGeometry.beam(local, vertices, Vec3.ZERO, new Vec3(0, 200, 0), .04, profile.argb(.4f));
            if (!detailed) return;
            EffectGeometry.beam(local, vertices, Vec3.ZERO, new Vec3(0, 200, 0), .09, profile.argb(.5f));
            EffectGeometry.beam(local, vertices, Vec3.ZERO, new Vec3(0, 200, 0), .22, profile.argb(.08f));
            for (int ring = 0; ring < 3; ring++) {
                EffectGeometry.ring(
                        local,
                        vertices,
                        .3,
                        1.5 + ring * 1.5,
                        .025,
                        profile.argb(.5f),
                        EffectGeometry.segments(profile));
            }
            EffectGeometry.ring(local, vertices, .65, .03, .035, profile.argb(.8f), EffectGeometry.segments(profile));
            EffectGeometry.beam(local, vertices, new Vec3(-.2, .05, 0), new Vec3(.2, .05, 0), .12, 0xe0eafff8);
            EffectGeometry.beam(local, vertices, new Vec3(0, .05, -.2), new Vec3(0, .05, .2), .12, 0xe0eafff8);
        });
        super.submit(state, pose, collector, camera);
    }
}
