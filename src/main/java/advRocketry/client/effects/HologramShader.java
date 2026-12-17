package advRocketry.client.effects;

import advRocketry.AdvancedRocketryConfig;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Procedural scanning surfaces; no baked texture or per-frame texture uploads. */
public final class HologramShader {
    private static final RenderType SURFACE = RenderType.create(
            "adv_rocketry_hologram",
            RenderSetup.builder(EffectPipelines.HOLOGRAM)
                    .setOitPipelines(EffectPipelines.OIT_HOLOGRAM)
                    .createRenderSetup());

    private HologramShader() {}

    public static boolean active() {
        return !ShaderCompatibility.shaderPackActive()
                && AdvancedRocketryConfig.advancedVfx()
                && EffectProfiles.get("hologram").enabled();
    }

    public static RenderType surface(Identifier fallback) {
        return active() ? SURFACE : RenderTypes.entityTranslucent(fallback);
    }

    public static int motionCode() {
        return AdvancedRocketryConfig.reducedMotion()
                ? 0
                : Math.round(EffectProfiles.get("hologram").speed() * 256);
    }
}
