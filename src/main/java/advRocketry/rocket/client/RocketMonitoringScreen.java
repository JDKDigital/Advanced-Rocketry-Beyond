// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiButton;
import advRocketry.client.ui.UiTheme;
import advRocketry.rocket.RocketMonitoringMenu;
import advRocketry.util.Texts;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class RocketMonitoringScreen extends ModContainerScreen<RocketMonitoringMenu> {
    private Button launch, redstone;

    public RocketMonitoringScreen(RocketMonitoringMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 226, 190);
    }

    private Component redstoneLabel() {
        return Texts.translate(
                "gui.adv_rocketry.rocket_monitoring.launch_input", RocketCargoPortScreen.mode(menu.value(8)));
    }

    @Override
    protected void init() {
        super.init();
        launch = action(Component.translatable("gui.adv_rocketry.rocket_monitoring.launch"), 0, 8, 164, 64, 18)
                .tone(UiButton.Tone.PRIMARY);
        redstone = action(redstoneLabel(), 1, 76, 164, 142, 18);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        launch.active = menu.value(9) != 0 && menu.value(4) == 0 && menu.value(7) == 0;
        refresh(redstone, redstoneLabel());
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        UiTheme.card(graphics, 8, 24, 210, 70);
        UiTheme.card(graphics, 8, 98, 210, 60);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawTitle(graphics);
        String state = menu.value(7) != 0
                ? "gui.adv_rocketry.rocket_monitoring.mission_in_progress"
                : menu.value(9) == 0
                        ? "gui.adv_rocketry.rocket_monitoring.no_rocket"
                        : switch (menu.value(4)) {
                            case 0 -> "gui.adv_rocketry.rocket_monitoring.ready";
                            case 1 -> "gui.adv_rocketry.rocket_monitoring.ascending";
                            case 2 -> "gui.adv_rocketry.rocket_monitoring.returning";
                            default -> "gui.adv_rocketry.rocket_monitoring.in_space";
                        };
        boolean linked = menu.value(9) != 0 || menu.value(7) != 0;
        drawLine(graphics, Component.translatable(state), 14, 29, 198, linked ? UiTheme.POSITIVE : UiTheme.WARNING);
        drawPair(
                graphics,
                Component.translatable("gui.adv_rocketry.rocket_monitoring.height"),
                Texts.translate("gui.adv_rocketry.rocket_monitoring.meters", UiTheme.number(menu.value(0))),
                14,
                43,
                198,
                UiTheme.TEXT);
        drawPair(
                graphics,
                Component.translatable("gui.adv_rocketry.rocket_monitoring.vertical_speed"),
                Texts.translate(
                        "gui.adv_rocketry.rocket_monitoring.meters_per_second",
                        String.format(Locale.ROOT, "%.1f", menu.value(1) / 5d)),
                14,
                55,
                198,
                UiTheme.TEXT);
        drawBar(
                graphics,
                Component.translatable(menu.value(10) == 1 ? "gui.adv_rocketry.ui.energy" : "gui.adv_rocketry.ui.fuel"),
                Texts.translate(
                        menu.value(10) == 1 ? "gui.adv_rocketry.ui.fe" : "gui.adv_rocketry.ui.mb",
                        UiTheme.number(menu.value(2)),
                        UiTheme.number(menu.value(3))),
                menu.value(2) / (double) Math.max(1, menu.value(3)),
                14,
                69,
                198,
                UiTheme.level(menu.value(2) / (double) Math.max(1, menu.value(3))));
        int seconds = menu.value(5);
        String mission = menu.value(7) == 2
                ? "gui.adv_rocketry.rocket_monitoring.gas_collection"
                : menu.value(7) == 1
                        ? "gui.adv_rocketry.rocket_monitoring.asteroid_mining"
                        : "gui.adv_rocketry.rocket_monitoring.no_mission";
        drawPair(
                graphics,
                Component.translatable(mission),
                menu.value(7) == 0
                        ? Component.empty()
                        : Component.literal(String.format(
                                Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)),
                14,
                104,
                198,
                UiTheme.ACCENT);
        String[] phases = {
            "gui.adv_rocketry.rocket_monitoring.outbound",
            "gui.adv_rocketry.rocket_monitoring.working",
            "gui.adv_rocketry.rocket_monitoring.inbound"
        };
        double progress = menu.value(6) / 1000d * 3;
        for (int phase = 0; phase < 3; phase++) {
            int x = 14 + phase * 67;
            boolean current = menu.value(7) != 0 && progress >= phase && progress < phase + 1;
            drawLine(
                    graphics,
                    Component.translatable(phases[phase]),
                    x,
                    122,
                    64,
                    current ? UiTheme.TEXT : UiTheme.MUTED);
            UiTheme.progress(graphics, x + 1, 135, 62, 6, progress - phase);
        }
    }
}
