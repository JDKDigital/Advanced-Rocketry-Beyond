package advRocketry.life.client;

import advRocketry.Main;
import advRocketry.client.Submit;
import advRocketry.life.SpaceSuitItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.ArmorType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

public final class SpaceHelmetLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>>
        extends RenderLayer<S, M> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath(Main.MODID, "space_helmet"), "main");
    private static final ModelLayerLocation SKIN =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath(Main.MODID, "space_helmet"), "skin");
    private static final Identifier TEXTURE = texture("spacesuit");
    private static final Identifier GLOW = texture("spacesuit_glow");
    private static final Identifier VISOR = texture("spacesuit_visor");
    private static final int VISOR_FRAMES = 24;
    private static final ContextKey<Boolean> HAT =
            new ContextKey<>(Identifier.fromNamespaceAndPath(Main.MODID, "space_helmet_hat"));
    private final ModelPart shell;
    private final ModelPart helmetLights;
    private final ModelPart chestLights;
    private final ModelPart skin;

    public SpaceHelmetLayer(RenderLayerParent<S, M> parent, EntityModelSet models) {
        super(parent);
        ModelPart root = models.bakeLayer(LAYER);
        shell = root.getChild("helmet");
        helmetLights = root.getChild("helmet_lights");
        chestLights = root.getChild("chest_lights");
        skin = models.bakeLayer(SKIN).getChild("hat");
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Main.MODID, "textures/models/armor/" + name + ".png");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder helmet = CubeListBuilder.create();
        SpaceSuitModel.cube(helmet, 0, 0, -5.0F, -6.5F, -4.5F, 10.0F, 7.0F, 9.0F, 0.0F);
        SpaceSuitModel.cube(helmet, 0, 32, -4.5F, -8.1F, -4.25F, 9.0F, 2.1F, 9.0F, 0.0F);
        SpaceSuitModel.cube(helmet, 70, 64, -4.5F, -6.5F, -5.5F, 9.0F, 1.0F, 1.0F, 0.0F);
        SpaceSuitModel.cube(helmet, 70, 66, -4.5F, -1.0F, -5.5F, 9.0F, 1.5F, 1.0F, 0.0F);
        SpaceSuitModel.cube(helmet, 72, 18, -5.5F, -9.5F, -4.5F, 2.0F, 2.0F, 2.0F, 0.0F);
        SpaceSuitModel.cube(helmet, 24, 72, 3.5F, -9.5F, -4.5F, 2.0F, 2.0F, 2.0F, 0.0F);
        SpaceSuitModel.cube(helmet, 68, 74, -3.0F, 0.0F, -6.25F, 2.0F, 1.5F, 1.5F, 0.0F);
        root.addOrReplaceChild("helmet", helmet, PartPose.ZERO);
        CubeListBuilder helmetLights = CubeListBuilder.create();
        SpaceSuitModel.cube(helmetLights, 72, 18, -5.5F, -9.5F, -4.5F, 2.0F, 2.0F, 2.0F, 0.01F);
        SpaceSuitModel.cube(helmetLights, 24, 72, 3.5F, -9.5F, -4.5F, 2.0F, 2.0F, 2.0F, 0.01F);
        root.addOrReplaceChild("helmet_lights", helmetLights, PartPose.ZERO);
        CubeListBuilder chestLights = CubeListBuilder.create();
        SpaceSuitModel.cube(chestLights, 36, 32, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, 0.41F);
        SpaceSuitModel.cube(chestLights, 64, 48, -3.0F, 0.5F, 2.3F, 6.0F, 7.5F, 3.0F, 0.01F);
        root.addOrReplaceChild("chest_lights", chestLights, PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static LayerDefinition createSkin() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot()
                .addOrReplaceChild(
                        "hat",
                        CubeListBuilder.create()
                                .texOffs(32, 0)
                                .addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.25F, 0.0F, 0.2F)),
                        PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    public static void definitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, SpaceHelmetLayer::createLayer);
        event.registerLayerDefinition(SKIN, SpaceHelmetLayer::createSkin);
    }

    public static void register(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            AvatarRenderer<AbstractClientPlayer> renderer = event.getPlayerRenderer(skin);
            if (renderer != null) addTo(renderer, event.getEntityModels());
        }
        for (var skin : event.getSkins()) {
            var renderer = event.getMannequinRenderer(skin);
            if (renderer != null) addTo(renderer, event.getEntityModels());
        }
        for (EntityType<?> type : event.getEntityTypes()) {
            if (event.getRenderer(type) instanceof LivingEntityRenderer<?, ?, ?> renderer
                    && renderer.getModel() instanceof HumanoidModel<?>) addTo(renderer, event.getEntityModels());
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addTo(LivingEntityRenderer renderer, EntityModelSet models) {
        renderer.addLayer(new SpaceHelmetLayer(renderer, models));
    }

    public static void hideHat(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
            @Override
            public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
                boolean covered = state.showHat && wears(state.headEquipment, ArmorType.HELMET);
                state.setRenderData(HAT, covered);
                if (covered) state.showHat = false;
            }
        });
    }

    private static boolean wears(ItemStack stack, ArmorType type) {
        return stack.getItem() instanceof SpaceSuitItem suit && suit.getType() == type;
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
        if (wears(state.chestEquipment, ArmorType.CHESTPLATE)) {
            pose.pushPose();
            getParentModel().root().translateAndRotate(pose);
            getParentModel().body.translateAndRotate(pose);
            lights(chestLights, pose, collector);
            pose.popPose();
        }
        if (!wears(state.headEquipment, ArmorType.HELMET)) return;
        pose.pushPose();
        getParentModel().root().translateAndRotate(pose);
        getParentModel().head.translateAndRotate(pose);
        if (state instanceof AvatarRenderState player
                && player.getRenderDataOrDefault(HAT, false)
                && !player.isInvisible)
            collector.submitModelPart(
                    skin,
                    pose,
                    RenderTypes.entityTranslucent(player.skin.body().texturePath()),
                    light,
                    LivingEntityRenderer.getOverlayCoords(player, 0.0F),
                    null);
        collector.submitModelPart(
                shell, pose, RenderTypes.armorCutoutNoCull(TEXTURE), light, OverlayTexture.NO_OVERLAY, null);
        lights(helmetLights, pose, collector);
        float age = state.ageInTicks;
        collector.submitCustomGeometry(
                pose, RenderTypes.entityTranslucentEmissive(VISOR), (last, vertices) -> visor(last, vertices, age));
        pose.popPose();
    }

    private static void lights(ModelPart part, PoseStack pose, SubmitNodeCollector collector) {
        Submit.draw(
                collector,
                pose,
                RenderTypes.armorCutoutNoCull(GLOW),
                (last, vertices) -> part.render(
                        last, new Unshaded(vertices), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY));
    }

    private static void visor(PoseStack.Pose pose, VertexConsumer vertices, float age) {
        int frame = Math.floorMod((int) (age / 2.0F), VISOR_FRAMES);
        float top = (float) frame / VISOR_FRAMES;
        float bottom = (float) (frame + 1) / VISOR_FRAMES;
        corner(pose, vertices, -4.0F, -6.0F, 0.0F, top);
        corner(pose, vertices, -4.0F, -1.0F, 0.0F, bottom);
        corner(pose, vertices, 4.0F, -1.0F, 1.0F, bottom);
        corner(pose, vertices, 4.0F, -6.0F, 1.0F, top);
    }

    private static void corner(PoseStack.Pose pose, VertexConsumer vertices, float x, float y, float u, float v) {
        vertices.addVertex(pose, x / 16.0F, y / 16.0F, -0.3F)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(0.0F, 1.0F, 0.0F);
    }
}
