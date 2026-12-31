// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.space.client;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.client.effects.ShaderCompatibility;
import advRocketry.life.AtmosphereSync;
import advRocketry.life.SpaceSuitItem;
import advRocketry.orbit.BeaconFinderItem;
import advRocketry.rocket.RocketEntity;
import advRocketry.space.AtmosphereVisuals;
import advRocketry.space.GalaxySync;
import advRocketry.space.Planet;
import advRocketry.space.TerrainType;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.CustomSkyboxRenderer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Atmosphere-dependent native sky behavior, using synchronized original planet properties. */
public final class PlanetEffects {
    private static final CustomSkyboxRenderer SUPPRESS_VANILLA_SKY = new CustomSkyboxRenderer() {
        @Override
        public boolean renderSky(
                LevelRenderState levelRenderState,
                SkyRenderState skyRenderState,
                Matrix4fc modelViewMatrix,
                Runnable setupFog) {
            return true;
        }
    };
    private static final double SHADER_CLOUDS_BELOW = -100000;
    private static Planet drawing;

    private PlanetEffects() {}

    private static boolean overworld(Level level) {
        return level.dimension() == Level.OVERWORLD;
    }

    private static boolean space(Planet planet) {
        return planet != null && planet.terrain == TerrainType.SPACE;
    }

    private static Planet planet(Level level) {
        return level == null ? null : GalaxySync.clientPlanet(level.dimension().identifier());
    }

    public static double packCloudHeight(double height) {
        Planet planet = planet(Minecraft.getInstance().level);
        return planet != null && (space(planet) || planet.atmosphere <= 75) ? SHADER_CLOUDS_BELOW : height;
    }

    static boolean visor(String id) {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        var helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        return helmet.getItem() instanceof SpaceSuitItem suit && suit.countModule(helmet, id) > 0;
    }

    private static boolean customConfigured(Level level, Planet planet) {
        return !planet.skyRenderOverride
                && (overworld(level)
                        ? AdvancedRocketryConfig.overworldSkyOverride()
                        : AdvancedRocketryConfig.skyOverride(space(planet)));
    }

    public static void extract(ExtractLevelRenderStateEvent event) {
        drawing = null;
        var level = event.getLevel();
        Planet planet = planet(level);
        if (planet == null) return;
        Camera camera = event.getCamera();
        LevelRenderState state = event.getRenderState();
        var player = Minecraft.getInstance().player;
        boolean freeFlight =
                player != null && player.getVehicle() instanceof RocketEntity rocket && rocket.navigation() != null;
        boolean custom = customConfigured(level, planet);
        boolean active = (freeFlight || custom)
                && !(camera.entity() instanceof LivingEntity living
                        && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)))
                && camera.getFluidInCamera() == FogType.NONE;
        if (active) {
            drawing = planet;
            state.customSkyboxRenderer = SUPPRESS_VANILLA_SKY;
        }
        if (space(planet) || planet.atmosphere <= 75 || custom) state.cloudColor = 0;
    }

    public static void afterSky(RenderLevelStageEvent.AfterSky event) {
        Planet planet = drawing;
        var client = Minecraft.getInstance();
        if (planet == null || client.level == null || ShaderCompatibility.shadowPass()) return;
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        PlanetSky.render(client.level, planet, new Matrix4f(event.getModelViewMatrix()), partialTick, () -> {});
    }

    public static void fogColor(ViewportEvent.ComputeFogColor event) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        Planet planet = planet(level);
        boolean overworld = overworld(level);
        if (space(planet) || planet != null && planet.atmosphere == 0) {
            event.setRed(0);
            event.setGreen(0);
            event.setBlue(0);
            return;
        }
        if (overworld || planet == null) return;
        Vec3 color = new Vec3(event.getRed(), event.getGreen(), event.getBlue());
        Vec3 tint = SkyDraw.rgb(planet.fogColor);
        if (!planet.colorOverride) tint = tint.multiply(color);
        float partialTick = (float) event.getPartialTick();
        tint = tint.scale(PlanetSky.illumination(
                planet, PlanetSky.dayAngle(level, partialTick), level.getGameTime() + (double) partialTick));
        event.setRed((float) Math.clamp(tint.x, 0, 1));
        event.setGreen((float) Math.clamp(tint.y, 0, 1));
        event.setBlue((float) Math.clamp(tint.z, 0, 1));
    }

    public static void disconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        drawing = null;
        AtmosphereSync.clearClient();
        BeaconFinderItem.clearClient();
        GalaxySync.clearClient();
        PlanetSky.clear();
        DistantTerrainView.clear();
    }

    public static void fog(ViewportEvent.RenderFog event) {
        var client = Minecraft.getInstance();
        if (client.level == null
                || !(event.getEnvironment() instanceof AtmosphericFogEnvironment)
                || event.getType() != FogType.ATMOSPHERIC) return;
        if (event.getCamera().entity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) return;
        Planet planet = GalaxySync.clientPlanet(client.level.dimension().identifier());
        if (planet == null) return;
        int pressure = AtmosphereSync.clientPressure(client.level.dimension().identifier(), planet.atmosphere);
        var fog = AtmosphereVisuals.fog(pressure, visor("atmosphere_upgrade"), event.getFogData().renderDistanceEnd);
        event.setNearPlaneDistance(DistantTerrainView.fog(planet, fog.near()));
        event.setFarPlaneDistance(DistantTerrainView.fog(planet, fog.far()));
    }
}
