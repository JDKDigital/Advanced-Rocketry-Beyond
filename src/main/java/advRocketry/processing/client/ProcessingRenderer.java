// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing.client;

import advRocketry.Main;
import advRocketry.client.Submit;
import advRocketry.client.effects.EffectGeometry;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.client.effects.EffectRenderTypes;
import advRocketry.client.effects.MachineIndicators;
import advRocketry.processing.MachineType;
import advRocketry.processing.ProcessingBlock;
import advRocketry.processing.ProcessingBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Original model coordinates and animation transforms, using modern vertex buffers. */
public final class ProcessingRenderer implements BlockEntityRenderer<ProcessingBlockEntity, ProcessingRenderer.State> {
    private static final Map<MachineType, ObjModel> MODELS = new HashMap<>();
    private static final Identifier ARC_CONTROLS =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/block/electric_arc_furnace_controls.png");
    private static final int NO_OVERLAY = OverlayTexture.NO_OVERLAY;

    private final ItemModelResolver items;
    private final Map<ProcessingBlock, BlockEntityRenderer<ProcessingBlockEntity, ?>> custom = new HashMap<>();

    public static final class State extends BlockEntityRenderState {
        MachineType machine;
        boolean formed;
        boolean running;
        Direction facing = Direction.NORTH;
        float progress;
        int progressTicks;
        long gameTime;
        float partialTick;
        int frontLight;
        int arcLight;
        int rodColor = -1;
        int liquidColor;
        boolean showItem;
        final ItemStackRenderState item = new ItemStackRenderState();
        FormedDeckRenderer.Plan slabs;
        CustomModel<?> custom;
    }

    private record CustomModel<S extends BlockEntityRenderState>(
            BlockEntityRenderer<ProcessingBlockEntity, S> renderer, S state) {
        void submit(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            renderer.submit(state, pose, collector, camera);
        }
    }

    public ProcessingRenderer(
            BlockEntityRendererProvider.Context context,
            Map<ProcessingBlock, BlockEntityRendererProvider<ProcessingBlockEntity, ?>> providers) {
        items = context.itemModelResolver();
        providers.forEach((machine, provider) -> custom.put(machine, provider.create(context)));
    }

    private static <S extends BlockEntityRenderState> CustomModel<S> extract(
            BlockEntityRenderer<ProcessingBlockEntity, S> renderer,
            ProcessingBlockEntity tile,
            float partialTick,
            Vec3 cameraPosition,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        S state = renderer.createRenderState();
        renderer.extractRenderState(tile, state, partialTick, cameraPosition, breakProgress);
        return new CustomModel<>(renderer, state);
    }

    public static void clearModels() {
        MODELS.clear();
    }

    private static Identifier modelPath(String id) {
        return Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/" + id + ".obj");
    }

    private static Identifier texturePath(String id) {
        return Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/" + id + ".png");
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public AABB getRenderBoundingBox(ProcessingBlockEntity tile) {
        var renderer = custom.get(tile.block());
        return renderer == null ? new AABB(tile.getBlockPos()).inflate(6) : renderer.getRenderBoundingBox(tile);
    }

    @Override
    public boolean shouldRender(ProcessingBlockEntity tile, Vec3 cameraPosition) {
        var renderer = custom.get(tile.block());
        return renderer == null
                ? BlockEntityRenderer.super.shouldRender(tile, cameraPosition)
                : renderer.shouldRender(tile, cameraPosition);
    }

    @Override
    public void extractRenderState(
            ProcessingBlockEntity tile,
            State state,
            float partialTick,
            Vec3 cameraPosition,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(tile, state, breakProgress);
        var level = tile.getLevel();
        state.machine = tile.block().builtIn();
        state.formed = tile.getBlockState().getValue(ProcessingBlock.FORMED);
        state.facing = tile.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        state.running = tile.running();
        state.progress = tile.progress(partialTick);
        state.partialTick = partialTick;
        state.gameTime = level == null ? 0 : level.getGameTime();
        state.progressTicks = tile.progressTicks();
        state.showItem = false;
        state.slabs = null;
        state.custom = null;
        state.item.clear();
        if (!state.formed || level == null) return;
        state.frontLight =
                LevelRenderer.getLightCoords(level, tile.getBlockPos().relative(state.facing));
        var renderer = custom.get(tile.block());
        if (renderer != null) state.custom = extract(renderer, tile, partialTick, cameraPosition, breakProgress);
        MachineType machine = state.machine;
        if (machine == null) return;
        if (machine == MachineType.PRECISION_LASER_ETCHER) state.slabs = FormedMaterialRenderer.slabs(tile.structure());
        if (machine == MachineType.ELECTRIC_ARC_FURNACE)
            state.arcLight =
                    LevelRenderer.getLightCoords(level, tile.getBlockPos().above(5));
        ItemStack stack = ItemStack.EMPTY;
        switch (machine) {
            case LATHE -> state.rodColor = ProcessingClient.partColor(tile.displayedOutput()) | 0xff000000;
            case PRECISION_ASSEMBLER -> {
                if (state.running) stack = tile.displayedOutput();
            }
            case CUTTING_MACHINE -> {
                if (state.running) stack = state.progress < .65 ? tile.displayedInput() : tile.displayedOutput();
            }
            case CRYSTALLIZER -> {
                ItemStack output = tile.displayedOutput();
                if (state.running && !output.isEmpty()) {
                    stack = output;
                    int tint = ProcessingClient.partColor(output);
                    state.liquidColor = 0xe4000000
                            | ((tint & 255) / 2 << 16)
                            | (((tint >> 8) & 255) / 2 << 8)
                            | ((tint >> 16) & 255) / 2;
                }
            }
            default -> {}
        }
        if (!stack.isEmpty()) {
            items.updateForTopItem(state.item, stack, ItemDisplayContext.FIXED, level, null, 0);
            state.showItem = !state.item.isEmpty();
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.custom != null) state.custom.submit(pose, collector, camera);
        else submitMachine(state, pose, collector);
        MachineIndicators.render(
                collector, pose, state.facing, state.running, state.progress, Vec3.atCenterOf(state.blockPos));
    }

    private void submitMachine(State state, PoseStack pose, SubmitNodeCollector collector) {
        MachineType machine = state.machine;
        if (!state.formed || machine == null) return;
        if (machine == MachineType.PRECISION_LASER_ETCHER)
            FormedMaterialRenderer.submitSlabs(state.slabs, collector, pose);
        if (machine == MachineType.ELECTRIC_ARC_FURNACE) {
            submitArcFurnace(state, pose, collector);
            return;
        }
        ObjModel model = MODELS.computeIfAbsent(machine, type -> new ObjModel(modelPath(type.id())));
        Identifier texture = texturePath(machine.id());
        RenderType type = RenderTypes.entityCutout(texture);
        Direction facing = state.facing;
        int light = state.frontLight;
        int overlay = NO_OVERLAY;
        float progress = state.progress;
        boolean running = state.running;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        float angle;
        if (machine == MachineType.CHEMICAL_REACTOR
                || machine == MachineType.CENTRIFUGE
                || machine == MachineType.ELECTROLYZER) {
            angle = (facing.getStepZ() == 1 ? 180 : 0) - facing.getStepX() * 90;
        } else if (machine == MachineType.LATHE || machine == MachineType.PRECISION_LASER_ETCHER) {
            angle = (facing.getStepX() == 1 ? 0 : 180) + facing.getStepZ() * 90;
        } else {
            angle = (facing.getStepX() == 1 ? 180 : 0) + facing.getStepZ() * 90;
        }
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        switch (machine) {
            case LATHE -> pose.translate(-0.5, -1, -2.5);
            case ROLLING_MACHINE, CRYSTALLIZER -> pose.translate(-0.5, 0, -1.5);
            case CHEMICAL_REACTOR -> pose.translate(1.5, -1, -0.5);
            case CENTRIFUGE -> pose.translate(-0.5, -1, 1.5);
            case PRECISION_LASER_ETCHER -> pose.translate(0.5, 0, 1.5);
            case CUTTING_MACHINE -> pose.translate(-0.5, 0, -1.5);
            case ELECTROLYZER -> pose.translate(1.5, 0, -0.5);
            default -> pose.translate(-0.5, 0, -0.5);
        }
        switch (machine) {
            case LATHE -> {
                model.submitPart(collector, type, pose, "Hull", light, overlay);
                pose.pushPose();
                if (running) pose.translate(0, 0, progress < 0.95 ? -(progress / 0.85) : -((1 - progress) / 0.05));
                model.submitPart(collector, type, pose, "Tool", light, overlay);
                pose.popPose();
                pose.pushPose();
                pose.translate(0.375, 0.9375, 0);
                if (running) pose.mulPose(Axis.ZP.rotationDegrees(progress * 1500));
                model.submitPart(collector, type, pose, "Shaft", light, overlay);
                pose.popPose();
                if (running) {
                    pose.pushPose();
                    pose.translate(.375, 1.1875, 0);
                    pose.mulPose(Axis.ZP.rotationDegrees(progress * 1500));
                    model.submitPart(collector, type, pose, "Rod", light, overlay, state.rodColor | 0xff000000);
                    pose.popPose();
                }
            }
            case ROLLING_MACHINE -> {
                model.submitPart(collector, type, pose, "Hull", light, overlay);
                roller(collector, type, model, "Roller_1", 1.375, 0.6875, -progress * 720, pose, light, overlay);
                roller(collector, type, model, "Roller_2", 1.9375, 0.6875, -progress * 720, pose, light, overlay);
                roller(collector, type, model, "Roller_3", 1.65625, 1.125, progress * 720, pose, light, overlay);
            }
            case CENTRIFUGE -> {
                model.submitPart(collector, type, pose, "Hull", light, overlay);
                pose.pushPose();
                if (running) pose.mulPose(Axis.YP.rotationDegrees((state.gameTime + state.partialTick) * -100));
                model.submitPart(collector, type, pose, "Cylinder", light, overlay);
                pose.popPose();
            }
            case PRECISION_ASSEMBLER -> {
                model.submitPart(collector, type, pose, "Hull", light, overlay);
                pose.pushPose();
                if (running) pose.translate(0, 0, 3 * progress);
                model.submitPart(collector, type, pose, "Tray", light, overlay);
                pose.popPose();
                if (running && state.showItem)
                    movingItem(state, 1, 1.2, 3 * progress + .75, pose, collector, light, overlay);
                int stage = 0;
                for (String group : new String[] {"ProcessA", "ProcessB", "ProcessC"}) {
                    pose.pushPose();
                    float step = 18 * progress - 6 * stage;
                    if (running) {
                        if (stage < 2 && step > 2 && step < 4) pose.translate(0, -.25 * (1 - Math.abs(step - 3)), 0);
                        if (stage == 2 && step > 1 && step < 3) {
                            pose.translate(1.55, 1.47, 0);
                            pose.mulPose(Axis.ZP.rotationDegrees(90 * (1 - Math.abs(step - 2))));
                            pose.translate(-1.55, -1.47, 0);
                        }
                    }
                    model.submitPart(collector, type, pose, group, light, overlay);
                    pose.popPose();
                    stage++;
                }
            }
            case PRECISION_LASER_ETCHER -> {
                model.submitPart(collector, type, pose, "Hull", light, overlay);
                pose.pushPose();
                float sweep = (progress * 16) % 1;
                double advance = progress < .875
                        ? progress - sweep / 16 + (sweep > .875 ? (sweep - .875) / 2 : 0)
                        : (1 - progress) / .15;
                double traverse = sweep < .875 ? sweep : (1 - sweep) / .15;
                if (running) pose.translate(0, 0, advance);
                model.submitPart(collector, type, pose, "Mount", light, overlay);
                pose.pushPose();
                if (running && progress < .875) pose.translate(-traverse, 0, 0);
                model.submitPart(collector, type, pose, "Laser", light, overlay);
                var laserProfile = EffectProfiles.get("etcher");
                if (running
                        && progress < .875
                        && EffectGeometry.visible(Vec3.atCenterOf(state.blockPos), laserProfile)
                        && EffectGeometry.reserve()) {
                    double radius = Math.max(Math.abs(-1.06 - traverse + 1.5), Math.abs(-1.94 + advance + 1.5));
                    double surface = radius <= .25 ? 1.4375 : radius <= .375 ? 1.40625 : radius <= .5 ? 1.3125 : 1;
                    double contact = surface + .006;
                    Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, beam) -> {
                        EffectGeometry.beam(
                                local,
                                beam,
                                new Vec3(-1.06, 1.56, -1.94),
                                new Vec3(-1.06, contact, -1.94),
                                .012,
                                laserProfile.argb(.9f));
                        local.pushPose();
                        local.translate(-1.06, contact, -1.94);
                        EffectGeometry.ring(
                                local, beam, .055, 0, .018, (laserProfile.argb(1) & 0xff000000) | 0xeaffff, 12);
                        local.popPose();
                    });
                }
                pose.popPose();
                pose.popPose();
            }
            case CUTTING_MACHINE -> {
                model.submitPart(collector, type, pose, "Hull", light, overlay);
                pose.pushPose();
                if (running) {
                    pose.translate(1, 1, 1.5);
                    pose.mulPose(Axis.XP.rotationDegrees(-6 * (state.progressTicks + state.partialTick)));
                    pose.translate(-1, -1, -1.5);
                }
                model.submitPart(collector, type, pose, "Saw", light, overlay);
                pose.popPose();
                if (running && state.showItem)
                    movingItem(state, 1, 1.05, 2.2 * progress + .45, pose, collector, light, overlay);
            }
            case CRYSTALLIZER -> {
                model.submitPart(collector, type, pose, "Hull", light, overlay);
                if (running && state.showItem) {
                    for (double z : new double[] {.7, 1.5, 2.3}) {
                        pose.pushPose();
                        pose.translate(1, 1.2, z);
                        pose.mulPose(Axis.YP.rotationDegrees((state.gameTime + state.partialTick) % 360));
                        pose.scale(progress, progress, progress);
                        item(state, pose, collector, light, overlay);
                        pose.popPose();
                    }
                    pose.pushPose();
                    pose.translate(0, 1.1, 0);
                    pose.scale(1, Math.max(0, progress < .05 ? 20 * progress : 1.1f - progress * 1.111f), 1);
                    pose.translate(0, -1.1, 0);
                    model.submitPart(
                            collector, RenderTypes.debugQuads(), pose, "Liquid", light, overlay, state.liquidColor);
                    pose.popPose();
                }
            }
            case ELECTROLYZER -> {
                model.submitAll(collector, type, pose, light, overlay, -1);
                if (running) {
                    float time = state.gameTime & 0xffff;
                    float y = .1f * (float) Math.sin(time * 2), z = .1f * (float) Math.sin((time + 200) * 3);
                    float[] ys = {0, y, -y, y, 0}, zs = {0, z, -z, z, 0};
                    Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, arc) -> {
                        for (int segment = 0; segment < 4; segment++) {
                            float x0 = -1.8f + segment * .15f, x1 = x0 + .15f;
                            for (int plane = 0; plane < 2; plane++) {
                                float dy = plane == 0 ? .01f : 0, dz = plane == 1 ? .01f : 0;
                                arc.addVertex(local.last(), x0, 1.4f + ys[segment] - dy, 1 + zs[segment] - dz)
                                        .setColor(163, 163, 255, 102);
                                arc.addVertex(local.last(), x1, 1.4f + ys[segment + 1] - dy, 1 + zs[segment + 1] - dz)
                                        .setColor(163, 163, 255, 102);
                                arc.addVertex(local.last(), x1, 1.4f + ys[segment + 1] + dy, 1 + zs[segment + 1] + dz)
                                        .setColor(163, 163, 255, 102);
                                arc.addVertex(local.last(), x0, 1.4f + ys[segment] + dy, 1 + zs[segment] + dz)
                                        .setColor(163, 163, 255, 102);
                            }
                        }
                    });
                }
            }
            default -> model.submitAll(collector, type, pose, light, overlay, 0xffffffff);
        }
        pose.popPose();
    }

    private static void submitArcFurnace(State state, PoseStack pose, SubmitNodeCollector collector) {
        Direction facing = state.facing;
        int light = state.arcLight;
        float angle =
                switch (facing) {
                    case EAST -> 270;
                    case SOUTH -> 180;
                    case WEST -> 90;
                    default -> 0;
                };
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        pose.translate(0, 1.5, 2);
        pose.scale(1.008f, 1.008f, 1.008f);
        pose.translate(0, -1.5, -2);
        MODELS.computeIfAbsent(MachineType.ELECTRIC_ARC_FURNACE, type -> new ObjModel(modelPath(type.id())))
                .submitAll(
                        collector,
                        RenderTypes.entityCutout(texturePath("electric_arc_furnace")),
                        pose,
                        light,
                        NO_OVERLAY,
                        -1);
        int panelLight = state.frontLight;
        float[][] corners = {{.5f, 1, -.56f}, {-.5f, 1, -.56f}, {-.5f, 0, -.56f}, {.5f, 0, -.56f}};
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(ARC_CONTROLS), (last, controls) -> {
            for (int i = 0; i < 4; i++)
                controls.addVertex(last, corners[i][0], corners[i][1], corners[i][2])
                        .setColor(-1)
                        .setUv(uv[i][0], uv[i][1])
                        .setOverlay(NO_OVERLAY)
                        .setLight(panelLight)
                        .setNormal(last, 0, 0, -1);
        });
        pose.popPose();
    }

    private static void movingItem(
            State state,
            double x,
            double y,
            double z,
            PoseStack pose,
            SubmitNodeCollector collector,
            int light,
            int overlay) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        item(state, pose, collector, light, overlay);
        pose.popPose();
    }

    private static void item(State state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
        if (!state.showItem) return;
        pose.scale(.5f, .5f, .5f);
        state.item.submit(pose, collector, light, overlay, 0);
    }

    private static void roller(
            SubmitNodeCollector collector,
            RenderType type,
            ObjModel model,
            String group,
            double x,
            double y,
            float angle,
            PoseStack pose,
            int light,
            int overlay) {
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        model.submitPart(collector, type, pose, group, light, overlay);
        pose.popPose();
    }
}
