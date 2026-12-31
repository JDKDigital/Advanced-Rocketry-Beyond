// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket.client;

import advRocketry.Main;
import advRocketry.client.ui.ModKeyCategory;
import advRocketry.client.ui.UiTheme;
import advRocketry.rocket.FlightInstruments;
import advRocketry.rocket.LandingMark;
import advRocketry.rocket.OrbitalFlightControl;
import advRocketry.rocket.OrbitalMotion;
import advRocketry.rocket.RocketControl;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.RocketRegistry;
import advRocketry.rocket.SpaceFlightControl;
import advRocketry.rocket.SpaceNavigation;
import advRocketry.space.GalaxySync;
import advRocketry.space.Planet;
import advRocketry.space.client.DistantTerrainView;
import advRocketry.space.client.OrbitFrame;
import advRocketry.util.Texts;
import com.google.common.reflect.TypeToken;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import org.joml.Quaterniondc;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class RocketClient {
    private static final Identifier HUD_LAYER = Identifier.fromNamespaceAndPath(Main.MODID, "rocket_hud");
    private static final ContextKey<Quaternionf> SEATED =
            new ContextKey<>(Identifier.fromNamespaceAndPath(Main.MODID, "seated"));
    private static boolean jumping;
    private static final KeyMapping RCS =
            new KeyMapping("key.adv_rocketry.rcs", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, ModKeyCategory.MAIN);
    private static final KeyMapping DOWN = new KeyMapping(
            "key.adv_rocketry.space_down", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, ModKeyCategory.MAIN);
    private static final KeyMapping STRAFE_LEFT = key("strafe_left", GLFW.GLFW_KEY_Z);
    private static final KeyMapping STRAFE_RIGHT = key("strafe_right", GLFW.GLFW_KEY_C);
    private static final KeyMapping PITCH_UP = key("pitch_up", GLFW.GLFW_KEY_DOWN);
    private static final KeyMapping PITCH_DOWN = key("pitch_down", GLFW.GLFW_KEY_UP);
    private static final KeyMapping ROLL_LEFT = key("roll_left", GLFW.GLFW_KEY_LEFT);
    private static final KeyMapping ROLL_RIGHT = key("roll_right", GLFW.GLFW_KEY_RIGHT);
    private static final KeyMapping BRAKE = key("brake", GLFW.GLFW_KEY_B);
    private static final KeyMapping ASSIST = key("approach_assist", GLFW.GLFW_KEY_G);
    private static final KeyMapping ORBIT = key("enter_orbit", GLFW.GLFW_KEY_O);
    private static final KeyMapping LANDING = key("mark_landing", GLFW.GLFW_KEY_V);
    private static final KeyMapping KEYS = key("flight_keys", GLFW.GLFW_KEY_H);
    private static final int MARK_SIZE = 7;
    private static boolean showKeys = true;

    private record Line(Component text, int color) {}

    private static int sequence;
    private static final Map<RocketEntity, RocketEngineSound> ENGINE_SOUNDS = new IdentityHashMap<>();
    private static final Map<RocketEntity, ReentrySound> REENTRY_SOUNDS = new IdentityHashMap<>();

    private RocketClient() {}

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.adv_rocketry." + name, InputConstants.Type.KEYSYM, key, ModKeyCategory.MAIN);
    }

    private static int axis(KeyMapping positive, KeyMapping negative) {
        return (positive.isDown() ? 1 : 0) - (negative.isDown() ? 1 : 0);
    }

    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        if (!(event.getCamera().entity().getVehicle() instanceof RocketEntity rocket)) return;
        float partial = (float) event.getPartialTick();
        Quaterniondc attitude = rocket.attitude(partial);
        if (attitude != null) {
            Vector3d view = OrbitalMotion.view(attitude, event.getYaw(), event.getPitch());
            event.setYaw((float) view.x);
            event.setPitch((float) view.y);
            event.setRoll((float) view.z);
        }
        if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        event.setPitch(event.getPitch() + ReentryGlow.shake(rocket, partial, 0));
        event.setRoll(event.getRoll() + ReentryGlow.shake(rocket, partial, 1));
    }

    public static void cameraDistance(CalculateDetachedCameraDistanceEvent event) {
        if (!(event.getCamera().entity().getVehicle() instanceof RocketEntity rocket)) return;
        var hull = rocket.structure();
        int longest = Math.max(hull.height, Math.max(hull.width, hull.depth));
        event.setDistance(Math.max(event.getDistance(), longest + 4));
    }

    public static void riderStates(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(
                new TypeToken<LivingEntityRenderer<? extends LivingEntity, LivingEntityRenderState, ?>>() {},
                (rider, state) -> {
                    Quaterniondc attitude = rider.getVehicle() instanceof RocketEntity rocket
                            ? rocket.attitude(state.partialTick)
                            : null;
                    state.setRenderData(SEATED, attitude == null ? null : new Quaternionf(attitude));
                });
    }

    @Nullable
    private static Quaternionf seated(EntityRenderState state) {
        return RenderSystem.getProjectionType() == ProjectionType.ORTHOGRAPHIC ? null : state.getRenderData(SEATED);
    }

    private static void turn(PoseStack pose, EntityRenderState rider, Quaternionf rotation) {
        pose.translate(0, rider.eyeHeight, 0);
        pose.mulPose(rotation);
        pose.translate(0, -rider.eyeHeight, 0);
    }

    public static void beforeRider(RenderLivingEvent.Pre<?, ?, ?> event) {
        Quaternionf rotation = seated(event.getRenderState());
        if (rotation == null) return;
        event.getPoseStack().pushPose();
        turn(event.getPoseStack(), event.getRenderState(), rotation);
    }

    public static void afterRider(RenderLivingEvent.Post<?, ?, ?> event) {
        if (seated(event.getRenderState()) != null) event.getPoseStack().popPose();
    }

    public static void riderName(RenderNameTagEvent.DoRender event) {
        Component score = event.getEntityRenderState().scoreText;
        if (score != null && event.getContent() != score) return;
        Quaternionf rotation = seated(event.getEntityRenderState());
        if (rotation != null)
            turn(event.getPoseStack(), event.getEntityRenderState(), new Quaternionf(rotation).conjugate());
    }

    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(RCS);
        event.register(DOWN);
        for (KeyMapping key : List.of(
                STRAFE_LEFT,
                STRAFE_RIGHT,
                PITCH_UP,
                PITCH_DOWN,
                ROLL_LEFT,
                ROLL_RIGHT,
                BRAKE,
                ASSIST,
                ORBIT,
                LANDING,
                KEYS)) event.register(key);
    }

    public static void layers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, HUD_LAYER, RocketClient::hud);
    }

    public static int hudHeight() {
        List<Line> lines = hudLines(Minecraft.getInstance());
        return lines == null ? 0 : lines.size() * 12 + 10;
    }

    private static List<Line> hudLines(Minecraft client) {
        if (client.player == null || !(client.player.getVehicle() instanceof RocketEntity rocket)) return null;
        if (client.options.hideGui || client.player.isSpectator()) return null;
        SpaceNavigation navigation = rocket.navigation();
        Component jump = client.options.keyJump.getTranslatedKeyMessage();
        if (navigation == null) {
            if (!rocket.asteroidRcs()) return null;
            return List.of(
                    new Line(Component.translatable("gui.adv_rocketry.rocket_hud.asteroid_rcs"), UiTheme.TEXT),
                    new Line(
                            Texts.translate(
                                    "gui.adv_rocketry.rocket_hud.asteroid_controls",
                                    RCS.getTranslatedKeyMessage(),
                                    jump,
                                    DOWN.getTranslatedKeyMessage()),
                            UiTheme.MUTED));
        }
        List<Line> lines = new ArrayList<>();
        Planet focus = GalaxySync.clientPlanet(navigation.focus);
        Component region = focus == null
                ? Component.translatable("gui.adv_rocketry.rocket_hud.solar_navigation")
                : Texts.translate("gui.adv_rocketry.rocket_hud.orbit", focus.name);
        Component rcs = Component.translatable(
                navigation.rcs ? "gui.adv_rocketry.rocket_hud.on" : "gui.adv_rocketry.rocket_hud.off");
        lines.add(new Line(
                navigation.orbital() && navigation.route() == null
                        ? Texts.translate(
                                "gui.adv_rocketry.rocket_hud.orbital_region",
                                region,
                                rcs,
                                KEYS.getTranslatedKeyMessage())
                        : Texts.translate("gui.adv_rocketry.rocket_hud.region", region, rcs),
                UiTheme.TEXT));
        if (navigation.orbital()) instruments(lines, rocket, navigation);
        else lines.add(new Line(placeLine(navigation), UiTheme.ACCENT));
        if (navigation.orbital() && (!showKeys || navigation.route() != null)) return lines;
        lines.add(new Line(
                Texts.translate(
                        "gui.adv_rocketry.rocket_hud.controls",
                        jump,
                        DOWN.getTranslatedKeyMessage(),
                        RCS.getTranslatedKeyMessage()),
                UiTheme.MUTED));
        if (navigation.orbital()) {
            lines.add(new Line(
                    Texts.translate(
                            "gui.adv_rocketry.rocket_hud.pitch_strafe",
                            PITCH_UP.getTranslatedKeyMessage(),
                            PITCH_DOWN.getTranslatedKeyMessage(),
                            STRAFE_LEFT.getTranslatedKeyMessage(),
                            STRAFE_RIGHT.getTranslatedKeyMessage()),
                    UiTheme.MUTED));
            lines.add(new Line(
                    Texts.translate(
                            "gui.adv_rocketry.rocket_hud.roll",
                            ROLL_LEFT.getTranslatedKeyMessage(),
                            ROLL_RIGHT.getTranslatedKeyMessage(),
                            ORBIT.getTranslatedKeyMessage()),
                    UiTheme.MUTED));
            lines.add(new Line(
                    Texts.translate(
                            "gui.adv_rocketry.rocket_hud.assist",
                            BRAKE.getTranslatedKeyMessage(),
                            ASSIST.getTranslatedKeyMessage(),
                            Component.translatable(
                                    navigation.assist()
                                            ? "gui.adv_rocketry.rocket_hud.on"
                                            : "gui.adv_rocketry.rocket_hud.off")),
                    UiTheme.MUTED));
        }
        return lines;
    }

    private static Component placeLine(SpaceNavigation navigation) {
        return Texts.translate(
                "gui.adv_rocketry.rocket_hud.speed",
                String.format(Locale.ROOT, "%.1f", navigation.velocity.length()),
                String.format(Locale.ROOT, "%.0f", navigation.position.x),
                String.format(Locale.ROOT, "%.0f", navigation.position.y),
                String.format(Locale.ROOT, "%.0f", navigation.position.z));
    }

    private static void instruments(List<Line> lines, RocketEntity rocket, SpaceNavigation navigation) {
        OrbitFrame frame = OrbitFrame.of(rocket, rocket.level().getGameTime());
        if (frame == null) lines.add(new Line(placeLine(navigation), UiTheme.ACCENT));
        else {
            FlightInstruments reading = FlightInstruments.read(navigation, frame.body(), frame.outward());
            lines.add(new Line(
                    Texts.translate(
                            "gui.adv_rocketry.rocket_hud.motion",
                            String.format(Locale.ROOT, "%.1f", navigation.velocity.length()),
                            String.format(Locale.ROOT, "%.0f", reading.height()),
                            String.format(Locale.ROOT, "%+.1f", reading.climb())),
                    UiTheme.ACCENT));
            String heading = String.format(Locale.ROOT, "%03d", reading.heading());
            lines.add(new Line(
                    navigation.fuel() < 0
                            ? Texts.translate("gui.adv_rocketry.rocket_hud.heading", heading)
                            : Texts.translate("gui.adv_rocketry.rocket_hud.heading_fuel", heading, navigation.fuel()),
                    UiTheme.ACCENT));
        }
        if (navigation.route() != null) {
            Planet goal = GalaxySync.clientPlanet(navigation.route().goal());
            long dock = navigation.route().dock();
            lines.add(new Line(
                    Texts.translate(
                            navigation.route().returning()
                                    ? "gui.adv_rocketry.rocket_hud.autopilot_returning"
                                    : "gui.adv_rocketry.rocket_hud.autopilot",
                            dock != 0
                                    ? Texts.translate("gui.adv_rocketry.rocket_hud.station", dock)
                                    : Component.literal(goal == null ? "?" : goal.name)),
                    UiTheme.TEXT));
        }
        Component landing = navigation.route() == null ? landingLine(navigation) : null;
        if (landing != null) lines.add(new Line(landing, UiTheme.MUTED));
        if (navigation.circling())
            lines.add(new Line(Component.translatable("gui.adv_rocketry.rocket_hud.entering_orbit"), UiTheme.MUTED));
        else if (navigation.orbit() != null) lines.add(new Line(orbitLine(navigation.orbit()), UiTheme.MUTED));
        if (navigation.target() != null) lines.add(new Line(targetLine(navigation.target()), UiTheme.MUTED));
        Vec3 ship = NearbyShipsView.nearest();
        if (ship != null)
            lines.add(new Line(
                    Texts.translate(
                            "gui.adv_rocketry.rocket_hud.nearby_ship",
                            String.format(Locale.ROOT, "%.0f", ship.length())),
                    UiTheme.TEXT));
        switch (navigation.site()) {
            case PREPARING ->
                lines.add(new Line(
                        Component.translatable("gui.adv_rocketry.rocket_hud.site_preparing"), UiTheme.WARNING));
            case WAITING ->
                lines.add(
                        new Line(Component.translatable("gui.adv_rocketry.rocket_hud.site_waiting"), UiTheme.WARNING));
            case READY ->
                lines.add(new Line(Component.translatable("gui.adv_rocketry.rocket_hud.site_ready"), UiTheme.POSITIVE));
            case NONE -> {}
        }
        if (navigation.route() == null && FlightInstruments.tooFast(navigation.target()))
            lines.add(new Line(
                    Texts.translate("gui.adv_rocketry.rocket_hud.too_fast", BRAKE.getTranslatedKeyMessage()),
                    UiTheme.NEGATIVE));
    }

    @Nullable
    private static Component landingLine(SpaceNavigation navigation) {
        var spot = DistantTerrainView.aimed();
        var landing = navigation.landing();
        if (spot != null)
            return Texts.translate(
                    "gui.adv_rocketry.rocket_hud.landing_aim", spot.x(), spot.z(), LANDING.getTranslatedKeyMessage());
        if (landing == null || landing.planet() != navigation.reference()) return null;
        return Texts.translate(
                "gui.adv_rocketry.rocket_hud.landing_marked",
                Mth.floor(landing.x()),
                Mth.floor(landing.z()),
                LANDING.getTranslatedKeyMessage());
    }

    private static void landingMark(GuiGraphicsExtractor graphics, DistantTerrainView.Mark mark) {
        int x = Math.round(mark.x() * graphics.guiWidth()), y = Math.round(mark.y() * graphics.guiHeight());
        int wide = Math.max(MARK_SIZE, Math.round(mark.width() * graphics.guiWidth() / 2) + 2);
        int high = Math.max(MARK_SIZE, Math.round(mark.height() * graphics.guiHeight() / 2) + 2);
        if (x < 0 || y < 0 || x > graphics.guiWidth() || y > graphics.guiHeight()) return;
        for (int side = -1; side <= 1; side += 2)
            for (int end = -1; end <= 1; end += 2) {
                graphics.horizontalLine(x + side * wide, x + side * (wide - 3), y + end * high, UiTheme.ACCENT);
                graphics.verticalLine(x + side * wide, y + end * high, y + end * (high - 3), UiTheme.ACCENT);
            }
        graphics.fill(x, y, x + 1, y + 1, UiTheme.ACCENT);
    }

    private static void markLanding(RocketEntity rocket, SpaceNavigation navigation) {
        var spot = DistantTerrainView.aimed();
        if (spot == null && navigation.landing() == null) return;
        ClientPacketDistributor.sendToServer(
                spot == null
                        ? new LandingMark(rocket.getId(), navigation.reference(), false, 0, 0)
                        : new LandingMark(rocket.getId(), spot.planet(), true, spot.x(), spot.z()));
    }

    private static Component orbitLine(OrbitalMotion.Orbit orbit) {
        Planet planet = GalaxySync.clientPlanet(orbit.planet());
        String name = planet == null ? "?" : planet.name;
        String low = String.format(Locale.ROOT, "%.0f", orbit.low());
        if (orbit.low() <= 0) return Texts.translate("gui.adv_rocketry.rocket_hud.orbit_falling", name);
        if (orbit.high() < 0) return Texts.translate("gui.adv_rocketry.rocket_hud.orbit_leaving", name, low);
        return Texts.translate(
                "gui.adv_rocketry.rocket_hud.orbit_range", name, low, String.format(Locale.ROOT, "%.0f", orbit.high()));
    }

    private static Component targetLine(OrbitalMotion.Target target) {
        Planet planet = GalaxySync.clientPlanet(target.planet());
        Component name = target.station() != 0
                ? Texts.translate("gui.adv_rocketry.rocket_hud.station", target.station())
                : Component.literal(planet == null ? "?" : planet.name);
        String gap = String.format(Locale.ROOT, "%.0f", target.gap());
        if (target.closing() < .5) return Texts.translate("gui.adv_rocketry.rocket_hud.target", name, gap);
        return Texts.translate(
                target.slowing()
                        ? "gui.adv_rocketry.rocket_hud.target_slowing"
                        : "gui.adv_rocketry.rocket_hud.target_closing",
                name,
                gap,
                String.format(Locale.ROOT, "%.0f", Math.ceil(target.gap() / target.closing() / 20)),
                String.format(Locale.ROOT, "%.0f", FlightInstruments.stopping(target.closing())));
    }

    private static void hud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        List<Line> lines = hudLines(client);
        if (lines == null) return;
        var mark = DistantTerrainView.mark();
        if (mark != null) landingMark(graphics, mark);
        int width = 0;
        for (Line line : lines) width = Math.max(width, client.font.width(line.text()));
        width = Math.min(width, graphics.guiWidth() - 28);
        UiTheme.hudPanel(graphics, 6, 6, width + 14, lines.size() * 12 + 6, UiTheme.ACCENT);
        for (int line = 0; line < lines.size(); line++)
            graphics.text(
                    client.font,
                    UiTheme.fit(client.font, lines.get(line).text(), width),
                    12,
                    10 + line * 12,
                    lines.get(line).color(),
                    false);
    }

    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RocketRegistry.ROCKET.get(), RocketRenderer::new);
        event.registerEntityRenderer(RocketRegistry.SEAT_MOUNT.get(), SeatRenderer::new);
    }

    public static void screens(RegisterMenuScreensEvent event) {
        event.register(RocketRegistry.MENU.get(), RocketScreen::new);
        event.register(RocketRegistry.CONSOLE_MENU.get(), RocketConsoleScreen::new);
        event.register(RocketRegistry.CARGO_PORT_MENU.get(), RocketCargoPortScreen::new);
        event.register(RocketRegistry.FUELING_MENU.get(), FuelingStationScreen::new);
        event.register(RocketRegistry.MONITORING_MENU.get(), RocketMonitoringScreen::new);
    }

    public static void controls(MovementInputUpdateEvent event) {
        boolean jump = event.getInput().keyPresses.jump();
        boolean toggle = RCS.consumeClick();
        boolean toggleAssist = ASSIST.consumeClick();
        boolean toggleOrbit = ORBIT.consumeClick();
        boolean mark = LANDING.consumeClick();
        if (KEYS.consumeClick()
                && event.getEntity().getVehicle() instanceof RocketEntity rocket
                && rocket.navigation() != null) showKeys = !showKeys;
        if (event.getEntity().getVehicle() instanceof RocketEntity rocket
                && (rocket.flight() == 3 || rocket.asteroidRcs() || rocket.flight() == 0 && toggle)) {
            boolean active = Minecraft.getInstance().screen == null;
            SpaceNavigation navigation = rocket.flight() == 3 ? rocket.navigation() : null;
            if (navigation != null && navigation.orbital()) {
                OrbitalMotion.Input input = active
                        ? new OrbitalMotion.Input(
                                (int) Math.signum(event.getInput().getMoveVector().y),
                                axis(STRAFE_RIGHT, STRAFE_LEFT),
                                (jump ? 1 : 0) - (DOWN.isDown() ? 1 : 0),
                                axis(PITCH_UP, PITCH_DOWN),
                                -(int) Math.signum(event.getInput().getMoveVector().x),
                                axis(ROLL_RIGHT, ROLL_LEFT),
                                BRAKE.isDown())
                        : OrbitalMotion.Input.NONE;
                ClientPacketDistributor.sendToServer(new OrbitalFlightControl(
                        rocket.getId(),
                        ++sequence,
                        input,
                        active && toggle,
                        active && toggleAssist,
                        active && toggleOrbit));
                if (active && mark) markLanding(rocket, navigation);
                jumping = jump;
                return;
            }
            ClientPacketDistributor.sendToServer(new SpaceFlightControl(
                    active ? (int) Math.signum(event.getInput().getMoveVector().y) : 0,
                    active ? -(int) Math.signum(event.getInput().getMoveVector().x) : 0,
                    active ? (jump ? 1 : 0) - (DOWN.isDown() ? 1 : 0) : 0,
                    active && toggle));
            jumping = jump;
            return;
        }
        while (RCS.consumeClick()) {}
        if (jump && !jumping && event.getEntity().getVehicle() instanceof RocketEntity)
            ClientPacketDistributor.sendToServer(new RocketControl());
        jumping = jump;
    }

    private static boolean finished(
            Map.Entry<RocketEntity, ? extends TickableSoundInstance> entry, @Nullable Level level) {
        return entry.getValue().isStopped() || entry.getKey().level() != level;
    }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ENGINE_SOUNDS.entrySet().removeIf(entry -> finished(entry, minecraft.level));
        REENTRY_SOUNDS.entrySet().removeIf(entry -> finished(entry, minecraft.level));
        if (minecraft.level == null) return;
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (!(entity instanceof RocketEntity rocket)) continue;
            if (ReentrySound.active(rocket) && !REENTRY_SOUNDS.containsKey(rocket)) {
                ReentrySound roar = new ReentrySound(rocket);
                REENTRY_SOUNDS.put(rocket, roar);
                minecraft.getSoundManager().play(roar);
            }
            if (!RocketEngineSound.active(rocket) || ENGINE_SOUNDS.containsKey(rocket)) continue;
            RocketEngineSound sound = new RocketEngineSound(rocket);
            ENGINE_SOUNDS.put(rocket, sound);
            minecraft.getSoundManager().play(sound);
        }
    }
}
