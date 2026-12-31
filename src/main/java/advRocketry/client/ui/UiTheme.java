// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.client.ui;

import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/** Shared native UI styling, following BBLib's dark-panel visual conventions. */
public final class UiTheme {
    public static final int WINDOW = 0xff16191c;
    public static final int PANEL = 0xff1b1f23;
    public static final int INSET = 0xff0e1113;
    public static final int HEADER = 0xff12403c;
    public static final int BORDER = 0xff454c52;
    public static final int TEXT = 0xffe4e9ec;
    public static final int MUTED = 0xff8c969c;
    public static final int DISABLED = 0xff5c666c;
    public static final int ACCENT = 0xff35f1d7;
    public static final int ACCENT_DIM = 0xff17544b;
    public static final int POSITIVE = 0xff58e07e;
    public static final int WARNING = 0xffe0b458;
    public static final int NEGATIVE = 0xffe05858;
    public static final int HUD_BACKGROUND = 0xd016191c;
    public static final int ENERGY = 0xfff0b03c;
    public static final int FUEL = 0xff4fa8f0;
    private static final int WINDOW_TOP = 0xff20262b;
    private static final int WINDOW_BOTTOM = 0xff14171a;
    private static final int CARD_TOP = 0xff242b31;
    private static final int CARD_BOTTOM = 0xff1d2328;
    private static final int CARD_BORDER = 0xff323a41;
    private static final int HIGHLIGHT = 0x14ffffff;
    private static final int SLOT_BORDER = 0xff39424a;
    private static final int METER_SEGMENTS = 10;

    private UiTheme() {}

    public static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    public static int mix(int from, int to, double amount) {
        return ARGB.srgbLerp((float) Math.clamp(amount, 0, 1), from, to);
    }

    private static int cornerInset(int radius, int row) {
        if (row < 0 || row >= radius) return 0;
        double dy = radius - (row + .5);
        int inset = (int) Math.ceil(radius - Math.sqrt(radius * radius - dy * dy) - .25);
        return row == 0 ? Math.max(1, inset) : Math.max(0, inset);
    }

    public static void round(
            GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius, int color) {
        round(graphics, x, y, width, height, radius, color, color);
    }

    public static void round(
            GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius, int top, int bottom) {
        if (width <= 0 || height <= 0) return;
        int corner = Math.min(radius, Math.min(width, height) / 2);
        for (int row = 0; row < corner; row++) {
            int inset = cornerInset(corner, row);
            graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, mix(top, bottom, row / (double) height));
            graphics.fill(
                    x + inset,
                    y + height - row - 1,
                    x + width - inset,
                    y + height - row,
                    mix(top, bottom, (height - row - 1) / (double) height));
        }
        graphics.fillGradient(
                x,
                y + corner,
                x + width,
                y + height - corner,
                mix(top, bottom, corner / (double) height),
                mix(top, bottom, (height - corner) / (double) height));
    }

    public static void roundOutline(
            GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius, int color) {
        int corner = Math.min(radius, Math.min(width, height) / 2);
        int above = cornerInset(corner, 0);
        graphics.fill(x + above, y, x + width - above, y + 1, color);
        graphics.fill(x + above, y + height - 1, x + width - above, y + height, color);
        for (int row = 1; row < corner; row++) {
            int inset = cornerInset(corner, row);
            int end = Math.max(above, inset + 1);
            graphics.fill(x + inset, y + row, x + end, y + row + 1, color);
            graphics.fill(x + width - end, y + row, x + width - inset, y + row + 1, color);
            graphics.fill(x + inset, y + height - row - 1, x + end, y + height - row, color);
            graphics.fill(x + width - end, y + height - row - 1, x + width - inset, y + height - row, color);
            above = inset;
        }
        int side = Math.max(1, corner);
        graphics.fill(x, y + side, x + 1, y + height - side, color);
        graphics.fill(x + width - 1, y + side, x + width, y + height - side, color);
    }

    public static void outline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y, x + 1, y + height, color);
        graphics.fill(x + width - 1, y, x + width, y + height, color);
    }

    public static void window(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        for (int spread = 3; spread > 0; spread--)
            round(
                    graphics,
                    x - spread,
                    y - spread + 2,
                    width + spread * 2,
                    height + spread * 2,
                    4 + spread,
                    0x28000000);
        round(graphics, x, y, width, height, 4, WINDOW_TOP, WINDOW_BOTTOM);
        round(graphics, x + 1, y + 1, width - 2, 19, 3, mix(HEADER, ACCENT_DIM, .5), HEADER);
        graphics.fill(x + 1, y + 17, x + width - 1, y + 20, WINDOW_TOP);
        graphics.fillGradient(x + 1, y + 12, x + width - 1, y + 18, HEADER, mix(HEADER, WINDOW_TOP, .35));
        graphics.fill(x + 1, y + 18, x + width - 1, y + 19, ACCENT_DIM);
        graphics.fill(x + 1, y + 18, x + 1 + width / 3, y + 19, ACCENT);
        graphics.fill(x + 4, y + 1, x + width - 4, y + 2, HIGHLIGHT);
        roundOutline(graphics, x, y, width, height, 4, BORDER);
    }

    public static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        round(graphics, x, y, width, height, 3, WINDOW_TOP, WINDOW_BOTTOM);
        roundOutline(graphics, x, y, width, height, 3, BORDER);
    }

    public static void card(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        round(graphics, x, y, width, height, 3, CARD_TOP, CARD_BOTTOM);
        roundOutline(graphics, x, y, width, height, 3, CARD_BORDER);
        graphics.fill(x + 3, y + 1, x + width - 3, y + 2, HIGHLIGHT);
    }

    public static void inset(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int border) {
        round(graphics, x, y, width, height, 2, INSET);
        roundOutline(graphics, x, y, width, height, 2, border);
    }

    public static void slot(GuiGraphicsExtractor graphics, int x, int y) {
        round(graphics, x - 1, y - 1, 18, 18, 1, SLOT_BORDER);
        graphics.fillGradient(x, y, x + 16, y + 16, INSET, 0xff151a1d);
        graphics.fill(x, y, x + 16, y + 1, 0xff080a0b);
    }

    public static void progress(GuiGraphicsExtractor graphics, int x, int y, int width, int height, double value) {
        progress(graphics, x, y, width, height, value, ACCENT);
    }

    public static void progress(
            GuiGraphicsExtractor graphics, int x, int y, int width, int height, double value, int color) {
        round(graphics, x - 1, y - 1, width + 2, height + 2, 1, CARD_BORDER);
        graphics.fill(x, y, x + width, y + height, INSET);
        int fill = Double.isFinite(value) ? (int) Math.round(Math.clamp(value, 0, 1) * width) : 0;
        if (fill <= 0 && value > 0) fill = 1;
        if (fill <= 0) return;
        graphics.fillGradient(x, y, x + fill, y + height, color, mix(color, INSET, .45));
        graphics.fill(x, y, x + fill, y + 1, mix(color, 0xffffffff, .35));
    }

    public static void hudPanel(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int accent) {
        graphics.fill(x, y, x + width, y + height, HUD_BACKGROUND);
        outline(graphics, x, y, width, height, BORDER);
        graphics.fill(x + 1, y + 1, x + 3, y + height - 1, accent);
    }

    public static void meter(
            GuiGraphicsExtractor graphics, int x, int y, int width, int height, double value, int color) {
        graphics.fill(x, y, x + width, y + height, INSET);
        int fill = Double.isFinite(value) ? (int) Math.round(Math.clamp(value, 0, 1) * width) : 0;
        if (fill > 0) graphics.fill(x, y, x + fill, y + height, color);
        for (int segment = 1; segment < METER_SEGMENTS; segment++) {
            int divider = x + width * segment / METER_SEGMENTS;
            graphics.fill(divider, y, divider + 1, y + height, INSET);
        }
        outline(graphics, x - 1, y - 1, width + 2, height + 2, BORDER);
    }

    public static int level(double fraction) {
        return fraction <= .1 ? NEGATIVE : fraction <= .25 ? WARNING : ACCENT;
    }

    public static boolean pulse(int tick) {
        return tick / 10 % 2 == 0;
    }

    public static void marker(GuiGraphicsExtractor graphics, int x, int y, int color) {
        for (int row = 0; row < 4; row++) graphics.fill(x - 3 + row, y + row, x + 4 - row, y + row + 1, color);
    }

    public static String fit(Font font, Component text, int width) {
        String value = text.getString();
        return font.width(value) <= width
                ? value
                : font.plainSubstrByWidth(value, Math.max(0, width - font.width("..."))) + "...";
    }

    public static void title(GuiGraphicsExtractor graphics, Font font, Component title, int x, int y, int width) {
        graphics.text(font, fit(font, title, width), x, y, TEXT, false);
    }
}
