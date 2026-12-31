// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.transport.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiButton;
import advRocketry.client.ui.UiEditBox;
import advRocketry.client.ui.UiTheme;
import advRocketry.transport.TransportBlock;
import advRocketry.transport.TransportBlockEntity;
import advRocketry.transport.TransportMenu;
import advRocketry.transport.TransportNetworks.Status;
import advRocketry.transport.TransportRegistry;
import advRocketry.transport.TransportSideConfig;
import advRocketry.transport.TransportTagEdit;
import advRocketry.transport.TransportTexts;
import advRocketry.util.Texts;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class TransportScreen extends ModContainerScreen<TransportMenu> {
    private static final String KEY = "gui.adv_rocketry.transport.";
    private static final String[] SIGNAL = {"always", "signal_on", "signal_off"};
    private static final int PANEL_X = 222;

    private record Setting(UiButton button, Supplier<Component> text, int mode) {}

    private final List<UiButton> sides = new ArrayList<>();
    private final List<UiButton> modes = new ArrayList<>();
    private final List<Setting> settings = new ArrayList<>();
    private UiEditBox tag;
    private UiButton addTag;

    public TransportScreen(TransportMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 420, 240);
        inventoryLabelX = 129;
        inventoryLabelY = 147;
    }

    private static Component text(String key, Object... values) {
        return Texts.translate(KEY + key, values);
    }

    private static Component signal(String key, int value) {
        return text(key, text(SIGNAL[Math.clamp(value, 0, 2)]));
    }

    private int selected() {
        return Math.clamp(menu.value(13), 0, 5);
    }

    private UiButton button(int id, int x, int y, int width, int height) {
        return (UiButton) addRenderableWidget(UiButton.builder(
                        Component.empty(), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
                .bounds(leftPos + x, topPos + y, width, height)
                .build());
    }

    private void setting(int id, int x, int y, int width, int mode, String tooltip, Supplier<Component> text) {
        var button = button(id, x, y, width, 16);
        button.setTooltip(Tooltip.create(text("tip." + tooltip)));
        settings.add(new Setting(button, text, mode));
    }

    @Override
    protected void init() {
        super.init();
        sides.clear();
        modes.clear();
        settings.clear();
        boolean item = menu.kind == TransportRegistry.Kind.ITEM, energy = menu.kind == TransportRegistry.Kind.ENERGY;
        if (item) {
            var storage = button(40, 340, 3, 74, 14);
            storage.setMessage(text("storage"));
            storage.setTooltip(Tooltip.create(text("tip.storage")));
        }
        for (int i = 0; i < 6; i++) {
            sides.add(button(10 + i, 8, 40 + i * 17, 148, 16));
            var mode = button(i, 158, 40 + i * 17, 54, 16);
            mode.setTooltip(Tooltip.create(text("tip.mode")));
            modes.add(mode);
        }
        int left = PANEL_X, right = PANEL_X + 96, extract = TransportBlockEntity.EXTRACT;
        setting(23, left, 52, 94, extract, "pull", () -> signal("pull", menu.value(16)));
        setting(
                22,
                right,
                52,
                94,
                extract,
                "send",
                () -> text(
                        "send",
                        text("send."
                                + TransportSideConfig.Routing.values()[Math.clamp(menu.value(15), 0, 4)]
                                        .name()
                                        .toLowerCase(Locale.ROOT))));
        setting(
                25,
                left,
                69,
                94,
                extract,
                "max",
                () -> text("max", menu.value(18) == Integer.MAX_VALUE ? text("no_limit") : "" + menu.value(18)));
        setting(26, right, 69, 94, extract, "retry", () -> text(menu.value(19) == 0 ? "retry_steady" : "retry_slower"));
        int insert = TransportBlockEntity.INSERT;
        setting(24, left, 52, 94, insert, "push", () -> signal("push", menu.value(17)));
        setting(
                32,
                right,
                52,
                94,
                insert,
                "void",
                () -> menu.value(25) == 1 ? text("void_on").copy().withStyle(ChatFormatting.RED) : text("void_off"));
        setting(20, left, 69, 16, insert, "priority", () -> Component.literal("-"));
        setting(21, left + 78, 69, 16, insert, "priority", () -> Component.literal("+"));
        setting(31, left, 86, 190, -1, "sensor", () -> text(menu.value(24) == 1 ? "sensor_on" : "sensor_off"));
        tag = null;
        addTag = null;
        if (!energy) {
            setting(28, left, 103, 60, -1, "filter", () -> text(menu.value(21) == 0 ? "filter_off" : "filter_on"));
            setting(
                    29,
                    left + 62,
                    103,
                    78,
                    -1,
                    "list",
                    () -> text(menu.value(22) == 0 ? "filter_allow" : "filter_deny"));
            setting(30, left + 142, 103, 48, -1, "exact", () -> text(menu.value(23) == 1 ? "exact" : "by_type"));
            tag = addRenderableWidget(new UiEditBox(font, leftPos + left, topPos + 141, 132, 15, text("tag_label")));
            tag.setMaxLength(256);
            tag.setHint(text("tag_hint").copy().withStyle(ChatFormatting.DARK_GRAY));
            tag.setTooltip(Tooltip.create(text("tip.tag")));
            addTag = (UiButton) addRenderableWidget(UiButton.builder(text("tag_add"), b -> addTag())
                    .bounds(leftPos + left + 134, topPos + 141, 56, 15)
                    .build());
        }
        setting(27, 8, 160, 116, -2, "channel", () -> text("channel", TransportTexts.channel(menu.value(20))));
        setting(7, 8, 177, 116, -2, "all_pull", () -> signal("all_pull", menu.value(7)));
        if (item) setting(6, 8, 194, 116, -2, "share", () -> text(menu.value(6) == 1 ? "share_evenly" : "share_fill"));
        if (menu.kind == TransportRegistry.Kind.FLUID)
            setting(8, 8, 194, 116, -2, "unlock", () -> text("clear_fluid_lock"));
        refresh();
    }

    private void addTag() {
        String[] parts = tag.getValue().trim().split("=", 2);
        int slot = -1;
        if (parts.length == 2)
            try {
                slot = Integer.parseInt(parts[0].trim()) - 1;
                if (slot < 0) return;
            } catch (NumberFormatException ignored) {
                return;
            }
        String name = parts[parts.length - 1].trim();
        if (slot > 8 || name.isEmpty()) return;
        ClientPacketDistributor.sendToServer(new TransportTagEdit(menu.containerId, menu.value(13), slot, name));
        tag.setValue("");
    }

    private boolean connected(int side) {
        var state = minecraft.level.getBlockState(menu.pos);
        return state.getBlock() instanceof TransportBlock && state.getValue(TransportBlock.SIDES[side]);
    }

    private boolean pipe(int side) {
        return minecraft
                        .level
                        .getBlockState(menu.pos.relative(Direction.values()[side]))
                        .getBlock()
                instanceof TransportBlock;
    }

    private Component neighbor(int side) {
        var state = minecraft.level.getBlockState(menu.pos.relative(Direction.values()[side]));
        return state.isAir() ? text("nothing") : state.getBlock().getName();
    }

    private boolean pointless(int side) {
        return menu.value(side) == TransportBlockEntity.EXTRACT && (!connected(side) || pipe(side));
    }

    private void refresh() {
        for (int i = 0; i < 6; i++) {
            var side = text("side_row", TransportTexts.side(Direction.values()[i]), neighbor(i));
            var button = sides.get(i);
            button.selected(i == selected());
            if (!connected(i)) side = side.copy().withColor(UiTheme.DISABLED & 0xffffff);
            if (!button.getMessage().equals(side)) button.setMessage(side);
            var mode = TransportTexts.mode(menu.value(i)).copy();
            modes.get(i)
                    .setMessage(
                            pointless(i)
                                    ? mode.withColor(UiTheme.WARNING & 0xffffff)
                                    : menu.value(i) == TransportBlockEntity.EXTRACT
                                            ? mode.withColor(UiTheme.ACCENT & 0xffffff)
                                            : connected(i) ? mode : mode.withColor(UiTheme.DISABLED & 0xffffff));
        }
        int mode = menu.value(selected());
        boolean open = mode != TransportBlockEntity.DISABLED;
        for (var setting : settings) {
            setting.button.visible = setting.mode == -2 || open && (setting.mode == -1 || setting.mode == mode);
            setting.button.setMessage(setting.text.get());
        }
        if (tag != null) tag.visible = addTag.visible = open;
    }

    @Override
    public void containerTick() {
        super.containerTick();
        refresh();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractLabels(graphics, mouseX, mouseY);
        var rate = text("rate." + menu.kind.name().toLowerCase(Locale.ROOT), menu.value(9));
        drawText(
                graphics,
                rate,
                (menu.kind == TransportRegistry.Kind.ITEM ? 334 : 412) - font.width(rate),
                6,
                UiTheme.MUTED,
                false);
        var status = Status.values()[Math.clamp(menu.value(27), 0, Status.values().length - 1)];
        int color =
                switch (status) {
                    case MOVING -> UiTheme.POSITIVE;
                    case READY, NOTHING_TO_TAKE -> UiTheme.TEXT;
                    case TOO_LARGE, MIXED_FLUIDS -> UiTheme.NEGATIVE;
                    default -> UiTheme.WARNING;
                };
        drawText(graphics, Component.translatable(TransportTexts.status(status)), 8, 27, color, false);
        int side = selected(), mode = menu.value(side);
        var name = TransportTexts.side(Direction.values()[side]);
        if (mode == TransportBlockEntity.DISABLED)
            drawText(graphics, text("side_off", name), PANEL_X, 41, UiTheme.MUTED, false);
        else if (pipe(side) && connected(side))
            drawText(graphics, text("side_pipe", name), PANEL_X, 41, UiTheme.WARNING, false);
        else if (!connected(side) && !pipe(side) && mode == TransportBlockEntity.INSERT && menu.value(25) == 1)
            drawText(graphics, text("side_void", name), PANEL_X, 41, UiTheme.NEGATIVE, false);
        else if (!connected(side)) drawText(graphics, text("side_nothing", name), PANEL_X, 41, UiTheme.WARNING, false);
        else
            drawText(
                    graphics,
                    text(mode == TransportBlockEntity.EXTRACT ? "side_from" : "side_into", neighbor(side)),
                    PANEL_X,
                    41,
                    UiTheme.ACCENT,
                    false);
        if (mode == TransportBlockEntity.INSERT) {
            var priority = text("priority", menu.value(14));
            graphics.text(font, priority, PANEL_X + 47 - font.width(priority) / 2, 73, UiTheme.TEXT, false);
        }
        drawText(graphics, text("whole"), 8, 150, UiTheme.MUTED, false);
        if (menu.kind == TransportRegistry.Kind.ITEM) {
            graphics.text(font, text("shared_filter"), 300, 163, UiTheme.MUTED, false);
            graphics.textWithWordWrap(font, text("shared_filter_help"), 300, 180, 112, UiTheme.DISABLED);
        }
    }
}
