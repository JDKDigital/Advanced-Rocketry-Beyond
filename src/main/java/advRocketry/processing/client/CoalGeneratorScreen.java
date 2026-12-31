// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiTheme;
import advRocketry.processing.CoalGeneratorMenu;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Compact native readout for the original LibVulpes coal generator. */
public final class CoalGeneratorScreen extends ModContainerScreen<CoalGeneratorMenu> {
    public CoalGeneratorScreen(CoalGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 173);
    }

    @Override
    protected void init() {
        super.init();
        slotHint(0, "gui.adv_rocketry.coal_generator.hint");
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        UiTheme.card(graphics, 8, 24, 160, 26);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        boolean burning = menu.burnTime() > 0;
        drawLine(graphics, Component.translatable("gui.adv_rocketry.coal_generator.fuel"), 36, 28, 128, UiTheme.TEXT);
        drawLine(
                graphics,
                burning
                        ? Texts.translate("gui.adv_rocketry.ui.seconds_left", (menu.burnTime() + 19) / 20)
                        : Component.translatable("gui.adv_rocketry.ui.not_running"),
                36,
                39,
                128,
                burning ? UiTheme.POSITIVE : UiTheme.MUTED);
        drawEnergy(graphics, menu.energy(), 10000, 8, 56, 160);
    }
}
