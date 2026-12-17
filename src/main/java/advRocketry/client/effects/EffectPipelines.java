package advRocketry.client.effects;

import advRocketry.Main;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

public final class EffectPipelines {
    public static final BlendFunction ADDITIVE_ALPHA = new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE);
    private static final BlendFunction ALPHA =
            new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA);
    private static final DepthStencilState TEST_ONLY = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);

    private static final RenderPipeline.Snippet MATRICES = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .buildSnippet();

    private static final RenderPipeline.Snippet GLOW_SNIPPET = RenderPipeline.builder(RenderPipelines.LIGHTNING_SNIPPET)
            .withCull(false)
            .buildSnippet();

    public static final RenderPipeline GLOW = RenderPipeline.builder(GLOW_SNIPPET)
            .withLocation(id("pipeline/glow"))
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withDepthStencilState(TEST_ONLY)
            .build();

    public static final OitPipelineSet OIT_GLOW = OitPipelineSet.builder(
                    id("glow"), RenderPipeline.builder(GLOW_SNIPPET).withShaderDefine("OIT_ADDITIVE"))
            .build();

    public static final RenderPipeline EMISSIVE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(id("pipeline/emissive"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withCull(false)
            .build();

    public static final RenderPipeline SURFACE = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(id("pipeline/surface"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withCull(false)
            .build();

    public static final RenderPipeline GLASS = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(id("pipeline/containment_glass"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(TEST_ONLY)
            .withCull(false)
            .build();

    private static final RenderPipeline.Snippet HOLOGRAM_SNIPPET = world("hologram", DefaultVertexFormat.ENTITY, false);

    public static final RenderPipeline HOLOGRAM = RenderPipeline.builder(HOLOGRAM_SNIPPET)
            .withLocation(id("pipeline/hologram"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(TEST_ONLY)
            .build();

    public static final OitPipelineSet OIT_HOLOGRAM = OitPipelineSet.builder(
                    id("hologram"), RenderPipeline.builder(HOLOGRAM_SNIPPET))
            .build();

    private static final RenderPipeline.Snippet WARP_RING_SNIPPET =
            world("warp_ring", DefaultVertexFormat.POSITION_TEX_COLOR, true);

    public static final RenderPipeline WARP_RING = RenderPipeline.builder(WARP_RING_SNIPPET)
            .withLocation(id("pipeline/warp_ring"))
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withDepthStencilState(TEST_ONLY)
            .build();

    public static final OitPipelineSet OIT_WARP_RING = OitPipelineSet.builder(
                    id("warp_ring"), RenderPipeline.builder(WARP_RING_SNIPPET).withShaderDefine("OIT_ADDITIVE"))
            .build();

    private static final RenderPipeline.Snippet PLUME_SNIPPET =
            world("rocket_plume", DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, false);

    public static final RenderPipeline PLUME = RenderPipeline.builder(PLUME_SNIPPET)
            .withLocation(id("pipeline/rocket_plume"))
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withDepthStencilState(TEST_ONLY)
            .build();

    public static final OitPipelineSet OIT_PLUME = OitPipelineSet.builder(
                    id("rocket_plume"), RenderPipeline.builder(PLUME_SNIPPET).withShaderDefine("OIT_ADDITIVE"))
            .build();

    private static final RenderPipeline.Snippet SMOKE_SNIPPET =
            world("rocket_smoke", DefaultVertexFormat.POSITION_TEX_COLOR, false);

    public static final RenderPipeline SMOKE = RenderPipeline.builder(SMOKE_SNIPPET)
            .withLocation(id("pipeline/rocket_smoke"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(TEST_ONLY)
            .build();

    public static final OitPipelineSet OIT_SMOKE = OitPipelineSet.builder(
                    id("rocket_smoke"), RenderPipeline.builder(SMOKE_SNIPPET))
            .build();

    public static final RenderPipeline DISTORTION = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
            .withLocation(id("pipeline/scene_distortion"))
            .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
            .withFragmentShader(id("core/scene_distortion"))
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("SceneSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("DistortionData", UniformType.UNIFORM_BUFFER)
                    .build())
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .build();

    public static final RenderPipeline SKY_COLOR =
            sky("sky_color", DefaultVertexFormat.POSITION_COLOR, ALPHA).build();

    public static final RenderPipeline SKY_COLOR_ADDITIVE = sky(
                    "sky_color_additive", DefaultVertexFormat.POSITION_COLOR, ADDITIVE_ALPHA)
            .withVertexShader(id("core/sky_color"))
            .withFragmentShader(id("core/sky_color"))
            .build();

    public static final RenderPipeline SKY_TEXTURE = sky("sky_texture", DefaultVertexFormat.POSITION_TEX_COLOR, ALPHA)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .build();

    public static final RenderPipeline SKY_TEXTURE_ADDITIVE = sky(
                    "sky_texture_additive", DefaultVertexFormat.POSITION_TEX_COLOR, ADDITIVE_ALPHA)
            .withVertexShader(id("core/sky_texture"))
            .withFragmentShader(id("core/sky_texture"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .build();

    public static final RenderPipeline PLANET_LIGHTING = sky(
                    "sky_planet_lighting", DefaultVertexFormat.POSITION_TEX_COLOR, ALPHA)
            .withVertexShader(id("core/sky_texture"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
            .withBindGroupLayout(uniform("PlanetLighting"))
            .build();

    public static final RenderPipeline STARS = sky("sky_stars", DefaultVertexFormat.POSITION_TEX_COLOR, ADDITIVE_ALPHA)
            .withBindGroupLayout(uniform("StarData"))
            .build();

    public static final RenderPipeline GALAXY = sky("sky_galaxy", DefaultVertexFormat.POSITION_COLOR, ADDITIVE_ALPHA)
            .withBindGroupLayout(uniform("GalaxyData"))
            .build();

    public static final RenderPipeline PLANET_CLOUDS = sky("planet_clouds", DefaultVertexFormat.POSITION_TEX, ALPHA)
            .withBindGroupLayout(uniform("CloudData"))
            .build();

    private EffectPipelines() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Main.MODID, path);
    }

    private static BindGroupLayout uniform(String name) {
        return BindGroupLayout.builder()
                .withUniform(name, UniformType.UNIFORM_BUFFER)
                .build();
    }

    private static RenderPipeline.Snippet world(String name, VertexFormat format, boolean cull) {
        return RenderPipeline.builder(MATRICES)
                .withVertexShader(id("core/" + name))
                .withFragmentShader(id("core/" + name))
                .withVertexBinding(0, format)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(cull)
                .buildSnippet();
    }

    private static RenderPipeline.Builder sky(String name, VertexFormat format, BlendFunction blend) {
        return RenderPipeline.builder(MATRICES)
                .withLocation(id("pipeline/" + name))
                .withVertexShader(id("core/" + name))
                .withFragmentShader(id("core/" + name))
                .withColorTargetState(new ColorTargetState(blend))
                .withVertexBinding(0, format)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(false);
    }

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(GLOW);
        event.registerPipeline(EMISSIVE);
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
        event.registerOitPipelineSet(OIT_GLOW);
        event.registerOitPipelineSet(OIT_HOLOGRAM);
        event.registerOitPipelineSet(OIT_WARP_RING);
        event.registerOitPipelineSet(OIT_PLUME);
        event.registerOitPipelineSet(OIT_SMOKE);
    }
}
