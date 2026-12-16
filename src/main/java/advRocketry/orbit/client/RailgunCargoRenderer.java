// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit.client;

import advRocketry.client.Submit;
import advRocketry.client.effects.EffectGeometry;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.client.effects.EffectRenderTypes;
import advRocketry.orbit.RailgunCargoEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** Renders the original railgun's rising item without creating a collectible duplicate. */
public final class RailgunCargoRenderer extends EntityRenderer<RailgunCargoEntity, RailgunCargoRenderer.State> {
    private final ItemModelResolver items;

    public static final class State extends EntityRenderState {
        final ItemStackRenderState item = new ItemStackRenderState();
        Vec3 position = Vec3.ZERO;
    }

    public RailgunCargoRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(RailgunCargoEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.position = entity.position();
        state.item.clear();
        if (!entity.display().isEmpty())
            items.updateForNonLiving(state.item, entity.display(), ItemDisplayContext.GROUND, entity);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.item.isEmpty()) return;
        pose.pushPose();
        pose.scale(.7f, .7f, .7f);
        state.item.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
        var profile = EffectProfiles.get("railgun");
        if (EffectGeometry.visible(state.position, profile)) {
            Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, trail) -> {
                EffectGeometry.beam(local, trail, Vec3.ZERO, new Vec3(0, -6, 0), .025, profile.argb(.65f));
                for (int i = 0; i < 4; i++) {
                    EffectGeometry.ring(
                            local,
                            trail,
                            .25 + i * .08,
                            -i * 1.5,
                            .015,
                            profile.argb(.6f - i * .12f),
                            EffectGeometry.segments(profile));
                }
            });
        }
        super.submit(state, pose, collector, camera);
    }
}
