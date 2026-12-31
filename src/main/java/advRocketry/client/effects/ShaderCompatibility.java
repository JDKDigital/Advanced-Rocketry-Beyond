package advRocketry.client.effects;

import com.mojang.blaze3d.opengl.DirectStateAccess;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.opengl.GlTextureView;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.neoforged.fml.ModList;

/** Optional Iris public API bridge without a mandatory shader-loader dependency. */
public final class ShaderCompatibility {
    private record Api(Object instance, Method active, Method shadow) {}

    private record World(
            Method manager,
            Method pipeline,
            Method overriding,
            Field beforeTranslucent,
            Field opaque,
            Field translucent,
            Method framebuffer) {}

    private static final class WorldTexture extends GlTexture {
        private WorldTexture(GpuTexture main) {
            super(
                    main.usage(),
                    "adv_rocketry shader world",
                    main.getFormat(),
                    main.getWidth(0),
                    main.getHeight(0),
                    1,
                    1,
                    0);
        }
    }

    private static final class WorldView extends GlTextureView {
        private final int framebuffer;

        private WorldView(GpuTexture main, int framebuffer) {
            super(new WorldTexture(main), 0, 1);
            this.framebuffer = framebuffer;
        }

        @Override
        public int getFbo(DirectStateAccess access, GpuTexture depth) {
            return framebuffer;
        }
    }

    private static final Api API = findApi();
    private static final World WORLD = findWorld();
    private static boolean failed;
    private static boolean worldFailed;

    private ShaderCompatibility() {}

    private static Api findApi() {
        if (!ModList.get().isLoaded("iris")) return null;
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return new Api(
                    type.getMethod("getInstance").invoke(null),
                    type.getMethod("isShaderPackInUse"),
                    type.getMethod("isRenderingShadowPass"));
        } catch (ReflectiveOperationException error) {
            LogUtils.getLogger().warn("Iris rendering API unavailable", error);
            return null;
        }
    }

    private static World findWorld() {
        if (API == null) return null;
        try {
            Class<?> rendering = Class.forName("net.irisshaders.iris.pipeline.IrisRenderingPipeline");
            Field opaque = rendering.getDeclaredField("defaultFB");
            Field translucent = rendering.getDeclaredField("defaultFBAlt");
            opaque.setAccessible(true);
            translucent.setAccessible(true);
            return new World(
                    Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager"),
                    Class.forName("net.irisshaders.iris.pipeline.PipelineManager")
                            .getMethod("getPipelineNullable"),
                    rendering.getMethod("shouldOverrideShaders"),
                    rendering.getField("isBeforeTranslucent"),
                    opaque,
                    translucent,
                    Class.forName("net.irisshaders.iris.gl.framebuffer.GlFramebuffer")
                            .getMethod("getId"));
        } catch (ReflectiveOperationException | RuntimeException error) {
            LogUtils.getLogger()
                    .warn("Iris world targets unavailable, the planet sky is not drawn with shaders", error);
            return null;
        }
    }

    public static GpuTextureView worldView(GpuTextureView main) {
        if (WORLD == null || worldFailed || !shaderPackActive()) return main;
        try {
            Object pipeline = WORLD.pipeline().invoke(WORLD.manager().invoke(null));
            if (!WORLD.overriding().getDeclaringClass().isInstance(pipeline)
                    || !(boolean) WORLD.overriding().invoke(pipeline)) return main;
            Field target = WORLD.beforeTranslucent().getBoolean(pipeline) ? WORLD.opaque() : WORLD.translucent();
            return new WorldView(main.texture(), (int) WORLD.framebuffer().invoke(target.get(pipeline)));
        } catch (ReflectiveOperationException | RuntimeException error) {
            worldFailed = true;
            LogUtils.getLogger().warn("Cannot draw into the Iris world target", error);
            return main;
        }
    }

    public static void copyShaders(RenderPipeline from, RenderPipeline to) {
        if (API == null) return;
        try {
            Class.forName("net.irisshaders.iris.pipeline.IrisPipelines")
                    .getMethod("copyPipeline", RenderPipeline.class, RenderPipeline.class)
                    .invoke(null, from, to);
        } catch (ReflectiveOperationException error) {
            LogUtils.getLogger().warn("Cannot assign Iris shaders to {}", to.getLocation(), error);
        }
    }

    public static boolean shaderPackActive() {
        return API != null && query(API.active());
    }

    public static boolean shadowPass() {
        return API != null && query(API.shadow());
    }

    private static boolean query(Method method) {
        if (failed) return false;
        try {
            return (boolean) method.invoke(API.instance());
        } catch (ReflectiveOperationException error) {
            failed = true;
            LogUtils.getLogger().warn("Cannot query Iris rendering state", error);
            return false;
        }
    }
}
