// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiButton;
import advRocketry.client.ui.UiTheme;
import advRocketry.rocket.RocketMenu;
import advRocketry.rocket.RocketPartBlock;
import advRocketry.space.GalaxySync;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

public final class RocketScreen extends ModContainerScreen<RocketMenu> {
    private Button destinationButton;
    private Button stationButton;
    private Button recoverButton;

    public RocketScreen(RocketMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 236, height(menu.entity.kind()));
    }

    private static int height(RocketPartBlock.@Nullable Kind kind) {
        if (kind == null) return 74;
        return switch (kind) {
            case STATION_BUILDER -> 225;
            case GUIDANCE -> 173;
            case BUILDER, DEPLOYABLE_BUILDER -> 142;
            default -> 74;
        };
    }

    @Override
    protected void init() {
        super.init();
        if (menu.entity.kind() == RocketPartBlock.Kind.BUILDER
                || menu.entity.kind() == RocketPartBlock.Kind.DEPLOYABLE_BUILDER) {
            button(Component.translatable("gui.adv_rocketry.rocket.scan"), 0, leftPos + 8, topPos + 115, 70);
            button(Component.translatable("gui.adv_rocketry.rocket.assemble"), 1, leftPos + 83, topPos + 115, 70);
            button(Component.translatable("gui.adv_rocketry.rocket.launch"), 2, leftPos + 158, topPos + 115, 70)
                    .tone(UiButton.Tone.PRIMARY);
        } else if (menu.entity.kind() == RocketPartBlock.Kind.STATION_BUILDER) {
            button(Component.translatable("gui.adv_rocketry.rocket.pack_station"), 4, leftPos + 8, topPos + 82, 220)
                    .tone(UiButton.Tone.PRIMARY);
            stationButton = button(stationLabel(), 5, leftPos + 8, topPos + 104, 108);
            slotHint(0, "gui.adv_rocketry.rocket.hint.hatch");
            slotHint(1, "gui.adv_rocketry.rocket.hint.blank_station_chip");
            slotHint(2, "gui.adv_rocketry.rocket.hint.packed_module");
            slotHint(3, "gui.adv_rocketry.rocket.hint.station_chip");
            recoverButton = button(
                    Component.translatable("gui.adv_rocketry.rocket.recover_chip"),
                    6,
                    leftPos + 120,
                    topPos + 104,
                    108);
            recoverButton.setTooltip(
                    Tooltip.create(Component.translatable("gui.adv_rocketry.rocket.recover_chip_tooltip")));
            updateStation();
        } else if (menu.entity.kind() == RocketPartBlock.Kind.GUIDANCE)
            destinationButton = button(
                    Component.translatable("gui.adv_rocketry.rocket.next_destination"),
                    3,
                    leftPos + 8,
                    topPos + 55,
                    220);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (stationButton != null) updateStation();
        if (destinationButton == null) return;
        destinationButton.active = !menu.getSlot(0).hasItem();
        refresh(
                destinationButton,
                Component.translatable(
                        destinationButton.active
                                ? "gui.adv_rocketry.rocket.next_destination"
                                : "gui.adv_rocketry.rocket.remove_chip_to_select"));
    }

    private Component stationLabel() {
        int id = menu.value(7);
        if (id == 0) return Component.translatable("gui.adv_rocketry.rocket.no_stations");
        var station = GalaxySync.clientStations().get((long) id);
        var planet = station == null ? null : GalaxySync.clientPlanet(station.orbitPlanet);
        return planet == null
                ? Texts.translate("message.adv_rocketry.station_chip.station", id)
                : Texts.translate("gui.adv_rocketry.rocket.station_at", id, planet.name);
    }

    private void updateStation() {
        Component label = stationLabel();
        if (!label.equals(stationButton.getMessage())) stationButton.setMessage(label);
        stationButton.active = menu.value(7) != 0;
        recoverButton.active = stationButton.active;
    }

    private UiButton button(Component label, int action, int x, int y, int width) {
        return (UiButton) addRenderableWidget(UiButton.builder(
                        label, button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action))
                .bounds(x, y, width, 18)
                .build());
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        var kind = menu.entity.kind();
        if (kind == RocketPartBlock.Kind.STATION_BUILDER) {
            UiTheme.card(graphics, 8, 43, 108, 35);
            UiTheme.card(graphics, 120, 43, 108, 35);
        } else if (kind == RocketPartBlock.Kind.GUIDANCE) UiTheme.card(graphics, 8, 24, 220, 26);
        else if (kind == RocketPartBlock.Kind.BUILDER || kind == RocketPartBlock.Kind.DEPLOYABLE_BUILDER)
            UiTheme.card(graphics, 8, 24, 220, 86);
    }

    private void drawEnergy(GuiGraphicsExtractor graphics, int x, int y, int width) {
        drawEnergy(graphics, menu.value(4) * 100, menu.entity.energy.getMaxEnergyStored(), x, y, width);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        var kind = menu.entity.kind();
        if (kind == RocketPartBlock.Kind.STATION_BUILDER) {
            drawEnergy(graphics, 8, 24, 220);
            drawLine(graphics, Component.translatable("gui.adv_rocketry.rocket.hatch"), 14, 47, 46, UiTheme.MUTED);
            drawLine(graphics, Component.translatable("gui.adv_rocketry.rocket.chip"), 62, 47, 50, UiTheme.MUTED);
            drawLine(graphics, Component.translatable("gui.adv_rocketry.rocket.module"), 126, 47, 46, UiTheme.MUTED);
            drawLine(graphics, Component.translatable("gui.adv_rocketry.rocket.chip"), 174, 47, 50, UiTheme.MUTED);
            return;
        }
        var planet = GalaxySync.clientPlanet(menu.value(0));
        Component destination = Component.literal(planet == null ? Integer.toString(menu.value(0)) : planet.name);
        Component destinationLabel = Component.translatable("gui.adv_rocketry.rocket.destination_label");
        if (kind == RocketPartBlock.Kind.GUIDANCE) {
            drawLine(
                    graphics,
                    Component.translatable("gui.adv_rocketry.rocket.guidance_slot"),
                    36,
                    28,
                    186,
                    UiTheme.TEXT);
            drawPair(graphics, destinationLabel, destination, 36, 39, 186, UiTheme.ACCENT);
            return;
        }
        if (kind == RocketPartBlock.Kind.BUILDER || kind == RocketPartBlock.Kind.DEPLOYABLE_BUILDER) {
            drawPair(graphics, destinationLabel, destination, 14, 29, 208, UiTheme.ACCENT);
            drawStat(graphics, "gui.adv_rocketry.rocket.mass", menu.value(1), 14, 42, 100);
            drawStat(graphics, "gui.adv_rocketry.rocket.thrust", menu.value(2), 122, 42, 100);
            drawPair(
                    graphics,
                    Component.translatable("gui.adv_rocketry.rocket.tank_capacity"),
                    Texts.translate(
                            menu.value(8) == 1
                                    ? "gui.adv_rocketry.machine.energy"
                                    : "gui.adv_rocketry.machine.millibuckets",
                            UiTheme.number(menu.value(3))),
                    14,
                    55,
                    208,
                    UiTheme.TEXT);
            drawEnergy(graphics, 14, 69, 208);
            int done = menu.value(6) - menu.value(5);
            boolean assembling = menu.value(5) > 0;
            drawBar(
                    graphics,
                    Component.translatable(
                            assembling
                                    ? "gui.adv_rocketry.rocket.assembling_label"
                                    : "gui.adv_rocketry.rocket.not_assembling"),
                    assembling ? Component.literal(done + " / " + menu.value(6)) : Component.empty(),
                    assembling ? done / (double) Math.max(1, menu.value(6)) : 0,
                    14,
                    89,
                    208,
                    UiTheme.ACCENT);
            return;
        }
        drawPair(graphics, destinationLabel, destination, 8, 26, 220, UiTheme.ACCENT);
        graphics.textWithWordWrap(
                font,
                Component.translatable(
                        kind == RocketPartBlock.Kind.TANK
                                ? menu.entity.energyCell()
                                        ? "gui.adv_rocketry.rocket.charge_the_cell"
                                        : "gui.adv_rocketry.rocket.fill_with_the_matching_propellant_bucket"
                                : "gui.adv_rocketry.rocket.board_the_rocket_and_press_jump"),
                8,
                41,
                220,
                UiTheme.TEXT);
    }

    private void drawStat(GuiGraphicsExtractor graphics, String key, int value, int x, int y, int width) {
        drawPair(
                graphics,
                Component.translatable(key),
                Component.literal(UiTheme.number(value)),
                x,
                y,
                width,
                UiTheme.TEXT);
    }
}
