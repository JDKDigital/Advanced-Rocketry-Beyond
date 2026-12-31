// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiTheme;
import advRocketry.rocket.FuelingStationBlockEntity;
import advRocketry.rocket.FuelingStationMenu;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class FuelingStationScreen extends ModContainerScreen<FuelingStationMenu> {
    private Button output;

    public FuelingStationScreen(FuelingStationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, DEFAULT_IMAGE_WIDTH, 184);
    }

    private Component outputLabel() {
        return Texts.translate(
                "gui.adv_rocketry.fueling_station.output", RocketCargoPortScreen.mode(menu.outputMode()));
    }

    @Override
    protected void init() {
        super.init();
        output = action(outputLabel(), 0, 8, 67, 160, 18);
        slotHint(0, "gui.adv_rocketry.fueling_station.hint.full");
        slotHint(1, "gui.adv_rocketry.fueling_station.hint.empty");
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh(output, outputLabel());
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        UiTheme.card(graphics, 110, 24, 58, 38);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        drawBar(
                graphics,
                Component.translatable("gui.adv_rocketry.ui.fuel"),
                Texts.translate("gui.adv_rocketry.machine.millibuckets", UiTheme.number(menu.fluidAmount())),
                menu.fluidAmount() / 5000d,
                8,
                25,
                96,
                UiTheme.FUEL);
        drawBar(
                graphics,
                Component.translatable("gui.adv_rocketry.ui.energy"),
                Texts.translate("gui.adv_rocketry.machine.energy", UiTheme.number(menu.energy())),
                menu.energy() / (double) FuelingStationBlockEntity.ENERGY_CAPACITY,
                8,
                45,
                96,
                UiTheme.ENERGY);
        graphics.text(font, ">", 137, 40, UiTheme.MUTED, false);
    }
}
