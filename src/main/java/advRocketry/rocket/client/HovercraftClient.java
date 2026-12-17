// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.client.ui.ModKeyCategory;
import advRocketry.rocket.HovercraftControl;
import advRocketry.rocket.HovercraftEntity;
import advRocketry.rocket.HovercraftRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class HovercraftClient {
    private static final KeyMapping UP = new KeyMapping(
            "key.adv_rocketry.hovercraft_up", InputConstants.Type.KEYBOARD, InputConstants.KEY_Z, ModKeyCategory.MAIN);
    private static final KeyMapping DOWN = new KeyMapping(
            "key.adv_rocketry.hovercraft_down",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_X,
            ModKeyCategory.MAIN);

    private HovercraftClient() {}

    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(UP);
        event.register(DOWN);
    }

    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(HovercraftRegistry.ENTITY.get(), HovercraftRenderer::new);
    }

    public static void controls(MovementInputUpdateEvent event) {
        if (!(event.getEntity().getVehicle() instanceof HovercraftEntity craft)) return;
        var input = event.getInput();
        boolean active = Minecraft.getInstance().gui.screen() == null;
        float forward = active ? input.getMoveVector().y : 0;
        float turn = active ? -input.getMoveVector().x : 0;
        boolean up = active && (UP.isDown() || input.keyPresses.jump());
        boolean down = active && DOWN.isDown();
        craft.control(event.getEntity(), forward, turn, up, down);
        ClientPacketDistributor.sendToServer(new HovercraftControl(forward, turn, up, down));
    }
}
