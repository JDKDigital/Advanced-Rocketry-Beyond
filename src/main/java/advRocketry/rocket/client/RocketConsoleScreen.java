// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiButton;
import advRocketry.client.ui.UiTheme;
import advRocketry.rocket.RocketConsoleMenu;
import advRocketry.space.GalaxySync;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class RocketConsoleScreen extends ModContainerScreen<RocketConsoleMenu> {
    private int padOffset;
    private Button destinationButton;
    private final Button[] padRows = new Button[4];

    public RocketConsoleScreen(RocketConsoleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 390, Math.max(216, menu.inventoryY + 92));
    }

    private UiButton button(Component label, int action, int x, int y, int width) {
        return (UiButton) addRenderableWidget(UiButton.builder(
                        label, clicked -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action))
                .bounds(leftPos + x, topPos + y, width, 18)
                .build());
    }

    @Override
    protected void init() {
        super.init();
        button(Component.literal("<"), 0, 13, 43, 18).active = menu.pages > 1;
        button(Component.literal(">"), 1, 163, 43, 18).active = menu.pages > 1;
        destinationButton = button(Component.translatable("gui.adv_rocketry.rocket.next_destination"), 4, 200, 40, 176);
        button(Component.translatable("gui.adv_rocketry.rocket.automatic_pad"), 5, 200, 61, 176);
        for (int row = 0; row < padRows.length; row++) {
            final int index = row;
            padRows[row] = addRenderableWidget(UiButton.builder(
                            Component.empty(),
                            clicked -> minecraft.gameMode.handleInventoryButtonClick(
                                    menu.containerId, 10 + padOffset + index))
                    .bounds(leftPos + 200, topPos + 95 + row * 20, 170, 18)
                    .build());
        }
        button(Component.translatable("gui.adv_rocketry.rocket.disassemble"), 2, 200, imageHeight - 28, 86)
                .tone(UiButton.Tone.DANGER);
        button(Component.translatable("gui.adv_rocketry.rocket.launch"), 3, 290, imageHeight - 28, 86)
                .tone(UiButton.Tone.PRIMARY);
        refreshPads();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        destinationButton.active = menu.value(3) != 0;
        destinationButton.setMessage(
                destinationButton.active
                        ? Component.translatable("gui.adv_rocketry.rocket_console.next_destination")
                        : Component.translatable("gui.adv_rocketry.rocket_console.destination_set_by_chip"));
    }

    private void refreshPads() {
        for (int row = 0; row < padRows.length; row++) {
            int index = padOffset + row;
            padRows[row].visible = index < menu.pads.size();
            if (!padRows[row].visible) continue;
            var pad = menu.pads.get(index);
            Component name = Component.literal(
                    pad.name().isBlank()
                            ? pad.position().getX() + ", " + pad.position().getZ()
                            : pad.name());
            padRows[row].setMessage(
                    pad.occupied() ? Texts.translate("gui.adv_rocketry.rocket_console.occupied", name) : name);
            ((UiButton) padRows[row]).selected(pad.position().equals(menu.selectedPad));
            padRows[row].active = !pad.occupied();
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (x >= leftPos + 200 && x < leftPos + 376 && y >= topPos + 95 && y < topPos + 175) {
            padOffset = Math.max(
                    0,
                    Math.min(Math.max(0, menu.pads.size() - padRows.length), padOffset - (int) Math.signum(vertical)));
            refreshPads();
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        UiTheme.card(graphics, 8, 39, 178, menu.inventoryY - 54);
        if (menu.pads.size() > padRows.length) {
            int thumb = Math.max(8, 78 * padRows.length / menu.pads.size());
            int offset = (78 - thumb) * padOffset / (menu.pads.size() - padRows.length);
            graphics.fill(373, 95, 376, 173, UiTheme.INSET);
            graphics.fill(373, 95 + offset, 376, 95 + offset + thumb, UiTheme.ACCENT);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        double fuel = menu.value(0) / (double) Math.max(1, menu.value(1));
        drawBar(
                graphics,
                Component.translatable(menu.value(4) == 1 ? "gui.adv_rocketry.ui.energy" : "gui.adv_rocketry.ui.fuel"),
                Texts.translate(
                        menu.value(4) == 1 ? "gui.adv_rocketry.ui.fe" : "gui.adv_rocketry.ui.mb",
                        UiTheme.number(menu.value(0)),
                        UiTheme.number(menu.value(1))),
                fuel,
                8,
                23,
                178,
                UiTheme.level(fuel));
        String name = UiTheme.fit(font, menu.inventoryName, 126);
        graphics.text(font, name, 97 - font.width(name) / 2, 48, UiTheme.TEXT, false);
        var planet = GalaxySync.clientPlanet(menu.value(2));
        drawPair(
                graphics,
                Component.translatable("gui.adv_rocketry.rocket.destination_label"),
                Component.literal(planet == null ? Integer.toString(menu.value(2)) : planet.name),
                200,
                27,
                176,
                UiTheme.ACCENT);
        drawLine(graphics, Component.translatable("gui.adv_rocketry.rocket_console.pads"), 200, 83, 176, UiTheme.MUTED);
        if (menu.pads.isEmpty())
            drawLine(
                    graphics,
                    Component.translatable("gui.adv_rocketry.rocket_console.no_pads"),
                    200,
                    97,
                    176,
                    UiTheme.DISABLED);
    }
}
