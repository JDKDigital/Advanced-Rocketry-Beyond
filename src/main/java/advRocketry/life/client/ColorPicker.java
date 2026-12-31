package advRocketry.life.client;

import advRocketry.client.ui.UiTheme;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class ColorPicker extends AbstractWidget {
    private static final int STRIP = 9;
    private static final int GAP = 4;
    private final IntConsumer changed;
    private float hue;
    private float saturation;
    private float value;
    private boolean dragging;
    private boolean strip;

    ColorPicker(int x, int y, int width, int height, Component label, IntConsumer changed) {
        super(x, y, width, height, label);
        this.changed = changed;
    }

    void color(int color) {
        float red = (color >> 16 & 255) / 255.0F;
        float green = (color >> 8 & 255) / 255.0F;
        float blue = (color & 255) / 255.0F;
        float high = Math.max(red, Math.max(green, blue));
        float range = high - Math.min(red, Math.min(green, blue));
        value = high;
        if (high > 0) saturation = range / high;
        if (range <= 0) return;
        float sector = high == red
                ? (green - blue) / range
                : high == green ? 2 + (blue - red) / range : 4 + (red - green) / range;
        hue = Mth.positiveModulo(sector / 6.0F, 1.0F);
    }

    boolean dragging() {
        return dragging;
    }

    void drag(double mouseX, double mouseY) {
        float across = (float) Math.clamp((mouseX - getX()) / (width - 1), 0, 1);
        if (strip) hue = Math.min(across, 0.999F);
        else {
            saturation = across;
            value = 1 - (float) Math.clamp((mouseY - getY()) / (field() - 1), 0, 1);
        }
        changed.accept(rgb(hue, saturation, value) & 0xffffff);
    }

    void release() {
        dragging = false;
    }

    private int field() {
        return height - STRIP - GAP;
    }

    private static int rgb(float hue, float saturation, float value) {
        return 0xff000000 | Mth.hsvToRgb(hue, saturation, value);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        strip = event.y() >= getY() + field();
        dragging = true;
        drag(event.x(), event.y());
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int field = field();
        int bar = getY() + height - STRIP;
        for (int column = 0; column < width; column++) {
            float across = column / (float) (width - 1);
            int x = getX() + column;
            graphics.fillGradient(x, getY(), x + 1, getY() + field, rgb(hue, across, 1), 0xff000000);
            graphics.fill(x, bar, x + 1, bar + STRIP, rgb(Math.min(across, 0.999F), 1, 1));
        }
        UiTheme.outline(graphics, getX() - 1, getY() - 1, width + 2, field + 2, UiTheme.BORDER);
        UiTheme.outline(graphics, getX() - 1, bar - 1, width + 2, STRIP + 2, UiTheme.BORDER);
        int x = getX() + Math.round(saturation * (width - 1));
        int y = getY() + Math.round((1 - value) * (field - 1));
        UiTheme.outline(graphics, x - 3, y - 3, 7, 7, 0xff000000);
        UiTheme.outline(graphics, x - 2, y - 2, 5, 5, 0xffffffff);
        int mark = getX() + Math.round(hue * (width - 1));
        graphics.fill(mark - 2, bar - 2, mark + 3, bar + STRIP + 2, 0xff000000);
        graphics.fill(mark - 1, bar - 1, mark + 2, bar + STRIP + 1, 0xffffffff);
        graphics.fill(mark, bar, mark + 1, bar + STRIP, rgb(hue, 1, 1));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }
}
