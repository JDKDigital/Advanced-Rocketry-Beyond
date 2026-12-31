// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiButton;
import advRocketry.client.ui.UiTheme;
import advRocketry.processing.MachineMenu;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;

public final class MachineScreen extends ModContainerScreen<MachineMenu> {
    public static final int PROGRESS_X = 9;
    public static final int PROGRESS_Y = 124;
    public static final int PROGRESS_WIDTH = 198;
    public static final int PROGRESS_HEIGHT = 5;
    private Button previous;
    private Button next;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.standalone ? 176 : 300, menu.inventoryY + 83);
    }

    @Override
    protected void init() {
        super.init();
        previous = addRenderableWidget(UiButton.builder(Component.literal("<"), button -> turnPage(-1))
                .bounds(leftPos + 216, topPos + 114, 20, 18)
                .build());
        next = addRenderableWidget(UiButton.builder(Component.literal(">"), button -> turnPage(1))
                .bounds(leftPos + 272, topPos + 114, 20, 18)
                .build());
        updateButtons();
    }

    private void turnPage(int delta) {
        menu.page(menu.page() + delta);
        updateButtons();
    }

    private void updateButtons() {
        previous.visible = next.visible = menu.pageCount() > 1;
        previous.active = menu.page() > 0;
        next.active = menu.page() + 1 < menu.pageCount();
    }

    private int cardX(int port) {
        return 8 + port % 2 * 144;
    }

    private int cardY(int port) {
        return 24 + port % 4 / 2 * 44;
    }

    private int lastPort() {
        return Math.min(menu.ports().size(), menu.page() * 4 + 4);
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        for (int port = menu.page() * 4; port < lastPort(); port++)
            UiTheme.card(graphics, cardX(port), cardY(port), menu.standalone ? 160 : 140, 41);
    }

    private static String label(MachinePorts.Kind kind) {
        return switch (kind) {
            case ITEM_INPUT -> "gui.adv_rocketry.machine.port.item_input";
            case ITEM_OUTPUT -> "gui.adv_rocketry.machine.port.item_output";
            case FLUID_INPUT -> "gui.adv_rocketry.machine.port.fluid_input";
            case FLUID_OUTPUT -> "gui.adv_rocketry.machine.port.fluid_output";
            case DATA_BUS -> "gui.adv_rocketry.machine.port.data_bus";
            case ENERGY_INPUT -> "gui.adv_rocketry.machine.port.energy_input";
            case CREATIVE_ENERGY_INPUT -> "gui.adv_rocketry.machine.port.creative_energy_input";
            case ENERGY_OUTPUT -> "gui.adv_rocketry.machine.port.energy_output";
            case SOLAR -> "gui.adv_rocketry.machine.port.solar";
        };
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        for (int index = menu.page() * 4; index < lastPort(); index++) {
            var port = menu.ports().get(index);
            int x = cardX(index) + 6, y = cardY(index);
            int width = menu.standalone ? 148 : 128;
            drawLine(graphics, Component.translatable(label(port.kind())), x, y + 5, width, UiTheme.MUTED);
            if (port.hasEnergy())
                drawBar(
                        graphics,
                        Texts.translate(
                                "gui.adv_rocketry.ui.fe",
                                UiTheme.number(menu.stored(index)),
                                UiTheme.number(port.energyStorage.getMaxEnergyStored())),
                        Component.empty(),
                        menu.stored(index) / (double) Math.max(1, port.energyStorage.getMaxEnergyStored()),
                        x,
                        y + 19,
                        width,
                        UiTheme.ENERGY);
            if (!port.hasFluid()) continue;
            graphics.text(font, ">", x + 23, y + 22, UiTheme.MUTED, false);
            var stack =
                    new FluidStack(BuiltInRegistries.FLUID.byId(menu.fluid(index)), Math.max(1, menu.stored(index)));
            drawLine(
                    graphics,
                    menu.stored(index) == 0 || stack.isEmpty()
                            ? Component.translatable("gui.adv_rocketry.fluid.empty")
                            : stack.getHoverName(),
                    x + 60,
                    y + 5,
                    width - 60,
                    UiTheme.TEXT);
            Component amount =
                    Texts.translate("gui.adv_rocketry.machine.millibuckets", UiTheme.number(menu.stored(index)));
            drawLine(graphics, amount, x + 60, y + 19, width - 60, UiTheme.TEXT);
            UiTheme.progress(
                    graphics,
                    x + 61,
                    y + 30,
                    width - 62,
                    4,
                    menu.stored(index) / (double) PortBlockEntity.FLUID_CAPACITY,
                    fluidColor(stack));
        }
        if (menu.standalone) return;
        drawPair(
                graphics,
                Component.translatable("gui.adv_rocketry.machine.progress"),
                Texts.translate("gui.adv_rocketry.ui.percent", Math.round(menu.progress() * 100)),
                8,
                114,
                200,
                UiTheme.TEXT);
        UiTheme.progress(graphics, PROGRESS_X, PROGRESS_Y, PROGRESS_WIDTH, PROGRESS_HEIGHT, menu.progress());
        if (menu.pageCount() > 1) {
            String page = (menu.page() + 1) + "/" + menu.pageCount();
            graphics.text(font, page, 254 - font.width(page) / 2, 119, UiTheme.MUTED, false);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0
                && mouseX >= leftPos
                && mouseX < leftPos + imageWidth
                && mouseY >= topPos + 20
                && mouseY < topPos + 134) {
            turnPage(scrollY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
