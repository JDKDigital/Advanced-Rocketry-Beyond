package advRocketry.client.effects;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Shared glow and translucent surfaces, with depth-aware Fabulous compositing. */
public final class EffectRenderTypes {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("neoforge", "textures/white.png");

    public static final RenderType GLOW = RenderType.create(
            "adv_rocketry_effect_glow",
            RenderSetup.builder(EffectPipelines.GLOW)
                    .setOitPipelines(EffectPipelines.OIT_GLOW)
                    .createRenderSetup());

    public static final RenderType EMISSIVE = RenderType.create(
            "adv_rocketry_emissive",
            RenderSetup.builder(EffectPipelines.EMISSIVE)
                    .setOitPipelines(RenderPipelines.OIT_ENTITY_EMISSIVE)
                    .withTexture("Sampler0", WHITE)
                    .useOverlay()
                    .createRenderSetup());

    public static final RenderType SMOKE = RenderType.create(
            "adv_rocketry_smoke_compatible",
            RenderSetup.builder(EffectPipelines.SURFACE)
                    .setOitPipelines(RenderPipelines.OIT_ENTITY)
                    .withTexture("Sampler0", WHITE)
                    .useLightmap()
                    .useOverlay()
                    .createRenderSetup());

    private EffectRenderTypes() {}

    public static RenderType containmentGlass(Identifier texture) {
        return RenderType.create(
                "adv_rocketry_containment_glass",
                RenderSetup.builder(EffectPipelines.GLASS)
                        .setOitPipelines(RenderPipelines.OIT_ENTITY)
                        .withTexture("Sampler0", texture)
                        .useLightmap()
                        .useOverlay()
                        .createRenderSetup());
    }
}
