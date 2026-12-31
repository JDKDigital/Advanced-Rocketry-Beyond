package advRocketry.client.effects;

import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Shared glow and translucent surfaces, with depth-aware Fabulous compositing. */
public final class EffectRenderTypes {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("neoforge", "textures/white.png");

    public static final RenderType GLOW = RenderType.create(
            "adv_rocketry_effect_glow",
            RenderSetup.builder(EffectPipelines.GLOW).createRenderSetup());

    public static final RenderType EMISSIVE = RenderType.create(
            "adv_rocketry_emissive",
            RenderSetup.builder(EffectPipelines.EMISSIVE)
                    .withTexture("Sampler0", WHITE)
                    .useOverlay()
                    .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
                    .createRenderSetup());

    public static final RenderType EMISSIVE_HAZE = RenderType.create(
            "adv_rocketry_emissive_haze",
            RenderSetup.builder(EffectPipelines.EMISSIVE_HAZE)
                    .withTexture("Sampler0", WHITE)
                    .useOverlay()
                    .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
                    .createRenderSetup());

    public static final RenderType SMOKE = RenderType.create(
            "adv_rocketry_smoke_compatible",
            RenderSetup.builder(EffectPipelines.SURFACE)
                    .withTexture("Sampler0", WHITE)
                    .useLightmap()
                    .useOverlay()
                    .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
                    .createRenderSetup());

    private EffectRenderTypes() {}

    public static RenderType containmentGlass(Identifier texture) {
        return RenderType.create(
                "adv_rocketry_containment_glass",
                RenderSetup.builder(EffectPipelines.GLASS)
                        .withTexture("Sampler0", texture)
                        .useLightmap()
                        .useOverlay()
                        .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
                        .createRenderSetup());
    }
}
