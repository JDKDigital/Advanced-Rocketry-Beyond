// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import advRocketry.client.Submit;
import advRocketry.client.effects.EffectGeometry;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.client.effects.EffectRenderTypes;
import advRocketry.client.effects.MachineIndicators;
import advRocketry.client.effects.ShaderCompatibility;
import advRocketry.client.effects.WarpRingShader;
import advRocketry.multiblock.PlacedMultiblock;
import advRocketry.orbit.HorizontalOrbitalBlock;
import advRocketry.orbit.OrbitalBlockEntity;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.RailgunLogic;
import advRocketry.orbit.WarpCoreLighting;
import advRocketry.processing.client.FormedDeckRenderer;
import advRocketry.processing.client.FormedMaterialRenderer;
import advRocketry.processing.client.ObjModel;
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
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Renders the original MIT solar array OBJ at its controller. */
public final class OrbitalRenderer implements BlockEntityRenderer<OrbitalBlockEntity, OrbitalRenderer.State> {
    private static final Identifier MODEL = Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/solar_array.obj");
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/solar_array.png");
    private static final Identifier OBSERVATORY_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/observatory.obj");
    private static final Identifier OBSERVATORY_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/observatory.png");
    private static final Identifier ELEVATOR_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/space_elevator.obj");
    private static final Identifier ELEVATOR_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/space_elevator.png");
    private static final Identifier AREA_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/area_gravity_controller.obj");
    private static final Identifier AREA_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/area_gravity_controller.png");
    private static final Identifier LASER_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/orbital_laser.obj");
    private static final Identifier LASER_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/orbital_laser.png");
    private static final Identifier SCANNER_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/biome_scanner.obj");
    private static final Identifier SCANNER_BASE_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/biome_scanner_base.obj");
    private static final Identifier SCANNER_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/biome_scanner.png");
    private static final Identifier BEACON_MODEL = Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/beacon.obj");
    private static final Identifier BEACON_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/beacon.png");
    private static final Identifier RAILGUN_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/railgun.obj");
    private static final Identifier RAILGUN_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/railgun.png");
    private static final Identifier PROCESSOR_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/astrobody_data_processor.obj");
    private static final Identifier PROCESSOR_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/astrobody_data_processor.png");
    private static final Identifier TERRAFORMER_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/atmosphere_terraformer.obj");
    private static final Identifier TERRAFORMER_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/atmosphere_terraformer.png");
    private static final Identifier BLACK_HOLE_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/black_hole_generator.obj");
    private static final Identifier BLACK_HOLE_GLASS =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/black_hole_generator_glass.obj");
    private static final Identifier BLACK_HOLE_LIGHTS =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/black_hole_generator_lights.obj");
    private static final Identifier SCANNER_BASE_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/biome_scanner_base.png");
    private static final Identifier BLACK_HOLE_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/black_hole_generator.png");
    private static final Identifier MICROWAVE_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/microwave_receiver.obj");
    private static final Identifier MICROWAVE_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/microwave_receiver.png");
    private static final Identifier WARP_CORE_MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/warp_core.obj");
    private static final Identifier WARP_CORE_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/warp_core.png");
    private static final Identifier WARP_CORE_GLASS_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/warp_core_glass.png");
    private static final Identifier WARP_CORE_RADIATION_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/warp_core_radiation.png");
    private static final RenderType WARP_CORE_GLASS = EffectRenderTypes.containmentGlass(WARP_CORE_GLASS_TEXTURE);
    private static final RenderType CONTAINMENT_GLASS = EffectRenderTypes.containmentGlass(BLACK_HOLE_TEXTURE);
    private static final Map<Identifier, ObjModel> MODELS = new HashMap<>();
    private static final RenderType WARP_RADIATION = RenderTypes.entityTranslucentEmissive(WARP_CORE_RADIATION_TEXTURE);
    private static final int NO_OVERLAY = OverlayTexture.NO_OVERLAY;

    private enum Kind {
        NONE,
        HOLOGRAPHIC_SELECTOR,
        BLACK_HOLE,
        WARP_CORE,
        MICROWAVE,
        OBSERVATORY,
        BIOME_SCANNER,
        BEACON,
        RAILGUN,
        ASTROBODY,
        TERRAFORMER,
        ELEVATOR,
        AREA_GRAVITY,
        LASER,
        SOLAR
    }

    public static final class State extends BlockEntityRenderState {
        Kind kind = Kind.NONE;
        OrbitalBlockEntity entity;
        boolean formed;
        boolean powered;
        boolean indicatorActive;
        boolean indicatorVisible;
        Direction exposed = Direction.UP;
        Direction front = Direction.NORTH;
        float partialTick;
        long gameTime;
        int light;
        int lightAbove;
        int lightWarp;
        float openProgress;
        float areaGravity;
        boolean station;
        boolean tethered;
        BlockPos emitterOffset = BlockPos.ZERO;
        FormedMaterialRenderer.Trim trim;
        FormedDeckRenderer.Plan slabs;
    }

    public OrbitalRenderer(BlockEntityRendererProvider.Context context) {}

    public static void clearModels() {
        MODELS.clear();
        FormedMaterialRenderer.clearModel();
        HologramBodyRenderer.clearModel();
    }

    private static ObjModel model(Identifier id) {
        return MODELS.computeIfAbsent(id, ObjModel::new);
    }

    private static float yaw(Direction front) {
        return (front.getStepX() == 1 ? 180 : 0) + front.getStepZ() * 90f;
    }

    private static Direction front(OrbitalBlockEntity entity) {
        return entity.getBlockState().getValue(HorizontalOrbitalBlock.FACING);
    }

    private static Kind kind(OrbitalBlockEntity entity) {
        if (entity.holographicSelector()) return Kind.HOLOGRAPHIC_SELECTOR;
        if (entity.blackHoleGenerator()) return Kind.BLACK_HOLE;
        if (entity.warpCore()) return Kind.WARP_CORE;
        if (entity.microwaveReceiver()) return Kind.MICROWAVE;
        if (entity.observatory()) return Kind.OBSERVATORY;
        if (entity.biomeScanner()) return Kind.BIOME_SCANNER;
        if (entity.beacon()) return Kind.BEACON;
        if (entity.railgun()) return Kind.RAILGUN;
        if (entity.astrobodyProcessor()) return Kind.ASTROBODY;
        if (entity.atmosphereTerraformer()) return Kind.TERRAFORMER;
        if (entity.spaceElevator()) return Kind.ELEVATOR;
        if (entity.areaGravityController()) return Kind.AREA_GRAVITY;
        if (entity.orbitalLaser()) return Kind.LASER;
        if (entity.solarArray()) return Kind.SOLAR;
        return Kind.NONE;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public AABB getRenderBoundingBox(OrbitalBlockEntity entity) {
        if (entity.holographicSelector()) return new AABB(entity.getBlockPos()).inflate(20);
        if (entity.spaceElevator()) return new AABB(entity.getBlockPos()).inflate(6, 3000, 6);
        if (entity.microwaveReceiver()) return new AABB(entity.getBlockPos()).inflate(3, 65, 3);
        if (entity.orbitalLaser()) return new AABB(entity.getBlockPos()).inflate(12);
        if (entity.railgun()) return new AABB(entity.getBlockPos()).inflate(11);
        if (entity.astrobodyProcessor()) return new AABB(entity.getBlockPos()).inflate(3);
        if (entity.atmosphereTerraformer()) return new AABB(entity.getBlockPos()).inflate(16);
        if (entity.blackHoleGenerator() || entity.warpCore() || entity.beacon())
            return new AABB(entity.getBlockPos()).inflate(5);
        return new AABB(entity.getBlockPos()).inflate(entity.observatory() ? 6 : 3);
    }

    @Override
    public void extractRenderState(
            OrbitalBlockEntity entity,
            State state,
            float partialTick,
            Vec3 cameraPosition,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(entity, state, breakProgress);
        var level = entity.getLevel();
        state.entity = entity;
        state.kind = Kind.NONE;
        state.trim = null;
        state.slabs = null;
        state.partialTick = partialTick;
        state.formed = entity.formed;
        state.powered = entity.powerMadeLastTick > 0;
        state.exposed = entity.getBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? entity.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING)
                : Direction.UP;
        state.indicatorVisible = state.exposed.getAxis().isHorizontal();
        state.indicatorActive = entity.formed && (state.powered || entity.terraformerRunning || entity.laser.running);
        if (level == null) return;
        state.gameTime = level.getGameTime();
        BlockPos pos = entity.getBlockPos();
        state.light = LevelRenderer.getLightCoords(level, pos.relative(state.exposed));
        Kind kind = kind(entity);
        state.kind = kind;
        if (kind == Kind.NONE || kind == Kind.HOLOGRAPHIC_SELECTOR) return;
        if (!entity.formed) return;
        switch (kind) {
            case BLACK_HOLE -> state.front = front(entity);
            case WARP_CORE -> {
                state.front = front(entity);
                state.lightWarp = LevelRenderer.getLightCoords(level, pos.above(4));
                state.trim = FormedMaterialRenderer.trim(entity, pos, "WarpControls", 0, 1);
            }
            case BIOME_SCANNER -> {
                var layout = PlacedMultiblock.of(entity, "biome_scanner");
                BlockPos support = layout == null ? null : layout.first('R');
                if (support != null) state.trim = FormedMaterialRenderer.trim(entity, support, "ScannerSupport", 0, 1);
                state.lightAbove = LevelRenderer.getLightCoords(level, pos.above());
            }
            case BEACON -> {
                var layout = PlacedMultiblock.of(entity, "beacon");
                BlockPos emitter = layout == null ? null : layout.first('R');
                if (emitter != null) state.trim = FormedMaterialRenderer.trim(entity, emitter, "BeaconEmitter", 0, 1);
            }
            case RAILGUN -> {
                state.front = front(entity);
                state.slabs = FormedMaterialRenderer.slabs(PlacedMultiblock.of(entity, "railgun"));
                state.emitterOffset = RailgunLogic.emitter(entity).subtract(pos);
            }
            case ASTROBODY -> {
                state.front = front(entity);
                state.slabs = FormedMaterialRenderer.slabs(PlacedMultiblock.of(entity, "astrobody_data_processor"));
            }
            case ELEVATOR -> {
                state.front = front(entity);
                state.slabs = FormedMaterialRenderer.slabs(PlacedMultiblock.of(entity, "space_elevator"));
                state.station = level.dimension() == OrbitalRegistry.SPACE_DIMENSION;
                state.tethered = !entity.elevatorDimension.isEmpty();
            }
            case AREA_GRAVITY -> state.areaGravity = entity.areaCurrentGravity;
            case OBSERVATORY -> {
                state.front = front(entity);
                state.openProgress = entity.observation.openProgress / 100f;
            }
            case TERRAFORMER, LASER, SOLAR -> state.front = front(entity);
            default -> {}
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.entity != null) OrbitalEffects.render(state.entity, state.partialTick, collector, pose);
        submitMachine(state, pose, collector);
        if (state.indicatorVisible)
            MachineIndicators.render(
                    collector, pose, state.exposed, state.indicatorActive, 1, Vec3.atCenterOf(state.blockPos));
    }

    private void submitMachine(State state, PoseStack pose, SubmitNodeCollector collector) {
        int light = state.light;
        int overlay = NO_OVERLAY;
        if (state.kind == Kind.NONE || state.kind == Kind.HOLOGRAPHIC_SELECTOR || !state.formed) return;
        switch (state.kind) {
            case BLACK_HOLE -> submitBlackHole(state, pose, collector, light, overlay);
            case WARP_CORE -> submitWarpCore(state, pose, collector, overlay);
            case MICROWAVE -> submitMicrowaveReceiver(state, pose, collector, light, overlay);
            case OBSERVATORY -> submitObservatory(state, pose, collector, light, overlay);
            case BIOME_SCANNER -> {
                FormedMaterialRenderer.submit(state.trim, collector, pose);
                pose.pushPose();
                pose.translate(.5, 0, .5);
                model(SCANNER_BASE_MODEL)
                        .submitAll(
                                collector,
                                RenderTypes.entityCutout(SCANNER_BASE_TEXTURE),
                                pose,
                                state.lightAbove,
                                overlay,
                                -1);
                pose.popPose();
                pose.pushPose();
                pose.translate(0, 0, 1);
                model(SCANNER_MODEL)
                        .submitAll(collector, RenderTypes.entityCutout(SCANNER_TEXTURE), pose, light, overlay, -1);
                pose.popPose();
            }
            case BEACON -> {
                FormedMaterialRenderer.submit(state.trim, collector, pose);
                pose.pushPose();
                pose.translate(-.5, .002, 1.5);
                var mesh = model(BEACON_MODEL);
                RenderType type = RenderTypes.entityCutout(BEACON_TEXTURE);
                mesh.submitPart(collector, type, pose, "Base", light, overlay);
                pose.translate(1, 0, 0);
                pose.scale(.8f, 1, .8f);
                mesh.submitPart(collector, type, pose, "OuterSpin", light, overlay);
                mesh.submitPart(collector, type, pose, "InnerSpin", light, overlay);
                pose.popPose();
            }
            case RAILGUN -> {
                FormedMaterialRenderer.submitSlabs(state.slabs, collector, pose);
                pose.pushPose();
                var offset = state.emitterOffset;
                pose.translate(offset.getX() + .5, offset.getY() + .002, offset.getZ() + .5);
                pose.scale(1.002f, 1.002f, 1.002f);
                pose.mulPose(Axis.YP.rotationDegrees(yaw(state.front)));
                model(RAILGUN_MODEL)
                        .submitAll(collector, RenderTypes.entityCutout(RAILGUN_TEXTURE), pose, light, overlay, -1);
                pose.popPose();
            }
            case ASTROBODY -> {
                FormedMaterialRenderer.submitSlabs(state.slabs, collector, pose);
                pose.pushPose();
                pose.translate(.5, 0, .5);
                pose.mulPose(Axis.YP.rotationDegrees(yaw(state.front)));
                pose.translate(-.5, -1, -1.5);
                model(PROCESSOR_MODEL)
                        .submitAll(collector, RenderTypes.entityCutout(PROCESSOR_TEXTURE), pose, light, overlay, -1);
                pose.popPose();
            }
            case TERRAFORMER -> {
                ObjModel terraformerModel = model(TERRAFORMER_MODEL);
                pose.pushPose();
                pose.translate(.5, 0, .5);
                pose.mulPose(Axis.YP.rotationDegrees(yaw(state.front)));
                pose.translate(1, 0, 0);
                RenderType terraformer = RenderTypes.entityCutout(TERRAFORMER_TEXTURE);
                for (String group : new String[] {"Fan", "Body", "DarkBody", "Floor", "Tubes", "BlueRing"})
                    terraformerModel.submitPart(collector, terraformer, pose, group, light, overlay);
                pose.popPose();
            }
            case ELEVATOR -> submitElevator(state, pose, collector, light, overlay);
            case AREA_GRAVITY -> submitAreaGravity(state, pose, collector, light, overlay);
            case LASER -> {
                pose.pushPose();
                pose.translate(.5, 0, .5);
                pose.mulPose(Axis.YP.rotationDegrees(yaw(state.front)));
                pose.translate(2.5, 0, 4.5);
                model(LASER_MODEL)
                        .submitAll(collector, RenderTypes.entityCutout(LASER_TEXTURE), pose, light, overlay, -1);
                pose.popPose();
            }
            case SOLAR -> {
                pose.pushPose();
                pose.translate(.5, 0, .5);
                pose.mulPose(Axis.YP.rotationDegrees(yaw(state.front) + 180));
                pose.translate(-.5, .002, .5);
                pose.translate(.5, 0, -.5);
                pose.scale(1.004f, 1.002f, 1.004f);
                pose.translate(-.5, 0, .5);
                model(MODEL).submitAll(collector, RenderTypes.entityCutout(TEXTURE), pose, light, overlay, -1);
                SolarArrayEffects.render(state.entity, state.partialTick, collector, pose);
                pose.popPose();
            }
            default -> {}
        }
    }

    private void submitBlackHole(State state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
        pose.pushPose();
        pose.translate(.5, -1, .5);
        pose.mulPose(Axis.YP.rotationDegrees(yaw(state.front) + 90));
        pose.translate(0, 0, 1);
        model(BLACK_HOLE_MODEL)
                .submitAll(collector, RenderTypes.entityCutout(BLACK_HOLE_TEXTURE), pose, light, overlay, -1);
        boolean active = state.powered;
        if (!ShaderCompatibility.shadowPass()) {
            model(BLACK_HOLE_GLASS).submitAll(collector, CONTAINMENT_GLASS, pose, light, overlay, -1);
            model(BLACK_HOLE_LIGHTS)
                    .submitAll(
                            collector,
                            active
                                    ? RenderTypes.entityTranslucentEmissive(BLACK_HOLE_TEXTURE)
                                    : RenderTypes.entityCutout(BLACK_HOLE_TEXTURE),
                            pose,
                            active ? LightCoordsUtil.FULL_BRIGHT : light,
                            overlay,
                            active ? -1 : 0xff53606a);
        }
        pose.popPose();
    }

    private void submitWarpCore(State state, PoseStack pose, SubmitNodeCollector collector, int overlay) {
        int light = state.lightWarp;
        FormedMaterialRenderer.submit(state.trim, collector, pose);
        pose.pushPose();
        Direction back = state.front.getOpposite();
        pose.translate(.5 + back.getStepX(), 0, .5 + back.getStepZ());
        ObjModel warp = model(WARP_CORE_MODEL);
        warp.submitPart(collector, RenderTypes.entityCutout(WARP_CORE_TEXTURE), pose, "Pedestal", light, overlay);
        if (!ShaderCompatibility.shadowPass()) {
            boolean moving = !AdvancedRocketryConfig.reducedMotion();
            double time = moving ? (double) state.gameTime + state.partialTick : 0;
            int pulse = 190 + (int) (42 * Math.sin(time * .09));
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees((float) ((time * 1.2) % 360)));
            warp.submitPart(
                    collector,
                    WARP_RADIATION,
                    pose,
                    "Radiation",
                    LightCoordsUtil.FULL_BRIGHT,
                    overlay,
                    pulse << 24 | 0x00ffffff);
            pose.popPose();
            Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, glow) -> {
                EffectGeometry.beam(local, glow, new Vec3(0, .64, 0), new Vec3(0, 4.08, 0), .15, 0x444acaff);
                for (int ring = 0; ring < WarpCoreLighting.RING_COUNT; ring++) {
                    double height = WarpCoreLighting.ringHeight(time, ring);
                    double intensity = moving ? WarpCoreLighting.ringPulse(time, ring) : .5;
                    int opacity = (int) (0xef * intensity);
                    EffectGeometry.ring(local, glow, .32, height, .035, opacity << 24 | 0x54d5ff, 16);
                }
            });
            WarpRingShader.render(collector, pose, time, moving);
            warp.submitPart(collector, WARP_CORE_GLASS, pose, "Glass", light, overlay);
        }
        pose.popPose();
    }

    private void submitAreaGravity(State state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
        ObjModel areaModel = model(AREA_MODEL);
        pose.pushPose();
        pose.translate(.5, -.498, .5);
        pose.scale(1.002f, 1.002f, 1.002f);
        RenderType type = RenderTypes.entityCutout(AREA_TEXTURE);
        areaModel.submitPart(collector, type, pose, "Hull", light, overlay);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((state.gameTime + state.partialTick) * 10f * state.areaGravity));
        for (int arm = 0; arm < 5; arm++) {
            pose.mulPose(Axis.YP.rotationDegrees(72));
            areaModel.submitPart(collector, type, pose, "Arm", light, overlay);
        }
        pose.popPose();
        areaModel.submitPart(collector, RenderTypes.entityTranslucent(AREA_TEXTURE), pose, "Blur", light, overlay);
        pose.popPose();
    }

    private void submitElevator(State state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
        FormedMaterialRenderer.submitSlabs(state.slabs, collector, pose);
        ObjModel elevatorModel = model(ELEVATOR_MODEL);
        Direction front = state.front;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        if (state.station) pose.mulPose((front.getAxis() == Direction.Axis.X ? Axis.XP : Axis.ZP).rotationDegrees(180));
        pose.mulPose(Axis.YP.rotationDegrees(yaw(front)));
        pose.translate(4.5, state.station ? -1 : 0, .5);
        RenderType type = RenderTypes.entityCutout(ELEVATOR_TEXTURE);
        elevatorModel.submitPart(collector, type, pose, "Anchor", light, overlay);
        if (state.tethered) elevatorModel.submitPart(collector, type, pose, "Tether", light, overlay);
        var profile = EffectProfiles.get("elevator");
        if (state.tethered
                && EffectGeometry.visible(Vec3.atCenterOf(state.blockPos), profile)
                && EffectGeometry.reserve()) {
            pose.translate(.5, 0, -.5);
            double shift = EffectGeometry.time(state.entity.getLevel(), state.partialTick, profile) % 256;
            Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, glow) -> {
                for (int ribbon = 0; ribbon < 4; ribbon++) {
                    double angle = Math.PI / 4 + ribbon * Math.PI / 2;
                    double x = Math.cos(angle) * .95, z = Math.sin(angle) * .95;
                    EffectGeometry.beam(local, glow, new Vec3(x, 1, z), new Vec3(x, 260, z), .055, profile.argb(.35f));
                }
                for (int index = 0; index < 16; index++) {
                    double height = 4 + (index * 16 + shift) % 256;
                    EffectGeometry.ring(
                            local, glow, 1.05, height, .06, profile.argb(.5f), EffectGeometry.segments(profile));
                }
            });
        }
        pose.popPose();
    }

    private void submitMicrowaveReceiver(
            State state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
        pose.pushPose();
        pose.translate(0, 1.01, 0);
        model(MICROWAVE_MODEL)
                .submitAll(collector, RenderTypes.entityCutout(MICROWAVE_TEXTURE), pose, light, overlay, -1);
        pose.popPose();
        if (!state.powered) return;
        Submit.draw(collector, pose, EffectRenderTypes.GLOW, (local, beam) -> {
            Matrix4f matrix = local.last().pose();
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                double next = (i + 1) * Math.PI / 4;
                float x0 = (float) (Math.cos(angle) * 1.7 + .5);
                float z0 = (float) (Math.sin(angle) * 1.7 + .5);
                float x1 = (float) (Math.cos(next) * 1.7 + .5);
                float z1 = (float) (Math.sin(next) * 1.7 + .5);
                beam.addVertex(matrix, x0, 3.0f, z0).setColor(85, 100, 110, 40);
                beam.addVertex(matrix, x1, 3.0f, z1).setColor(85, 100, 110, 40);
                beam.addVertex(matrix, .5f, 65, .5f).setColor(85, 100, 110, 0);
                beam.addVertex(matrix, .5f, 65, .5f).setColor(85, 100, 110, 0);
            }
        });
    }

    private void submitObservatory(State state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
        ObjModel observatoryModel = model(OBSERVATORY_MODEL);
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(yaw(state.front)));
        pose.translate(2, -1, 0);
        RenderType type = RenderTypes.entityCutout(OBSERVATORY_TEXTURE);
        observatoryModel.submitPart(collector, type, pose, "Base", light, overlay);
        float opening = state.openProgress;
        if (opening > 0) {
            observatoryModel.submitPart(collector, type, pose, "Axis", light, overlay);
            observatoryModel.submitPart(collector, type, pose, "Scope", light, overlay);
        }
        pose.pushPose();
        pose.translate(0, 0, -opening * 1.125f);
        observatoryModel.submitPart(collector, type, pose, "CasingXMinus", light, overlay);
        pose.popPose();
        pose.pushPose();
        pose.translate(0, 0, opening * 1.125f);
        observatoryModel.submitPart(collector, type, pose, "CasingXPlus", light, overlay);
        pose.popPose();
        pose.popPose();
    }
}
