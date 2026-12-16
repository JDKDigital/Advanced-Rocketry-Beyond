// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.Main;
import advRocketry.processing.client.ObjModel;
import advRocketry.rocket.HovercraftEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Renders the original MIT hovercraft mesh and texture. */
public final class HovercraftRenderer extends EntityRenderer<HovercraftEntity, HovercraftRenderer.State> {
    private static final Identifier MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/legacy/hovercraft.obj");
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/legacy/advancedrocketry/models/hovercraft.png");
    private static ObjModel model;

    public static final class State extends EntityRenderState {
        float yaw;
    }

    public HovercraftRenderer(EntityRendererProvider.Context context) {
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
    public void extractRenderState(HovercraftEntity craft, State state, float partialTick) {
        super.extractRenderState(craft, state, partialTick);
        state.yaw = Mth.rotLerp(partialTick, craft.yRotO, craft.getYRot());
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (model == null) model = new ObjModel(MODEL);
        pose.pushPose();
        pose.translate(0, 1, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.yaw));
        model.submitAll(
                collector, RenderTypes.entityCutout(TEXTURE), pose, state.lightCoords, OverlayTexture.NO_OVERLAY, -1);
        pose.popPose();
        super.submit(state, pose, collector, camera);
    }
}
