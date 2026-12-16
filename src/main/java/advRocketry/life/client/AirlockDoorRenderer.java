package advRocketry.life.client;

import advRocketry.Main;
import advRocketry.life.AirlockDoorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

public class AirlockDoorRenderer implements BlockEntityRenderer<AirlockDoorBlockEntity, AirlockDoorRenderer.State> {
    private static final Identifier UPPER = Identifier.fromNamespaceAndPath(Main.MODID, "block/smallairlockdoor_upper");
    private static final Identifier LOWER = Identifier.fromNamespaceAndPath(Main.MODID, "block/smallairlockdoor_lower");
    private static final float NEAR = 0.5f;
    private static final float FAR = 2.5f;
    private static final float SIDE_MIN = 1;
    private static final float SIDE_MAX = 15;

    private final SpriteGetter sprites;

    public static final class State extends BlockEntityRenderState {
        boolean visible;
        float open;
        boolean towardHigh;
        float yaw;
        float sideFrom;
        float sideTo;
        float bottom;
        float top;
        float u0;
        float u1;
        float e0;
        float e1;
        float vTop;
        float vBottom;
    }

    public AirlockDoorRenderer(BlockEntityRendererProvider.Context context) {
        sprites = context.sprites();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(
            AirlockDoorBlockEntity door,
            State result,
            float partialTick,
            Vec3 cameraPosition,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(door, result, breakProgress);
        result.visible = false;
        BlockState state = door.getBlockState();
        if (!(state.getBlock() instanceof DoorBlock)) return;
        float open = door.openness(partialTick);
        if (open >= 1) return;
        result.visible = true;
        result.open = open;
        boolean upper = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER;
        boolean towardHigh = state.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT;
        TextureAtlasSprite sprite = sprites.get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, upper ? UPPER : LOWER));
        float shift = (SIDE_MAX - SIDE_MIN) * open;
        result.towardHigh = towardHigh;
        result.sideFrom = towardHigh ? SIDE_MIN + shift : SIDE_MIN;
        result.sideTo = towardHigh ? SIDE_MAX : SIDE_MAX - shift;
        float texFrom = towardHigh ? SIDE_MIN : SIDE_MIN + shift;
        float texTo = towardHigh ? SIDE_MAX - shift : SIDE_MAX;
        result.bottom = upper ? 0 : 3;
        result.top = upper ? 13 : 16;
        result.yaw = -(state.getValue(DoorBlock.FACING).toYRot() + 90);
        result.u0 = sprite.getU(texFrom / 16f);
        result.u1 = sprite.getU(texTo / 16f);
        result.vTop = sprite.getV((16 - result.top) / 16f);
        result.vBottom = sprite.getV((16 - result.bottom) / 16f);
        result.e0 = sprite.getU(1 / 16f);
        result.e1 = sprite.getU(2 / 16f);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.visible) return;
        poseStack.pushPose();
        poseStack.translate(0.5, 0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(state.yaw));
        poseStack.translate(-0.5, 0, -0.5);
        poseStack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        collector.submitCustomGeometry(
                poseStack, RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS), (pose, buffer) -> {
                    int light = state.lightCoords;
                    int overlay = OverlayTexture.NO_OVERLAY;
                    float bottom = state.bottom, top = state.top;
                    float sideFrom = state.sideFrom, sideTo = state.sideTo;
                    float u0 = state.u0, u1 = state.u1, vTop = state.vTop, vBottom = state.vBottom;
                    vertex(buffer, pose, NEAR, bottom, sideFrom, u0, vBottom, light, overlay, -1, 0, 0);
                    vertex(buffer, pose, NEAR, bottom, sideTo, u1, vBottom, light, overlay, -1, 0, 0);
                    vertex(buffer, pose, NEAR, top, sideTo, u1, vTop, light, overlay, -1, 0, 0);
                    vertex(buffer, pose, NEAR, top, sideFrom, u0, vTop, light, overlay, -1, 0, 0);
                    vertex(buffer, pose, FAR, bottom, sideTo, u1, vBottom, light, overlay, 1, 0, 0);
                    vertex(buffer, pose, FAR, bottom, sideFrom, u0, vBottom, light, overlay, 1, 0, 0);
                    vertex(buffer, pose, FAR, top, sideFrom, u0, vTop, light, overlay, 1, 0, 0);
                    vertex(buffer, pose, FAR, top, sideTo, u1, vTop, light, overlay, 1, 0, 0);
                    if (state.open > 0) {
                        float e0 = state.e0, e1 = state.e1;
                        if (state.towardHigh) {
                            vertex(buffer, pose, FAR, bottom, sideFrom, e0, vBottom, light, overlay, 0, 0, -1);
                            vertex(buffer, pose, NEAR, bottom, sideFrom, e1, vBottom, light, overlay, 0, 0, -1);
                            vertex(buffer, pose, NEAR, top, sideFrom, e1, vTop, light, overlay, 0, 0, -1);
                            vertex(buffer, pose, FAR, top, sideFrom, e0, vTop, light, overlay, 0, 0, -1);
                        } else {
                            vertex(buffer, pose, NEAR, bottom, sideTo, e0, vBottom, light, overlay, 0, 0, 1);
                            vertex(buffer, pose, FAR, bottom, sideTo, e1, vBottom, light, overlay, 0, 0, 1);
                            vertex(buffer, pose, FAR, top, sideTo, e1, vTop, light, overlay, 0, 0, 1);
                            vertex(buffer, pose, NEAR, top, sideTo, e0, vTop, light, overlay, 0, 0, 1);
                        }
                    }
                });
        poseStack.popPose();
    }

    private static void vertex(
            VertexConsumer buffer,
            PoseStack.Pose pose,
            float depth,
            float y,
            float side,
            float u,
            float v,
            int light,
            int overlay,
            float nx,
            float ny,
            float nz) {
        buffer.addVertex(pose, depth, y, side)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
