// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Native editable text with shared text and focus colors. */
public final class UiEditBox extends EditBox {
    private boolean painting;

    public UiEditBox(Font font, int x, int y, int width, int height, Component label) {
        super(font, x, y, width, height, label);
        setTextColor(UiTheme.TEXT);
        setTextColorUneditable(UiTheme.DISABLED);
        setTextShadow(false);
    }

    @Override
    public void setHint(Component hint) {
        super.setHint(hint.copy().withColor(UiTheme.DISABLED));
    }

    @Override
    public boolean isBordered() {
        return !painting && super.isBordered();
    }

    @Override
    public int getInnerWidth() {
        return painting ? getWidth() - 8 : super.getInnerWidth();
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean framed = isVisible() && isBordered();
        if (framed)
            UiTheme.inset(
                    graphics,
                    getX(),
                    getY(),
                    getWidth(),
                    getHeight(),
                    isFocused() ? UiTheme.ACCENT : isHovered() ? UiTheme.MUTED : UiTheme.BORDER);
        painting = framed;
        try {
            super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
        } finally {
            painting = false;
        }
    }
}
