// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.processing.HoloProjectorItem;
import advRocketry.processing.ProjectorBlueprint;
import advRocketry.util.Texts;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public final class StructurePreview {
    private static final int REFRESH_TICKS = 10;
    private static final int CYCLE_TICKS = 20;
    private static final float PULSE_TICKS = 40;
    private static final float GHOST_SCALE = .5f;
    private static final float GHOST_ALPHA = .2f;
    private static final RenderType GHOST = RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
    private static List<ProjectorBlueprint.Cell> cells = List.of();
    private static List<ProjectorBlueprint.Cell> ghosts = List.of();
    private static List<BlockPos> invalid = List.of();
    private static long refreshedAt = Long.MIN_VALUE;
    private static int refreshedLayer = -2;
    private static List<Integer> layers = List.of();
    private static int selectedLayer = -1;
    private static ResourceKey<Level> dimension;

    private StructurePreview() {}

    public static void clear() {
        cells = List.of();
        ghosts = List.of();
        invalid = List.of();
        refreshedAt = Long.MIN_VALUE;
        layers = List.of();
        selectedLayer = -1;
        dimension = null;
    }

    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static boolean inSelectedDimension(Minecraft minecraft) {
        if (cells.isEmpty()) return false;
        if (minecraft.level != null && minecraft.level.dimension() == dimension) return true;
        clear();
        return false;
    }

    public static void select(Identifier id, BlockPos anchor, Direction facing) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        dimension = level.dimension();
        cells = ProjectorBlueprint.cells(level.registryAccess(), id, anchor, facing);
        layers = cells.stream()
                .map(cell -> cell.position().getY())
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
        selectedLayer = -1;
        refreshedAt = Long.MIN_VALUE;
    }

    public static void scroll(InputEvent.MouseScrollingEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!inSelectedDimension(minecraft)
                || minecraft.player == null
                || minecraft.gui.screen() != null
                || !minecraft.player.isShiftKeyDown()
                || !(minecraft.player.getMainHandItem().getItem() instanceof HoloProjectorItem)
                        && !(minecraft.player.getOffhandItem().getItem() instanceof HoloProjectorItem)
                || event.getScrollDeltaY() == 0) return;
        int count = layers.size();
        if (count == 0) return;
        int step = event.getScrollDeltaY() < 0 ? 1 : -1;
        selectedLayer = Math.floorMod(selectedLayer + step + 1, count + 1) - 1;
        minecraft.player.sendOverlayMessage(
                selectedLayer < 0
                        ? Component.translatable("gui.adv_rocketry.structure_preview.projector_all_layers")
                        : Texts.translate(
                                "gui.adv_rocketry.structure_preview.projector_layer", (selectedLayer + 1), count));
        event.setCanceled(true);
    }

    public static void render(SubmitCustomGeometryEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!inSelectedDimension(minecraft)
                || minecraft.player == null
                || !(minecraft.player.getMainHandItem().getItem() instanceof HoloProjectorItem)
                        && !(minecraft.player.getOffhandItem().getItem() instanceof HoloProjectorItem)) return;
        var camera = event.getLevelRenderState().cameraRenderState.pos;
        long gameTime = minecraft.level.getGameTime();
        if (refreshedAt == Long.MIN_VALUE
                || gameTime - refreshedAt >= REFRESH_TICKS
                || gameTime < refreshedAt
                || refreshedLayer != selectedLayer) refresh(minecraft, camera);
        if (ghosts.isEmpty() && invalid.isEmpty()) return;
        float time = gameTime + minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float pulse = .5f + .5f * (float) Math.sin(time * Math.PI * 2 / PULSE_TICKS);
        int cycle = (int) (gameTime / CYCLE_TICKS);
        var profile = EffectProfiles.get("diagnostics");
        boolean exploded =
                AdvancedRocketryConfig.advancedVfx() && profile.enabled() && minecraft.player.isShiftKeyDown();
        int bottom = layers.isEmpty() ? 0 : layers.getLast();
        PoseStack pose = event.getPoseStack();
        SubmitNodeCollector collector = event.getSubmitNodeCollector();
        BlockStateModelSet models = minecraft.getModelManager().getBlockStateModelSet();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        QuadInstance instance = new QuadInstance();
        instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
        instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
        int alpha = Math.round(255 * GHOST_ALPHA);
        List<Ghost> drawn = new ArrayList<>();
        for (ProjectorBlueprint.Cell cell : ghosts) {
            BlockState state =
                    cell.options().get(Math.floorMod(cycle, cell.options().size()));
            BlockPos pos = cell.position();
            List<BlockStateModelPart> parts = new ArrayList<>();
            models.get(state).collectParts(minecraft.level, pos, state, RandomSource.create(42L), parts);
            Matrix4f placement = new Matrix4f(pose.last().pose());
            placement.translate(
                    (float) pos.getX() + .5f,
                    (float) (pos.getY() + .5 + lift(exploded, pos, bottom)),
                    (float) pos.getZ() + .5f);
            placement.scale(GHOST_SCALE);
            placement.translate(-.5f, -.5f, -.5f);
            drawn.add(new Ghost(parts, placement));
        }
        if (!drawn.isEmpty()) {
            collector.submitCustomGeometry(pose, GHOST, (last, vertices) -> {
                for (Ghost ghost : drawn) {
                    PoseStack.Pose placed = new PoseStack.Pose();
                    placed.pose().set(ghost.matrix());
                    placed.normal().set(ghost.matrix().normal(new Matrix3f()));
                    for (BlockStateModelPart part : ghost.parts()) {
                        for (int side = -1; side < 6; side++) {
                            Direction direction = side < 0 ? null : Direction.from3DDataValue(side);
                            for (BakedQuad quad : part.getQuads(direction)) {
                                Direction shadeFace = quad.materialInfo().shadeDirectionOverride();
                                float shade = shade(shadeFace == null ? quad.direction() : shadeFace);
                                int channel = Math.round(255 * shade);
                                instance.setColor(ARGB.color(alpha, channel, channel, channel));
                                vertices.putBakedQuad(placed, quad, instance);
                            }
                        }
                    }
                }
            });
        }
        if (!invalid.isEmpty()) {
            List<BlockPos> boxes = invalid;
            float fill = .15f + .3f * pulse;
            float edge = .6f + .4f * pulse;
            collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (last, filled) -> {
                for (BlockPos pos : boxes) {
                    double lift = lift(exploded, pos, bottom);
                    box(
                            last,
                            filled,
                            pos.getX() - .005,
                            pos.getY() - .005 + lift,
                            pos.getZ() - .005,
                            pos.getX() + 1.005,
                            pos.getY() + 1.005 + lift,
                            pos.getZ() + 1.005,
                            ARGB.colorFromFloat(fill, 1, .1f, .1f));
                }
            });
            collector.submitCustomGeometry(pose, RenderTypes.lines(), (last, lines) -> {
                for (BlockPos pos : boxes) {
                    double lift = lift(exploded, pos, bottom);
                    edges(
                            last,
                            lines,
                            pos.getX() - .005,
                            pos.getY() - .005 + lift,
                            pos.getZ() - .005,
                            pos.getX() + 1.005,
                            pos.getY() + 1.005 + lift,
                            pos.getZ() + 1.005,
                            ARGB.colorFromFloat(edge, 1, .15f, .15f));
                }
            });
        }
        pose.popPose();
    }

    private record Ghost(List<BlockStateModelPart> parts, Matrix4f matrix) {}

    private static float shade(Direction direction) {
        return switch (direction) {
            case DOWN -> .5f;
            case UP -> 1f;
            case NORTH, SOUTH -> .8f;
            case WEST, EAST -> .6f;
        };
    }

    private static void box(
            PoseStack.Pose pose,
            VertexConsumer vertices,
            double x0,
            double y0,
            double z0,
            double x1,
            double y1,
            double z1,
            int color) {
        float[][] corners = new float[8][];
        for (int i = 0; i < 8; i++)
            corners[i] = new float[] {
                (float) ((i & 1) == 0 ? x0 : x1), (float) ((i & 2) == 0 ? y0 : y1), (float) ((i & 4) == 0 ? z0 : z1)
            };
        for (int[] face :
                new int[][] {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 4, 6, 2}, {1, 3, 7, 5}})
            for (int index : face)
                vertices.addVertex(pose, corners[index][0], corners[index][1], corners[index][2])
                        .setColor(color);
    }

    private static void edges(
            PoseStack.Pose pose,
            VertexConsumer lines,
            double x0,
            double y0,
            double z0,
            double x1,
            double y1,
            double z1,
            int color) {
        for (int i = 0; i < 8; i++) {
            for (int axis = 0; axis < 3; axis++) {
                if ((i & (1 << axis)) != 0) continue;
                int j = i | (1 << axis);
                float nx = axis == 0 ? 1 : 0, ny = axis == 1 ? 1 : 0, nz = axis == 2 ? 1 : 0;
                for (int corner : new int[] {i, j})
                    lines.addVertex(
                                    pose,
                                    (float) ((corner & 1) == 0 ? x0 : x1),
                                    (float) ((corner & 2) == 0 ? y0 : y1),
                                    (float) ((corner & 4) == 0 ? z0 : z1))
                            .setColor(color)
                            .setNormal(pose, nx, ny, nz)
                            .setLineWidth(2.5f);
            }
        }
    }

    private static double lift(boolean exploded, BlockPos pos, int bottom) {
        return exploded ? (pos.getY() - bottom) * .75 : 0;
    }

    private static void refresh(Minecraft minecraft, Vec3 camera) {
        refreshedAt = minecraft.level.getGameTime();
        refreshedLayer = selectedLayer;
        List<ProjectorBlueprint.Cell> nextGhosts = new ArrayList<>();
        List<BlockPos> nextInvalid = new ArrayList<>();
        int drawn = 0;
        for (ProjectorBlueprint.Cell cell : cells) {
            if (++drawn > 4096) break;
            BlockPos pos = cell.position();
            if (selectedLayer >= 0 && pos.getY() != layers.get(selectedLayer)) continue;
            if (!minecraft.level.hasChunkAt(pos) || pos.distToCenterSqr(camera) > 64 * 64) continue;
            BlockState state = minecraft.level.getBlockState(pos);
            if (cell.matches().test(state)) continue;
            if ((state.isAir() || state.canBeReplaced()) && !cell.options().isEmpty()) nextGhosts.add(cell);
            else nextInvalid.add(pos);
        }
        ghosts = List.copyOf(nextGhosts);
        invalid = List.copyOf(nextInvalid);
    }
}
