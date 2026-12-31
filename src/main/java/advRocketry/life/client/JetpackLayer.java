// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life.client;

import advRocketry.Main;
import advRocketry.life.ElectricJetpackItem;
import advRocketry.life.JetpackControl;
import advRocketry.life.SpaceSuitItem;
import advRocketry.processing.client.ObjModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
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
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/jetpack.png");
    private static final Identifier ELECTRIC_TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/electric_jetpack.png");
    private static ObjModel model;

    public JetpackLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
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
        model.submitAll(
                collector,
                RenderTypes.entityCutout(jetpack.getItem() instanceof ElectricJetpackItem ? ELECTRIC_TEXTURE : TEXTURE),
                pose,
                light,
                OverlayTexture.NO_OVERLAY,
                -1);
        DevFlames.render(pose, collector, state);
        pose.popPose();
    }
}
