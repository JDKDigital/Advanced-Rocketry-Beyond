package advRocketry.life.client;

import advRocketry.Main;
import advRocketry.life.LifeSupportRegistry;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

public final class SpaceSuitModel implements IClientItemExtensions {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/models/armor/spacesuit.png");
    private static final List<SpaceSuitModel> PIECES = List.of(
            new SpaceSuitModel("helmet"),
            new SpaceSuitModel("chestplate"),
            new SpaceSuitModel("leggings"),
            new SpaceSuitModel("boots"));
    private final ModelLayerLocation layer;
    private final Map<Model<?>, Worn> worn = new IdentityHashMap<>();

    private SpaceSuitModel(String piece) {
        layer = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Main.MODID, "space_suit"), piece);
    }

    public static void register(RegisterClientExtensionsEvent event) {
        event.registerItem(PIECES.get(0), LifeSupportRegistry.HELMET.get());
        event.registerItem(PIECES.get(1), LifeSupportRegistry.CHEST.get());
        event.registerItem(PIECES.get(2), LifeSupportRegistry.LEGS.get());
        event.registerItem(PIECES.get(3), LifeSupportRegistry.BOOTS.get());
    }

    public static void definitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(PIECES.get(0).layer, () -> bake(empty()));
        event.registerLayerDefinition(PIECES.get(1).layer, SpaceSuitModel::chestplate);
        event.registerLayerDefinition(PIECES.get(2).layer, SpaceSuitModel::leggings);
        event.registerLayerDefinition(PIECES.get(3).layer, SpaceSuitModel::boots);
    }

    public static void forget(EntityRenderersEvent.AddLayers event) {
        for (SpaceSuitModel piece : PIECES) piece.worn.clear();
    }

    private static MeshDefinition empty() {
        MeshDefinition mesh = new MeshDefinition();
        for (String part : new String[] {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"})
            mesh.getRoot().addOrReplaceChild(part, CubeListBuilder.create(), PartPose.ZERO);
        mesh.getRoot().getChild("head").addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        return mesh;
    }

    private static LayerDefinition bake(MeshDefinition mesh) {
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static LayerDefinition chestplate() {
        MeshDefinition mesh = empty();
        PartDefinition root = mesh.getRoot();
        CubeDeformation shell = new CubeDeformation(1.0F);
        root.addOrReplaceChild(
                "body",
                CubeListBuilder.create().texOffs(64, 0).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, shell),
                PartPose.ZERO);
        root.addOrReplaceChild(
                "right_arm",
                CubeListBuilder.create().texOffs(88, 0).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, shell),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild(
                "left_arm",
                CubeListBuilder.create().texOffs(104, 0).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, shell),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        return bake(mesh);
    }

    private static LayerDefinition leggings() {
        MeshDefinition mesh = empty();
        PartDefinition root = mesh.getRoot();
        CubeDeformation shell = new CubeDeformation(0.4F);
        root.addOrReplaceChild(
                "body",
                CubeListBuilder.create()
                        .texOffs(64, 16)
                        .addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.5F)),
                PartPose.ZERO);
        root.addOrReplaceChild(
                "right_leg",
                CubeListBuilder.create().texOffs(88, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, shell),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild(
                "left_leg",
                CubeListBuilder.create().texOffs(104, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, shell),
                PartPose.offset(1.9F, 12.0F, 0.0F));
        return bake(mesh);
    }

    private static LayerDefinition boots() {
        MeshDefinition mesh = empty();
        PartDefinition root = mesh.getRoot();
        CubeDeformation shell = new CubeDeformation(0.9F);
        root.addOrReplaceChild(
                "right_leg",
                CubeListBuilder.create().texOffs(64, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, shell),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild(
                "left_leg",
                CubeListBuilder.create().texOffs(80, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, shell),
                PartPose.offset(1.9F, 12.0F, 0.0F));
        return bake(mesh);
    }

    @Override
    public Model<?> getHumanoidArmorModel(ItemStack stack, EquipmentClientInfo.LayerType type, Model original) {
        if (!(original instanceof HumanoidModel<?> armor)) return original;
        return worn.computeIfAbsent(
                armor, key -> new Worn(Minecraft.getInstance().getEntityModels().bakeLayer(layer), armor));
    }

    @Override
    public Identifier getArmorTexture(
            ItemStack stack, EquipmentClientInfo.LayerType type, EquipmentClientInfo.Layer layer, Identifier fallback) {
        return TEXTURE;
    }

    private static final class Worn extends HumanoidModel<HumanoidRenderState> {
        private final HumanoidModel<HumanoidRenderState> armor;

        @SuppressWarnings("unchecked")
        private Worn(ModelPart root, HumanoidModel<?> armor) {
            super(root);
            this.armor = (HumanoidModel<HumanoidRenderState>) armor;
        }

        @Override
        public void setupAnim(HumanoidRenderState state) {
            armor.setupAnim(state);
            root.loadPose(armor.root().storePose());
            root.xScale = armor.root().xScale;
            root.yScale = armor.root().yScale;
            root.zScale = armor.root().zScale;
            ClientHooks.copyModelProperties(armor, this);
        }
    }
}
