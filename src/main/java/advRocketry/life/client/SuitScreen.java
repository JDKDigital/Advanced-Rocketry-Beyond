// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiButton;
import advRocketry.client.ui.UiEditBox;
import advRocketry.client.ui.UiTheme;
import advRocketry.life.LifeSupportRegistry;
import advRocketry.life.SuitColors;
import advRocketry.life.SuitPaint;
import advRocketry.life.SuitWorkstationMenu;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class SuitScreen<T extends AbstractContainerMenu> extends ModContainerScreen<T> {
    private static final int SUIT_WIDTH = 176;
    private static final int COLORS_WIDTH = 136;
    private static final int[] DEFAULTS = {0x6b567c, 0xaa6cfe};
    private final boolean workstation;
    private final int[] chosen = {SuitColors.UNSET, SuitColors.UNSET};
    private boolean coloring;
    private int editing;
    private boolean typing;
    private ColorPicker picker;
    private UiEditBox hex;
    private UiButton apply;
    private UiButton worn;
    private List<ItemStack> preview = List.of();
    private ItemStack chest = ItemStack.EMPTY;

    public SuitScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title, DEFAULT_IMAGE_WIDTH, 164);
        workstation = menu instanceof SuitWorkstationMenu;
    }

    @Override
    protected void init() {
        super.init();
        for (var slot : menu.slots)
            if (!(slot.container instanceof Inventory))
                slotHint(
                        slot.index,
                        workstation && slot.index == 0
                                ? "gui.adv_rocketry.suit.hint.armor"
                                : "gui.adv_rocketry.suit.hint.module");
        if (!workstation) return;
        UiButton toggle = button("colors", imageWidth - 50, 3, 44, 13, () -> {
            coloring = !coloring;
            if (coloring) load();
            imageWidth = coloring ? SUIT_WIDTH + COLORS_WIDTH : SUIT_WIDTH;
            rebuildWidgets();
        });
        toggle.selected(coloring);
        picker = null;
        hex = null;
        if (!coloring) return;
        for (int index = 0; index < chosen.length; index++) {
            int target = index;
            UiButton tab =
                    button(index == 0 ? "colors.primary" : "colors.secondary", 176 + index * 64, 24, 62, 15, () -> {
                        editing = target;
                        rebuildWidgets();
                    });
            tab.selected(editing == index);
            tip(tab, index == 0 ? "colors.primary.tip" : "colors.secondary.tip");
        }
        picker = addRenderableWidget(new ColorPicker(
                leftPos + 178, topPos + 44, 72, 70, text("colors.picker"), color -> choose(color, true)));
        hex = addRenderableWidget(new UiEditBox(font, leftPos + 177, topPos + 118, 74, 14, text("colors.hex")));
        hex.setMaxLength(7);
        hex.setFilter(value -> value.matches("#?[0-9a-fA-F]*"));
        hex.setResponder(value -> {
            String digits = value.startsWith("#") ? value.substring(1) : value;
            if (!typing && digits.length() == 6) choose(Integer.parseInt(digits, 16), false);
        });
        tip(hex, "colors.hex");
        apply = button("colors.apply", 176, 137, 46, 16, () -> send(false));
        apply.tone(UiButton.Tone.PRIMARY);
        tip(apply, "colors.apply.tip");
        worn = button("colors.worn", 224, 137, 80, 16, () -> send(true));
        tip(worn, "colors.worn.tip");
        tip(
                button("colors.reset", 254, 117, 50, 16, () -> {
                    chosen[0] = SuitColors.UNSET;
                    chosen[1] = SuitColors.UNSET;
                    show(true);
                }),
                "colors.reset.tip");
        show(true);
        containerTick();
    }

    public List<Rect2i> colorArea() {
        return coloring ? List.of(new Rect2i(leftPos + SUIT_WIDTH, topPos, COLORS_WIDTH, imageHeight)) : List.of();
    }

    private static Component text(String key) {
        return Component.translatable("gui.adv_rocketry.suit." + key);
    }

    private static void tip(AbstractWidget widget, String key) {
        widget.setTooltip(Tooltip.create(text(key)));
    }

    private UiButton button(String key, int x, int y, int width, int height, Runnable press) {
        return (UiButton) addRenderableWidget(UiButton.builder(text(key), button -> press.run())
                .bounds(leftPos + x, topPos + y, width, height)
                .build());
    }

    private void load() {
        ItemStack stack = ((SuitWorkstationMenu) menu).suit();
        if (stack.isEmpty()) stack = minecraft.player.getItemBySlot(EquipmentSlot.CHEST);
        chest = stack.is(LifeSupportRegistry.CHEST.get())
                ? stack.copy()
                : minecraft.player.getItemBySlot(EquipmentSlot.CHEST).copy();
        SuitColors colors = SuitColors.of(stack);
        chosen[0] = colors.primary();
        chosen[1] = colors.secondary();
    }

    private int color(int index) {
        return chosen[index] < 0 ? DEFAULTS[index] : chosen[index];
    }

    private void choose(int color, boolean picked) {
        chosen[editing] = color;
        if (!picked) picker.color(color);
        show(picked);
    }

    private void show(boolean updateHex) {
        if (updateHex) {
            typing = true;
            hex.setValue(String.format(Locale.ROOT, "#%06X", color(editing)));
            typing = false;
        }
        if (!picker.dragging()) picker.color(color(editing));
        SuitColors colors = new SuitColors(chosen[0], chosen[1]);
        preview = Stream.of(
                        LifeSupportRegistry.BOOTS,
                        LifeSupportRegistry.LEGS,
                        LifeSupportRegistry.CHEST,
                        LifeSupportRegistry.HELMET)
                .map(item -> {
                    ItemStack stack = chest.is(item.get()) ? chest.copy() : new ItemStack(item.get());
                    colors.apply(stack);
                    return stack;
                })
                .toList();
    }

    private void send(boolean wearing) {
        ClientPacketDistributor.sendToServer(
                new SuitPaint(menu.containerId, wearing, new SuitColors(chosen[0], chosen[1])));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!coloring) return;
        apply.active = !((SuitWorkstationMenu) menu).suit().isEmpty();
        worn.active = SuitWorkstationMenu.wearsSuit(minecraft.player);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (hex != null && hex.isFocused() && !event.isEscape()) return hex.keyPressed(event) || hex.canConsumeInput();
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean entering = hex != null && !hex.isFocused() && hex.isMouseOver(event.x(), event.y());
        boolean handled = super.mouseClicked(event, doubleClick);
        if (entering && hex != null && hex.isFocused()) {
            hex.moveCursorToEnd(false);
            hex.setHighlightPos(0);
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (picker == null || !picker.dragging()) return super.mouseDragged(event, dragX, dragY);
        picker.drag(event.x(), event.y());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (picker != null) picker.release();
        return super.mouseReleased(event);
    }

    private void drawPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int left = leftPos + 255;
        int top = topPos + 45;
        int right = leftPos + 303;
        int bottom = topPos + 114;
        var state = minecraft
                .getEntityRenderDispatcher()
                .getRenderer(minecraft.player)
                .createRenderState(minecraft.player, 1.0F);
        if (!(state instanceof HumanoidRenderState person)) return;
        person.shadowPieces.clear();
        person.outlineColor = 0;
        person.feetEquipment = preview.get(0);
        person.legsEquipment = preview.get(1);
        person.chestEquipment = preview.get(2);
        person.headEquipment = preview.get(3);
        float across = (float) Math.atan(((left + right) / 2.0F - mouseX) / 40.0F) * 20.0F;
        float down = (float) Math.atan(((top + bottom) / 2.0F - mouseY) / 40.0F) * 20.0F;
        person.bodyRot = 180.0F + across;
        person.yRot = across;
        person.xRot = -down;
        person.boundingBoxHeight /= person.scale;
        person.scale = 1.0F;
        Quaternionf tilt = new Quaternionf().rotateX((float) Math.toRadians(down));
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
        graphics.entity(
                person,
                29,
                new Vector3f(0.0F, person.boundingBoxHeight / 2.0F + 0.0625F, 0.0F),
                rotation,
                tilt,
                left,
                top,
                right,
                bottom);
    }

    @Override
    protected void extractBg(GuiGraphicsExtractor graphics, float partialTick, int mouseX, int mouseY) {
        super.extractBg(graphics, partialTick, mouseX, mouseY);
        if (coloring) drawPreview(graphics, mouseX, mouseY);
    }

    @Override
    protected void drawTitle(GuiGraphicsExtractor graphics) {
        if (workstation) UiTheme.title(graphics, font, title, 8, 6, 114);
        else super.drawTitle(graphics);
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        if (workstation) {
            UiTheme.card(graphics, 8, 24, 30, 41);
            UiTheme.card(graphics, 38, 24, 130, 41);
            if (coloring) UiTheme.inset(graphics, 254, 43, 50, 72, UiTheme.BORDER);
        } else UiTheme.card(graphics, 8, 24, 160, 41);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        if (workstation)
            drawLine(graphics, Component.translatable("gui.adv_rocketry.suit.armor"), 13, 29, 24, UiTheme.MUTED);
        drawLine(
                graphics,
                Component.translatable("gui.adv_rocketry.suit.modules"),
                workstation ? 44 : 14,
                29,
                110,
                UiTheme.MUTED);
        if (!coloring) return;
        for (int index = 0; index < chosen.length; index++) {
            int x = 179 + index * 64;
            graphics.fill(x, 36, x + 56, 38, 0xff000000 | color(index));
        }
    }
}
