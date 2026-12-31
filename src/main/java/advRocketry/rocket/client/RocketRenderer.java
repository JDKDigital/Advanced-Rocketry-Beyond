// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.rocket.RocketAttitude;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.RocketStructure;
import advRocketry.util.TagIo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;
import org.joml.Quaterniondc;
import org.joml.Quaternionf;

public final class RocketRenderer extends EntityRenderer<RocketEntity, RocketRenderer.State> {
    private final Map<RocketStructure, ModelData[]> modelData = new WeakHashMap<>();

    public static final class State extends EntityRenderState {
        RocketEntity rocket;
        RocketStructure structure;
        MovingBlockRenderState[] movingBlocks;
        float partialTick;
        float tilt;
        float heading;
        Quaterniondc attitude;
    }

    public RocketRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRender(RocketEntity rocket, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(rocket, frustum, x, y, z)) return true;
        return (rocket.enginesActive() || ReentrySound.active(rocket))
                && rocket.shouldRender(x, y, z)
                && frustum.isVisible(getBoundingBoxForCulling(rocket)
                        .expandTowards(0, -10, 0)
                        .inflate(2.5));
    }

    @Override
    public void extractRenderState(RocketEntity rocket, State state, float partialTick) {
        super.extractRenderState(rocket, state, partialTick);
        state.rocket = rocket;
        state.structure = rocket.structure();
        state.partialTick = partialTick;
        state.tilt = rocket.tilt(partialTick);
        state.heading = rocket.heading(Mth.rotLerp(partialTick, rocket.yRotO, rocket.getYRot()), state.tilt);
        state.attitude = rocket.attitude(partialTick);
        state.movingBlocks = movingBlocks(
                rocket,
                state.structure,
                modelData.computeIfAbsent(state.structure, structure -> modelData(rocket, structure)));
    }

    private static MovingBlockRenderState[] movingBlocks(
            RocketEntity rocket, RocketStructure structure, ModelData[] modelData) {
        MovingBlockRenderState[] blocks = new MovingBlockRenderState[modelData.length];
        if (!(rocket.level() instanceof ClientLevel level)) return blocks;
        BlockPos origin = rocket.origin();
        for (int i = 0; i < blocks.length; i++) {
            if (modelData[i] == null) continue;
            var cell = structure.cells.get(i);
            MovingBlockRenderState moving = new MovingBlockRenderState();
            moving.randomSeedPos = cell.position();
            moving.blockPos = origin.offset(cell.position());
            moving.blockState = cell.state();
            moving.biome = level.getBiome(moving.blockPos);
            moving.cardinalLighting = level.cardinalLighting();
            moving.lightEngine = level.getLightEngine();
            moving.modelData = modelData[i];
            blocks[i] = moving;
        }
        return blocks;
    }

    private static ModelData[] modelData(RocketEntity rocket, RocketStructure structure) {
        ModelData[] models = new ModelData[structure.cells.size()];
        if (!(rocket.level() instanceof ClientLevel level)) return models;
        BlockPos origin = rocket.origin();
        for (int i = 0; i < models.length; i++) {
            var cell = structure.cells.get(i);
            if (cell.data().isEmpty() || !(cell.state().getBlock() instanceof EntityBlock block)) continue;
            BlockEntity entity = block.newBlockEntity(origin.offset(cell.position()), cell.state());
            if (entity == null) continue;
            entity.setLevel(level);
            entity.handleUpdateTag(TagIo.input(level.registryAccess(), cell.data()));
            ModelData data = entity.getModelData();
            if (!data.getProperties().isEmpty()) models[i] = data;
        }
        return models;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var structure = state.structure;
        pose.pushPose();
        if (state.attitude != null) {
            pose.mulPose(new Quaternionf(state.attitude));
            pose.mulPose(Axis.XP.rotationDegrees(RocketAttitude.FLAT));
        } else if (state.tilt > 0) {
            pose.mulPose(Axis.YP.rotationDegrees(-state.heading));
            pose.mulPose(Axis.XP.rotationDegrees(state.tilt));
        }
        pose.translate(-structure.width / 2d, 0, -structure.depth / 2d);
        drawHull(structure, state.movingBlocks, pose, collector, state.lightCoords, state.outlineColor);
        RocketExhaust.render(state.rocket, state.partialTick, collector, pose);
        pose.popPose();
        ReentryGlow.render(state.rocket, state.partialTick, pose, collector);
        super.submit(state, pose, collector, camera);
    }

    static void drawHull(
            RocketStructure structure,
            MovingBlockRenderState[] moving,
            PoseStack pose,
            SubmitNodeCollector collector,
            int light,
            int outline) {
        var resolver = Minecraft.getInstance().getBlockModelResolver();
        Map<BlockState, BlockModelRenderState> models = new IdentityHashMap<>();
        for (int i = 0; i < structure.cells.size(); i++) {
            var cell = structure.cells.get(i);
            pose.pushPose();
            pose.translate(
                    cell.position().getX(),
                    cell.position().getY(),
                    cell.position().getZ());
            if (moving != null && moving[i] != null) collector.submitMovingBlock(pose, moving[i]);
            else
                models.computeIfAbsent(cell.state(), block -> {
                            BlockModelRenderState model = new BlockModelRenderState();
                            resolver.update(model, block, BlockDisplayContext.create());
                            return model;
                        })
                        .submit(pose, collector, light, OverlayTexture.NO_OVERLAY, outline);
            pose.popPose();
        }
    }
}
