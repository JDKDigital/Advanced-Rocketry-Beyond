// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiButton;
import advRocketry.client.ui.UiEditBox;
import advRocketry.client.ui.UiTheme;
import advRocketry.orbit.AsteroidCatalog;
import advRocketry.orbit.BeaconLogic;
import advRocketry.orbit.DockingPortConfig;
import advRocketry.orbit.OrbitalAction;
import advRocketry.orbit.OrbitalBlockEntity;
import advRocketry.orbit.OrbitalMenu;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.WarpCoreLogic;
import advRocketry.orbit.WarpLogic;
import advRocketry.space.GalaxyData;
import advRocketry.space.GalaxySync;
import advRocketry.space.Planet;
import advRocketry.util.Texts;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class OrbitalScreen extends ModContainerScreen<OrbitalMenu> {
    private static final int PICKER_ROW = 13;
    private static final int PICKER_ROWS = 9;
    private static final int SURVEY_ROWS = 4;
    private boolean targetPicker;
    private int targetScroll;
    private int scannerPage;
    private int asteroidPreviewScroll;
    private UiButton toggle;
    private UiButton second;
    private UiButton third;
    private Button artifactsBack;
    private Button artifactsForward;
    private List<Identifier> earthBiomes;
    private SurveyKey surveyKey;
    private List<SurveyRow> surveyRows = List.of();
    private EditBox dockingIdBox;
    private EditBox dockingTargetBox;

    public OrbitalScreen(OrbitalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.entity.observatory() ? 320 : 176, menu.inventoryTop + 83);
    }

    private UiButton button(String key, OrbitalAction action, int x, int y, int width) {
        return action("gui.adv_rocketry.orbital." + key, action.id(), x, y, width);
    }

    private static Component text(String key, Object... args) {
        return Texts.translate("gui.adv_rocketry.orbital." + key, args);
    }

    private void stepper(OrbitalAction down, OrbitalAction up, String step, int y) {
        action(Component.literal("-" + step), down.id(), 100, y, 33, 18);
        action(Component.literal("+" + step), up.id(), 135, y, 33, 18);
    }

    @Override
    protected void init() {
        super.init();
        var entity = menu.entity;
        if (entity.warpController()) initWarpController();
        else if (entity.selectorControls()) initSelector();
        else if (entity.observatory()) initObservatory();
        else if (entity.dockingPort()) initDockingPort();
        else if (entity.builder()) {
            button("build", OrbitalAction.BUILD, 8, 91, 78).tone(UiButton.Tone.PRIMARY);
            button("copy_chip", OrbitalAction.COPY_CHIP, 90, 91, 78);
            slotHint(0, "gui.adv_rocketry.orbital.hint.controller");
            for (int slot = 1; slot <= 6; slot++) slotHint(slot, "gui.adv_rocketry.orbital.hint.module");
            slotHint(7, "gui.adv_rocketry.orbital.hint.chassis");
            slotHint(8, "gui.adv_rocketry.orbital.hint.build_chip");
            slotHint(9, "gui.adv_rocketry.orbital.hint.build_output");
            slotHint(10, "gui.adv_rocketry.orbital.hint.blank_chip");
        } else if (entity.atmosphereTerraformer()) {
            second = button("increase", OrbitalAction.TERRAFORM_INCREASE, 8, 76, 52);
            third = button("decrease", OrbitalAction.TERRAFORM_DECREASE, 62, 76, 52);
            toggle = button("pause", OrbitalAction.TERRAFORM_TOGGLE, 116, 76, 52);
        } else if (entity.stationAltitudeController())
            stepper(OrbitalAction.ALTITUDE_DOWN, OrbitalAction.ALTITUDE_UP, "2k", 38);
        else if (entity.stationGravityController())
            stepper(OrbitalAction.GRAVITY_DOWN, OrbitalAction.GRAVITY_UP, "10%", 38);
        else if (entity.stationOrientationController()) {
            stepper(OrbitalAction.ROTATION_X_DOWN, OrbitalAction.ROTATION_X_UP, "10", 37);
            stepper(OrbitalAction.ROTATION_Y_DOWN, OrbitalAction.ROTATION_Y_UP, "10", 57);
            stepper(OrbitalAction.ROTATION_Z_DOWN, OrbitalAction.ROTATION_Z_UP, "10", 77);
            button("reset", OrbitalAction.ROTATION_RESET, 100, 97, 68);
        } else if (entity.spaceElevator())
            button("travel", OrbitalAction.TRAVEL, 8, 57, 160).tone(UiButton.Tone.PRIMARY);
        else if (entity.areaGravityController()) {
            stepper(OrbitalAction.AREA_GRAVITY_DOWN, OrbitalAction.AREA_GRAVITY_UP, "10%", 25);
            second = button("radius_2", OrbitalAction.AREA_RADIUS, 8, 46, 78);
            third = button("direction", OrbitalAction.AREA_DIRECTION, 90, 46, 78);
        } else if (entity.orbitalLaser()) {
            toggle = button("start", OrbitalAction.LASER_TOGGLE, 8, 57, 78).tone(UiButton.Tone.PRIMARY);
            second = button("clear_jam", OrbitalAction.LASER_CLEAR_JAM, 90, 57, 78);
            action(Component.literal("X-"), OrbitalAction.LASER_X_DOWN.id(), 8, 78, 38, 18);
            action(Component.literal("X+"), OrbitalAction.LASER_X_UP.id(), 48, 78, 38, 18);
            action(Component.literal("Z-"), OrbitalAction.LASER_Z_DOWN.id(), 90, 78, 38, 18);
            action(Component.literal("Z+"), OrbitalAction.LASER_Z_UP.id(), 130, 78, 38, 18);
            third = button("mining_mode", OrbitalAction.LASER_TERRAIN, 8, 99, 160);
        } else if (entity.biomeScanner()) {
            second = (UiButton) addRenderableWidget(UiButton.builder(
                            Component.translatable("gui.adv_rocketry.orbital.previous"), button -> scannerPage--)
                    .bounds(leftPos + 8, topPos + 113, 56, 18)
                    .build());
            third = (UiButton) addRenderableWidget(
                    UiButton.builder(Component.translatable("gui.adv_rocketry.orbital.next"), button -> scannerPage++)
                            .bounds(leftPos + 112, topPos + 113, 56, 18)
                            .build());
        } else if (entity.astrobodyProcessor()) {
            toggle = button("channel_composition", OrbitalAction.RESEARCH_COMPOSITION, 8, 76, 66);
            second = button("channel_distance", OrbitalAction.RESEARCH_OPTICAL, 76, 76, 50);
            third = button("channel_mass", OrbitalAction.RESEARCH_MASS, 128, 76, 40);
        } else if (entity.railgun()) {
            stepper(OrbitalAction.RAILGUN_MINIMUM_DOWN, OrbitalAction.RAILGUN_MINIMUM_UP, "1", 76);
            toggle = button("signal", OrbitalAction.RAILGUN_REDSTONE, 8, 97, 160);
        } else if (entity.beacon()) toggle = button("toggle_beacon", OrbitalAction.BEACON_TOGGLE, 8, 38, 160);
        else if (entity.terminal()) {
            button("download", OrbitalAction.TRANSFER_DATA, 8, 76, 160).tone(UiButton.Tone.PRIMARY);
            slotHint(0, "gui.adv_rocketry.orbital.hint.satellite_chip");
            slotHint(1, "gui.adv_rocketry.orbital.hint.data_unit");
        }
        updateButtons();
    }

    private void initWarpController() {
        toggle = (UiButton) addRenderableWidget(UiButton.builder(Component.empty(), button -> {
                    targetPicker = true;
                    targetScroll = 0;
                })
                .bounds(leftPos + 8, topPos + 24, 160, 18)
                .build());
        button("warp", OrbitalAction.WARP, 8, 112, 48).tone(UiButton.Tone.PRIMARY);
        button("discover", OrbitalAction.DISCOVER, 58, 112, 58);
        button("import_chip", OrbitalAction.IMPORT_PLANET, 118, 112, 50);
        slotHint(0, "gui.adv_rocketry.orbital.hint.planet_chip");
        slotHint(1, "gui.adv_rocketry.orbital.hint.distance");
        slotHint(2, "gui.adv_rocketry.orbital.hint.mass");
        slotHint(3, "gui.adv_rocketry.orbital.hint.composition");
        for (int slot = 4; slot <= 8; slot++) slotHint(slot, "gui.adv_rocketry.orbital.required_artifacts");
    }

    private void initSelector() {
        selector("selector.next", OrbitalAction.SELECTOR_NEXT, 0, 0);
        selector("selector.target", OrbitalAction.SELECTOR_TARGET, 1, 0);
        selector("selector.center", OrbitalAction.SELECTOR_CENTER, 2, 0);
        selector("selector.back", OrbitalAction.SELECTOR_BACK, 0, 1);
        second = selector("selector.star", OrbitalAction.SELECTOR_STAR, 1, 1);
        third = selector("selector.redstone", OrbitalAction.SELECTOR_REDSTONE, 2, 1);
        selector("selector.size_down", OrbitalAction.SELECTOR_SIZE_DOWN, 0, 2);
        selector("selector.size_up", OrbitalAction.SELECTOR_SIZE_UP, 2, 2);
    }

    private UiButton selector(String key, OrbitalAction action, int column, int row) {
        return addRenderableWidget(new SelectorButton(UiButton.builder(text(key), button -> press(action.id()))
                .bounds(leftPos + 8 + column * 54, topPos + 38 + row * 20, 52, 18)));
    }

    private void initObservatory() {
        second = button("next_target", OrbitalAction.NEXT_ASTEROID, 96, 57, 74);
        button("observe", OrbitalAction.OBSERVE, 8, 78, 79)
                .tone(UiButton.Tone.PRIMARY)
                .setTooltip(Tooltip.create(text("observe_cost")));
        button("program_chip", OrbitalAction.PROGRAM_ASTEROID, 91, 78, 79)
                .setTooltip(Tooltip.create(text("program_cost")));
        slotHint(0, "gui.adv_rocketry.orbital.hint.asteroid_chip");
        slotHint(1, "gui.adv_rocketry.orbital.hint.distance");
        slotHint(2, "gui.adv_rocketry.orbital.hint.composition");
        slotHint(3, "gui.adv_rocketry.orbital.hint.mass");
        slotHint(4, "gui.adv_rocketry.orbital.hint.programmed_chip");
        slotHint(5, "gui.adv_rocketry.orbital.hint.auto_programmer");
        if (!menu.artifactStrip()) return;
        for (int slot = 0; slot < OrbitalMenu.ARTIFACT_WINDOW; slot++)
            slotHint(6 + slot, "gui.adv_rocketry.orbital.required_artifacts");
        artifactsBack = addRenderableWidget(UiButton.builder(Component.literal("<"), button -> scrollArtifacts(-1))
                .bounds(leftPos + 137, topPos + 109, 16, 18)
                .build());
        artifactsForward = addRenderableWidget(UiButton.builder(Component.literal(">"), button -> scrollArtifacts(1))
                .bounds(leftPos + 154, topPos + 109, 16, 18)
                .build());
    }

    private void initDockingPort() {
        String id = dockingIdBox == null ? menu.entity.dockingId : dockingIdBox.getValue();
        String target = dockingTargetBox == null ? menu.entity.dockingTarget : dockingTargetBox.getValue();
        dockingIdBox = dockingBox("my_id", id, 25);
        dockingTargetBox = dockingBox("target_id", target, 46);
        addRenderableWidget(((UiButton) UiButton.builder(
                                text("save_ids"),
                                button -> ClientPacketDistributor.sendToServer(new DockingPortConfig(
                                        menu.entity.getBlockPos(),
                                        dockingIdBox.getValue(),
                                        dockingTargetBox.getValue())))
                        .bounds(leftPos + 8, topPos + 67, 160, 18)
                        .build())
                .tone(UiButton.Tone.PRIMARY));
    }

    private EditBox dockingBox(String key, String value, int y) {
        EditBox box = new UiEditBox(font, leftPos + 58, topPos + y, 110, 18, text(key));
        box.setMaxLength(32);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    private static Component signal(int mode) {
        return text("signal_mode." + Math.clamp(mode, 0, 2));
    }

    private void updateButtons() {
        var entity = menu.entity;
        if (entity.warpController()) {
            var planet = GalaxySync.clientPlanet(menu.warpDestination());
            refresh(toggle, text("target", planet == null ? menu.warpDestination() : planet.name));
        } else if (entity.selectorControls()) {
            refresh(second, text("selector.star_value", menu.hologramStar() < 0 ? "-" : menu.hologramStar()));
            third.selected(menu.hologramRedstone() != 0);
            third.setTooltip(Tooltip.create(signal(menu.hologramRedstone())));
        } else if (entity.atmosphereTerraformer()) {
            second.selected(menu.terraformingEnabled() && menu.terraformingDirection() > 0);
            third.selected(menu.terraformingEnabled() && menu.terraformingDirection() < 0);
            refresh(toggle, text(menu.terraformingEnabled() ? "pause" : "resume"));
        } else if (entity.areaGravityController()) {
            refresh(second, text("radius", menu.areaRadius()));
            refresh(third, text("toward", side(menu.areaDirection())));
        } else if (entity.orbitalLaser()) {
            refresh(toggle, text(menu.laserRunning() ? "stop" : "start"));
            second.active = menu.laserJammed();
            refresh(third, text("mining_mode", text(menu.laserTerrain() ? "laser_terrain" : "laser_void")));
            third.active = !menu.laserRunning();
        } else if (entity.biomeScanner()) {
            int pages = biomePages();
            scannerPage = Math.clamp(scannerPage, 0, pages - 1);
            second.visible = third.visible = pages > 1;
            second.active = scannerPage > 0;
            third.active = scannerPage + 1 < pages;
        } else if (entity.astrobodyProcessor()) {
            toggle.selected((menu.researchChannels() & 1) != 0);
            second.selected((menu.researchChannels() & 2) != 0);
            third.selected((menu.researchChannels() & 4) != 0);
        } else if (entity.railgun()) refresh(toggle, signal(menu.railgunRedstone()));
        else if (entity.beacon()) {
            refresh(toggle, text(menu.beaconEnabled() ? "beacon_enabled" : "beacon_disabled"));
            toggle.selected(menu.beaconEnabled());
        } else if (entity.observatory()) second.active = menu.asteroidOptions() > 0;
    }

    private static Component side(int direction) {
        return Component.translatable(
                "gui.adv_rocketry.transport.side." + Direction.values()[Math.clamp(direction, 0, 5)].getName());
    }

    private List<Identifier> biomes() {
        var planet = GalaxySync.clientPlanet(menu.scannedPlanet());
        return planet == null ? List.of() : planet.id == GalaxyData.EARTH_ID ? earthBiomes() : planet.biomes;
    }

    private int biomePages() {
        return Math.max(1, (biomes().size() + 5) / 6);
    }

    private boolean singleSlot() {
        var entity = menu.entity;
        return entity.hatch()
                || entity.microwaveReceiver()
                || entity.blackHoleGenerator()
                || entity.railgun()
                || entity.astrobodyProcessor()
                || entity.atmosphereTerraformer();
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        var entity = menu.entity;
        if (singleSlot()) UiTheme.card(graphics, 8, 24, 160, 26);
        else if (entity.terminal()) {
            UiTheme.card(graphics, 8, 24, 78, 26);
            UiTheme.card(graphics, 90, 24, 78, 26);
        } else if (entity.biomeScanner()) UiTheme.card(graphics, 8, 24, 160, 86);
        else if (entity.observatory()) UiTheme.card(graphics, 178, 24, 134, imageHeight - 31);
    }

    private void drawSlotCard(GuiGraphicsExtractor graphics, Component label, Component content) {
        Component detail = label.getString().equalsIgnoreCase(content.getString())
                ? Component.translatable("gui.adv_rocketry.ui.inserted")
                : content;
        drawLine(graphics, label, 36, 28, 128, UiTheme.TEXT);
        drawLine(graphics, detail, 36, 39, 128, UiTheme.MUTED);
    }

    private Component slotContent(int slot) {
        ItemStack stack = menu.getSlot(slot).getItem();
        return stack.isEmpty() ? Component.translatable("gui.adv_rocketry.ui.empty") : stack.getHoverName();
    }

    private void drawStored(GuiGraphicsExtractor graphics, int y) {
        drawEnergy(graphics, menu.energy(), menu.entity.energy.getMaxEnergyStored(), 8, y, 160);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        var entity = menu.entity;
        if (entity.warpController()) {
            drawStored(graphics, 46);
            drawBar(
                    graphics,
                    text("discovery"),
                    text("percent", menu.discoveryTicks() / 10),
                    menu.discoveryTicks() / 1000d,
                    8,
                    63,
                    160,
                    UiTheme.ACCENT);
            drawLine(graphics, text("chip_and_data"), 8, 81, 70, UiTheme.MUTED);
            drawLine(graphics, text("artifacts"), 80, 81, 88, UiTheme.MUTED);
        } else if (entity.selectorControls()) {
            var planet = GalaxySync.clientPlanet(menu.hologramTarget());
            drawPair(
                    graphics,
                    text("selected"),
                    planet == null ? text("none") : Component.literal(planet.name),
                    8,
                    25,
                    160,
                    UiTheme.ACCENT);
            Component size = text("selector.size", menu.hologramSize());
            graphics.text(font, size, 88 - font.width(size) / 2, 83, UiTheme.TEXT, false);
        } else if (entity.stationAltitudeController()) {
            drawPair(graphics, text("current"), kilometers(menu.stationAltitude()), 8, 25, 160, UiTheme.TEXT);
            drawPair(graphics, text("target_5"), kilometers(menu.stationTargetAltitude()), 8, 43, 86, UiTheme.ACCENT);
        } else if (entity.stationGravityController()) {
            drawPair(
                    graphics, text("current"), text("percent", menu.stationCurrentGravity()), 8, 25, 160, UiTheme.TEXT);
            drawPair(
                    graphics,
                    text("target_5"),
                    text("percent", menu.stationTargetGravity()),
                    8,
                    43,
                    86,
                    UiTheme.ACCENT);
        } else if (entity.stationOrientationController()) {
            drawLine(graphics, text("rotation_per_hour"), 8, 25, 160, UiTheme.MUTED);
            for (int axis = 0; axis < 3; axis++)
                drawPair(
                        graphics,
                        Component.literal(String.valueOf("XYZ".charAt(axis))),
                        Component.literal(String.valueOf(menu.targetRotation(axis))),
                        8,
                        42 + axis * 20,
                        84,
                        menu.targetRotation(axis) == 0 ? UiTheme.TEXT : UiTheme.ACCENT);
        } else if (entity.observatory()) drawObservatory(graphics);
        else if (entity.spaceElevator()) {
            drawLine(graphics, text("geostationary_tether"), 8, 25, 160, UiTheme.MUTED);
            drawStored(graphics, 38);
        } else if (entity.areaGravityController())
            drawPair(graphics, text("gravity"), text("percent", menu.areaGravity()), 8, 30, 86, UiTheme.ACCENT);
        else if (entity.orbitalLaser()) {
            String state = menu.laserJammed() ? "laser_jammed" : menu.laserRunning() ? "laser_running" : "laser_idle";
            int color = menu.laserJammed() ? UiTheme.NEGATIVE : menu.laserRunning() ? UiTheme.POSITIVE : UiTheme.MUTED;
            drawLine(graphics, text(state), 8, 25, 60, color);
            drawPair(
                    graphics,
                    Component.empty(),
                    text("target_4", menu.laserX(), menu.laserZ()),
                    40,
                    25,
                    128,
                    UiTheme.TEXT);
            drawStored(graphics, 38);
        } else if (entity.biomeScanner()) drawBiomes(graphics);
        else if (entity.beacon()) {
            boolean ready = BeaconLogic.complete(entity);
            drawPair(
                    graphics,
                    text("frame"),
                    text(ready ? "frame_ready" : "frame_incomplete"),
                    8,
                    25,
                    160,
                    ready ? UiTheme.POSITIVE : UiTheme.WARNING);
        } else if (entity.dockingPort()) {
            drawLine(graphics, text("my_id"), 8, 30, 48, UiTheme.MUTED);
            drawLine(graphics, text("target_5"), 8, 51, 48, UiTheme.MUTED);
        } else if (entity.warpCore()) {
            drawBar(
                    graphics,
                    text("warp_fuel"),
                    text("of", menu.stationFuel(), WarpCoreLogic.MAX_FUEL),
                    menu.stationFuel() / (double) WarpCoreLogic.MAX_FUEL,
                    8,
                    25,
                    160,
                    UiTheme.ACCENT);
            drawLine(
                    graphics,
                    text(menu.warpCoreFormed() ? "warp_core_formed" : "build_the_warp_core_frame"),
                    8,
                    45,
                    160,
                    menu.warpCoreFormed() ? UiTheme.POSITIVE : UiTheme.WARNING);
        } else if (entity.builder()) drawBuilder(graphics);
        else if (entity.terminal()) {
            drawLine(graphics, text("id_chip"), 36, 33, 48, UiTheme.TEXT);
            drawLine(graphics, text("data_unit"), 118, 33, 48, UiTheme.TEXT);
            drawStored(graphics, 56);
        } else if (entity.solarArray()) drawStored(graphics, 26);
        else if (singleSlot()) drawSingleSlot(graphics);
    }

    private static Component kilometers(int altitude) {
        return text("kilometers", UiTheme.number(altitude * 200L + 100));
    }

    private void drawSingleSlot(GuiGraphicsExtractor graphics) {
        var entity = menu.entity;
        Component detail = slotContent(0);
        if (entity.hatch()) {
            drawSlotCard(graphics, text("satellite_payload"), detail);
            return;
        }
        if (entity.microwaveReceiver()) drawSlotCard(graphics, text("microwave_satellite_chip"), detail);
        else if (entity.blackHoleGenerator())
            drawSlotCard(
                    graphics,
                    Component.translatable("gui.adv_rocketry.horizon.chip"),
                    Component.translatable("gui.adv_rocketry.horizon.bonus", menu.horizonBonus()));
        else if (entity.astrobodyProcessor()) drawSlotCard(graphics, text("asteroid_chip"), detail);
        else if (entity.railgun()) {
            drawSlotCard(graphics, text("linker"), detail);
            drawPair(
                    graphics,
                    text("minimum_items"),
                    Component.literal("" + menu.railgunMinimum()),
                    8,
                    81,
                    86,
                    UiTheme.ACCENT);
        } else if (entity.atmosphereTerraformer()) {
            drawSlotCard(graphics, text("biome_changer_remote"), detail);
            drawBar(
                    graphics,
                    text("cycle"),
                    text("percent", String.format(Locale.ROOT, "%.1f", menu.terraformingTicks() / 10d)),
                    menu.terraformingTicks() / 1000d,
                    8,
                    56,
                    160,
                    UiTheme.ACCENT);
            return;
        }
        drawStored(graphics, 56);
    }

    private void drawBuilder(GuiGraphicsExtractor graphics) {
        drawLine(graphics, text("satellite"), 8, 25, 50, UiTheme.MUTED);
        drawLine(graphics, text("modules"), 60, 25, 108, UiTheme.MUTED);
        drawLine(graphics, text("chip"), 8, 57, 48, UiTheme.MUTED);
        drawLine(graphics, text("blank_chip"), 59, 57, 60, UiTheme.MUTED);
        Component output = text("output");
        graphics.text(font, output, 168 - font.width(output), 57, UiTheme.MUTED, false);
        drawBar(
                graphics,
                text(menu.builderProgress() > 0 ? "assembling" : "assembly_ready"),
                menu.builderProgress() > 0 ? text("percent", menu.builderProgress()) : Component.empty(),
                menu.builderProgress() / 100d,
                8,
                113,
                160,
                UiTheme.ACCENT);
    }

    private void drawBiomes(GuiGraphicsExtractor graphics) {
        int planetId = menu.scannedPlanet();
        var planet = GalaxySync.clientPlanet(planetId);
        if (planet == null) {
            graphics.textWithWordWrap(
                    font,
                    text(planetId == -1 ? "station_in_warp_transit" : "scanner_frame_or_station_unavailable"),
                    14,
                    30,
                    148,
                    UiTheme.WARNING);
            return;
        }
        drawLine(graphics, text("biomes_below", planet.name), 14, 28, 148, UiTheme.MUTED);
        List<Identifier> biomes = biomes();
        if (biomes.isEmpty()) drawLine(graphics, text("no_biome_catalog_entries"), 14, 41, 148, UiTheme.TEXT);
        int first = scannerPage * 6;
        for (int index = first; index < Math.min(first + 6, biomes.size()); index++)
            drawLine(
                    graphics,
                    Component.translatable(biomes.get(index).toLanguageKey("biome")),
                    14,
                    41 + (index - first) * 11,
                    148,
                    UiTheme.TEXT);
        if (biomePages() > 1) {
            Component page = text("of", scannerPage + 1, biomePages());
            graphics.text(font, page, 88 - font.width(page) / 2, 118, UiTheme.MUTED, false);
        }
    }

    private void drawObservatory(GuiGraphicsExtractor graphics) {
        String[] columns = {"chip", "column.distance", "column.composition", "column.mass", "output", "column.auto"};
        for (int slot = 0; slot < columns.length; slot++) {
            Component label = text(columns[slot]);
            graphics.text(font, label, 22 + slot * 27 - font.width(label) / 2, 25, UiTheme.MUTED, false);
        }
        int candidate = menu.asteroidCandidate();
        List<AsteroidCatalog.Asteroid> asteroids = AsteroidCatalog.types(minecraft.level.registryAccess());
        boolean chosen = candidate >= 0 && candidate < asteroids.size();
        drawLine(
                graphics,
                chosen
                        ? asteroids.get(candidate).displayName()
                        : text(menu.asteroidOptions() > 0 ? "select_a_target" : "no_scan"),
                8,
                57,
                86,
                chosen ? UiTheme.ACCENT : UiTheme.MUTED);
        drawLine(
                graphics,
                text("target_3", menu.asteroidOptionIndex() + 1, menu.asteroidOptions()),
                8,
                67,
                86,
                UiTheme.MUTED);
        if (menu.artifactStrip()) drawLine(graphics, text("required_artifacts"), 8, 99, 160, UiTheme.MUTED);
        renderAsteroidSurvey(graphics, chosen ? asteroids.get(candidate) : null);
    }

    private void renderAsteroidSurvey(GuiGraphicsExtractor graphics, AsteroidCatalog.@Nullable Asteroid asteroid) {
        drawLine(graphics, text("estimated_cargo"), 184, 29, 122, UiTheme.MUTED);
        int bottom = imageHeight - 12;
        drawPair(
                graphics,
                text("composition"),
                Component.literal(UiTheme.number(menu.compositionData())),
                184,
                bottom - 20,
                122,
                UiTheme.TEXT);
        drawPair(
                graphics,
                text("mass"),
                Component.literal(UiTheme.number(menu.massData())),
                184,
                bottom - 9,
                122,
                UiTheme.TEXT);
        if (asteroid == null) {
            graphics.textWithWordWrap(font, text("survey_help"), 184, 43, 122, UiTheme.DISABLED);
            return;
        }
        drawPair(
                graphics,
                text("mission_time"),
                text("times", asteroid.timeMultiplier()),
                184,
                bottom - 31,
                122,
                UiTheme.TEXT);
        List<SurveyRow> entries = survey(asteroid);
        asteroidPreviewScroll = Math.clamp(asteroidPreviewScroll, 0, Math.max(0, entries.size() - SURVEY_ROWS));
        for (int row = 0; row < SURVEY_ROWS && asteroidPreviewScroll + row < entries.size(); row++) {
            SurveyRow surveyRow = entries.get(asteroidPreviewScroll + row);
            AsteroidCatalog.SurveyEntry entry = surveyRow.entry();
            int y = 41 + row * 24;
            graphics.item(surveyRow.stack(), 184, y + 1);
            drawLine(graphics, surveyRow.stack().getHoverName(), 204, y, 98, UiTheme.TEXT);
            drawLine(
                    graphics,
                    Component.literal(entry.midpoint() + " +/- " + entry.variability()),
                    204,
                    y + 10,
                    98,
                    UiTheme.MUTED);
        }
        if (entries.size() > SURVEY_ROWS) {
            int track = SURVEY_ROWS * 24 - 4;
            int thumb = Math.max(8, track * SURVEY_ROWS / entries.size());
            int offset = (track - thumb) * asteroidPreviewScroll / (entries.size() - SURVEY_ROWS);
            graphics.fill(306, 41, 308, 41 + track, UiTheme.INSET);
            graphics.fill(306, 41 + offset, 308, 41 + offset + thumb, UiTheme.ACCENT);
        }
    }

    private List<Identifier> earthBiomes() {
        if (earthBiomes == null)
            earthBiomes = minecraft.level.registryAccess().lookupOrThrow(Registries.BIOME).keySet().stream()
                    .sorted()
                    .toList();
        return earthBiomes;
    }

    private List<SurveyRow> survey(AsteroidCatalog.Asteroid asteroid) {
        SurveyKey key = new SurveyKey(asteroid, menu.asteroidSeed(), menu.compositionData(), menu.massData());
        if (!key.equals(surveyKey)) {
            surveyKey = key;
            surveyRows = AsteroidCatalog.survey(asteroid, key.seed(), key.composition(), key.mass()).stream()
                    .flatMap(entry -> BuiltInRegistries.ITEM
                            .getOptional(entry.item())
                            .filter(item -> item != Items.AIR)
                            .map(item -> new SurveyRow(entry, new ItemStack(item)))
                            .stream())
                    .toList();
        }
        return surveyRows;
    }

    private record SurveyKey(AsteroidCatalog.Asteroid asteroid, long seed, int composition, int mass) {}

    private record SurveyRow(AsteroidCatalog.SurveyEntry entry, ItemStack stack) {}

    private void scrollArtifacts(int delta) {
        int before = menu.artifactOffset();
        menu.scrollArtifacts(delta);
        if (menu.artifactOffset() != before)
            minecraft.gameMode.handleInventoryButtonClick(
                    menu.containerId,
                    delta < 0 ? OrbitalAction.ARTIFACTS_BACK.id() : OrbitalAction.ARTIFACTS_FORWARD.id());
    }

    @Override
    public void containerTick() {
        super.containerTick();
        updateButtons();
        if (artifactsBack != null) {
            boolean scroll = menu.artifactsScroll();
            artifactsBack.visible = scroll;
            artifactsForward.visible = scroll;
            artifactsBack.active = menu.artifactOffset() > 0;
            artifactsForward.active = menu.visibleArtifactSlots() == OrbitalMenu.ARTIFACT_WINDOW
                    && menu.artifactOffset() + OrbitalMenu.ARTIFACT_WINDOW
                            < Math.min(OrbitalBlockEntity.ARTIFACT_SLOTS, menu.artifactsInUse() + 1);
        }
    }

    private List<Planet> warpTargets() {
        return WarpLogic.destinations(
                GalaxySync.clientPlanets(), GalaxySync.clientStationAt(menu.entity.getBlockPos()));
    }

    private int pickerLeft() {
        return leftPos + 8;
    }

    private int pickerTop() {
        return topPos + 24;
    }

    private int pickerWidth() {
        return imageWidth - 16;
    }

    private int pickerRows(List<Planet> targets) {
        return Math.max(1, Math.min(PICKER_ROWS, targets.size()));
    }

    private int pickerHeight(List<Planet> targets) {
        return 18 + pickerRows(targets) * PICKER_ROW;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (!targetPicker) return;
        List<Planet> targets = warpTargets();
        targetScroll = Math.clamp(targetScroll, 0, Math.max(0, targets.size() - PICKER_ROWS));
        int x = pickerLeft();
        int y = pickerTop();
        int width = pickerWidth();
        graphics.nextStratum();
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xa0000000);
        UiTheme.panel(graphics, x, y, width, pickerHeight(targets));
        graphics.text(
                font,
                Component.translatable("gui.adv_rocketry.orbital.select_target"),
                x + 4,
                y + 4,
                UiTheme.ACCENT,
                false);
        if (targets.isEmpty())
            graphics.text(
                    font,
                    Component.translatable("gui.adv_rocketry.orbital.no_targets"),
                    x + 4,
                    y + 18,
                    UiTheme.MUTED,
                    false);
        for (int row = 0; row < pickerRows(targets) && row + targetScroll < targets.size(); row++) {
            Planet planet = targets.get(row + targetScroll);
            int top = y + 15 + row * PICKER_ROW;
            boolean hovered = mouseX >= x + 2 && mouseX < x + width - 2 && mouseY >= top && mouseY < top + PICKER_ROW;
            if (hovered) graphics.fill(x + 2, top, x + width - 2, top + PICKER_ROW, UiTheme.ACCENT_DIM);
            graphics.text(
                    font,
                    UiTheme.fit(font, Component.literal(planet.name), width - 12),
                    x + 6,
                    top + 3,
                    planet.id == menu.warpDestination() ? UiTheme.ACCENT : UiTheme.TEXT,
                    false);
        }
        if (targets.size() > PICKER_ROWS) {
            int track = pickerRows(targets) * PICKER_ROW;
            int thumb = Math.max(6, track * PICKER_ROWS / targets.size());
            int offset = (track - thumb) * targetScroll / (targets.size() - PICKER_ROWS);
            graphics.fill(x + width - 4, y + 15 + offset, x + width - 2, y + 15 + offset + thumb, UiTheme.ACCENT);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!targetPicker) return super.mouseClicked(event, doubleClick);
        double mouseX = event.x();
        double mouseY = event.y();
        List<Planet> targets = warpTargets();
        int x = pickerLeft();
        int y = pickerTop();
        int row = (int) Math.floor((mouseY - y - 15) / PICKER_ROW);
        if (mouseX >= x + 2
                && mouseX < x + pickerWidth() - 2
                && mouseY >= y + 15
                && row >= 0
                && row < pickerRows(targets)
                && row + targetScroll < targets.size()) {
            minecraft.gameMode.handleInventoryButtonClick(
                    menu.containerId, WarpLogic.SELECT_DESTINATION + targets.get(row + targetScroll).id);
        }
        targetPicker = false;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (targetPicker && event.key() == 256) {
            targetPicker = false;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (targetPicker) {
            targetScroll -= (int) Math.signum(scrollY);
            return true;
        }
        if (menu.artifactStrip()
                && menu.artifactsScroll()
                && mouseX >= leftPos + 8
                && mouseX < leftPos + 176
                && mouseY >= topPos + 107
                && mouseY < topPos + 129) {
            scrollArtifacts(scrollY > 0 ? -1 : 1);
            return true;
        }
        if (menu.entity.observatory()
                && mouseX >= leftPos + 176
                && mouseX < leftPos + imageWidth
                && mouseY >= topPos
                && mouseY < topPos + imageHeight) {
            asteroidPreviewScroll = Math.max(0, asteroidPreviewScroll - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static final class SelectorButton extends UiButton {
        SelectorButton(Button.Builder builder) {
            super(builder);
        }

        @Override
        public void playDownSound(SoundManager manager) {
            manager.play(SimpleSoundInstance.forUI(OrbitalRegistry.SELECTOR_BUTTON_SOUND.get(), 1f, .7f));
        }
    }
}
