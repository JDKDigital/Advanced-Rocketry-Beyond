// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.client.ui.ModKeyCategory;
import advRocketry.life.DevThrusters;
import advRocketry.life.JetpackControl;
import advRocketry.life.JetpackToggle;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Sends held jump input only while a jetpack-equipped chest suit is worn. */
public final class JetpackClient {
    private static final KeyMapping TOGGLE = new KeyMapping(
            "key.adv_rocketry.toggle_jetpack", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, ModKeyCategory.MAIN);

    private static Boolean sentChoice;

    private JetpackClient() {}

    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(ModKeyCategory.MAIN);
        event.register(TOGGLE);
    }

    public static void tick(ClientTickEvent.Post event) {
        while (TOGGLE.consumeClick()) {
            var player = Minecraft.getInstance().player;
            if (player != null) ClientPacketDistributor.sendToServer(new JetpackToggle(player.isShiftKeyDown()));
        }
        sendChoice();
    }

    private static void sendChoice() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            sentChoice = null;
            return;
        }
        boolean shown = AdvancedRocketryConfig.devThrusters();
        if (!DevThrusters.dev(player) || sentChoice != null && sentChoice == shown) return;
        sentChoice = shown;
        ClientPacketDistributor.sendToServer(new DevThrusters.Choice(shown));
    }

    public static void controls(MovementInputUpdateEvent event) {
        var chest = event.getEntity().getItemBySlot(EquipmentSlot.CHEST);
        if (event.getInput().keyPresses.jump() && JetpackControl.enabled(chest))
            ClientPacketDistributor.sendToServer(new JetpackControl());
    }
}
