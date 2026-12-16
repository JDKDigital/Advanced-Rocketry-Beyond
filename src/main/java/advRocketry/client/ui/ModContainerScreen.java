// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.client.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Common window, slot, title and tooltip treatment for every native mod menu. */
public abstract class ModContainerScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    private record TextRegion(Component text, int x, int y, int width) {}

    private final List<TextRegion> clippedText = new ArrayList<>();
    private int designHeight;
    protected final int imageWidth;
    protected int imageHeight;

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
        inventoryLabelY = DEFAULT_IMAGE_HEIGHT - 94;
    }

    @Override
    protected void init() {
        if (designHeight == 0) designHeight = imageHeight;
        imageHeight = designHeight;
        int contentBottom =
                menu.slots.stream().mapToInt(slot -> slot.y + 17).max().orElse(0);
        if (imageHeight > height - 4 && contentBottom <= height) imageHeight = Math.max(height - 4, contentBottom);
        super.init();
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
        for (var slot : menu.slots) if (slot.isActive()) UiTheme.slot(graphics, leftPos + slot.x, topPos + slot.y);
    }

    protected void drawTitle(GuiGraphicsExtractor graphics) {
        UiTheme.title(graphics, font, title, 8, 8, imageWidth - 16);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawTitle(graphics);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, UiTheme.MUTED, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        clippedText.clear();
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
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
