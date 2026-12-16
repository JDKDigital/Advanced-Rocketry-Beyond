package advRocketry.processing.client;

import advRocketry.Main;
import advRocketry.multiblock.FormedMachineParts;
import advRocketry.processing.MachinePartBlock;
import advRocketry.processing.PortBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A visible role marker remains on every accessible face of a formed machine port. */
public final class PortMarkerRenderer implements BlockEntityRenderer<PortBlockEntity, PortMarkerRenderer.State> {
    private static final float LOW = 1f / 16f;
    private static final float HIGH = 15f / 16f;
    private static final float OUTSIDE = 1f / 32f;

    public static final class State extends BlockEntityRenderState {
        boolean visible;
        Identifier texture;
        final int[] light = new int[6];
    }

    public PortMarkerRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public AABB getRenderBoundingBox(PortBlockEntity port) {
        return new AABB(port.getBlockPos()).inflate(OUTSIDE);
    }

    @Override
    public void extractRenderState(
            PortBlockEntity port,
            State state,
            float partialTick,
            Vec3 cameraPosition,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(port, state, breakProgress);
        state.visible = port.getBlockState().getValue(MachinePartBlock.ASSEMBLED)
                && FormedMachineParts.controllerAt(port.getLevel(), port.getBlockPos()) == null;
        if (!state.visible) return;
        state.texture = Identifier.fromNamespaceAndPath(
                Main.MODID, "textures/block/port_marker_" + port.kind().name().toLowerCase() + ".png");
        for (Direction face : Direction.values())
            state.light[face.ordinal()] = LevelRenderer.getLightCoords(
                    port.getLevel(), port.getBlockPos().relative(face));
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.visible) return;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(state.texture), (last, vertices) -> {
            for (Direction face : Direction.values())
                drawFace(vertices, last, face, state.light[face.ordinal()], OverlayTexture.NO_OVERLAY);
        });
    }

    private static void drawFace(VertexConsumer vertices, PoseStack.Pose pose, Direction face, int light, int overlay) {
        float near = -OUTSIDE;
        float far = 1 + OUTSIDE;
        float[][] corners =
                switch (face) {
                    case NORTH ->
                        new float[][] {{HIGH, HIGH, near}, {LOW, HIGH, near}, {LOW, LOW, near}, {HIGH, LOW, near}};
                    case SOUTH ->
                        new float[][] {{LOW, HIGH, far}, {HIGH, HIGH, far}, {HIGH, LOW, far}, {LOW, LOW, far}};
                    case WEST ->
                        new float[][] {{near, HIGH, LOW}, {near, HIGH, HIGH}, {near, LOW, HIGH}, {near, LOW, LOW}};
                    case EAST -> new float[][] {{far, HIGH, HIGH}, {far, HIGH, LOW}, {far, LOW, LOW}, {far, LOW, HIGH}};
                    case UP -> new float[][] {{LOW, far, LOW}, {HIGH, far, LOW}, {HIGH, far, HIGH}, {LOW, far, HIGH}};
                    case DOWN ->
                        new float[][] {{LOW, near, HIGH}, {HIGH, near, HIGH}, {HIGH, near, LOW}, {LOW, near, LOW}};
                };
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int i = 0; i < 4; i++)
            vertices.addVertex(pose, corners[i][0], corners[i][1], corners[i][2])
                    .setColor(-1)
                    .setUv(uv[i][0], uv[i][1])
                    .setOverlay(overlay)
                    .setLight(light)
                    .setNormal(pose, face.getStepX(), face.getStepY(), face.getStepZ());
    }
}
