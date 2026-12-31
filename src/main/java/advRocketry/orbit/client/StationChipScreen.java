// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiButton;
import advRocketry.client.ui.UiEditBox;
import advRocketry.client.ui.UiTheme;
import advRocketry.orbit.StationChipAction;
import advRocketry.orbit.StationChipMenu;
import advRocketry.space.GalaxySync;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Scrollable per-planet destinations, including the protected Last departure. */
public final class StationChipScreen extends ModContainerScreen<StationChipMenu> {
    private int offset;
    private EditBox name;
    private final Button[] rows = new Button[6];

    public StationChipScreen(StationChipMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 300, 230);
        offset = Math.max(0, menu.selected - 5);
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < rows.length; i++) {
            final int row = i;
            rows[i] = addRenderableWidget(UiButton.builder(Component.empty(), button -> send(3, offset + row))
                    .bounds(leftPos + 12, topPos + 41 + i * 21, 270, 19)
                    .build());
        }
        name = addRenderableWidget(new UiEditBox(
                font,
                leftPos + 12,
                topPos + 179,
                192,
                18,
                Component.translatable("gui.adv_rocketry.station_chip.destination_name")));
        name.setMaxLength(32);
        name.setHint(Component.translatable("gui.adv_rocketry.station_chip.destination_name"));
        var add = addRenderableWidget(
                UiButton.builder(Component.translatable("gui.adv_rocketry.station_chip.add_here"), button -> send(2, 0))
                        .bounds(leftPos + 210, topPos + 178, 78, 20)
                        .build());
        ((UiButton) add).tone(UiButton.Tone.PRIMARY);
        add.active = menu.canAdd && menu.locations.size() < 128;
        var delete = addRenderableWidget(
                UiButton.builder(Component.translatable("gui.adv_rocketry.station_chip.delete"), button -> send(1, 0))
                        .bounds(leftPos + 12, topPos + 204, 82, 20)
                        .build());
        delete.active = menu.selected > 0;
        ((UiButton) delete).tone(UiButton.Tone.DANGER);
        var clear = addRenderableWidget(UiButton.builder(
                        Component.translatable("gui.adv_rocketry.station_chip.clear_saved"), button -> send(0, 0))
                .bounds(leftPos + 100, topPos + 204, 100, 20)
                .build());
        clear.active = menu.locations.size() > 1;
        ((UiButton) clear).tone(UiButton.Tone.DANGER);
        addRenderableWidget(
                UiButton.builder(Component.translatable("gui.adv_rocketry.station_chip.done"), button -> onClose())
                        .bounds(leftPos + 206, topPos + 204, 82, 20)
                        .build());
        refreshRows();
    }

    private void send(int action, int index) {
        ClientPacketDistributor.sendToServer(new StationChipAction(menu.containerId, action, index, name.getValue()));
    }

    private void refreshRows() {
        for (int i = 0; i < rows.length; i++) {
            int index = offset + i;
            rows[i].visible = index < menu.locations.size();
            if (rows[i].visible) {
                var location = menu.locations.get(index);
                Component name = index == 0
                        ? Component.translatable("gui.adv_rocketry.station_chip.last")
                        : Component.literal(location.name());
                rows[i].setMessage(Component.empty()
                        .append(name)
                        .append(": " + location.pos().getX() + ", "
                                + location.pos().getZ()));
                ((UiButton) rows[i]).selected(index == menu.selected);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (x >= leftPos + 12 && x < leftPos + 288 && y >= topPos + 41 && y < topPos + 168) {
            offset = Math.max(
                    0,
                    Math.min(Math.max(0, menu.locations.size() - rows.length), offset - (int) Math.signum(vertical)));
            refreshRows();
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (name.isFocused() && event.key() != 256) return name.keyPressed(event) || name.canConsumeInput();
        return super.keyPressed(event);
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        if (menu.locations.isEmpty()) UiTheme.card(graphics, 12, 41, 276, 125);
        if (menu.locations.size() <= rows.length) return;
        int thumb = Math.max(8, 124 * rows.length / menu.locations.size());
        int travel = (124 - thumb) * offset / (menu.locations.size() - rows.length);
        graphics.fill(285, 41, 288, 165, UiTheme.INSET);
        graphics.fill(285, 41 + travel, 288, 41 + travel + thumb, UiTheme.ACCENT);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawTitle(graphics);
        var planet = GalaxySync.clientPlanet(menu.planet);
        drawPair(
                graphics,
                Component.translatable(
                        menu.canAdd
                                ? "gui.adv_rocketry.station_chip.saved"
                                : "gui.adv_rocketry.station_chip.choose_ground"),
                planet == null ? Component.literal("" + menu.planet) : Component.literal(planet.name),
                12,
                27,
                276,
                UiTheme.ACCENT);
        if (!menu.locations.isEmpty()) return;
        Component empty = Component.translatable("gui.adv_rocketry.station_chip.no_saved_destinations");
        graphics.text(font, empty, 150 - font.width(empty) / 2, 99, UiTheme.MUTED, false);
    }
}
