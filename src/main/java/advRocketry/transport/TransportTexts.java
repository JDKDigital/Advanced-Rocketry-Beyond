// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.transport;

import java.util.Locale;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

public final class TransportTexts {
    private static final String[] MODES = {
        "gui.adv_rocketry.transport.mode_insert",
        "gui.adv_rocketry.transport.mode_extract",
        "gui.adv_rocketry.transport.mode_disabled"
    };

    private TransportTexts() {}

    public static String status(TransportNetworks.Status status) {
        return "gui.adv_rocketry.transport.status." + status.name().toLowerCase(Locale.ROOT);
    }

    public static Component side(Direction side) {
        return Component.translatable("gui.adv_rocketry.transport.side." + side.getName());
    }

    public static Component mode(int mode) {
        return Component.translatable(MODES[Math.clamp(mode, 0, 2)]);
    }

    public static Component channel(int channel) {
        return channel < 0
                ? Component.translatable("gui.adv_rocketry.transport.channel.none")
                : Component.translatable(
                        "color.minecraft." + DyeColor.byId(channel).getName());
    }
}
