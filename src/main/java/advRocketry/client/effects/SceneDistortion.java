package advRocketry.client.effects;

import advRocketry.AdvancedRocketryConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/** Shared, bounded scene refraction for gravity lenses and rocket heat. Render-thread owned. */
public final class SceneDistortion {
    private static final int UBO_SIZE = 13 * 16;

    private record Source(Vec3 center, float radius) {}

    private record Heat(Vec3 start, Vec3 end, float radius) {}

    private static final List<Source> pending = new ArrayList<>();
    private static final List<Heat> heat = new ArrayList<>();
    private static TextureTarget scene;
    private static int idleFrames;

    private SceneDistortion() {}

    public static void submit(Vec3 center, float radius) {
        if (pending.size() < 64) pending.add(new Source(center, radius));
    }

    public static void submitHeat(Vec3 nozzle) {
        if (heat.size() < 64) heat.add(new Heat(nozzle.add(0, -.3, 0), nozzle.add(0, -9, 0), 2.3f));
    }

    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        release();
    }

    private static void release() {
        pending.clear();
        heat.clear();
        idleFrames = 0;
        if (scene != null) {
            scene.destroyBuffers();
            scene = null;
        }
    }

    public static void render(RenderLevelStageEvent.AfterLevel event) {
        if (!AdvancedRocketryConfig.singularityDistortion()) pending.clear();
        if (!EffectProfiles.get("rocket").enabled()) heat.clear();
        if ((pending.isEmpty() && heat.isEmpty())
                || !AdvancedRocketryConfig.advancedVfx()
                || AdvancedRocketryConfig.reducedMotion()
                || AdvancedRocketryConfig.effectDetail() < 2
                || ShaderCompatibility.shaderPackActive()) {
            pending.clear();
            heat.clear();
            if (++idleFrames > 120) release();
            return;
        }
        idleFrames = 0;
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        RenderTarget target = client.gameRenderer.mainRenderTarget();
        var camera = event.getLevelRenderState().cameraRenderState;
        Vec3 cameraPosition = camera.pos;
        pending.sort(Comparator.comparingDouble(source -> source.center.distanceToSqr(cameraPosition)));
        var chosen = List.copyOf(pending.subList(0, Math.min(4, pending.size())));
        pending.clear();
        heat.sort(Comparator.comparingDouble(source -> source.start.distanceToSqr(cameraPosition)));
        var chosenHeat = List.copyOf(heat.subList(0, Math.min(4, heat.size())));
        heat.clear();
        if (target.width <= 0 || target.height <= 0) return;
        if (scene == null)
            scene = new TextureTarget(
                    "adv_rocketry scene distortion",
                    target.width,
                    target.height,
                    target.getColorTexture().getFormat(),
                    target.getDepthTexture().getFormat());
        else if (scene.width != target.width || scene.height != target.height)
            scene.resize(target.width, target.height);
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(
                target.getColorTexture(), scene.getColorTexture(), 0, 0, 0, 0, 0, target.width, target.height);
        scene.copyDepthFrom(target);
        Matrix4fc view = event.getModelViewMatrix();
        Matrix4fc projection = camera.projectionMatrix;
        Vector4f[] lenses = new Vector4f[4];
        for (int i = 0; i < 4; i++) {
            Vector4f lens = new Vector4f(-10, -10, 0, 0);
            if (i < chosen.size()) {
                var source = chosen.get(i);
                Vec3 relative = source.center.subtract(cameraPosition);
                Vector4f transformed = new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1);
                view.transform(transformed);
                if (transformed.z < -source.radius * 1.5f) {
                    Vector4f center = projection.transform(new Vector4f(transformed));
                    Vector4f edge = projection.transform(new Vector4f(transformed).add(source.radius, 0, 0, 0));
                    Vector4f front = projection.transform(new Vector4f(transformed).add(0, 0, source.radius, 0));
                    lens.set(
                            center.x / center.w * .5f + .5f,
                            center.y / center.w * .5f + .5f,
                            Math.abs(edge.x / edge.w - center.x / center.w) * .5f,
                            depth(front.z / front.w));
                }
            }
            lenses[i] = lens;
        }
        Vector4f[] starts = new Vector4f[4];
        Vector4f[] ends = new Vector4f[4];
        for (int i = 0; i < 4; i++) {
            Vector4f start = new Vector4f(-10, -10, 0, 0);
            Vector4f end = new Vector4f(-10, -10, 0, 0);
            if (i < chosenHeat.size()) {
                var source = chosenHeat.get(i);
                start = projectHeat(source.start, source.radius, cameraPosition, view, projection);
                end = projectHeat(source.end, source.radius, cameraPosition, view, projection);
                if (start.z == 0 || end.z == 0) {
                    start.z = 0;
                    end.z = 0;
                }
            }
            starts[i] = start;
            ends[i] = end;
        }
        float heatTime = (float) EffectGeometry.time(
                client.level,
                client.getDeltaTracker().getGameTimeDeltaPartialTick(false),
                EffectProfiles.get("rocket"));
        float heatStrength = EffectProfiles.get("rocket").opacity();
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        EffectDraw.with(EffectPipelines.DISTORTION)
                .texture("SceneSampler", scene.getColorTextureView(), sampler)
                .texture("DepthSampler", scene.getDepthTextureView(), sampler)
                .uniform("DistortionData", UBO_SIZE, builder -> {
                    for (Vector4f lens : lenses) builder.putVec4(lens.x, lens.y, lens.z, lens.w);
                    for (Vector4f start : starts) builder.putVec4(start.x, start.y, start.z, start.w);
                    for (Vector4f end : ends) builder.putVec4(end.x, end.y, end.z, end.w);
                    builder.putVec4(target.width, target.height, heatTime, heatStrength);
                })
                .drawFullscreen();
    }

    private static float depth(float ndc) {
        return RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? ndc : ndc * .5f + .5f;
    }

    private static Vector4f projectHeat(Vec3 point, float radius, Vec3 camera, Matrix4fc view, Matrix4fc projection) {
        Vec3 relative = point.subtract(camera);
        var transformed = new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1);
        view.transform(transformed);
        if (transformed.z >= -radius) return new Vector4f(-10, -10, 0, 0);
        var center = projection.transform(new Vector4f(transformed));
        var edge = projection.transform(new Vector4f(transformed).add(radius, 0, 0, 0));
        var front = projection.transform(new Vector4f(transformed).add(0, 0, radius, 0));
        return new Vector4f(
                center.x / center.w * .5f + .5f,
                center.y / center.w * .5f + .5f,
                Math.abs(edge.x / edge.w - center.x / center.w) * .5f,
                depth(front.z / front.w));
    }
}
