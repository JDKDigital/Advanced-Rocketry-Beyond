// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit.client;

import advRocketry.Main;
import advRocketry.client.Submit;
import advRocketry.client.effects.EffectGeometry;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.client.effects.EffectRenderTypes;
import advRocketry.orbit.ElevatorCapsule;
import advRocketry.processing.client.ObjModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Original space-elevator capsule mesh with its original texture. */
public final class ElevatorCapsuleRenderer extends EntityRenderer<ElevatorCapsule, ElevatorCapsuleRenderer.State> {
    private static final Identifier MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/space_elevator.obj");
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/space_elevator.png");
    private static ObjModel model;

    public static final class State extends EntityRenderState {
        float yaw;
        boolean inMotion;
        Vec3 position = Vec3.ZERO;
    }

    public ElevatorCapsuleRenderer(EntityRendererProvider.Context context) {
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
    public void extractRenderState(ElevatorCapsule capsule, State state, float partialTick) {
        super.extractRenderState(capsule, state, partialTick);
        state.yaw = Mth.rotLerp(partialTick, capsule.yRotO, capsule.getYRot());
        state.inMotion = capsule.inMotion();
        state.position = capsule.position();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (model == null) model = new ObjModel(MODEL);
        int light = state.lightCoords;
        RenderType type = RenderTypes.entityCutout(TEXTURE);
        pose.pushPose();
        pose.translate(0, 1, 0);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        model.submitPart(collector, type, pose, "Capsule", light, OverlayTexture.NO_OVERLAY);
        if (state.inMotion) model.submitPart(collector, type, pose, "Door", light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        var profile = EffectProfiles.get("elevator");
        if (state.inMotion && EffectGeometry.visible(state.position, profile) && EffectGeometry.reserve()) {
            Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, glow) -> {
                EffectGeometry.ring(local, glow, 2.25, .15, .025, profile.argb(.6f), EffectGeometry.segments(profile));
                EffectGeometry.ring(local, glow, 2.25, 4.1, .025, profile.argb(.6f), EffectGeometry.segments(profile));
            });
        }
        super.submit(state, pose, collector, camera);
    }
}
