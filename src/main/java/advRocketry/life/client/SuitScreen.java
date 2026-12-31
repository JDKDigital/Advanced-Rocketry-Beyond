// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiTheme;
import advRocketry.life.SuitWorkstationMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

public final class SuitScreen<T extends AbstractContainerMenu> extends ModContainerScreen<T> {
    private final boolean workstation;

    public SuitScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title, DEFAULT_IMAGE_WIDTH, 164);
        workstation = menu instanceof SuitWorkstationMenu;
    }

    @Override
    protected void init() {
        super.init();
        for (var slot : menu.slots)
            if (!(slot.container instanceof Inventory))
                slotHint(
                        slot.index,
                        workstation && slot.index == 0
                                ? "gui.adv_rocketry.suit.hint.armor"
                                : "gui.adv_rocketry.suit.hint.module");
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        if (workstation) {
            UiTheme.card(graphics, 8, 24, 30, 41);
            UiTheme.card(graphics, 38, 24, 130, 41);
        } else UiTheme.card(graphics, 8, 24, 160, 41);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        if (workstation)
            drawLine(graphics, Component.translatable("gui.adv_rocketry.suit.armor"), 13, 29, 24, UiTheme.MUTED);
        drawLine(
                graphics,
                Component.translatable("gui.adv_rocketry.suit.modules"),
                workstation ? 44 : 14,
                29,
                110,
                UiTheme.MUTED);
    }
}
