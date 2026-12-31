// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiTheme;
import advRocketry.life.OxygenBlockEntity;
import advRocketry.life.OxygenMenu;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class OxygenScreen extends ModContainerScreen<OxygenMenu> {
    public OxygenScreen(OxygenMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 200, menu.charger() ? 86 : 92);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawTitle(graphics);
        boolean hydrogen = menu.charger() && menu.value(4) == 1;
        drawBar(
                graphics,
                Component.translatable(
                        hydrogen ? "fluid_type.adv_rocketry.hydrogen" : "fluid_type.adv_rocketry.oxygen"),
                Texts.translate(
                        "gui.adv_rocketry.ui.mb",
                        UiTheme.number(menu.value(1)),
                        UiTheme.number(OxygenBlockEntity.TANK_CAPACITY)),
                menu.value(1) / (double) OxygenBlockEntity.TANK_CAPACITY,
                8,
                26,
                184,
                hydrogen ? UiTheme.NEGATIVE : UiTheme.FUEL);
        if (menu.charger()) {
            drawEnergy(graphics, menu.value(0), OxygenBlockEntity.CHARGER_ENERGY_CAPACITY, 8, 46, 184);
            drawLine(
                    graphics,
                    Component.translatable("gui.adv_rocketry.oxygen.stand_here_to_refill_your_suit"),
                    8,
                    69,
                    184,
                    UiTheme.MUTED);
            return;
        }
        drawEnergy(graphics, menu.value(0), OxygenBlockEntity.ENERGY_CAPACITY, 8, 46, 184);
        boolean active = menu.value(3) == 1;
        drawPair(
                graphics,
                Texts.translate("gui.adv_rocketry.oxygen.room_volume", UiTheme.number(menu.value(2))),
                Component.translatable(
                        active
                                ? "gui.adv_rocketry.oxygen.supplying_breathable_air"
                                : "gui.adv_rocketry.oxygen.inactive"),
                8,
                70,
                184,
                active ? UiTheme.POSITIVE : UiTheme.WARNING);
    }
}
