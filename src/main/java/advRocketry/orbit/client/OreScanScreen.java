// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiTheme;
import advRocketry.orbit.OreScanMenu;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class OreScanScreen extends ModContainerScreen<OreScanMenu> {
    public OreScanScreen(OreScanMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 188, 212);
    }

    private static int heat(int ore) {
        double value = ore / 255d;
        return value < .5
                ? UiTheme.mix(0xff131a20, 0xff1c7a6d, value * 2)
                : UiTheme.mix(0xff1c7a6d, 0xfff7d35c, value * 2 - 1);
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        UiTheme.inset(graphics, 12, 24, 164, 164, UiTheme.BORDER);
        for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++)
                graphics.fill(14 + x * 10, 26 + z * 10, 23 + x * 10, 35 + z * 10, heat(menu.pixel(x, z)));
        UiTheme.roundOutline(graphics, 93, 105, 11, 11, 1, UiTheme.TEXT);
        for (int step = 0; step < 60; step++) graphics.fill(80 + step, 195, 81 + step, 201, heat(step * 255 / 59));
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawTitle(graphics);
        drawLine(graphics, Component.translatable("gui.adv_rocketry.ore_scan.density"), 12, 194, 50, UiTheme.MUTED);
        Component low = Component.translatable("gui.adv_rocketry.ore_scan.low");
        graphics.text(font, low, 76 - font.width(low), 194, UiTheme.MUTED, false);
        drawLine(graphics, Component.translatable("gui.adv_rocketry.ore_scan.high"), 144, 194, 32, UiTheme.MUTED);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int x = Math.floorDiv(mouseX - leftPos - 14, 10), z = Math.floorDiv(mouseY - topPos - 26, 10);
        if (x < 0 || x > 15 || z < 0 || z > 15) return;
        int ores = (menu.pixel(x, z) + 1) / 64;
        graphics.setTooltipForNextFrame(
                font,
                Texts.translate("gui.adv_rocketry.ore_scan.cell", x * 2 - 16, z * 2 - 16, ores > 3 ? "4+" : ores),
                mouseX,
                mouseY);
    }
}
