package advRocketry.life.client;

import advRocketry.Main;
import advRocketry.life.LifeSupportRegistry;
import advRocketry.life.SuitColors;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterConditionalItemModelPropertyEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.jspecify.annotations.Nullable;

public final class SpaceSuitModel implements IClientItemExtensions {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/models/armor/spacesuit.png");
    private static final Identifier COLOR = Identifier.fromNamespaceAndPath(Main.MODID, "suit_color");
    private static final Identifier DYE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/models/armor/spacesuit_dye.png");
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

    static void cube(
            CubeListBuilder cubes,
            int u,
            int v,
            float x,
            float y,
            float z,
            float width,
            float height,
            float depth,
            float grow) {
        int w = (int) (width + 0.001F);
        int h = (int) (height + 0.001F);
        int d = (int) (depth + 0.001F);
        float growX = (width - w) / 2.0F;
        float growY = (height - h) / 2.0F;
        float growZ = (depth - d) / 2.0F;
        cubes.texOffs(u, v)
                .addBox(
                        x + growX,
                        y + growY,
                        z + growZ,
                        w,
                        h,
                        d,
                        new CubeDeformation(growX + grow, growY + grow, growZ + grow));
    }

    private static LayerDefinition chestplate() {
        MeshDefinition mesh = empty();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder body = CubeListBuilder.create();
        cube(body, 36, 32, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, 0.4F);
        cube(body, 38, 0, -4.75F, 8.5F, -2.85F, 9.5F, 2.0F, 5.0F, 0.0F);
        cube(body, 72, 13, -4.5F, 9.5F, -4.75F, 4.0F, 3.5F, 2.0F, 0.0F);
        cube(body, 64, 48, -3.0F, 0.5F, 2.3F, 6.0F, 7.5F, 3.0F, 0.0F);
        cube(body, 38, 13, -5.5F, 1.0F, -5.75F, 4.25F, 1.5F, 1.5F, 0.0F);
        cube(body, 16, 72, -7.0F, -2.0F, -5.75F, 1.5F, 4.5F, 3.0F, 0.0F);
        cube(body, 72, 6, -7.0F, -1.9F, -2.75F, 1.5F, 1.5F, 6.5F, 0.0F);
        cube(body, 64, 71, -7.0F, -2.0F, 3.5F, 1.5F, 6.0F, 1.5F, 0.0F);
        cube(body, 48, 13, -5.5F, 2.5F, 3.25F, 3.0F, 1.5F, 1.5F, 0.0F);
        root.addOrReplaceChild("body", body, PartPose.offset(0.0F, 0.0F, 0.0F));
        CubeListBuilder rightArm = CubeListBuilder.create();
        cube(rightArm, 56, 7, -3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, 0.3F);
        cube(rightArm, 70, 68, -3.0F, 6.5F, -2.0F, 4.0F, 2.0F, 4.0F, 0.55F);
        root.addOrReplaceChild("right_arm", rightArm, PartPose.offset(-5.0F, 2.0F, 0.0F));
        CubeListBuilder leftArm = CubeListBuilder.create();
        cube(leftArm, 0, 59, -1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, 0.3F);
        cube(leftArm, 48, 71, -1.0F, 6.5F, -2.0F, 4.0F, 2.0F, 4.0F, 0.55F);
        root.addOrReplaceChild("left_arm", leftArm, PartPose.offset(5.0F, 2.0F, 0.0F));
        return bake(mesh);
    }

    private static LayerDefinition leggings() {
        MeshDefinition mesh = empty();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder rightLeg = CubeListBuilder.create();
        cube(rightLeg, 32, 64, -2.55F, -0.5F, -2.3F, 4.85F, 9.0F, 4.6F, 0.0F);
        cube(rightLeg, 66, 0, -2.75F, 2.0F, -2.55F, 4.5F, 1.5F, 5.0F, 0.0F);
        root.addOrReplaceChild("right_leg", rightLeg, PartPose.offset(-2.0F, 12.0F, 0.0F));
        CubeListBuilder leftLeg = CubeListBuilder.create();
        cube(leftLeg, 16, 59, -2.3F, -0.5F, -2.3F, 4.6F, 9.0F, 4.6F, 0.02F);
        cube(leftLeg, 64, 58, -1.95F, 2.0F, -2.55F, 4.5F, 1.5F, 5.0F, 0.02F);
        root.addOrReplaceChild("left_leg", leftLeg, PartPose.offset(2.0F, 12.0F, 0.0F));
        return bake(mesh);
    }

    private static LayerDefinition boots() {
        MeshDefinition mesh = empty();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder rightBoot = CubeListBuilder.create();
        cube(rightBoot, 60, 32, -3.1F, 9.2F, -3.1F, 5.4F, 3.1F, 6.0F, 0.0F);
        cube(rightBoot, 48, 64, -3.15F, 8.25F, -3.25F, 5.0F, 1.5F, 6.0F, 0.0F);
        root.addOrReplaceChild("right_leg", rightBoot, PartPose.offset(-2.0F, 12.0F, 0.0F));
        CubeListBuilder leftBoot = CubeListBuilder.create();
        cube(leftBoot, 56, 23, -2.3F, 9.2F, -3.1F, 5.05F, 3.1F, 6.0F, 0.02F);
        cube(leftBoot, 60, 41, -2.1F, 8.25F, -3.25F, 5.0F, 1.5F, 6.0F, 0.02F);
        root.addOrReplaceChild("left_leg", leftBoot, PartPose.offset(2.0F, 12.0F, 0.0F));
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
        return layer.dyeable().isPresent() ? DYE : TEXTURE;
    }

    @Override
    public int getArmorLayerTintColor(ItemStack stack, EquipmentClientInfo.Layer layer, int index, int fallback) {
        return layer.dyeable().isPresent() ? dye(SuitColors.of(stack)) : -1;
    }

    public record Tint(boolean secondary) implements ItemTintSource, ConditionalItemModelProperty {
        private static final MapCodec<Tint> MAP_CODEC =
                Codec.BOOL.fieldOf("secondary").xmap(Tint::new, Tint::secondary);

        @Override
        public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
            return 0xff000000 | color(stack);
        }

        @Override
        public boolean get(
                ItemStack stack,
                @Nullable ClientLevel level,
                @Nullable LivingEntity owner,
                int seed,
                ItemDisplayContext context) {
            return color(stack) >= 0;
        }

        private int color(ItemStack stack) {
            SuitColors colors = SuitColors.of(stack);
            return secondary ? colors.secondary() : colors.primary();
        }

        @Override
        public MapCodec<Tint> type() {
            return MAP_CODEC;
        }
    }

    public static void itemColors(RegisterColorHandlersEvent.ItemTintSources event) {
        event.register(COLOR, Tint.MAP_CODEC);
    }

    public static void itemProperties(RegisterConditionalItemModelPropertyEvent event) {
        event.register(COLOR, Tint.MAP_CODEC);
    }

    static int dye(SuitColors colors) {
        return colors.primary() < 0 ? 0 : 0xff000000 | colors.primary();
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
