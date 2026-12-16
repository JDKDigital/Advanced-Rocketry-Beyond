package advRocketry.rocket.client;

import advRocketry.client.effects.EffectPipelines;
import advRocketry.client.effects.ShaderCompatibility;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

/** Texture-free exhaust surfaces with depth testing and no depth writes. */
public final class RocketEffectShader {
    public static final RenderType SMOKE = RenderType.create(
            "rocket_smoke",
            RenderSetup.builder(EffectPipelines.SMOKE).bufferSize(4096).createRenderSetup());
    public static final RenderType PLUME = RenderType.create(
            "rocket_plume",
            RenderSetup.builder(EffectPipelines.PLUME).bufferSize(4096).createRenderSetup());

    private RocketEffectShader() {}

    public static boolean ready() {
        return true;
    }

    public static boolean needsCompatibilityGeometry() {
        return ShaderCompatibility.shaderPackActive();
    }
}
