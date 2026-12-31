package advRocketry.client.effects;

import advRocketry.Main;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

public final class EffectPipelines {
    public static final BlendFunction ADDITIVE_ALPHA = new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE);
    private static final DepthStencilState TEST_ONLY = new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false);

    public static final RenderPipeline GLOW = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(id("pipeline/glow"))
            .withVertexShader(Identifier.withDefaultNamespace("core/rendertype_lightning"))
            .withFragmentShader(Identifier.withDefaultNamespace("core/rendertype_lightning"))
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
            .withDepthStencilState(TEST_ONLY)
            .withCull(false)
            .build();

    public static final RenderPipeline EMISSIVE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(id("pipeline/emissive"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withSampler("Sampler1")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withCull(false)
            .build();

    public static final RenderPipeline EMISSIVE_HAZE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(id("pipeline/emissive_haze"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withSampler("Sampler1")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(TEST_ONLY)
            .withCull(false)
            .build();

    public static final RenderPipeline SURFACE = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(id("pipeline/surface"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withSampler("Sampler1")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withCull(false)
            .build();

    public static final RenderPipeline GLASS = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(id("pipeline/containment_glass"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withSampler("Sampler1")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(TEST_ONLY)
            .withCull(false)
            .build();

    public static final RenderPipeline HOLOGRAM = RenderPipeline.builder(
                    RenderPipelines.MATRICES_PROJECTION_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(id("pipeline/hologram"))
            .withVertexShader(id("core/hologram"))
            .withFragmentShader(id("core/hologram"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .withDepthStencilState(TEST_ONLY)
            .withCull(false)
            .build();

    public static final RenderPipeline WARP_RING = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(id("pipeline/warp_ring"))
            .withVertexShader(id("core/warp_ring"))
            .withFragmentShader(id("core/warp_ring"))
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withDepthStencilState(TEST_ONLY)
            .withCull(true)
            .build();

    public static final RenderPipeline PLUME = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(id("pipeline/rocket_plume"))
            .withVertexShader(id("core/rocket_plume"))
            .withFragmentShader(id("core/rocket_plume"))
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS)
            .withDepthStencilState(TEST_ONLY)
            .withCull(false)
            .build();

    public static final RenderPipeline SMOKE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(id("pipeline/rocket_smoke"))
            .withVertexShader(id("core/rocket_smoke"))
            .withFragmentShader(id("core/rocket_smoke"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withDepthStencilState(TEST_ONLY)
            .withCull(false)
            .build();

    public static final RenderPipeline DISTORTION = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
            .withLocation(id("pipeline/scene_distortion"))
            .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
            .withFragmentShader(id("core/scene_distortion"))
            .withSampler("SceneSampler")
            .withSampler("DepthSampler")
            .withUniform("DistortionData", UniformType.UNIFORM_BUFFER)
            .withCull(false)
            .build();

    public static final RenderPipeline SKY_COLOR = sky(
                    "sky_color",
                    DefaultVertexFormat.POSITION_COLOR,
                    new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA))
            .build();

    public static final RenderPipeline SKY_COLOR_ADDITIVE = sky(
                    "sky_color_additive", DefaultVertexFormat.POSITION_COLOR, ADDITIVE_ALPHA)
            .withVertexShader(id("core/sky_color"))
            .withFragmentShader(id("core/sky_color"))
            .build();

    public static final RenderPipeline SKY_TEXTURE = sky(
                    "sky_texture",
                    DefaultVertexFormat.POSITION_TEX_COLOR,
                    new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA))
            .withSampler("Sampler0")
            .build();

    public static final RenderPipeline SKY_TEXTURE_ADDITIVE = sky(
                    "sky_texture_additive", DefaultVertexFormat.POSITION_TEX_COLOR, ADDITIVE_ALPHA)
            .withVertexShader(id("core/sky_texture"))
            .withFragmentShader(id("core/sky_texture"))
            .withSampler("Sampler0")
            .build();

    public static final RenderPipeline PLANET_LIGHTING = sky(
                    "sky_planet_lighting",
                    DefaultVertexFormat.POSITION_TEX_COLOR,
                    new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA))
            .withVertexShader(id("core/sky_texture"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withUniform("PlanetLighting", UniformType.UNIFORM_BUFFER)
            .build();

    public static final RenderPipeline STARS = sky("sky_stars", DefaultVertexFormat.POSITION_TEX_COLOR, ADDITIVE_ALPHA)
            .withUniform("StarData", UniformType.UNIFORM_BUFFER)
            .build();

    public static final RenderPipeline GALAXY = sky("sky_galaxy", DefaultVertexFormat.POSITION_COLOR, ADDITIVE_ALPHA)
            .withUniform("GalaxyData", UniformType.UNIFORM_BUFFER)
            .build();

    public static final RenderPipeline PLANET_CLOUDS = sky(
                    "planet_clouds",
                    DefaultVertexFormat.POSITION_TEX,
                    new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA))
            .withUniform("CloudData", UniformType.UNIFORM_BUFFER)
            .withUniform("Globals", UniformType.UNIFORM_BUFFER)
            .build();

    public static final RenderPipeline SKY_TERRAIN = sky(
                    "sky_terrain",
                    DefaultVertexFormat.POSITION_COLOR,
                    new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA))
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withUniform("TerrainData", UniformType.UNIFORM_BUFFER)
            .build();

    public static final RenderPipeline ARRIVAL = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
            .withLocation(id("pipeline/arrival"))
            .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
            .withFragmentShader(id("core/arrival"))
            .withSampler("PictureSampler")
            .withUniform("ArrivalData", UniformType.UNIFORM_BUFFER)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build();

    private EffectPipelines() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Main.MODID, path);
    }

    private static RenderPipeline.Builder sky(String name, VertexFormat format, BlendFunction blend) {
        return RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
                .withLocation(id("pipeline/" + name))
                .withVertexShader(id("core/" + name))
                .withFragmentShader(id("core/" + name))
                .withColorTargetState(new ColorTargetState(blend))
                .withVertexFormat(format, VertexFormat.Mode.QUADS)
                .withCull(false);
    }

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(GLOW);
        event.registerPipeline(EMISSIVE);
        event.registerPipeline(EMISSIVE_HAZE);
        event.registerPipeline(SURFACE);
        event.registerPipeline(GLASS);
        event.registerPipeline(HOLOGRAM);
        event.registerPipeline(WARP_RING);
        event.registerPipeline(PLUME);
        event.registerPipeline(SMOKE);
        event.registerPipeline(DISTORTION);
        event.registerPipeline(SKY_COLOR);
        event.registerPipeline(SKY_COLOR_ADDITIVE);
        event.registerPipeline(SKY_TEXTURE);
        event.registerPipeline(SKY_TEXTURE_ADDITIVE);
        event.registerPipeline(PLANET_LIGHTING);
        event.registerPipeline(STARS);
        event.registerPipeline(GALAXY);
        event.registerPipeline(PLANET_CLOUDS);
        event.registerPipeline(SKY_TERRAIN);
        event.registerPipeline(ARRIVAL);
        ShaderCompatibility.copyShaders(RenderPipelines.LIGHTNING, GLOW);
        ShaderCompatibility.copyShaders(RenderPipelines.ENTITY_TRANSLUCENT_EMISSIVE, EMISSIVE);
        ShaderCompatibility.copyShaders(RenderPipelines.ENTITY_TRANSLUCENT_EMISSIVE, EMISSIVE_HAZE);
        ShaderCompatibility.copyShaders(RenderPipelines.ENTITY_TRANSLUCENT, SURFACE);
        ShaderCompatibility.copyShaders(RenderPipelines.ENTITY_TRANSLUCENT, GLASS);
    }
}
