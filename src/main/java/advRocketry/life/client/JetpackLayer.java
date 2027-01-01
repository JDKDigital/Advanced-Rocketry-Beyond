// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import advRocketry.client.ui.UiTheme;
import advRocketry.life.ElectricJetpackItem;
import advRocketry.life.JetpackBurn;
import advRocketry.life.JetpackControl;
import advRocketry.life.SpaceSuitItem;
import advRocketry.life.SuitColors;
import advRocketry.processing.client.ObjModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Renders the original MIT jetpack OBJ when installed in a space suit. */
public final class JetpackLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier MODEL = Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/jetpack.obj");
    private static final Identifier TEXTURE = texture("jetpack");
    private static final Identifier DYE = texture("jetpack_dye");
    private static final Identifier GLOW = texture("jetpack_glow");
    private static final Identifier GLOW_DYE = texture("jetpack_glow_dye");
    private static final Identifier GLOW_CORE = texture("jetpack_glow_core");
    private static ObjModel model;

    public JetpackLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/" + name + ".png");
    }

    public static void register(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            AvatarRenderer<AbstractClientPlayer> renderer = event.getPlayerRenderer(skin);
            if (renderer != null) renderer.addLayer(new JetpackLayer(renderer));
        }
    }

    public static void clearModel() {
        model = null;
    }

    @Override
    public void submit(
            PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        ItemStack jetpack = SpaceSuitItem.findModule(state.chestEquipment, JetpackControl::jetpack);
        if (jetpack.isEmpty()) return;
        if (model == null) model = new ObjModel(MODEL);
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        boolean electric = jetpack.getItem() instanceof ElectricJetpackItem;
        String kind = electric ? "electric" : "fuel";
        SuitColors colors = SuitColors.of(state.chestEquipment);
        housing(kind, pose, collector, TEXTURE, light, -1);
        int dye = SpaceSuitModel.dye(colors);
        if (dye != 0) housing(kind, pose, collector.order(1), DYE, light, dye);
        if (colors.secondary() < 0) lights(kind, "_glow", pose, collector, GLOW, -1);
        else {
            int color = 0xff000000 | colors.secondary();
            lights(kind, "_glow", pose, collector, GLOW_DYE, color);
            lights(kind, "_core", pose, collector, GLOW_CORE, UiTheme.mix(color, -1, SpaceHelmetLayer.CORE_WHITENESS));
        }
        var level = Minecraft.getInstance().level;
        if (!state.isInvisible && level != null && level.getEntity(state.id) instanceof AbstractClientPlayer player) {
            float strength = JetpackBurn.strength(player, state.partialTick);
            if (strength > 0) {
                if (JetpackBurn.starry(player) && AdvancedRocketryConfig.devThrusters())
                    DevFlames.render(pose, collector, player, strength, state.ageInTicks);
                else
                    JetExhaust.render(
                            pose, collector, player, strength, state.ageInTicks, electric, colors.secondary());
            }
        }
        pose.popPose();
    }

    private static void housing(
            String kind,
            PoseStack pose,
            OrderedSubmitNodeCollector collector,
            Identifier texture,
            int light,
            int color) {
        var type = RenderTypes.armorCutoutNoCull(texture);
        model.submitPart(collector, type, pose, "body", light, OverlayTexture.NO_OVERLAY, color);
        model.submitPart(collector, type, pose, kind, light, OverlayTexture.NO_OVERLAY, color);
    }

    private static void lights(
            String kind, String part, PoseStack pose, SubmitNodeCollector collector, Identifier texture, int color) {
        var type = RenderTypes.armorCutoutNoCull(texture);
        model.submitLights(collector, type, pose, "body" + part, color);
        model.submitLights(collector, type, pose, kind + part, color);
    }
}
