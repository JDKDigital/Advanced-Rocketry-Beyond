// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.client.ui;

import advRocketry.util.Texts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.fluids.FluidStack;

/** Common window, slot, title and tooltip treatment for every native mod menu. */
public abstract class ModContainerScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    private record TextRegion(Component text, int x, int y, int width) {}

    private final List<TextRegion> clippedText = new ArrayList<>();
    private final Map<Integer, Component> slotHints = new HashMap<>();
    private int designHeight;
    protected int imageWidth;
    protected int imageHeight;
    private int inventoryLeft = -1;

    protected static final int BAR_HEIGHT = 16;

    protected UiButton action(Component label, int id, int x, int y, int width, int height) {
        return (UiButton) addRenderableWidget(UiButton.builder(label, button -> press(id))
                .bounds(leftPos + x, topPos + y, width, height)
                .build());
    }

    protected UiButton action(String key, int id, int x, int y, int width) {
        return action(Component.translatable(key), id, x, y, width, 18);
    }

    protected void press(int id) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    protected static void refresh(Button button, Component label) {
        if (!label.equals(button.getMessage())) button.setMessage(label);
    }

    protected void slotHint(int slot, String key) {
        slotHints.put(slot, Component.translatable(key));
    }

    protected void panels(GuiGraphicsExtractor graphics) {}

    protected void drawLine(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
        if (font.width(text) > width) clippedText.add(new TextRegion(text, x, y, width));
        graphics.text(font, UiTheme.fit(font, text, width), x, y, color, false);
    }

    protected void drawPair(
            GuiGraphicsExtractor graphics, Component label, Component value, int x, int y, int width, int color) {
        int valueWidth = Math.min(font.width(value), width * 3 / 4);
        drawLine(graphics, label, x, y, width - valueWidth - 4, UiTheme.MUTED);
        drawLine(graphics, value, x + width - valueWidth, y, valueWidth, color);
    }

    protected void drawBar(
            GuiGraphicsExtractor graphics,
            Component label,
            Component value,
            double fraction,
            int x,
            int y,
            int width,
            int color) {
        drawPair(graphics, label, value, x, y, width, UiTheme.TEXT);
        UiTheme.progress(graphics, x + 1, y + 11, width - 2, 4, fraction, color);
    }

    protected void drawEnergy(GuiGraphicsExtractor graphics, int stored, int capacity, int x, int y, int width) {
        drawBar(
                graphics,
                Component.translatable("gui.adv_rocketry.ui.energy"),
                Texts.translate("gui.adv_rocketry.ui.fe", UiTheme.number(stored), UiTheme.number(capacity)),
                stored / (double) Math.max(1, capacity),
                x,
                y,
                width,
                UiTheme.ENERGY);
    }

    protected void drawFluid(
            GuiGraphicsExtractor graphics, FluidStack stack, int amount, int capacity, int x, int y, int width) {
        boolean known = amount > 0 && !stack.isEmpty();
        drawBar(
                graphics,
                known ? stack.getHoverName() : Component.translatable("gui.adv_rocketry.ui.empty"),
                Texts.translate("gui.adv_rocketry.ui.mb", UiTheme.number(amount), UiTheme.number(capacity)),
                amount / (double) Math.max(1, capacity),
                x,
                y,
                width,
                known ? fluidColor(stack) : UiTheme.FUEL);
    }

    protected static int fluidColor(FluidStack stack) {
        var source = Minecraft.getInstance()
                .getModelManager()
                .getFluidStateModelSet()
                .get(stack.getFluid().defaultFluidState())
                .fluidTintSource();
        int tint = source == null ? -1 : source.colorAsStack(stack) | 0xff000000;
        return tint == 0xffffffff ? UiTheme.FUEL : tint;
    }

    protected void drawText(GuiGraphicsExtractor graphics, String text, int x, int y, int color, boolean shadow) {
        drawText(graphics, Component.literal(text), x, y, color, shadow);
    }

    protected void drawText(GuiGraphicsExtractor graphics, Component text, int x, int y, int color, boolean shadow) {
        int available = Math.max(0, imageWidth - x - 8);
        if (font.width(text) > available) clippedText.add(new TextRegion(text, x, y, available));
        graphics.text(font, UiTheme.fit(font, text, available), x, y, color, shadow);
    }

    protected ModContainerScreen(T menu, Inventory inventory, Component title) {
        this(menu, inventory, title, DEFAULT_IMAGE_WIDTH, DEFAULT_IMAGE_HEIGHT);
    }

    protected ModContainerScreen(T menu, Inventory inventory, Component title, int imageWidth, int imageHeight) {
        super(menu, inventory, title, imageWidth, imageHeight);
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
    }

    @Override
    protected void init() {
        if (designHeight == 0) designHeight = imageHeight;
        imageHeight = designHeight;
        int contentBottom =
                menu.slots.stream().mapToInt(slot -> slot.y + 17).max().orElse(0);
        if (imageHeight > height - 4 && contentBottom <= height) imageHeight = Math.max(height - 4, contentBottom);
        for (var slot : menu.slots)
            if (slot.container instanceof Inventory) {
                inventoryLeft = slot.x;
                inventoryLabelX = slot.x;
                inventoryLabelY = slot.y - 11;
                break;
            }
        super.init();
        leftPos = (width - imageWidth) / 2;
        topPos = (height - imageHeight) / 2;
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my, int xo, int yo) {
        return mx < xo || my < yo || mx >= xo + imageWidth || my >= yo + imageHeight;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        extractBg(graphics, partialTick, mouseX, mouseY);
    }

    protected void extractBg(GuiGraphicsExtractor graphics, float partialTick, int mouseX, int mouseY) {
        UiTheme.window(graphics, leftPos, topPos, imageWidth, imageHeight);
        graphics.pose().pushMatrix();
        graphics.pose().translate(leftPos, topPos);
        panels(graphics);
        graphics.pose().popMatrix();
        for (var slot : menu.slots) if (slot.isActive()) UiTheme.slot(graphics, leftPos + slot.x, topPos + slot.y);
    }

    protected void drawTitle(GuiGraphicsExtractor graphics) {
        UiTheme.title(graphics, font, title, 8, 6, imageWidth - 16);
    }

    protected void drawFrame(GuiGraphicsExtractor graphics) {
        drawTitle(graphics);
        if (inventoryLeft >= 0)
            graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, UiTheme.MUTED, false);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        clippedText.clear();
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (hoveredSlot != null && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            var hint = slotHints.get(hoveredSlot.index);
            if (hint != null) graphics.setTooltipForNextFrame(font, hint, mouseX, mouseY);
        }
        for (var region : clippedText)
            if (mouseX >= leftPos + region.x()
                    && mouseX < leftPos + region.x() + region.width()
                    && mouseY >= topPos + region.y()
                    && mouseY < topPos + region.y() + font.lineHeight)
                graphics.setTooltipForNextFrame(
                        font, font.split(region.text(), Math.min(300, width - 24)), mouseX, mouseY);
        if (font.width(title) > imageWidth - 16
                && mouseX >= leftPos + 4
                && mouseX < leftPos + imageWidth - 4
                && mouseY >= topPos + 4
                && mouseY < topPos + 20) graphics.setTooltipForNextFrame(font, title, mouseX, mouseY);
    }
}
