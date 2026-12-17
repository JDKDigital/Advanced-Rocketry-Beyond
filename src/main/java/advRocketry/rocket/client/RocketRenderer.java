// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.RocketStructure;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

public final class RocketRenderer extends EntityRenderer<RocketEntity, RocketRenderer.State> {
    private final BlockModelResolver blocks;
    private final Map<BlockState, BlockModelRenderState> models = new HashMap<>();

    public static final class State extends EntityRenderState {
        RocketEntity rocket;
        RocketStructure structure;
        float yaw;
        float partialTick;
        boolean tipped;
    }

    public RocketRenderer(EntityRendererProvider.Context context) {
        super(context);
        blocks = context.getBlockModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRender(
            RocketEntity rocket, Frustum frustum, double x, double y, double z, float partialTicks) {
        if (super.shouldRender(rocket, frustum, x, y, z, partialTicks)) return true;
        return rocket.enginesActive()
                && rocket.shouldRender(x, y, z)
                && frustum.isVisible(getBoundingBoxForCulling(rocket, partialTicks)
                        .expandTowards(0, -10, 0)
                        .inflate(2.5));
    }

    @Override
    public void extractRenderState(RocketEntity rocket, State state, float partialTick) {
        super.extractRenderState(rocket, state, partialTick);
        state.rocket = rocket;
        state.structure = rocket.structure();
        state.partialTick = partialTick;
        state.yaw = Mth.rotLerp(partialTick, rocket.yRotO, rocket.getYRot());
        state.tipped = rocket.flight() == 3 || rocket.asteroidRcs();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var structure = state.structure;
        pose.pushPose();
        if (state.tipped) {
            pose.rotate(Axis.YP.rotationDegrees(-state.yaw));
            pose.rotate(Axis.XP.rotationDegrees(90));
        }
        pose.translate(-structure.width / 2d, 0, -structure.depth / 2d);
        for (var cell : structure.cells) {
            pose.pushPose();
            pose.translate(
                    cell.position().getX(),
                    cell.position().getY(),
                    cell.position().getZ());
            models.computeIfAbsent(cell.state(), block -> {
                        BlockModelRenderState model = new BlockModelRenderState();
                        blocks.update(model, block, BlockDisplayContext.create());
                        return model;
                    })
                    .submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
        RocketExhaust.render(state.rocket, state.partialTick, collector, pose);
        pose.popPose();
        super.submit(state, pose, collector, camera);
    }
}
